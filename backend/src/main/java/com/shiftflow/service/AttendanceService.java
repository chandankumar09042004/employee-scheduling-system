package com.shiftflow.service;

import com.shiftflow.dto.AttendanceDtos;
import com.shiftflow.entity.AttendanceRecord;
import com.shiftflow.entity.Shift;
import com.shiftflow.entity.ShiftAssignment;
import com.shiftflow.entity.enums.AssignmentStatus;
import com.shiftflow.entity.enums.AttendanceStatus;
import com.shiftflow.exception.BadRequestException;
import com.shiftflow.exception.ConflictException;
import com.shiftflow.exception.ForbiddenException;
import com.shiftflow.exception.ResourceNotFoundException;
import com.shiftflow.mapper.EntityMapper;
import com.shiftflow.repository.AttendanceRecordRepository;
import com.shiftflow.repository.ShiftAssignmentRepository;
import com.shiftflow.security.AccessControlService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class AttendanceService {

    private static final int LATE_GRACE_MINUTES = 5;

    private final AttendanceRecordRepository attendanceRepository;
    private final ShiftAssignmentRepository assignmentRepository;
    private final AccessControlService accessControl;
    private final EntityMapper mapper;

    public AttendanceService(AttendanceRecordRepository attendanceRepository,
                             ShiftAssignmentRepository assignmentRepository,
                             AccessControlService accessControl,
                             EntityMapper mapper) {
        this.attendanceRepository = attendanceRepository;
        this.assignmentRepository = assignmentRepository;
        this.accessControl = accessControl;
        this.mapper = mapper;
    }

    @Transactional
    public AttendanceDtos.AttendanceResponse checkIn(AttendanceDtos.CheckInRequest req) {
        Long empId = accessControl.currentPrincipal().getEmployeeId();
        if (empId == null) {
            throw new BadRequestException("Employee profile required for attendance check-in");
        }
        ShiftAssignment assignment = assignmentRepository.findById(req.shiftAssignmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Shift assignment not found"));

        if (!assignment.getEmployee().getId().equals(empId)) {
            throw new ForbiddenException("Cannot check in for another employee's shift");
        }
        if (assignment.getStatus() == AssignmentStatus.CANCELLED) {
            throw new ConflictException("Cannot check in to a cancelled shift assignment");
        }
        if (attendanceRepository.findByShiftAssignmentId(assignment.getId()).isPresent()) {
            throw new ConflictException("Duplicate check-in prevented: attendance already recorded for this shift");
        }

        LocalDateTime now = LocalDateTime.now();
        Shift shift = assignment.getShift();
        LocalDateTime scheduledStart = shift.getStartDateTime();

        long minutesAfterStart = Duration.between(scheduledStart, now).toMinutes();
        boolean isLate = minutesAfterStart > LATE_GRACE_MINUTES;
        int lateMinutes = isLate ? (int) minutesAfterStart : 0;

        AttendanceRecord record = new AttendanceRecord();
        record.setEmployee(assignment.getEmployee());
        record.setShiftAssignment(assignment);
        record.setAttendanceDate(shift.getShiftDate());
        record.setCheckInTime(now);
        record.setIsLate(isLate);
        record.setLateMinutes(lateMinutes);
        record.setStatus(AttendanceStatus.CHECKED_IN);
        record.setNotes(req.notes());

        return mapper.toAttendanceResponse(attendanceRepository.save(record));
    }

    @Transactional
    public AttendanceDtos.AttendanceResponse checkOut(AttendanceDtos.CheckOutRequest req) {
        Long empId = accessControl.currentPrincipal().getEmployeeId();
        if (empId == null) {
            throw new BadRequestException("Employee profile required for attendance check-out");
        }
        ShiftAssignment assignment = assignmentRepository.findById(req.shiftAssignmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Shift assignment not found"));

        if (!assignment.getEmployee().getId().equals(empId)) {
            throw new ForbiddenException("Cannot check out for another employee's shift");
        }

        AttendanceRecord record = attendanceRepository.findByShiftAssignmentId(assignment.getId())
                .orElseThrow(() -> new BadRequestException("Cannot check out without checking in first"));

        if (record.getCheckOutTime() != null) {
            throw new ConflictException("Already checked out for this shift");
        }

        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(record.getCheckInTime())) {
            throw new BadRequestException("Invalid check-out time earlier than check-in time");
        }

        Shift shift = assignment.getShift();
        LocalDateTime scheduledEnd = shift.getEndDateTime();
        long earlyMins = Duration.between(now, scheduledEnd).toMinutes();
        boolean isEarly = earlyMins > LATE_GRACE_MINUTES;

        int workedMins = (int) Math.max(0, Duration.between(record.getCheckInTime(), now).toMinutes());

        record.setCheckOutTime(now);
        record.setWorkedMinutes(workedMins);
        record.setIsEarlyDeparture(isEarly);
        record.setEarlyDepartureMinutes(isEarly ? (int) earlyMins : 0);
        record.setStatus(AttendanceStatus.COMPLETED);
        if (req.notes() != null && !req.notes().isBlank()) {
            record.setNotes(req.notes());
        }

        assignment.setStatus(AssignmentStatus.COMPLETED);
        assignmentRepository.save(assignment);

        return mapper.toAttendanceResponse(attendanceRepository.save(record));
    }

    @Transactional(readOnly = true)
    public List<AttendanceDtos.AttendanceResponse> getMyAttendance(LocalDate start, LocalDate end) {
        Long empId = accessControl.currentPrincipal().getEmployeeId();
        if (empId == null) {
            return List.of();
        }
        if (start != null && end != null) {
            return attendanceRepository.findByEmployeeIdAndAttendanceDateBetweenOrderByAttendanceDateDesc(empId, start, end)
                    .stream().map(mapper::toAttendanceResponse).toList();
        }
        return attendanceRepository.findByEmployeeIdOrderByAttendanceDateDesc(empId)
                .stream().map(mapper::toAttendanceResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<AttendanceDtos.AttendanceResponse> getReport(LocalDate start, LocalDate end, Long departmentId) {
        accessControl.requireManagerOrAdmin();
        LocalDate s = start != null ? start : LocalDate.now().withDayOfMonth(1);
        LocalDate e = end != null ? end : LocalDate.now();
        Long scopedDept = accessControl.resolveScopedDepartmentId(departmentId);
        return attendanceRepository.findReport(s, e, scopedDept)
                .stream().map(mapper::toAttendanceResponse).toList();
    }

    @Transactional(readOnly = true)
    public AttendanceDtos.AttendanceSummaryDto summarizeEmployee(Long employeeId, LocalDate start, LocalDate end) {
        List<AttendanceRecord> records = attendanceRepository
                .findByEmployeeIdAndAttendanceDateBetweenOrderByAttendanceDateDesc(employeeId, start, end);
        long completed = records.stream().filter(r -> r.getStatus() == AttendanceStatus.COMPLETED).count();
        long active = records.stream().filter(r -> r.getStatus() == AttendanceStatus.CHECKED_IN).count();
        long late = records.stream().filter(r -> Boolean.TRUE.equals(r.getIsLate())).count();
        long early = records.stream().filter(r -> Boolean.TRUE.equals(r.getIsEarlyDeparture())).count();
        double hours = records.stream().mapToInt(AttendanceRecord::getWorkedMinutes).sum() / 60.0;
        return new AttendanceDtos.AttendanceSummaryDto(
                records.size(), completed, active, late, early, Math.round(hours * 100.0) / 100.0
        );
    }
}
