package com.shiftflow.service;

import com.shiftflow.dto.ShiftDtos;
import com.shiftflow.entity.*;
import com.shiftflow.entity.enums.*;
import com.shiftflow.exception.BadRequestException;
import com.shiftflow.exception.ConflictException;
import com.shiftflow.exception.ForbiddenException;
import com.shiftflow.exception.ResourceNotFoundException;
import com.shiftflow.mapper.EntityMapper;
import com.shiftflow.repository.*;
import com.shiftflow.security.AccessControlService;
import com.shiftflow.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class ShiftService {

    private final ShiftRepository shiftRepository;
    private final ShiftAssignmentRepository assignmentRepository;
    private final DepartmentRepository departmentRepository;
    private final EmployeeRepository employeeRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final UserRepository userRepository;
    private final SchedulingRuleService ruleService;
    private final NotificationService notificationService;
    private final AccessControlService accessControl;
    private final EntityMapper mapper;

    public ShiftService(ShiftRepository shiftRepository,
                        ShiftAssignmentRepository assignmentRepository,
                        DepartmentRepository departmentRepository,
                        EmployeeRepository employeeRepository,
                        LeaveRequestRepository leaveRequestRepository,
                        UserRepository userRepository,
                        SchedulingRuleService ruleService,
                        NotificationService notificationService,
                        AccessControlService accessControl,
                        EntityMapper mapper) {
        this.shiftRepository = shiftRepository;
        this.assignmentRepository = assignmentRepository;
        this.departmentRepository = departmentRepository;
        this.employeeRepository = employeeRepository;
        this.leaveRequestRepository = leaveRequestRepository;
        this.userRepository = userRepository;
        this.ruleService = ruleService;
        this.notificationService = notificationService;
        this.accessControl = accessControl;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<ShiftDtos.ShiftResponse> listShifts(LocalDate startDate, LocalDate endDate,
                                                    Long departmentId, ShiftType shiftType, ShiftStatus status) {
        UserPrincipal p = accessControl.currentPrincipal();
        LocalDate start = startDate != null ? startDate : LocalDate.now().minusDays(7);
        LocalDate end = endDate != null ? endDate : LocalDate.now().plusDays(30);
        Long effectiveDept = p.getRole() == Role.ADMIN ? departmentId : p.getDepartmentId();

        return shiftRepository.findInDateRange(start, end, effectiveDept).stream()
                .filter(s -> shiftType == null || s.getShiftType() == shiftType)
                .filter(s -> status == null || s.getStatus() == status)
                .map(mapper::toShiftResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ShiftDtos.ShiftResponse getShift(Long id) {
        Shift shift = shiftRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Shift not found"));
        UserPrincipal p = accessControl.currentPrincipal();
        if (p.getRole() != Role.ADMIN && !shift.getDepartment().getId().equals(p.getDepartmentId())) {
            throw new ForbiddenException("Cannot access shifts outside your department");
        }
        return mapper.toShiftResponse(shift);
    }

    @Transactional
    public ShiftDtos.ShiftResponse createShift(ShiftDtos.ShiftCreateRequest req) {
        accessControl.requireManagerOrAdmin();
        accessControl.assertDepartmentAccess(req.departmentId());

        Department dept = departmentRepository.findById(req.departmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Department not found"));

        Shift shift = new Shift();
        String code = (req.shiftCode() != null && !req.shiftCode().isBlank())
                ? req.shiftCode().trim().toUpperCase()
                : generateShiftCode(dept.getCode(), req.shiftDate());
        if (shiftRepository.existsByShiftCodeIgnoreCase(code)) {
            throw new ConflictException("Shift code already exists: " + code);
        }

        boolean crosses = Boolean.TRUE.equals(req.crossesMidnight()) || !req.endTime().isAfter(req.startTime());
        shift.setShiftCode(code);
        shift.setShiftName(req.shiftName().trim());
        shift.setShiftType(req.shiftType());
        shift.setDepartment(dept);
        shift.setShiftDate(req.shiftDate());
        shift.setStartTime(req.startTime());
        shift.setEndTime(req.endTime());
        shift.setCrossesMidnight(crosses);
        shift.setBreakDurationMinutes(req.breakDurationMinutes() != null ? req.breakDurationMinutes() : 30);
        shift.setRequiredEmployees(req.requiredEmployees() != null ? req.requiredEmployees() : 1);
        shift.setStatus(ShiftStatus.OPEN);
        shift.setNotes(req.notes());

        if (req.requiredSkills() != null) {
            for (String skill : req.requiredSkills()) {
                if (skill != null && !skill.isBlank()) {
                    ShiftRequiredSkill srs = new ShiftRequiredSkill();
                    srs.setShift(shift);
                    srs.setSkillName(skill.trim());
                    shift.getRequiredSkills().add(srs);
                }
            }
        }

        return mapper.toShiftResponse(shiftRepository.save(shift));
    }

    @Transactional
    public ShiftDtos.ShiftResponse updateShift(Long id, ShiftDtos.ShiftUpdateRequest req) {
        accessControl.requireManagerOrAdmin();
        Shift shift = shiftRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Shift not found"));
        accessControl.assertDepartmentAccess(shift.getDepartment().getId());
        accessControl.assertDepartmentAccess(req.departmentId());

        Department dept = departmentRepository.findById(req.departmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Department not found"));

        boolean crosses = Boolean.TRUE.equals(req.crossesMidnight()) || !req.endTime().isAfter(req.startTime());
        shift.setShiftName(req.shiftName().trim());
        shift.setShiftType(req.shiftType());
        shift.setDepartment(dept);
        shift.setShiftDate(req.shiftDate());
        shift.setStartTime(req.startTime());
        shift.setEndTime(req.endTime());
        shift.setCrossesMidnight(crosses);
        if (req.breakDurationMinutes() != null) shift.setBreakDurationMinutes(req.breakDurationMinutes());
        if (req.requiredEmployees() != null) shift.setRequiredEmployees(req.requiredEmployees());
        if (req.status() != null) shift.setStatus(req.status());
        shift.setNotes(req.notes());

        if (req.requiredSkills() != null) {
            shift.getRequiredSkills().clear();
            for (String skill : req.requiredSkills()) {
                if (skill != null && !skill.isBlank()) {
                    ShiftRequiredSkill srs = new ShiftRequiredSkill();
                    srs.setShift(shift);
                    srs.setSkillName(skill.trim());
                    shift.getRequiredSkills().add(srs);
                }
            }
        }

        refreshShiftFillStatus(shift);
        Shift saved = shiftRepository.save(shift);

        for (ShiftAssignment sa : saved.getAssignments()) {
            if (sa.getStatus() != AssignmentStatus.CANCELLED) {
                notificationService.notifyUser(
                        sa.getEmployee().getUser().getId(),
                        "Shift Updated",
                        "Your shift '" + saved.getShiftName() + "' on " + saved.getShiftDate() + " was updated.",
                        NotificationType.SHIFT_UPDATED,
                        "SHIFT",
                        saved.getId()
                );
                notificationService.pushScheduleUpdateEvent(
                        sa.getEmployee().getUser().getId(),
                        "schedule_updated",
                        Map.of("shiftId", saved.getId(), "shiftDate", saved.getShiftDate().toString())
                );
            }
        }
        return mapper.toShiftResponse(saved);
    }

    @Transactional
    public void deleteShift(Long id) {
        accessControl.requireManagerOrAdmin();
        Shift shift = shiftRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Shift not found"));
        accessControl.assertDepartmentAccess(shift.getDepartment().getId());
        shiftRepository.delete(shift);
    }

    @Transactional(readOnly = true)
    public ShiftDtos.ConflictCheckResponse checkAssignmentConflicts(Long shiftId, Long employeeId) {
        Shift shift = shiftRepository.findById(shiftId)
                .orElseThrow(() -> new ResourceNotFoundException("Shift not found"));
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
        List<String> conflicts = detectAssignmentConflicts(shift, employee, null);
        return new ShiftDtos.ConflictCheckResponse(conflicts.isEmpty(), conflicts);
    }

    @Transactional
    public ShiftDtos.ShiftResponse assignEmployee(Long shiftId, ShiftDtos.AssignEmployeeRequest req) {
        accessControl.requireManagerOrAdmin();
        Shift shift = shiftRepository.findById(shiftId)
                .orElseThrow(() -> new ResourceNotFoundException("Shift not found"));
        accessControl.assertDepartmentAccess(shift.getDepartment().getId());

        Employee employee = employeeRepository.findById(req.employeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));

        List<String> conflicts = detectAssignmentConflicts(shift, employee, null);
        if (!conflicts.isEmpty()) {
            throw new ConflictException(String.join("; ", conflicts));
        }

        long activeCount = shift.getAssignments().stream()
                .filter(a -> a.getStatus() != AssignmentStatus.CANCELLED)
                .count();
        if (activeCount >= shift.getRequiredEmployees()) {
            throw new ConflictException("Shift already has required number of employees (" + shift.getRequiredEmployees() + ")");
        }

        User actor = userRepository.findById(accessControl.currentPrincipal().getUserId()).orElse(null);

        ShiftAssignment assignment = assignmentRepository.findByShiftIdAndEmployeeId(shiftId, employee.getId())
                .orElseGet(ShiftAssignment::new);
        assignment.setShift(shift);
        assignment.setEmployee(employee);
        assignment.setSchedulePeriod(shift.getSchedulePeriod());
        assignment.setAssignmentSource(AssignmentSource.MANUAL);
        assignment.setStatus(AssignmentStatus.PUBLISHED);
        assignment.setAssignedBy(actor);
        assignment.setNotes(req.notes());
        assignmentRepository.save(assignment);

        if (!shift.getAssignments().contains(assignment)) {
            shift.getAssignments().add(assignment);
        }
        refreshShiftFillStatus(shift);
        Shift saved = shiftRepository.save(shift);

        notificationService.notifyUser(
                employee.getUser().getId(),
                "New Shift Assigned",
                "You have been assigned to '" + shift.getShiftName() + "' on " + shift.getShiftDate()
                        + " (" + shift.getStartTime() + " - " + shift.getEndTime() + ").",
                NotificationType.SHIFT_ASSIGNED,
                "SHIFT",
                shift.getId()
        );
        notificationService.pushScheduleUpdateEvent(
                employee.getUser().getId(),
                "schedule_updated",
                Map.of("shiftId", shift.getId(), "employeeId", employee.getId())
        );

        return mapper.toShiftResponse(saved);
    }

    @Transactional
    public void unassignEmployee(Long assignmentId) {
        accessControl.requireManagerOrAdmin();
        ShiftAssignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Assignment not found"));
        Shift shift = assignment.getShift();
        accessControl.assertDepartmentAccess(shift.getDepartment().getId());

        Long userId = assignment.getEmployee().getUser().getId();
        shift.getAssignments().remove(assignment);
        assignmentRepository.delete(assignment);
        refreshShiftFillStatus(shift);
        shiftRepository.save(shift);

        notificationService.notifyUser(
                userId,
                "Shift Assignment Removed",
                "You were unassigned from '" + shift.getShiftName() + "' on " + shift.getShiftDate() + ".",
                NotificationType.SHIFT_UPDATED,
                "SHIFT",
                shift.getId()
        );
        notificationService.pushScheduleUpdateEvent(userId, "schedule_updated", Map.of("shiftId", shift.getId()));
    }

    @Transactional(readOnly = true)
    public List<ShiftDtos.RosterItemResponse> getRoster(LocalDate startDate, LocalDate endDate,
                                                        Long departmentId, Long employeeId) {
        UserPrincipal p = accessControl.currentPrincipal();
        LocalDate start = startDate != null ? startDate : LocalDate.now().withDayOfMonth(1);
        LocalDate end = endDate != null ? endDate : start.plusDays(30);

        List<AssignmentStatus> visibleStatuses = List.of(
                AssignmentStatus.ASSIGNED, AssignmentStatus.PUBLISHED, AssignmentStatus.COMPLETED);

        if (p.getRole() == Role.EMPLOYEE) {
            if (employeeId != null && !employeeId.equals(p.getEmployeeId())) {
                throw new ForbiddenException("Employees can only view their own roster");
            }
            return assignmentRepository.findActiveForEmployeeBetween(p.getEmployeeId(), start, end)
                    .stream()
                    .filter(a -> a.getStatus() == AssignmentStatus.PUBLISHED || a.getStatus() == AssignmentStatus.ASSIGNED || a.getStatus() == AssignmentStatus.COMPLETED)
                    .map(mapper::toRosterItem)
                    .toList();
        }

        Long scopedDept = accessControl.resolveScopedDepartmentId(departmentId);
        if (employeeId != null) {
            Employee emp = employeeRepository.findById(employeeId)
                    .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
            accessControl.assertEmployeeReadAccess(emp);
            return assignmentRepository.findActiveForEmployeeBetween(employeeId, start, end)
                    .stream()
                    .map(mapper::toRosterItem)
                    .toList();
        }

        return assignmentRepository.findRoster(visibleStatuses, start, end, scopedDept)
                .stream()
                .map(mapper::toRosterItem)
                .toList();
    }

    public List<String> detectAssignmentConflicts(Shift targetShift, Employee employee, Long ignoreAssignmentId) {
        List<String> conflicts = new ArrayList<>();
        if (employee.getEmploymentStatus() != EmploymentStatus.ACTIVE) {
            conflicts.add("Employee " + employee.getFullName() + " is not ACTIVE (status: " + employee.getEmploymentStatus() + ")");
        }

        SchedulingRule rule = ruleService.resolveEffectiveRule(targetShift.getDepartment().getId());
        if (Boolean.TRUE.equals(rule.getEnforceDepartmentMatch())
                && !employee.getDepartment().getId().equals(targetShift.getDepartment().getId())) {
            conflicts.add("Employee belongs to department '" + employee.getDepartment().getName()
                    + "' instead of '" + targetShift.getDepartment().getName() + "'");
        }

        if (assignmentRepository.existsByShiftIdAndEmployeeIdAndStatusNot(
                targetShift.getId(), employee.getId(), AssignmentStatus.CANCELLED)) {
            if (ignoreAssignmentId == null) {
                conflicts.add("Employee is already assigned to this shift");
            }
        }

        List<LeaveRequest> leaves = leaveRequestRepository.findOverlappingByEmployee(
                employee.getId(), RequestStatus.APPROVED, targetShift.getShiftDate(), targetShift.getShiftDate());
        if (!leaves.isEmpty()) {
            conflicts.add("Employee has an approved leave on " + targetShift.getShiftDate());
        }

        if (Boolean.TRUE.equals(rule.getEnforceSkillMatch()) && !targetShift.getRequiredSkills().isEmpty()) {
            Set<String> empSkills = new HashSet<>();
            employee.getSkills().forEach(s -> empSkills.add(s.getSkillName().trim().toLowerCase()));
            for (ShiftRequiredSkill reqSkill : targetShift.getRequiredSkills()) {
                if (!empSkills.contains(reqSkill.getSkillName().trim().toLowerCase())) {
                    // Check if another already-assigned employee on this shift covers the skill
                    boolean coveredByOther = targetShift.getAssignments().stream()
                            .filter(a -> a.getStatus() != AssignmentStatus.CANCELLED)
                            .filter(a -> !a.getEmployee().getId().equals(employee.getId()))
                            .anyMatch(a -> a.getEmployee().getSkills().stream()
                                    .anyMatch(sk -> sk.getSkillName().equalsIgnoreCase(reqSkill.getSkillName())));
                    if (!coveredByOther && targetShift.getRequiredEmployees() == 1) {
                        conflicts.add("Employee lacks required skill '" + reqSkill.getSkillName() + "'");
                    }
                }
            }
        }

        LocalDate windowStart = targetShift.getShiftDate().minusDays(7);
        LocalDate windowEnd = targetShift.getShiftDate().plusDays(7);
        List<ShiftAssignment> nearby = assignmentRepository.findActiveForEmployeeBetween(employee.getId(), windowStart, windowEnd);

        LocalDateTime sStart = targetShift.getStartDateTime();
        LocalDateTime sEnd = targetShift.getEndDateTime();
        int minRestHours = rule.getMinRestHoursBetweenShifts() != null ? rule.getMinRestHoursBetweenShifts() : 11;

        int weekMinutes = targetShift.getNetDurationMinutes();
        LocalDate weekStart = targetShift.getShiftDate().with(java.time.DayOfWeek.MONDAY);
        LocalDate weekEnd = weekStart.plusDays(6);

        for (ShiftAssignment existing : nearby) {
            if (ignoreAssignmentId != null && existing.getId().equals(ignoreAssignmentId)) {
                continue;
            }
            Shift exShift = existing.getShift();
            if (exShift.getId().equals(targetShift.getId())) {
                continue;
            }
            LocalDateTime eStart = exShift.getStartDateTime();
            LocalDateTime eEnd = exShift.getEndDateTime();

            if (sStart.isBefore(eEnd) && eStart.isBefore(sEnd)) {
                conflicts.add("Overlaps with shift '" + exShift.getShiftName() + "' on " + exShift.getShiftDate());
            } else {
                long gapHours = eEnd.isBefore(sStart) || eEnd.equals(sStart)
                        ? Duration.between(eEnd, sStart).toHours()
                        : Duration.between(sEnd, eStart).toHours();
                if (gapHours < minRestHours) {
                    conflicts.add("Violates minimum rest period (" + gapHours + "h < " + minRestHours
                            + "h) around shift '" + exShift.getShiftName() + "'");
                }
            }

            if (!exShift.getShiftDate().isBefore(weekStart) && !exShift.getShiftDate().isAfter(weekEnd)) {
                weekMinutes += exShift.getNetDurationMinutes();
            }
        }

        int maxWeekMinutes = employee.getWeeklyWorkingHours() * 60;
        if (weekMinutes > maxWeekMinutes) {
            conflicts.add(String.format("Exceeds weekly working hours limit (%.1fh > %dh)",
                    weekMinutes / 60.0, employee.getWeeklyWorkingHours()));
        }

        return conflicts;
    }

    public void refreshShiftFillStatus(Shift shift) {
        if (shift.getStatus() == ShiftStatus.CANCELLED) {
            return;
        }
        long assigned = shift.getAssignments().stream()
                .filter(a -> a.getStatus() != AssignmentStatus.CANCELLED)
                .count();
        if (assigned <= 0) {
            shift.setStatus(ShiftStatus.OPEN);
        } else if (assigned < shift.getRequiredEmployees()) {
            shift.setStatus(ShiftStatus.PARTIAL);
        } else {
            shift.setStatus(ShiftStatus.FILLED);
        }
    }

    private String generateShiftCode(String deptCode, LocalDate date) {
        String base = "SH-" + deptCode + "-" + date.toString().replace("-", "");
        String candidate = base + "-" + (100 + new Random().nextInt(900));
        while (shiftRepository.existsByShiftCodeIgnoreCase(candidate)) {
            candidate = base + "-" + (100 + new Random().nextInt(900));
        }
        return candidate;
    }
}
