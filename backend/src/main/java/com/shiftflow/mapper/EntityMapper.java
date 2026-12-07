package com.shiftflow.mapper;

import com.shiftflow.dto.*;
import com.shiftflow.entity.*;
import com.shiftflow.entity.enums.AssignmentStatus;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class EntityMapper {

    public EmployeeDtos.EmployeeResponse toEmployeeResponse(Employee e) {
        return new EmployeeDtos.EmployeeResponse(
                e.getId(),
                e.getEmployeeCode(),
                e.getUser().getId(),
                e.getUser().getRole(),
                e.getFullName(),
                e.getEmail(),
                e.getPhoneNumber(),
                e.getDepartment().getId(),
                e.getDepartment().getName(),
                e.getDesignation(),
                e.getJoiningDate(),
                e.getEmploymentStatus(),
                e.getShiftPreference(),
                e.getWeeklyWorkingHours(),
                e.getProfilePictureUrl(),
                e.getManager() != null ? e.getManager().getId() : null,
                e.getManager() != null ? e.getManager().getFullName() : null,
                e.getSkills().stream()
                        .map(s -> new EmployeeDtos.SkillDto(s.getSkillName(), s.getProficiencyLevel()))
                        .toList(),
                e.getAvailabilities().stream()
                        .map(a -> new EmployeeDtos.AvailabilityDto(
                                a.getDayOfWeek(),
                                a.getIsAvailable(),
                                a.getPreferredShiftType(),
                                a.getAvailableFrom(),
                                a.getAvailableTo()
                        ))
                        .toList()
        );
    }

    public EmployeeDtos.EmployeeSummaryDto toEmployeeSummary(Employee e) {
        return new EmployeeDtos.EmployeeSummaryDto(
                e.getId(),
                e.getEmployeeCode(),
                e.getFullName(),
                e.getDesignation(),
                e.getDepartment().getId(),
                e.getDepartment().getName(),
                e.getSkills().stream().map(EmployeeSkill::getSkillName).toList()
        );
    }

    public ShiftDtos.ShiftResponse toShiftResponse(Shift s) {
        List<ShiftDtos.ShiftAssignmentSummary> activeAssignments = s.getAssignments().stream()
                .filter(a -> a.getStatus() != AssignmentStatus.CANCELLED)
                .map(a -> new ShiftDtos.ShiftAssignmentSummary(
                        a.getId(),
                        a.getEmployee().getId(),
                        a.getEmployee().getEmployeeCode(),
                        a.getEmployee().getFullName(),
                        a.getEmployee().getDesignation(),
                        a.getAssignmentSource(),
                        a.getStatus()
                ))
                .toList();

        return new ShiftDtos.ShiftResponse(
                s.getId(),
                s.getShiftCode(),
                s.getShiftName(),
                s.getShiftType(),
                s.getDepartment().getId(),
                s.getDepartment().getName(),
                s.getSchedulePeriod() != null ? s.getSchedulePeriod().getId() : null,
                s.getShiftDate(),
                s.getStartTime(),
                s.getEndTime(),
                s.getCrossesMidnight(),
                s.getBreakDurationMinutes(),
                s.getNetDurationMinutes(),
                s.getRequiredEmployees(),
                activeAssignments.size(),
                s.getStatus(),
                s.getRequiredSkills().stream().map(ShiftRequiredSkill::getSkillName).toList(),
                s.getNotes(),
                activeAssignments
        );
    }

    public ShiftDtos.RosterItemResponse toRosterItem(ShiftAssignment a) {
        Shift s = a.getShift();
        Employee e = a.getEmployee();
        return new ShiftDtos.RosterItemResponse(
                a.getId(),
                s.getId(),
                s.getShiftCode(),
                s.getShiftName(),
                s.getShiftType(),
                s.getDepartment().getId(),
                s.getDepartment().getName(),
                s.getShiftDate(),
                s.getStartTime(),
                s.getEndTime(),
                s.getCrossesMidnight(),
                s.getBreakDurationMinutes(),
                s.getNetDurationMinutes(),
                e.getId(),
                e.getEmployeeCode(),
                e.getFullName(),
                e.getDesignation(),
                a.getAssignmentSource(),
                a.getStatus(),
                a.getSchedulePeriod() != null ? a.getSchedulePeriod().getId() : null
        );
    }

    public LeaveDtos.LeaveRequestResponse toLeaveResponse(LeaveRequest lr) {
        return new LeaveDtos.LeaveRequestResponse(
                lr.getId(),
                lr.getEmployee().getId(),
                lr.getEmployee().getEmployeeCode(),
                lr.getEmployee().getFullName(),
                lr.getEmployee().getDepartment().getName(),
                lr.getLeaveType(),
                lr.getStartDate(),
                lr.getEndDate(),
                lr.getTotalDays(),
                lr.getReason(),
                lr.getStatus(),
                lr.getReviewedBy() != null ? lr.getReviewedBy().getEmail() : null,
                lr.getReviewComment(),
                lr.getReviewedAt(),
                lr.getCreatedAt()
        );
    }

    public LeaveDtos.LeaveBalanceResponse toLeaveBalanceResponse(LeaveBalance lb) {
        return new LeaveDtos.LeaveBalanceResponse(
                lb.getId(),
                lb.getEmployee().getId(),
                lb.getLeaveYear(),
                lb.getLeaveType(),
                lb.getTotalDays(),
                lb.getUsedDays(),
                lb.getPendingDays(),
                lb.getRemainingDays()
        );
    }

    public SwapDtos.SwapRequestResponse toSwapResponse(ShiftSwapRequest sr) {
        Shift reqShift = sr.getRequesterAssignment().getShift();
        Shift tgtShift = sr.getTargetAssignment() != null ? sr.getTargetAssignment().getShift() : null;
        return new SwapDtos.SwapRequestResponse(
                sr.getId(),
                sr.getRequesterEmployee().getId(),
                sr.getRequesterEmployee().getFullName(),
                sr.getTargetEmployee().getId(),
                sr.getTargetEmployee().getFullName(),
                sr.getRequesterAssignment().getId(),
                reqShift.getShiftName(),
                reqShift.getShiftDate(),
                reqShift.getStartTime(),
                reqShift.getEndTime(),
                sr.getTargetAssignment() != null ? sr.getTargetAssignment().getId() : null,
                tgtShift != null ? tgtShift.getShiftName() : null,
                tgtShift != null ? tgtShift.getShiftDate() : null,
                tgtShift != null ? tgtShift.getStartTime() : null,
                tgtShift != null ? tgtShift.getEndTime() : null,
                sr.getReason(),
                sr.getStatus(),
                sr.getValidationSummary(),
                sr.getReviewedBy() != null ? sr.getReviewedBy().getEmail() : null,
                sr.getReviewComment(),
                sr.getReviewedAt(),
                sr.getCreatedAt()
        );
    }

    public AttendanceDtos.AttendanceResponse toAttendanceResponse(AttendanceRecord ar) {
        Shift s = ar.getShiftAssignment().getShift();
        return new AttendanceDtos.AttendanceResponse(
                ar.getId(),
                ar.getEmployee().getId(),
                ar.getEmployee().getEmployeeCode(),
                ar.getEmployee().getFullName(),
                ar.getEmployee().getDepartment().getName(),
                ar.getShiftAssignment().getId(),
                s.getShiftName(),
                ar.getAttendanceDate(),
                s.getStartTime(),
                s.getEndTime(),
                ar.getCheckInTime(),
                ar.getCheckOutTime(),
                ar.getWorkedMinutes(),
                ar.getIsLate(),
                ar.getLateMinutes(),
                ar.getIsEarlyDeparture(),
                ar.getEarlyDepartureMinutes(),
                ar.getStatus(),
                ar.getNotes()
        );
    }

    public DashboardDtos.NotificationResponse toNotificationResponse(Notification n) {
        return new DashboardDtos.NotificationResponse(
                n.getId(),
                n.getTitle(),
                n.getMessage(),
                n.getNotificationType(),
                n.getIsRead(),
                n.getReferenceType(),
                n.getReferenceId(),
                n.getCreatedAt()
        );
    }
}
