package com.shiftflow.dto;

import com.shiftflow.entity.enums.RequestStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public final class SwapDtos {

    public record SwapCreateRequest(
            @NotNull Long requesterAssignmentId,
            @NotNull Long targetEmployeeId,
            Long targetAssignmentId,
            @NotBlank String reason
    ) {}

    public record SwapReviewRequest(
            String comment
    ) {}

    public record SwapRequestResponse(
            Long id,
            Long requesterEmployeeId,
            String requesterName,
            Long targetEmployeeId,
            String targetName,
            Long requesterAssignmentId,
            String requesterShiftName,
            LocalDate requesterShiftDate,
            LocalTime requesterShiftStart,
            LocalTime requesterShiftEnd,
            Long targetAssignmentId,
            String targetShiftName,
            LocalDate targetShiftDate,
            LocalTime targetShiftStart,
            LocalTime targetShiftEnd,
            String reason,
            RequestStatus status,
            String validationSummary,
            String reviewedByEmail,
            String reviewComment,
            LocalDateTime reviewedAt,
            LocalDateTime createdAt
    ) {}
}
