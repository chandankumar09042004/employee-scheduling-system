package com.shiftflow.dto;

import com.shiftflow.entity.enums.LeaveType;
import com.shiftflow.entity.enums.RequestStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalDateTime;

public final class LeaveDtos {

    public record LeaveApplyRequest(
            @NotNull LeaveType leaveType,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            @NotBlank String reason
    ) {}

    public record LeaveReviewRequest(
            String comment
    ) {}

    public record LeaveRequestResponse(
            Long id,
            Long employeeId,
            String employeeCode,
            String employeeName,
            String departmentName,
            LeaveType leaveType,
            LocalDate startDate,
            LocalDate endDate,
            Double totalDays,
            String reason,
            RequestStatus status,
            String reviewedByEmail,
            String reviewComment,
            LocalDateTime reviewedAt,
            LocalDateTime createdAt
    ) {}

    public record LeaveBalanceResponse(
            Long id,
            Long employeeId,
            Integer leaveYear,
            LeaveType leaveType,
            Double totalDays,
            Double usedDays,
            Double pendingDays,
            Double remainingDays
    ) {}
}
