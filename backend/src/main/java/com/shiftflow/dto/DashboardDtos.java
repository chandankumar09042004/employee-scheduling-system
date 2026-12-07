package com.shiftflow.dto;

import com.shiftflow.entity.enums.NotificationType;

import java.time.LocalDateTime;
import java.util.List;

public final class DashboardDtos {

    public record ChartPointDto(
            String label,
            double value,
            double secondaryValue
    ) {}

    public record AdminDashboardResponse(
            long totalEmployees,
            long activeEmployees,
            long todayScheduledEmployees,
            long unassignedShifts,
            long pendingLeaveRequests,
            long pendingSwapRequests,
            long schedulingConflictsCount,
            List<ChartPointDto> departmentHeadcount,
            List<ChartPointDto> weeklyShiftDistribution,
            List<ChartPointDto> monthlyShiftDistribution,
            List<ChartPointDto> nightShiftDistribution,
            List<ChartPointDto> employeeWorkingHours,
            List<ChartPointDto> attendanceAnalytics
    ) {}

    public record EmployeeDashboardResponse(
            EmployeeDtos.EmployeeResponse profile,
            ShiftDtos.RosterItemResponse todaysShift,
            List<ShiftDtos.RosterItemResponse> upcomingShifts,
            List<ShiftDtos.RosterItemResponse> weeklySchedule,
            List<ShiftDtos.RosterItemResponse> monthlySchedule,
            double totalWorkingHoursThisMonth,
            long nightShiftsCountThisMonth,
            List<LeaveDtos.LeaveBalanceResponse> leaveBalances,
            long pendingLeaveRequestsCount,
            long pendingSwapRequestsCount,
            long unreadNotificationsCount,
            AttendanceDtos.AttendanceSummaryDto attendanceSummary
    ) {}

    public record NotificationResponse(
            Long id,
            String title,
            String message,
            NotificationType notificationType,
            Boolean isRead,
            String referenceType,
            Long referenceId,
            LocalDateTime createdAt
    ) {}
}
