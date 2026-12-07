package com.shiftflow.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiftflow.dto.SchedulingDtos;
import com.shiftflow.dto.ShiftDtos;
import com.shiftflow.entity.*;
import com.shiftflow.entity.enums.*;
import com.shiftflow.exception.BadRequestException;
import com.shiftflow.exception.ConflictException;
import com.shiftflow.exception.ResourceNotFoundException;
import com.shiftflow.mapper.EntityMapper;
import com.shiftflow.repository.*;
import com.shiftflow.security.AccessControlService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.*;

@Service
public class AiSchedulingService {

    private final RestClient aiEngineRestClient;
    private final ObjectMapper objectMapper;
    private final SchedulePeriodRepository periodRepository;
    private final ScheduleApprovalRepository approvalRepository;
    private final DepartmentRepository departmentRepository;
    private final EmployeeRepository employeeRepository;
    private final ShiftRepository shiftRepository;
    private final ShiftAssignmentRepository assignmentRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final UserRepository userRepository;
    private final SchedulingRuleService ruleService;
    private final ShiftService shiftService;
    private final NotificationService notificationService;
    private final AccessControlService accessControl;
    private final EntityMapper mapper;

    private record StoredPreview(
            String summary,
            List<SchedulingDtos.DiagnosticDto> diagnostics,
            List<SchedulingDtos.FairnessMetricDto> fairnessMetrics,
            List<SchedulingDtos.AiGeneratedAssignment> proposedAssignments
    ) {}

    public AiSchedulingService(RestClient aiEngineRestClient,
                               ObjectMapper objectMapper,
                               SchedulePeriodRepository periodRepository,
                               ScheduleApprovalRepository approvalRepository,
                               DepartmentRepository departmentRepository,
                               EmployeeRepository employeeRepository,
                               ShiftRepository shiftRepository,
                               ShiftAssignmentRepository assignmentRepository,
                               LeaveRequestRepository leaveRequestRepository,
                               UserRepository userRepository,
                               SchedulingRuleService ruleService,
                               ShiftService shiftService,
                               NotificationService notificationService,
                               AccessControlService accessControl,
                               EntityMapper mapper) {
        this.aiEngineRestClient = aiEngineRestClient;
        this.objectMapper = objectMapper;
        this.periodRepository = periodRepository;
        this.approvalRepository = approvalRepository;
        this.departmentRepository = departmentRepository;
        this.employeeRepository = employeeRepository;
        this.shiftRepository = shiftRepository;
        this.assignmentRepository = assignmentRepository;
        this.leaveRequestRepository = leaveRequestRepository;
        this.userRepository = userRepository;
        this.ruleService = ruleService;
        this.shiftService = shiftService;
        this.notificationService = notificationService;
        this.accessControl = accessControl;
        this.mapper = mapper;
    }

    @Transactional
    public SchedulingDtos.SchedulePeriodResponse generateSchedule(SchedulingDtos.GenerateScheduleRequest req) {
        accessControl.requireManagerOrAdmin();
        if (req.endDate().isBefore(req.startDate())) {
            throw new BadRequestException("End date must be on or after start date");
        }
        Long scopedDeptId = accessControl.resolveScopedDepartmentId(req.departmentId());
        if (scopedDeptId != null) {
            accessControl.assertDepartmentAccess(scopedDeptId);
        }

        Department dept = scopedDeptId != null
                ? departmentRepository.findById(scopedDeptId).orElseThrow(() -> new ResourceNotFoundException("Department not found"))
                : null;

        List<Shift> shifts = shiftRepository.findInDateRange(req.startDate(), req.endDate(), scopedDeptId).stream()
                .filter(s -> s.getStatus() != ShiftStatus.CANCELLED)
                .toList();
        if (shifts.isEmpty()) {
            throw new BadRequestException("No active shifts found in the selected date range and department");
        }

        List<Employee> employees = scopedDeptId != null
                ? employeeRepository.findByDepartmentId(scopedDeptId)
                : employeeRepository.findAll();

        SchedulingRule rule = ruleService.resolveEffectiveRule(scopedDeptId);

        // Fetch approved leaves and existing published/assigned shifts around period for cross-boundary checks
        List<LeaveRequest> approvedLeaves = leaveRequestRepository.findApprovedLeavesInRange(
                req.startDate().minusDays(1), req.endDate().plusDays(1), scopedDeptId);
        Map<Long, List<LocalDate>> leaveDatesByEmp = new HashMap<>();
        for (LeaveRequest lr : approvedLeaves) {
            LocalDate d = lr.getStartDate();
            while (!d.isAfter(lr.getEndDate())) {
                leaveDatesByEmp.computeIfAbsent(lr.getEmployee().getId(), k -> new ArrayList<>()).add(d);
                d = d.plusDays(1);
            }
        }

        List<ShiftAssignment> existingOutside = assignmentRepository.findRoster(
                List.of(AssignmentStatus.ASSIGNED, AssignmentStatus.PUBLISHED, AssignmentStatus.COMPLETED),
                req.startDate().minusDays(7),
                req.endDate().plusDays(7),
                null
        );
        Set<Long> targetShiftIds = new HashSet<>(shifts.stream().map(Shift::getId).toList());
        List<SchedulingDtos.AiExistingAssignment> existingInputs = existingOutside.stream()
                .filter(sa -> !targetShiftIds.contains(sa.getShift().getId()))
                .map(sa -> new SchedulingDtos.AiExistingAssignment(
                        sa.getEmployee().getId(),
                        sa.getShift().getId(),
                        sa.getShift().getShiftDate(),
                        sa.getShift().getStartDateTime(),
                        sa.getShift().getEndDateTime(),
                        sa.getShift().getNetDurationMinutes(),
                        sa.getShift().isNightShift()
                ))
                .toList();

        // Count prior night shifts in past 14 days for fairness continuity
        List<SchedulingDtos.AiEmployeeInput> aiEmployees = employees.stream().map(e -> {
            List<ShiftAssignment> prevAssigns = assignmentRepository.findActiveForEmployeeBetween(
                    e.getId(), req.startDate().minusDays(14), req.startDate().minusDays(1));
            int prevNights = (int) prevAssigns.stream().filter(a -> a.getShift().isNightShift()).count();

            Set<LocalDate> prevWorkedDates = new HashSet<>();
            prevAssigns.forEach(a -> prevWorkedDates.add(a.getShift().getShiftDate()));
            int streak = 0;
            LocalDate checkDate = req.startDate().minusDays(1);
            while (prevWorkedDates.contains(checkDate)) {
                streak++;
                checkDate = checkDate.minusDays(1);
            }

            List<SchedulingDtos.AiAvailabilitySlot> availSlots = e.getAvailabilities().stream()
                    .map(a -> new SchedulingDtos.AiAvailabilitySlot(
                            a.getDayOfWeek().name(),
                            Boolean.TRUE.equals(a.getIsAvailable()),
                            a.getPreferredShiftType().name(),
                            a.getAvailableFrom(),
                            a.getAvailableTo()
                    ))
                    .toList();

            return new SchedulingDtos.AiEmployeeInput(
                    e.getId(),
                    e.getFullName(),
                    e.getDepartment().getId(),
                    e.getSkills().stream().map(EmployeeSkill::getSkillName).toList(),
                    e.getShiftPreference().name(),
                    e.getWeeklyWorkingHours(),
                    e.getEmploymentStatus().name(),
                    availSlots,
                    leaveDatesByEmp.getOrDefault(e.getId(), List.of()),
                    prevNights,
                    streak
            );
        }).toList();

        List<SchedulingDtos.AiShiftInput> aiShifts = shifts.stream()
                .map(s -> new SchedulingDtos.AiShiftInput(
                        s.getId(),
                        s.getShiftName(),
                        s.getShiftType().name(),
                        s.getDepartment().getId(),
                        s.getShiftDate(),
                        s.getStartTime(),
                        s.getEndTime(),
                        Boolean.TRUE.equals(s.getCrossesMidnight()),
                        s.getBreakDurationMinutes(),
                        s.getRequiredEmployees(),
                        s.getRequiredSkills().stream().map(ShiftRequiredSkill::getSkillName).toList()
                ))
                .toList();

        SchedulingDtos.AiRulesInput aiRules = new SchedulingDtos.AiRulesInput(
                rule.getMinRestHoursBetweenShifts(),
                rule.getMaxConsecutiveWorkDays(),
                rule.getMaxNightShiftsPerWeek(),
                rule.getMinWeeklyOffDays(),
                Boolean.TRUE.equals(rule.getEnforceSkillMatch()),
                Boolean.TRUE.equals(rule.getEnforceDepartmentMatch()),
                rule.getFairnessWeight(),
                rule.getPreferenceWeight()
        );

        SchedulingDtos.AiEngineRequest payload = new SchedulingDtos.AiEngineRequest(
                req.startDate(),
                req.endDate(),
                scopedDeptId,
                aiEmployees,
                aiShifts,
                existingInputs,
                aiRules,
                req.timeLimitSeconds() != null ? req.timeLimitSeconds() : 10.0
        );

        SchedulingDtos.AiEngineResponse aiResp;
        try {
            aiResp = aiEngineRestClient.post()
                    .uri("/api/v1/schedule/generate")
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(SchedulingDtos.AiEngineResponse.class);
        } catch (Exception ex) {
            throw new BadRequestException("AI Scheduling Engine is unreachable or failed: " + ex.getMessage());
        }

        if (aiResp == null) {
            throw new BadRequestException("Empty response received from AI Scheduling Engine");
        }

        User actor = userRepository.findById(accessControl.currentPrincipal().getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        SchedulePeriod period = new SchedulePeriod();
        String pName = (req.periodName() != null && !req.periodName().isBlank())
                ? req.periodName().trim()
                : (dept != null ? dept.getName() : "Company") + " Roster " + req.startDate() + " to " + req.endDate();
        period.setName(pName);
        period.setDepartment(dept);
        period.setStartDate(req.startDate());
        period.setEndDate(req.endDate());
        period.setGeneratedByAi(true);
        period.setSolverStatus(aiResp.solver_status());
        period.setOptimizationScore(aiResp.optimization_score());
        period.setStatus(aiResp.feasible() ? SchedulePeriodStatus.PENDING_APPROVAL : SchedulePeriodStatus.DRAFT);
        period.setCreatedBy(actor);

        StoredPreview preview = new StoredPreview(
                aiResp.summary(),
                aiResp.diagnostics() != null ? aiResp.diagnostics() : List.of(),
                aiResp.fairness_metrics() != null ? aiResp.fairness_metrics() : List.of(),
                aiResp.assignments() != null ? aiResp.assignments() : List.of()
        );
        try {
            period.setConflictReportJson(objectMapper.writeValueAsString(preview));
        } catch (Exception ignored) {
        }

        SchedulePeriod savedPeriod = periodRepository.save(period);
        recordApproval(savedPeriod, ApprovalAction.SUBMITTED, actor, aiResp.summary());

        return toPeriodResponse(savedPeriod);
    }

    @Transactional
    public SchedulingDtos.SchedulePeriodResponse approvePeriod(Long periodId, SchedulingDtos.ScheduleActionRequest req) {
        accessControl.requireManagerOrAdmin();
        SchedulePeriod period = periodRepository.findById(periodId)
                .orElseThrow(() -> new ResourceNotFoundException("Schedule period not found"));
        if (period.getDepartment() != null) {
            accessControl.assertDepartmentAccess(period.getDepartment().getId());
        }
        if (period.getStatus() == SchedulePeriodStatus.PUBLISHED) {
            throw new ConflictException("Schedule period is already published");
        }

        StoredPreview preview = readPreview(period);
        if (preview.proposedAssignments() == null || preview.proposedAssignments().isEmpty()) {
            throw new BadRequestException("Cannot approve an infeasible or empty schedule period");
        }

        User actor = userRepository.findById(accessControl.currentPrincipal().getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        // Clear any prior draft/assigned assignments linked to this period before saving validated roster
        List<Shift> periodShifts = shiftRepository.findInDateRange(
                period.getStartDate(),
                period.getEndDate(),
                period.getDepartment() != null ? period.getDepartment().getId() : null
        );
        Map<Long, Shift> shiftMap = new HashMap<>();
        for (Shift s : periodShifts) {
            shiftMap.put(s.getId(), s);
        }

        for (SchedulingDtos.AiGeneratedAssignment ga : preview.proposedAssignments()) {
            Shift shift = shiftMap.get(ga.shift_id());
            if (shift == null) {
                shift = shiftRepository.findById(ga.shift_id())
                        .orElseThrow(() -> new ResourceNotFoundException("Shift not found: " + ga.shift_id()));
            }
            Employee emp = employeeRepository.findById(ga.employee_id())
                    .orElseThrow(() -> new ResourceNotFoundException("Employee not found: " + ga.employee_id()));

            // Validate hard constraints before persisting to MySQL
            List<String> conflicts = shiftService.detectAssignmentConflicts(shift, emp, null);
            if (!conflicts.isEmpty()) {
                // Skip if already assigned to exact same shift, otherwise fail validation
                boolean alreadyExact = assignmentRepository.existsByShiftIdAndEmployeeIdAndStatusNot(
                        shift.getId(), emp.getId(), AssignmentStatus.CANCELLED);
                if (!alreadyExact) {
                    throw new ConflictException("Validation failed for " + emp.getFullName() + " on "
                            + shift.getShiftName() + ": " + String.join(", ", conflicts));
                }
                continue;
            }

            ShiftAssignment sa = new ShiftAssignment();
            sa.setShift(shift);
            sa.setEmployee(emp);
            sa.setSchedulePeriod(period);
            sa.setAssignmentSource(AssignmentSource.AI_OPTIMIZED);
            sa.setStatus(AssignmentStatus.ASSIGNED);
            sa.setAssignedBy(actor);
            sa.setNotes("AI OR-Tools Optimized Roster #" + period.getId());
            assignmentRepository.save(sa);

            shift.setSchedulePeriod(period);
            if (!shift.getAssignments().contains(sa)) {
                shift.getAssignments().add(sa);
            }
            shiftService.refreshShiftFillStatus(shift);
            shiftRepository.save(shift);
        }

        period.setStatus(SchedulePeriodStatus.APPROVED);
        SchedulePeriod saved = periodRepository.save(period);
        recordApproval(saved, ApprovalAction.APPROVED, actor, req != null ? req.comments() : "Approved AI schedule");
        return toPeriodResponse(saved);
    }

    @Transactional
    public SchedulingDtos.SchedulePeriodResponse publishPeriod(Long periodId, SchedulingDtos.ScheduleActionRequest req) {
        accessControl.requireManagerOrAdmin();
        SchedulePeriod period = periodRepository.findById(periodId)
                .orElseThrow(() -> new ResourceNotFoundException("Schedule period not found"));
        if (period.getDepartment() != null) {
            accessControl.assertDepartmentAccess(period.getDepartment().getId());
        }

        // Auto-approve first if still PENDING_APPROVAL
        if (period.getStatus() == SchedulePeriodStatus.PENDING_APPROVAL) {
            approvePeriod(periodId, req);
            period = periodRepository.findById(periodId).orElseThrow();
        }
        if (period.getStatus() != SchedulePeriodStatus.APPROVED && period.getStatus() != SchedulePeriodStatus.PUBLISHED) {
            throw new BadRequestException("Only APPROVED schedule periods can be published");
        }

        List<ShiftAssignment> assignments = assignmentRepository.findBySchedulePeriodId(periodId);
        Set<Long> notifiedUserIds = new HashSet<>();
        for (ShiftAssignment sa : assignments) {
            if (sa.getStatus() != AssignmentStatus.CANCELLED && sa.getStatus() != AssignmentStatus.COMPLETED) {
                sa.setStatus(AssignmentStatus.PUBLISHED);
                assignmentRepository.save(sa);
                Long uid = sa.getEmployee().getUser().getId();
                if (notifiedUserIds.add(uid)) {
                    notificationService.notifyUser(
                            uid,
                            "Schedule Published",
                            "Roster '" + period.getName() + "' (" + period.getStartDate() + " to " + period.getEndDate() + ") is now live.",
                            NotificationType.SCHEDULE_PUBLISHED,
                            "SCHEDULE_PERIOD",
                            period.getId()
                    );
                    notificationService.pushScheduleUpdateEvent(
                            uid,
                            "schedule_published",
                            Map.of("periodId", period.getId(), "startDate", period.getStartDate().toString())
                    );
                }
            }
        }

        User actor = userRepository.findById(accessControl.currentPrincipal().getUserId()).orElseThrow();
        period.setStatus(SchedulePeriodStatus.PUBLISHED);
        SchedulePeriod saved = periodRepository.save(period);
        recordApproval(saved, ApprovalAction.PUBLISHED, actor, req != null ? req.comments() : "Published to employees");
        return toPeriodResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<SchedulingDtos.SchedulePeriodResponse> listPeriods() {
        accessControl.requireManagerOrAdmin();
        Long scopedDept = accessControl.resolveScopedDepartmentId(null);
        List<SchedulePeriod> periods = scopedDept != null
                ? periodRepository.findByDepartmentIdOrderByCreatedAtDesc(scopedDept)
                : periodRepository.findAllByOrderByCreatedAtDesc();
        return periods.stream().map(this::toPeriodResponse).toList();
    }

    @Transactional(readOnly = true)
    public SchedulingDtos.SchedulePeriodResponse getPeriod(Long id) {
        accessControl.requireManagerOrAdmin();
        SchedulePeriod period = periodRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Schedule period not found"));
        if (period.getDepartment() != null) {
            accessControl.assertDepartmentAccess(period.getDepartment().getId());
        }
        return toPeriodResponse(period);
    }

    private void recordApproval(SchedulePeriod period, ApprovalAction action, User actor, String comments) {
        ScheduleApproval approval = new ScheduleApproval();
        approval.setSchedulePeriod(period);
        approval.setAction(action);
        approval.setActedBy(actor);
        approval.setComments(comments);
        approvalRepository.save(approval);
    }

    private StoredPreview readPreview(SchedulePeriod period) {
        if (period.getConflictReportJson() == null || period.getConflictReportJson().isBlank()) {
            return new StoredPreview("", List.of(), List.of(), List.of());
        }
        try {
            return objectMapper.readValue(period.getConflictReportJson(), StoredPreview.class);
        } catch (Exception e) {
            return new StoredPreview("", List.of(), List.of(), List.of());
        }
    }

    private SchedulingDtos.SchedulePeriodResponse toPeriodResponse(SchedulePeriod p) {
        StoredPreview preview = readPreview(p);
        List<ShiftDtos.RosterItemResponse> draftItems = new ArrayList<>();

        List<ShiftAssignment> savedAssigns = assignmentRepository.findBySchedulePeriodId(p.getId());
        if (!savedAssigns.isEmpty()) {
            draftItems = savedAssigns.stream().map(mapper::toRosterItem).toList();
        } else if (preview.proposedAssignments() != null && !preview.proposedAssignments().isEmpty()) {
            // Hydrate preview from proposed assignments before DB approval
            for (SchedulingDtos.AiGeneratedAssignment ga : preview.proposedAssignments()) {
                Shift s = shiftRepository.findById(ga.shift_id()).orElse(null);
                Employee e = employeeRepository.findById(ga.employee_id()).orElse(null);
                if (s != null && e != null) {
                    draftItems.add(new ShiftDtos.RosterItemResponse(
                            null,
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
                            AssignmentSource.AI_OPTIMIZED,
                            AssignmentStatus.DRAFT,
                            p.getId()
                    ));
                }
            }
        }

        List<SchedulingDtos.ApprovalHistoryDto> approvals = approvalRepository
                .findBySchedulePeriodIdOrderByActedAtDesc(p.getId())
                .stream()
                .map(a -> new SchedulingDtos.ApprovalHistoryDto(
                        a.getId(), a.getAction(), a.getActedBy().getEmail(), a.getComments(), a.getActedAt()))
                .toList();

        return new SchedulingDtos.SchedulePeriodResponse(
                p.getId(),
                p.getName(),
                p.getDepartment() != null ? p.getDepartment().getId() : null,
                p.getDepartment() != null ? p.getDepartment().getName() : "All Departments",
                p.getStartDate(),
                p.getEndDate(),
                p.getStatus(),
                p.getGeneratedByAi(),
                p.getSolverStatus(),
                p.getOptimizationScore(),
                preview.summary(),
                preview.diagnostics(),
                preview.fairnessMetrics(),
                draftItems,
                approvals,
                p.getCreatedAt()
        );
    }
}
