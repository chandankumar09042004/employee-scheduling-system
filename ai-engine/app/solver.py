from __future__ import annotations

import time as py_time
from collections import defaultdict
from dataclasses import dataclass
from datetime import date, datetime, timedelta
from typing import Dict, List, Optional, Set, Tuple

from ortools.sat.python import cp_model

from app.schemas import (
    ConflictDiagnostic,
    EmployeeFairnessMetric,
    EmployeeInput,
    ExistingAssignmentInput,
    GeneratedAssignment,
    ScheduleGenerationRequest,
    ScheduleGenerationResponse,
    ScheduleValidationRequest,
    ScheduleValidationResponse,
    SchedulingRulesInput,
    ShiftInput,
)


@dataclass(frozen=True)
class ShiftMeta:
    shift: ShiftInput
    start_dt: datetime
    end_dt: datetime
    net_minutes: int
    is_night: bool
    iso_week: Tuple[int, int]
    day_name: str


@dataclass
class RelaxationFlags:
    ignore_rest_hours: bool = False
    ignore_weekly_hours: bool = False
    ignore_night_cap: bool = False
    ignore_off_days: bool = False
    ignore_consecutive_days: bool = False
    ignore_skill_match: bool = False


def compute_shift_meta(shift: ShiftInput) -> ShiftMeta:
    crosses = shift.crosses_midnight or (shift.end_time <= shift.start_time)
    start_dt = datetime.combine(shift.shift_date, shift.start_time)
    end_date = shift.shift_date + timedelta(days=1 if crosses else 0)
    end_dt = datetime.combine(end_date, shift.end_time)
    total_mins = int((end_dt - start_dt).total_seconds() // 60)
    net_minutes = max(0, total_mins - shift.break_duration_minutes)
    is_night = (
        shift.shift_type.upper() == "NIGHT"
        or crosses
        or shift.start_time.hour >= 20
        or shift.start_time.hour < 5
    )
    iso = shift.shift_date.isocalendar()
    return ShiftMeta(
        shift=shift,
        start_dt=start_dt,
        end_dt=end_dt,
        net_minutes=net_minutes,
        is_night=is_night,
        iso_week=(iso.year, iso.week),
        day_name=shift.shift_date.strftime("%A").upper(),
    )


def intervals_conflict(
    start1: datetime,
    end1: datetime,
    start2: datetime,
    end2: datetime,
    min_rest_hours: int,
) -> Tuple[bool, str]:
    """Return (True, reason) if two shifts overlap or violate minimum rest hours."""
    if start1 < end2 and start2 < end1:
        return True, "OVERLAP"
    if min_rest_hours > 0:
        if end1 <= start2:
            gap_hours = (start2 - end1).total_seconds() / 3600.0
        else:
            gap_hours = (start1 - end2).total_seconds() / 3600.0
        if gap_hours < min_rest_hours:
            return True, f"REST_VIOLATION ({gap_hours:.1f}h < {min_rest_hours}h)"
    return False, ""


def check_employee_shift_eligibility(
    emp: EmployeeInput,
    meta: ShiftMeta,
    rules: SchedulingRulesInput,
    existing_for_emp: List[ExistingAssignmentInput],
    ignore_rest_hours: bool = False,
) -> Tuple[bool, Optional[str]]:
    if emp.employment_status.upper() != "ACTIVE":
        return False, "INACTIVE_EMPLOYEE"

    if rules.enforce_department_match and emp.department_id != meta.shift.department_id:
        return False, "DEPARTMENT_MISMATCH"

    if meta.shift.shift_date in set(emp.approved_leave_dates):
        return False, "APPROVED_LEAVE"

    avail_map = {a.day_of_week.upper(): a for a in emp.availability}
    slot = avail_map.get(meta.day_name)
    if slot is not None:
        if not slot.is_available:
            return False, "UNAVAILABLE_DAY"
        if (
            not meta.shift.crosses_midnight
            and meta.shift.end_time > meta.shift.start_time
            and slot.available_from is not None
            and slot.available_to is not None
        ):
            if meta.shift.start_time < slot.available_from or meta.shift.end_time > slot.available_to:
                return False, "OUTSIDE_AVAILABILITY_WINDOW"

    rest_hours = 0 if ignore_rest_hours else rules.min_rest_hours_between_shifts
    for ex in existing_for_emp:
        conflict, reason = intervals_conflict(
            meta.start_dt, meta.end_dt, ex.start_datetime, ex.end_datetime, rest_hours
        )
        if conflict:
            return False, f"EXISTING_SHIFT_{reason}"

    return True, None


def _preference_bonus(emp: EmployeeInput, meta: ShiftMeta) -> int:
    s_type = meta.shift.shift_type.upper()
    avail_map = {a.day_of_week.upper(): a for a in emp.availability}
    slot = avail_map.get(meta.day_name)
    if slot and slot.preferred_shift_type and slot.preferred_shift_type.upper() != "ANY":
        return 2 if slot.preferred_shift_type.upper() == s_type else 0
    if emp.shift_preference and emp.shift_preference.upper() != "ANY":
        return 1 if emp.shift_preference.upper() == s_type else 0
    return 0


def _build_and_solve(
    request: ScheduleGenerationRequest,
    shift_metas: List[ShiftMeta],
    existing_by_emp: Dict[int, List[ExistingAssignmentInput]],
    relax: RelaxationFlags,
    time_limit_seconds: float,
) -> Tuple[int, Optional[cp_model.CpSolver], Dict[Tuple[int, int], cp_model.IntVar]]:
    model = cp_model.CpModel()
    rules = request.rules

    emp_skills_lower: Dict[int, Set[str]] = {
        e.id: {s.strip().lower() for s in e.skills if s.strip()} for e in request.employees
    }

    # Decision variables x[(emp_id, shift_id)] only for eligible pairs
    x: Dict[Tuple[int, int], cp_model.IntVar] = {}
    eligible_emps_per_shift: Dict[int, List[EmployeeInput]] = defaultdict(list)
    eligible_shifts_per_emp: Dict[int, List[ShiftMeta]] = defaultdict(list)

    for meta in shift_metas:
        for emp in request.employees:
            ok, _ = check_employee_shift_eligibility(
                emp,
                meta,
                rules,
                existing_by_emp.get(emp.id, []),
                ignore_rest_hours=relax.ignore_rest_hours,
            )
            if ok:
                var = model.NewBoolVar(f"x_e{emp.id}_s{meta.shift.id}")
                x[(emp.id, meta.shift.id)] = var
                eligible_emps_per_shift[meta.shift.id].append(emp)
                eligible_shifts_per_emp[emp.id].append(meta)

    # 1. Required staffing per shift
    for meta in shift_metas:
        vars_for_shift = [x[(e.id, meta.shift.id)] for e in eligible_emps_per_shift[meta.shift.id]]
        model.Add(sum(vars_for_shift) == meta.shift.required_employees)

    # 2. Required skills per shift
    if rules.enforce_skill_match and not relax.ignore_skill_match:
        for meta in shift_metas:
            for req_skill in meta.shift.required_skills:
                req_norm = req_skill.strip().lower()
                if not req_norm:
                    continue
                skilled_vars = [
                    x[(e.id, meta.shift.id)]
                    for e in eligible_emps_per_shift[meta.shift.id]
                    if req_norm in emp_skills_lower[e.id]
                ]
                model.Add(sum(skilled_vars) >= 1)

    # 3. Pairwise overlap & minimum rest period between candidate shifts
    rest_hours = 0 if relax.ignore_rest_hours else rules.min_rest_hours_between_shifts
    for emp in request.employees:
        emp_shifts = eligible_shifts_per_emp.get(emp.id, [])
        n = len(emp_shifts)
        for i in range(n):
            for j in range(i + 1, n):
                s1 = emp_shifts[i]
                s2 = emp_shifts[j]
                conflict, _ = intervals_conflict(
                    s1.start_dt, s1.end_dt, s2.start_dt, s2.end_dt, rest_hours
                )
                if conflict:
                    model.Add(x[(emp.id, s1.shift.id)] + x[(emp.id, s2.shift.id)] <= 1)

    # Index shifts by employee -> week and employee -> date
    existing_week_minutes: Dict[Tuple[int, Tuple[int, int]], int] = defaultdict(int)
    existing_week_nights: Dict[Tuple[int, Tuple[int, int]], int] = defaultdict(int)
    for emp_id, ex_list in existing_by_emp.items():
        for ex in ex_list:
            iso = ex.shift_date.isocalendar()
            wk = (iso.year, iso.week)
            existing_week_minutes[(emp_id, wk)] += ex.net_minutes
            if ex.is_night:
                existing_week_nights[(emp_id, wk)] += 1

    # All distinct dates in period
    period_dates: List[date] = []
    cur = request.start_date
    while cur <= request.end_date:
        period_dates.append(cur)
        cur += timedelta(days=1)

    dates_by_week: Dict[Tuple[int, int], List[date]] = defaultdict(list)
    for d in period_dates:
        iso = d.isocalendar()
        dates_by_week[(iso.year, iso.week)].append(d)

    # 4. Weekly max hours, weekly max night shifts, worked_day indicators, off days, consecutive days
    for emp in request.employees:
        emp_shifts = eligible_shifts_per_emp.get(emp.id, [])
        shifts_by_week: Dict[Tuple[int, int], List[ShiftMeta]] = defaultdict(list)
        shifts_by_date: Dict[date, List[ShiftMeta]] = defaultdict(list)
        for meta in emp_shifts:
            shifts_by_week[meta.iso_week].append(meta)
            shifts_by_date[meta.shift.shift_date].append(meta)

        if not relax.ignore_weekly_hours:
            for wk, wk_shifts in shifts_by_week.items():
                already_mins = existing_week_minutes.get((emp.id, wk), 0)
                max_mins = max(0, emp.weekly_working_hours * 60 - already_mins)
                model.Add(
                    sum(meta.net_minutes * x[(emp.id, meta.shift.id)] for meta in wk_shifts) <= max_mins
                )

        if not relax.ignore_night_cap and rules.max_night_shifts_per_week >= 0:
            for wk, wk_shifts in shifts_by_week.items():
                night_vars = [x[(emp.id, meta.shift.id)] for meta in wk_shifts if meta.is_night]
                if night_vars:
                    already_nights = existing_week_nights.get((emp.id, wk), 0)
                    cap = max(0, rules.max_night_shifts_per_week - already_nights)
                    model.Add(sum(night_vars) <= cap)

        # Daily work indicator variables
        worked_day: Dict[date, cp_model.IntVar] = {}
        for d in period_dates:
            day_shifts = shifts_by_date.get(d, [])
            if not day_shifts:
                w = model.NewConstant(0)
            else:
                w = model.NewBoolVar(f"worked_e{emp.id}_{d.isoformat()}")
                day_vars = [x[(emp.id, m.shift.id)] for m in day_shifts]
                for dv in day_vars:
                    model.Add(w >= dv)
                model.Add(w <= sum(day_vars))
            worked_day[d] = w

        # Weekly off days
        if not relax.ignore_off_days and rules.min_weekly_off_days > 0:
            max_work_days_per_week = max(0, 7 - rules.min_weekly_off_days)
            for wk, wk_dates in dates_by_week.items():
                if len(wk_dates) > max_work_days_per_week:
                    model.Add(sum(worked_day[d] for d in wk_dates) <= max_work_days_per_week)

        # Max consecutive work days
        if not relax.ignore_consecutive_days and rules.max_consecutive_work_days > 0:
            window_size = rules.max_consecutive_work_days + 1
            if len(period_dates) >= window_size:
                for idx in range(len(period_dates) - window_size + 1):
                    win = period_dates[idx : idx + window_size]
                    model.Add(sum(worked_day[d] for d in win) <= rules.max_consecutive_work_days)

            # Respect trailing consecutive work days immediately preceding start_date
            prev_streak = max(0, emp.consecutive_work_days_before_period)
            if prev_streak > 0:
                allowed_initial = max(0, rules.max_consecutive_work_days - prev_streak)
                initial_check_len = min(len(period_dates), allowed_initial + 1)
                if initial_check_len > allowed_initial:
                    model.Add(
                        sum(worked_day[period_dates[i]] for i in range(initial_check_len))
                        <= allowed_initial
                    )

    # 5. Soft Objectives: Hours fairness, Night shift fairness, Employee preference
    active_emps = [e for e in request.employees if e.employment_status.upper() == "ACTIVE"]
    if active_emps and shift_metas:
        max_possible_mins = sum(m.net_minutes for m in shift_metas)
        total_mins_vars = []
        night_cnt_vars = []
        pref_terms = []

        max_nights_bound = len(shift_metas) + max((e.previous_night_shifts_count for e in active_emps), default=0)

        for emp in active_emps:
            emp_shifts = eligible_shifts_per_emp.get(emp.id, [])
            t_mins = model.NewIntVar(0, max_possible_mins + 1, f"tot_mins_e{emp.id}")
            if emp_shifts:
                model.Add(
                    t_mins == sum(m.net_minutes * x[(emp.id, m.shift.id)] for m in emp_shifts)
                )
            else:
                model.Add(t_mins == 0)
            total_mins_vars.append(t_mins)

            n_cnt = model.NewIntVar(0, max_nights_bound + 1, f"nights_e{emp.id}")
            night_shifts_for_emp = [m for m in emp_shifts if m.is_night]
            if night_shifts_for_emp:
                model.Add(
                    n_cnt
                    == emp.previous_night_shifts_count
                    + sum(x[(emp.id, m.shift.id)] for m in night_shifts_for_emp)
                )
            else:
                model.Add(n_cnt == emp.previous_night_shifts_count)
            night_cnt_vars.append(n_cnt)

            for m in emp_shifts:
                bonus = _preference_bonus(emp, m)
                if bonus > 0:
                    pref_terms.append(bonus * x[(emp.id, m.shift.id)])

        max_mins_var = model.NewIntVar(0, max_possible_mins + 1, "max_mins")
        min_mins_var = model.NewIntVar(0, max_possible_mins + 1, "min_mins")
        model.AddMaxEquality(max_mins_var, total_mins_vars)
        model.AddMinEquality(min_mins_var, total_mins_vars)

        max_nights_var = model.NewIntVar(0, max_nights_bound + 1, "max_nights")
        min_nights_var = model.NewIntVar(0, max_nights_bound + 1, "min_nights")
        model.AddMaxEquality(max_nights_var, night_cnt_vars)
        model.AddMinEquality(min_nights_var, night_cnt_vars)

        fair_w = max(0, rules.fairness_weight)
        pref_w = max(0, rules.preference_weight)
        pref_expr = sum(pref_terms) if pref_terms else 0

        model.Maximize(
            pref_w * 30 * pref_expr
            - fair_w * (max_mins_var - min_mins_var)
            - fair_w * 120 * (max_nights_var - min_nights_var)
        )

    solver = cp_model.CpSolver()
    solver.parameters.max_time_in_seconds = max(1.0, time_limit_seconds)
    solver.parameters.num_search_workers = 4
    status = solver.Solve(model)
    return status, solver, x


def _diagnose_infeasibility(
    request: ScheduleGenerationRequest,
    shift_metas: List[ShiftMeta],
    existing_by_emp: Dict[int, List[ExistingAssignmentInput]],
) -> List[ConflictDiagnostic]:
    diagnostics: List[ConflictDiagnostic] = []
    rules = request.rules
    emp_skills_lower = {
        e.id: {s.strip().lower() for s in e.skills if s.strip()} for e in request.employees
    }

    # Pre-flight per-shift checks
    for meta in shift_metas:
        eligible_emps: List[EmployeeInput] = []
        rejection_reasons: Dict[str, int] = defaultdict(int)
        for emp in request.employees:
            ok, reason = check_employee_shift_eligibility(
                emp, meta, rules, existing_by_emp.get(emp.id, [])
            )
            if ok:
                eligible_emps.append(emp)
            elif reason:
                rejection_reasons[reason] += 1

        if len(eligible_emps) < meta.shift.required_employees:
            reason_summary = ", ".join(f"{k}: {v}" for k, v in sorted(rejection_reasons.items()))
            diagnostics.append(
                ConflictDiagnostic(
                    code="INSUFFICIENT_ELIGIBLE_STAFF",
                    severity="ERROR",
                    shift_id=meta.shift.id,
                    shift_name=meta.shift.shift_name,
                    shift_date=meta.shift.shift_date,
                    message=(
                        f"Shift '{meta.shift.shift_name}' on {meta.shift.shift_date} requires "
                        f"{meta.shift.required_employees} staff, but only {len(eligible_emps)} eligible "
                        f"employees are available ({reason_summary or 'none configured'})."
                    ),
                )
            )

        if rules.enforce_skill_match:
            for req_skill in meta.shift.required_skills:
                norm = req_skill.strip().lower()
                if not norm:
                    continue
                skilled_count = sum(1 for e in eligible_emps if norm in emp_skills_lower[e.id])
                if skilled_count == 0:
                    diagnostics.append(
                        ConflictDiagnostic(
                            code="MISSING_REQUIRED_SKILL",
                            severity="ERROR",
                            shift_id=meta.shift.id,
                            shift_name=meta.shift.shift_name,
                            shift_date=meta.shift.shift_date,
                            message=(
                                f"Shift '{meta.shift.shift_name}' on {meta.shift.shift_date} requires skill "
                                f"'{req_skill}', but no eligible available employee possesses this skill."
                            ),
                        )
                    )

    # Overall capacity check
    total_required_minutes = sum(m.net_minutes * m.shift.required_employees for m in shift_metas)
    active_emps = [e for e in request.employees if e.employment_status.upper() == "ACTIVE"]
    distinct_weeks = {m.iso_week for m in shift_metas}
    total_capacity_minutes = sum(e.weekly_working_hours * 60 * max(1, len(distinct_weeks)) for e in active_emps)
    if total_required_minutes > total_capacity_minutes:
        diagnostics.append(
            ConflictDiagnostic(
                code="CAPACITY_EXCEEDED",
                severity="ERROR",
                message=(
                    f"Total required shift workload ({total_required_minutes / 60:.1f}h) exceeds total "
                    f"active employee weekly capacity ({total_capacity_minutes / 60:.1f}h)."
                ),
            )
        )

    # Progressive constraint relaxation to isolate interacting constraints
    relax_probes = [
        (
            "MIN_REST_HOURS_CONFLICT",
            RelaxationFlags(ignore_rest_hours=True),
            f"Minimum rest constraint ({rules.min_rest_hours_between_shifts}h between shifts) prevents covering all shifts.",
        ),
        (
            "WEEKLY_HOURS_CAP_CONFLICT",
            RelaxationFlags(ignore_weekly_hours=True),
            "Employee weekly working hour limits prevent covering all required shifts.",
        ),
        (
            "NIGHT_SHIFT_CAP_CONFLICT",
            RelaxationFlags(ignore_night_cap=True),
            f"Maximum night shifts per week ({rules.max_night_shifts_per_week}) is too restrictive for the number of night shifts.",
        ),
        (
            "WEEKLY_OFF_DAYS_CONFLICT",
            RelaxationFlags(ignore_off_days=True),
            f"Minimum weekly off days ({rules.min_weekly_off_days} day/week) prevents full coverage.",
        ),
        (
            "CONSECUTIVE_WORK_DAYS_CONFLICT",
            RelaxationFlags(ignore_consecutive_days=True),
            f"Maximum consecutive working days ({rules.max_consecutive_work_days}) prevents full coverage.",
        ),
        (
            "SKILL_COVERAGE_CONFLICT",
            RelaxationFlags(ignore_skill_match=True),
            "Required skill constraints cannot be satisfied simultaneously with rest/hour constraints.",
        ),
    ]

    for code, flags, msg in relax_probes:
        status, _, _ = _build_and_solve(
            request, shift_metas, existing_by_emp, flags, time_limit_seconds=3.0
        )
        if status in (cp_model.OPTIMAL, cp_model.FEASIBLE):
            diagnostics.append(
                ConflictDiagnostic(
                    code=code,
                    severity="ERROR",
                    message=msg,
                )
            )

    if not diagnostics:
        diagnostics.append(
            ConflictDiagnostic(
                code="COMBINED_CONSTRAINTS_INFEASIBLE",
                severity="ERROR",
                message=(
                    "No valid schedule exists under the combination of staffing requirements, approved leaves, "
                    "rest periods, weekly hour caps, and skill constraints. Consider adding staff or relaxing multiple rules."
                ),
            )
        )
    return diagnostics


def generate_optimized_schedule(request: ScheduleGenerationRequest) -> ScheduleGenerationResponse:
    t0 = py_time.perf_counter()
    if not request.shifts:
        return ScheduleGenerationResponse(
            feasible=True,
            solver_status="OPTIMAL",
            optimization_score=0.0,
            solve_time_ms=0,
            assignments=[],
            fairness_metrics=[],
            diagnostics=[],
            summary="No open shifts provided in the requested period.",
        )

    shift_metas = [compute_shift_meta(s) for s in request.shifts]
    existing_by_emp: Dict[int, List[ExistingAssignmentInput]] = defaultdict(list)
    for ex in request.existing_assignments:
        existing_by_emp[ex.employee_id].append(ex)

    status, solver, x = _build_and_solve(
        request,
        shift_metas,
        existing_by_emp,
        RelaxationFlags(),
        time_limit_seconds=request.time_limit_seconds,
    )
    elapsed_ms = int((py_time.perf_counter() - t0) * 1000)

    status_name = solver.StatusName(status) if solver else "UNKNOWN"
    if status in (cp_model.OPTIMAL, cp_model.FEASIBLE) and solver is not None:
        assignments: List[GeneratedAssignment] = []
        emp_map = {e.id: e for e in request.employees}
        meta_map = {m.shift.id: m for m in shift_metas}

        hours_by_emp: Dict[int, float] = defaultdict(float)
        shifts_cnt_by_emp: Dict[int, int] = defaultdict(int)
        nights_by_emp: Dict[int, int] = defaultdict(int)
        prefs_by_emp: Dict[int, int] = defaultdict(int)

        for (emp_id, shift_id), var in x.items():
            if solver.Value(var) == 1:
                emp = emp_map[emp_id]
                meta = meta_map[shift_id]
                pref_matched = _preference_bonus(emp, meta) > 0
                assignments.append(
                    GeneratedAssignment(
                        shift_id=shift_id,
                        employee_id=emp_id,
                        shift_date=meta.shift.shift_date,
                        preference_matched=pref_matched,
                    )
                )
                hours_by_emp[emp_id] += round(meta.net_minutes / 60.0, 2)
                shifts_cnt_by_emp[emp_id] += 1
                if meta.is_night:
                    nights_by_emp[emp_id] += 1
                if pref_matched:
                    prefs_by_emp[emp_id] += 1

        fairness_metrics = [
            EmployeeFairnessMetric(
                employee_id=e.id,
                full_name=e.full_name,
                assigned_shifts=shifts_cnt_by_emp[e.id],
                assigned_hours=round(hours_by_emp[e.id], 2),
                night_shifts=nights_by_emp[e.id],
                preferences_matched=prefs_by_emp[e.id],
            )
            for e in request.employees
            if e.employment_status.upper() == "ACTIVE"
        ]

        return ScheduleGenerationResponse(
            feasible=True,
            solver_status=status_name,
            optimization_score=float(solver.ObjectiveValue()),
            solve_time_ms=elapsed_ms,
            assignments=assignments,
            fairness_metrics=fairness_metrics,
            diagnostics=[],
            summary=(
                f"Generated {len(assignments)} optimal shift assignments across {len(shift_metas)} shifts "
                f"using Google OR-Tools CP-SAT ({status_name} in {elapsed_ms} ms)."
            ),
        )

    diagnostics = _diagnose_infeasibility(request, shift_metas, existing_by_emp)
    elapsed_ms = int((py_time.perf_counter() - t0) * 1000)
    return ScheduleGenerationResponse(
        feasible=False,
        solver_status=status_name,
        optimization_score=None,
        solve_time_ms=elapsed_ms,
        assignments=[],
        fairness_metrics=[],
        diagnostics=diagnostics,
        summary=f"No feasible schedule found ({status_name}). Identified {len(diagnostics)} constraint issue(s).",
    )


def validate_proposed_schedule(request: ScheduleValidationRequest) -> ScheduleValidationResponse:
    """Validate manual assignments or swaps against all hard scheduling constraints."""
    violations: List[ConflictDiagnostic] = []
    rules = request.rules
    emp_map = {e.id: e for e in request.employees}
    meta_map = {s.id: compute_shift_meta(s) for s in request.shifts}
    existing_by_emp: Dict[int, List[ExistingAssignmentInput]] = defaultdict(list)
    for ex in request.existing_assignments:
        existing_by_emp[ex.employee_id].append(ex)

    seen_pairs: Set[Tuple[int, int]] = set()
    assigned_by_emp: Dict[int, List[ShiftMeta]] = defaultdict(list)
    assigned_by_shift: Dict[int, List[EmployeeInput]] = defaultdict(list)

    for cand in request.proposed_assignments:
        pair = (cand.employee_id, cand.shift_id)
        if pair in seen_pairs:
            violations.append(
                ConflictDiagnostic(
                    code="DUPLICATE_ASSIGNMENT",
                    severity="ERROR",
                    shift_id=cand.shift_id,
                    message=f"Duplicate assignment detected for employee {cand.employee_id} and shift {cand.shift_id}.",
                )
            )
            continue
        seen_pairs.add(pair)

        emp = emp_map.get(cand.employee_id)
        meta = meta_map.get(cand.shift_id)
        if not emp or not meta:
            violations.append(
                ConflictDiagnostic(
                    code="UNKNOWN_ENTITY",
                    severity="ERROR",
                    shift_id=cand.shift_id,
                    message="Employee or shift reference not found in validation payload.",
                )
            )
            continue

        ok, reason = check_employee_shift_eligibility(
            emp, meta, rules, existing_by_emp.get(emp.id, [])
        )
        if not ok:
            violations.append(
                ConflictDiagnostic(
                    code=reason or "INELIGIBLE",
                    severity="ERROR",
                    shift_id=meta.shift.id,
                    shift_name=meta.shift.shift_name,
                    shift_date=meta.shift.shift_date,
                    message=f"Employee {emp.full_name} cannot work '{meta.shift.shift_name}' ({reason}).",
                )
            )

        assigned_by_emp[emp.id].append(meta)
        assigned_by_shift[meta.shift.id].append(emp)

    # Check pairwise conflicts & weekly hours within proposed set
    for emp_id, metas in assigned_by_emp.items():
        emp = emp_map[emp_id]
        metas_sorted = sorted(metas, key=lambda m: m.start_dt)
        for i in range(len(metas_sorted)):
            for j in range(i + 1, len(metas_sorted)):
                conflict, reason = intervals_conflict(
                    metas_sorted[i].start_dt,
                    metas_sorted[i].end_dt,
                    metas_sorted[j].start_dt,
                    metas_sorted[j].end_dt,
                    rules.min_rest_hours_between_shifts,
                )
                if conflict:
                    violations.append(
                        ConflictDiagnostic(
                            code="SHIFT_TIME_CONFLICT",
                            severity="ERROR",
                            shift_id=metas_sorted[j].shift.id,
                            shift_name=metas_sorted[j].shift.shift_name,
                            shift_date=metas_sorted[j].shift.shift_date,
                            message=(
                                f"{emp.full_name} has {reason} between '{metas_sorted[i].shift.shift_name}' "
                                f"and '{metas_sorted[j].shift.shift_name}'."
                            ),
                        )
                    )

        mins_by_week: Dict[Tuple[int, int], int] = defaultdict(int)
        for m in metas:
            mins_by_week[m.iso_week] += m.net_minutes
        for ex in existing_by_emp.get(emp_id, []):
            iso = ex.shift_date.isocalendar()
            mins_by_week[(iso.year, iso.week)] += ex.net_minutes

        for wk, total_m in mins_by_week.items():
            if total_m > emp.weekly_working_hours * 60:
                violations.append(
                    ConflictDiagnostic(
                        code="MAX_WEEKLY_HOURS_EXCEEDED",
                        severity="ERROR",
                        message=(
                            f"{emp.full_name} exceeds weekly limit ({total_m / 60:.1f}h > {emp.weekly_working_hours}h) "
                            f"in ISO week {wk[0]}-W{wk[1]}."
                        ),
                    )
                )

    return ScheduleValidationResponse(valid=len(violations) == 0, violations=violations)
