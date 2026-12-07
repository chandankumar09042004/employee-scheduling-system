from datetime import date, time
from fastapi.testclient import TestClient

from app.main import app
from app.schemas import (
    EmployeeInput,
    ScheduleGenerationRequest,
    SchedulingRulesInput,
    ShiftInput,
)
from app.solver import generate_optimized_schedule


client = TestClient(app)


def _emp(
    eid: int,
    name: str,
    skills=None,
    pref="ANY",
    hours=40,
    leaves=None,
    status="ACTIVE",
    dept=1,
):
    return EmployeeInput(
        id=eid,
        full_name=name,
        department_id=dept,
        skills=skills or [],
        shift_preference=pref,
        weekly_working_hours=hours,
        employment_status=status,
        approved_leave_dates=leaves or [],
    )


def _shift(
    sid: int,
    name: str,
    stype: str,
    sdate: date,
    start: time,
    end: time,
    req_emp: int = 1,
    skills=None,
    crosses: bool = False,
    dept: int = 1,
):
    return ShiftInput(
        id=sid,
        shift_name=name,
        shift_type=stype,
        department_id=dept,
        shift_date=sdate,
        start_time=start,
        end_time=end,
        crosses_midnight=crosses,
        break_duration_minutes=0,
        required_employees=req_emp,
        required_skills=skills or [],
    )


def test_health_endpoint():
    res = client.get("/health")
    assert res.status_code == 200
    assert res.json()["status"] == "UP"


def test_respects_approved_leave_and_inactive_status():
    d = date(2026, 12, 14)
    emps = [
        _emp(1, "Alice", skills=["Java"], leaves=[d]),
        _emp(2, "Bob", skills=["Java"], status="INACTIVE"),
        _emp(3, "Charlie", skills=["Java"]),
    ]
    shifts = [_shift(10, "Morning", "MORNING", d, time(9, 0), time(17, 0), req_emp=1, skills=["Java"])]
    req = ScheduleGenerationRequest(start_date=d, end_date=d, employees=emps, shifts=shifts)
    res = generate_optimized_schedule(req)
    assert res.feasible is True
    assert len(res.assignments) == 1
    assert res.assignments[0].employee_id == 3


def test_enforces_minimum_rest_between_night_and_morning():
    d1 = date(2026, 12, 14)
    d2 = date(2026, 12, 15)
    emps = [
        _emp(1, "Alice", skills=["Ops"]),
        _emp(2, "Bob", skills=["Ops"]),
    ]
    shifts = [
        _shift(1, "Night D1", "NIGHT", d1, time(22, 0), time(6, 0), crosses=True),
        _shift(2, "Morning D2", "MORNING", d2, time(8, 0), time(16, 0)),
    ]
    req = ScheduleGenerationRequest(
        start_date=d1,
        end_date=d2,
        employees=emps,
        shifts=shifts,
        rules=SchedulingRulesInput(min_rest_hours_between_shifts=11),
    )
    res = generate_optimized_schedule(req)
    assert res.feasible is True
    by_shift = {a.shift_id: a.employee_id for a in res.assignments}
    # Only 2 hours between 06:00 and 08:00, so different employees must be assigned
    assert by_shift[1] != by_shift[2]


def test_enforces_weekly_max_hours_and_fair_night_distribution():
    dates = [date(2026, 12, 14 + i) for i in range(4)]
    emps = [
        _emp(1, "Alice", skills=["Support"], hours=24),
        _emp(2, "Bob", skills=["Support"], hours=24),
    ]
    shifts = [
        _shift(i + 1, f"Night {i+1}", "NIGHT", d, time(22, 0), time(6, 0), crosses=True)
        for i, d in enumerate(dates)
    ]
    req = ScheduleGenerationRequest(
        start_date=dates[0],
        end_date=dates[-1],
        employees=emps,
        shifts=shifts,
        rules=SchedulingRulesInput(max_night_shifts_per_week=2, min_rest_hours_between_shifts=11),
    )
    res = generate_optimized_schedule(req)
    assert res.feasible is True
    counts = {}
    for a in res.assignments:
        counts[a.employee_id] = counts.get(a.employee_id, 0) + 1
    assert counts == {1: 2, 2: 2}


def test_infeasible_explains_missing_skill_and_staffing():
    d = date(2026, 12, 14)
    emps = [_emp(1, "Alice", skills=["Billing"])]
    shifts = [
        _shift(1, "ICU Triage", "MORNING", d, time(8, 0), time(16, 0), req_emp=2, skills=["Triage"])
    ]
    req = ScheduleGenerationRequest(start_date=d, end_date=d, employees=emps, shifts=shifts)
    res = client.post("/api/v1/schedule/generate", json=req.model_dump(mode="json"))
    assert res.status_code == 200
    data = res.json()
    assert data["feasible"] is False
    codes = {d_item["code"] for d_item in data["diagnostics"]}
    assert "INSUFFICIENT_ELIGIBLE_STAFF" in codes
    assert "MISSING_REQUIRED_SKILL" in codes


def test_validate_endpoint_detects_overlap():
    d = date(2026, 12, 14)
    emps = [_emp(1, "Alice", skills=["Ops"])]
    shifts = [
        _shift(1, "Morning", "MORNING", d, time(9, 0), time(17, 0)),
        _shift(2, "Overlap", "CUSTOM", d, time(13, 0), time(21, 0)),
    ]
    payload = {
        "employees": [e.model_dump(mode="json") for e in emps],
        "shifts": [s.model_dump(mode="json") for s in shifts],
        "proposed_assignments": [
            {"shift_id": 1, "employee_id": 1},
            {"shift_id": 2, "employee_id": 1},
        ],
    }
    res = client.post("/api/v1/schedule/validate", json=payload)
    assert res.status_code == 200
    body = res.json()
    assert body["valid"] is False
    assert any(v["code"] == "SHIFT_TIME_CONFLICT" for v in body["violations"])
