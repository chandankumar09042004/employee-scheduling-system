package com.shiftflow.dto;

import com.shiftflow.entity.enums.AssignmentSource;
import com.shiftflow.entity.enums.AssignmentStatus;
import com.shiftflow.entity.enums.ShiftStatus;
import com.shiftflow.entity.enums.ShiftType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public final class ShiftDtos {

    public record ShiftCreateRequest(
            String shiftCode,
            @NotBlank String shiftName,
            @NotNull ShiftType shiftType,
            @NotNull Long departmentId,
            @NotNull LocalDate shiftDate,
            @NotNull LocalTime startTime,
            @NotNull LocalTime endTime,
            Boolean crossesMidnight,
            @Min(0) Integer breakDurationMinutes,
            @Min(1) Integer requiredEmployees,
            List<String> requiredSkills,
            String notes
    ) {}

    public record ShiftUpdateRequest(
            @NotBlank String shiftName,
            @NotNull ShiftType shiftType,
            @NotNull Long departmentId,
            @NotNull LocalDate shiftDate,
            @NotNull LocalTime startTime,
            @NotNull LocalTime endTime,
            Boolean crossesMidnight,
            @Min(0) Integer breakDurationMinutes,
            @Min(1) Integer requiredEmployees,
            ShiftStatus status,
            List<String> requiredSkills,
            String notes
    ) {}

    public record ShiftAssignmentSummary(
            Long assignmentId,
            Long employeeId,
            String employeeCode,
            String employeeName,
            String designation,
            AssignmentSource assignmentSource,
            AssignmentStatus status
    ) {}

    public record ShiftResponse(
            Long id,
            String shiftCode,
            String shiftName,
            ShiftType shiftType,
            Long departmentId,
            String departmentName,
            Long schedulePeriodId,
            LocalDate shiftDate,
            LocalTime startTime,
            LocalTime endTime,
            Boolean crossesMidnight,
            Integer breakDurationMinutes,
            Integer netDurationMinutes,
            Integer requiredEmployees,
            Integer assignedCount,
            ShiftStatus status,
            List<String> requiredSkills,
            String notes,
            List<ShiftAssignmentSummary> assignments
    ) {}

    public record AssignEmployeeRequest(
            @NotNull Long employeeId,
            String notes
    ) {}

    public record RosterItemResponse(
            Long assignmentId,
            Long shiftId,
            String shiftCode,
            String shiftName,
            ShiftType shiftType,
            Long departmentId,
            String departmentName,
            LocalDate shiftDate,
            LocalTime startTime,
            LocalTime endTime,
            Boolean crossesMidnight,
            Integer breakDurationMinutes,
            Integer netDurationMinutes,
            Long employeeId,
            String employeeCode,
            String employeeName,
            String designation,
            AssignmentSource assignmentSource,
            AssignmentStatus status,
            Long schedulePeriodId
    ) {}

    public record ConflictCheckResponse(
            boolean valid,
            List<String> conflicts
    ) {}
}
