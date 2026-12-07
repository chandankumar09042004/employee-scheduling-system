package com.shiftflow.dto;

import com.shiftflow.entity.enums.EmploymentStatus;
import com.shiftflow.entity.enums.ProficiencyLevel;
import com.shiftflow.entity.enums.Role;
import com.shiftflow.entity.enums.ShiftPreference;
import jakarta.validation.constraints.*;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public final class EmployeeDtos {

    public record SkillDto(
            @NotBlank String skillName,
            ProficiencyLevel proficiencyLevel
    ) {}

    public record AvailabilityDto(
            @NotNull DayOfWeek dayOfWeek,
            Boolean isAvailable,
            ShiftPreference preferredShiftType,
            LocalTime availableFrom,
            LocalTime availableTo
    ) {}

    public record EmployeeCreateRequest(
            String employeeCode,
            @NotBlank @Size(max = 150) String fullName,
            @NotBlank @Email String email,
            @Size(min = 8, max = 100) String password,
            String phoneNumber,
            @NotNull Long departmentId,
            @NotBlank String designation,
            LocalDate joiningDate,
            EmploymentStatus employmentStatus,
            ShiftPreference shiftPreference,
            @Min(8) @Max(80) Integer weeklyWorkingHours,
            String profilePictureUrl,
            Long managerId,
            Role role,
            List<SkillDto> skills,
            List<AvailabilityDto> availabilities
    ) {}

    public record EmployeeUpdateRequest(
            @NotBlank @Size(max = 150) String fullName,
            String phoneNumber,
            @NotNull Long departmentId,
            @NotBlank String designation,
            LocalDate joiningDate,
            EmploymentStatus employmentStatus,
            ShiftPreference shiftPreference,
            @Min(8) @Max(80) Integer weeklyWorkingHours,
            String profilePictureUrl,
            Long managerId,
            Role role,
            List<SkillDto> skills,
            List<AvailabilityDto> availabilities
    ) {}

    public record EmployeeSelfUpdateRequest(
            String phoneNumber,
            ShiftPreference shiftPreference,
            String profilePictureUrl,
            List<AvailabilityDto> availabilities
    ) {}

    public record EmployeeResponse(
            Long id,
            String employeeCode,
            Long userId,
            Role role,
            String fullName,
            String email,
            String phoneNumber,
            Long departmentId,
            String departmentName,
            String designation,
            LocalDate joiningDate,
            EmploymentStatus employmentStatus,
            ShiftPreference shiftPreference,
            Integer weeklyWorkingHours,
            String profilePictureUrl,
            Long managerId,
            String managerName,
            List<SkillDto> skills,
            List<AvailabilityDto> availabilities
    ) {}

    public record EmployeeSummaryDto(
            Long id,
            String employeeCode,
            String fullName,
            String designation,
            Long departmentId,
            String departmentName,
            List<String> skills
    ) {}

    public record EmployeeStatsResponse(
            Long employeeId,
            String fullName,
            long totalShiftsAssigned,
            long completedShifts,
            long nightShiftsCount,
            double totalScheduledHoursThisMonth,
            double totalWorkedHoursThisMonth,
            long lateCheckIns,
            double approvedLeaveDaysThisYear
    ) {}
}
