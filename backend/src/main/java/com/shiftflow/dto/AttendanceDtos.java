package com.shiftflow.dto;

import com.shiftflow.entity.enums.AttendanceStatus;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public final class AttendanceDtos {

    public record CheckInRequest(
            @NotNull Long shiftAssignmentId,
            String notes
    ) {}

    public record CheckOutRequest(
            @NotNull Long shiftAssignmentId,
            String notes
    ) {}

    public record AttendanceResponse(
            Long id,
            Long employeeId,
            String employeeCode,
            String employeeName,
            String departmentName,
            Long shiftAssignmentId,
            String shiftName,
            LocalDate attendanceDate,
            LocalTime scheduledStart,
            LocalTime scheduledEnd,
            LocalDateTime checkInTime,
            LocalDateTime checkOutTime,
            Integer workedMinutes,
            Boolean isLate,
            Integer lateMinutes,
            Boolean isEarlyDeparture,
            Integer earlyDepartureMinutes,
            AttendanceStatus status,
            String notes
    ) {}

    public record AttendanceSummaryDto(
            long totalRecords,
            long completedShifts,
            long activeCheckIns,
            long lateArrivals,
            long earlyDepartures,
            double totalWorkedHours
    ) {}
}
