package com.shiftflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.shiftflow.dto.SchedulingDtos;
import com.shiftflow.entity.*;
import com.shiftflow.entity.enums.*;
import com.shiftflow.mapper.EntityMapper;
import com.shiftflow.repository.*;
import com.shiftflow.security.AccessControlService;
import com.shiftflow.security.UserPrincipal;
import com.shiftflow.service.AiSchedulingService;
import com.shiftflow.service.NotificationService;
import com.shiftflow.service.SchedulingRuleService;
import com.shiftflow.service.ShiftService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AiSchedulingServiceUnitTest {

    @Mock private RestClient aiEngineRestClient;
    @Mock private RestClient.RequestBodyUriSpec requestBodyUriSpec;
    @Mock private RestClient.RequestBodySpec requestBodySpec;
    @Mock private RestClient.ResponseSpec responseSpec;

    @Mock private SchedulePeriodRepository periodRepository;
    @Mock private ScheduleApprovalRepository approvalRepository;
    @Mock private DepartmentRepository departmentRepository;
    @Mock private EmployeeRepository employeeRepository;
    @Mock private ShiftRepository shiftRepository;
    @Mock private ShiftAssignmentRepository assignmentRepository;
    @Mock private LeaveRequestRepository leaveRequestRepository;
    @Mock private UserRepository userRepository;
    @Mock private SchedulingRuleService ruleService;
    @Mock private ShiftService shiftService;
    @Mock private NotificationService notificationService;
    @Mock private AccessControlService accessControl;

    @Test
    void generateScheduleStoresPreviewWithoutPersistingAssignmentsUntilApproved() {
        AiSchedulingService service = new AiSchedulingService(
                aiEngineRestClient,
                new ObjectMapper().registerModule(new JavaTimeModule()),
                periodRepository,
                approvalRepository,
                departmentRepository,
                employeeRepository,
                shiftRepository,
                assignmentRepository,
                leaveRequestRepository,
                userRepository,
                ruleService,
                shiftService,
                notificationService,
                accessControl,
                new EntityMapper()
        );

        LocalDate d = LocalDate.of(2026, 12, 20);
        Department dept = new Department();
        dept.setId(1L);
        dept.setCode("ENG");
        dept.setName("Engineering");

        User mgrUser = new User();
        mgrUser.setId(10L);
        mgrUser.setEmail("mgr@shiftflow.ai");
        mgrUser.setRole(Role.MANAGER);

        UserPrincipal principal = new UserPrincipal(10L, "mgr@shiftflow.ai", "hash", Role.MANAGER, true, 1L, 1L);
        when(accessControl.currentPrincipal()).thenReturn(principal);
        when(accessControl.resolveScopedDepartmentId(1L)).thenReturn(1L);
        when(departmentRepository.findById(1L)).thenReturn(Optional.of(dept));
        when(userRepository.findById(10L)).thenReturn(Optional.of(mgrUser));

        Employee emp = new Employee();
        emp.setId(5L);
        emp.setEmployeeCode("EMP-5");
        emp.setFullName("Aarav Patel");
        emp.setDepartment(dept);
        emp.setDesignation("SRE");
        emp.setEmploymentStatus(EmploymentStatus.ACTIVE);
        emp.setShiftPreference(ShiftPreference.MORNING);
        emp.setWeeklyWorkingHours(40);

        Shift shift = new Shift();
        shift.setId(20L);
        shift.setShiftCode("SH-20");
        shift.setShiftName("Morning Ops");
        shift.setShiftType(ShiftType.MORNING);
        shift.setDepartment(dept);
        shift.setShiftDate(d);
        shift.setStartTime(LocalTime.of(8, 0));
        shift.setEndTime(LocalTime.of(16, 0));
        shift.setRequiredEmployees(1);

        when(shiftRepository.findInDateRange(d, d, 1L)).thenReturn(List.of(shift));
        when(employeeRepository.findByDepartmentId(1L)).thenReturn(List.of(emp));
        when(ruleService.resolveEffectiveRule(1L)).thenReturn(new SchedulingRule());
        when(leaveRequestRepository.findApprovedLeavesInRange(any(), any(), eq(1L))).thenReturn(List.of());
        when(assignmentRepository.findRoster(any(), any(), any(), isNull())).thenReturn(List.of());
        when(assignmentRepository.findActiveForEmployeeBetween(eq(5L), any(), any())).thenReturn(List.of());

        SchedulingDtos.AiEngineResponse engineResp = new SchedulingDtos.AiEngineResponse(
                true,
                "OPTIMAL",
                100.0,
                12,
                List.of(new SchedulingDtos.AiGeneratedAssignment(20L, 5L, d, true)),
                List.of(new SchedulingDtos.FairnessMetricDto(5L, "Aarav Patel", 1, 7.5, 0, 1)),
                List.of(),
                "Optimal schedule generated"
        );

        when(aiEngineRestClient.post()).thenReturn(requestBodyUriSpec);
        when(requestBodyUriSpec.uri(anyString())).thenReturn(requestBodySpec);
        when(requestBodySpec.contentType(any())).thenReturn(requestBodySpec);
        when(requestBodySpec.body(any(Object.class))).thenReturn(requestBodySpec);
        when(requestBodySpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(SchedulingDtos.AiEngineResponse.class)).thenReturn(engineResp);

        when(periodRepository.save(any(SchedulePeriod.class))).thenAnswer(inv -> {
            SchedulePeriod sp = inv.getArgument(0);
            sp.setId(99L);
            return sp;
        });
        when(shiftRepository.findById(20L)).thenReturn(Optional.of(shift));
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(emp));
        when(assignmentRepository.findBySchedulePeriodId(99L)).thenReturn(List.of());
        when(approvalRepository.findBySchedulePeriodIdOrderByActedAtDesc(99L)).thenReturn(List.of());

        SchedulingDtos.SchedulePeriodResponse resp = service.generateSchedule(
                new SchedulingDtos.GenerateScheduleRequest("Sprint Roster", 1L, d, d, 10.0));

        assertThat(resp.status()).isEqualTo(SchedulePeriodStatus.PENDING_APPROVAL);
        assertThat(resp.solverStatus()).isEqualTo("OPTIMAL");
        assertThat(resp.draftAssignments()).hasSize(1);
        // Must NOT persist shift_assignments until manager/admin approval
        verify(assignmentRepository, never()).save(any(ShiftAssignment.class));
    }
}
