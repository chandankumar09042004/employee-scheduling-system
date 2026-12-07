package com.shiftflow.dto;

import com.shiftflow.entity.enums.ApprovalAction;
import com.shiftflow.entity.enums.SchedulePeriodStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

public final class SchedulingDtos {

    public record GenerateScheduleRequest(
            String periodName,
            Long departmentId,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            Double timeLimitSeconds
    ) {}

    public record ScheduleActionRequest(
            String comments
    ) {}

    public record SchedulingRuleDto(
            Long id,
            Long departmentId,
            String departmentName,
            @Min(0) @Max(24) Integer minRestHoursBetweenShifts,
            @Min(1) @Max(14) Integer maxConsecutiveWorkDays,
            @Min(0) @Max(7) Integer maxNightShiftsPerWeek,
            @Min(0) @Max(4) Integer minWeeklyOffDays,
            Boolean enforceSkillMatch,
            Boolean enforceDepartmentMatch,
            @Min(0) @Max(100) Integer fairnessWeight,
            @Min(0) @Max(100) Integer preferenceWeight
    ) {}

    public record ApprovalHistoryDto(
            Long id,
            ApprovalAction action,
            String actedByEmail,
            String comments,
            LocalDateTime actedAt
    ) {}

    public record FairnessMetricDto(
            Long employee_id,
            String full_name,
            Integer assigned_shifts,
            Double assigned_hours,
            Integer night_shifts,
            Integer preferences_matched
    ) {}

    public record DiagnosticDto(
            String code,
            String severity,
            Long shift_id,
            String shift_name,
            LocalDate shift_date,
            String message
    ) {}

    public record SchedulePeriodResponse(
            Long id,
            String name,
            Long departmentId,
            String departmentName,
            LocalDate startDate,
            LocalDate endDate,
            SchedulePeriodStatus status,
            Boolean generatedByAi,
            String solverStatus,
            Double optimizationScore,
            String summary,
            List<DiagnosticDto> diagnostics,
            List<FairnessMetricDto> fairnessMetrics,
            List<ShiftDtos.RosterItemResponse> draftAssignments,
            List<ApprovalHistoryDto> approvals,
            LocalDateTime createdAt
    ) {}

    // Wire DTOs for Python FastAPI AI Engine
    public record AiAvailabilitySlot(
            String day_of_week,
            boolean is_available,
            String preferred_shift_type,
            LocalTime available_from,
            LocalTime available_to
    ) {}

    public record AiEmployeeInput(
            Long id,
            String full_name,
            Long department_id,
            List<String> skills,
            String shift_preference,
            Integer weekly_working_hours,
            String employment_status,
            List<AiAvailabilitySlot> availability,
            List<LocalDate> approved_leave_dates,
            Integer previous_night_shifts_count,
            Integer consecutive_work_days_before_period
    ) {}

    public record AiShiftInput(
            Long id,
            String shift_name,
            String shift_type,
            Long department_id,
            LocalDate shift_date,
            LocalTime start_time,
            LocalTime end_time,
            boolean crosses_midnight,
            Integer break_duration_minutes,
            Integer required_employees,
            List<String> required_skills
    ) {}

    public record AiExistingAssignment(
            Long employee_id,
            Long shift_id,
            LocalDate shift_date,
            LocalDateTime start_datetime,
            LocalDateTime end_datetime,
            Integer net_minutes,
            boolean is_night
    ) {}

    public record AiRulesInput(
            Integer min_rest_hours_between_shifts,
            Integer max_consecutive_work_days,
            Integer max_night_shifts_per_week,
            Integer min_weekly_off_days,
            boolean enforce_skill_match,
            boolean enforce_department_match,
            Integer fairness_weight,
            Integer preference_weight
    ) {}

    public record AiEngineRequest(
            LocalDate start_date,
            LocalDate end_date,
            Long department_id,
            List<AiEmployeeInput> employees,
            List<AiShiftInput> shifts,
            List<AiExistingAssignment> existing_assignments,
            AiRulesInput rules,
            Double time_limit_seconds
    ) {}

    public record AiGeneratedAssignment(
            Long shift_id,
            Long employee_id,
            LocalDate shift_date,
            boolean preference_matched
    ) {}

    public record AiEngineResponse(
            boolean feasible,
            String solver_status,
            Double optimization_score,
            Integer solve_time_ms,
            List<AiGeneratedAssignment> assignments,
            List<FairnessMetricDto> fairness_metrics,
            List<DiagnosticDto> diagnostics,
            String summary
    ) {}
}
