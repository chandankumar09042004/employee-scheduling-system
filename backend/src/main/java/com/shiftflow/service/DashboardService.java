package com.shiftflow.service;

import com.shiftflow.dto.AttendanceDtos;
import com.shiftflow.dto.DashboardDtos;
import com.shiftflow.dto.LeaveDtos;
import com.shiftflow.dto.ShiftDtos;
import com.shiftflow.entity.*;
import com.shiftflow.entity.enums.*;
import com.shiftflow.exception.ResourceNotFoundException;
import com.shiftflow.mapper.EntityMapper;
import com.shiftflow.repository.*;
import com.shiftflow.security.AccessControlService;
import com.shiftflow.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class DashboardService {

    private final EmployeeRepository employeeRepository;
    private final ShiftRepository shiftRepository;
    private final ShiftAssignmentRepository assignmentRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final ShiftSwapRequestRepository swapRequestRepository;
    private final AttendanceRecordRepository attendanceRepository;
    private final LeaveService leaveService;
    private final AttendanceService attendanceService;
    private final NotificationService notificationService;
    private final ShiftService shiftService;
    private final AccessControlService accessControl;
    private final EntityMapper mapper;

    public DashboardService(EmployeeRepository employeeRepository,
                            ShiftRepository shiftRepository,
                            ShiftAssignmentRepository assignmentRepository,
                            LeaveRequestRepository leaveRequestRepository,
                            ShiftSwapRequestRepository swapRequestRepository,
                            AttendanceRecordRepository attendanceRepository,
                            LeaveService leaveService,
                            AttendanceService attendanceService,
                            NotificationService notificationService,
                            ShiftService shiftService,
                            AccessControlService accessControl,
                            EntityMapper mapper) {
        this.employeeRepository = employeeRepository;
        this.shiftRepository = shiftRepository;
        this.assignmentRepository = assignmentRepository;
        this.leaveRequestRepository = leaveRequestRepository;
        this.swapRequestRepository = swapRequestRepository;
        this.attendanceRepository = attendanceRepository;
        this.leaveService = leaveService;
        this.attendanceService = attendanceService;
        this.notificationService = notificationService;
        this.shiftService = shiftService;
        this.accessControl = accessControl;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public DashboardDtos.AdminDashboardResponse getAdminOrManagerDashboard(Long requestedDeptId) {
        accessControl.requireManagerOrAdmin();
        Long deptId = accessControl.resolveScopedDepartmentId(requestedDeptId);
        LocalDate today = LocalDate.now();
        LocalDate weekStart = today.with(DayOfWeek.MONDAY);
        LocalDate weekEnd = weekStart.plusDays(6);
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate monthEnd = monthStart.withDayOfMonth(monthStart.lengthOfMonth());

        long totalEmployees = deptId == null
                ? employeeRepository.count()
                : employeeRepository.countByDepartmentId(deptId);
        long activeEmployees = deptId == null
                ? employeeRepository.countByEmploymentStatus(EmploymentStatus.ACTIVE)
                : employeeRepository.countByDepartmentIdAndEmploymentStatus(deptId, EmploymentStatus.ACTIVE);

        List<AssignmentStatus> activeAssignStatuses = List.of(
                AssignmentStatus.ASSIGNED, AssignmentStatus.PUBLISHED, AssignmentStatus.COMPLETED);

        long todayScheduled = assignmentRepository.countScheduledEmployeesOnDate(today, activeAssignStatuses, deptId);
        long unassignedShifts = deptId == null
                ? shiftRepository.countByStatusInAndShiftDateGreaterThanEqual(List.of(ShiftStatus.OPEN, ShiftStatus.PARTIAL), today)
                : shiftRepository.countByDepartmentIdAndStatusInAndShiftDateGreaterThanEqual(
                        deptId, List.of(ShiftStatus.OPEN, ShiftStatus.PARTIAL), today);

        long pendingLeaves = deptId == null
                ? leaveRequestRepository.countByStatus(RequestStatus.PENDING)
                : leaveRequestRepository.countByEmployeeDepartmentIdAndStatus(deptId, RequestStatus.PENDING);

        long pendingSwaps = deptId == null
                ? swapRequestRepository.countByStatus(RequestStatus.PENDING)
                : swapRequestRepository.countByRequesterEmployeeDepartmentIdAndStatus(deptId, RequestStatus.PENDING);

        List<ShiftAssignment> monthRoster = assignmentRepository.findRoster(activeAssignStatuses, monthStart, monthEnd, deptId);
        List<ShiftAssignment> weekRoster = monthRoster.stream()
                .filter(a -> !a.getShift().getShiftDate().isBefore(weekStart) && !a.getShift().getShiftDate().isAfter(weekEnd))
                .toList();

        // Count real conflicts across upcoming shifts
        long conflictsCount = 0;
        List<ShiftAssignment> upcomingCheck = monthRoster.stream()
                .filter(a -> !a.getShift().getShiftDate().isBefore(today))
                .toList();
        for (ShiftAssignment a : upcomingCheck) {
            if (!shiftService.detectAssignmentConflicts(a.getShift(), a.getEmployee(), a.getId()).isEmpty()) {
                conflictsCount++;
            }
        }

        // Department headcount chart
        List<DashboardDtos.ChartPointDto> deptHeadcount = new ArrayList<>();
        if (deptId == null) {
            for (Object[] row : employeeRepository.countEmployeesByDepartment()) {
                deptHeadcount.add(new DashboardDtos.ChartPointDto((String) row[0], ((Number) row[1]).doubleValue(), 0));
            }
        } else {
            deptHeadcount.add(new DashboardDtos.ChartPointDto("Assigned Department", activeEmployees, totalEmployees));
        }

        // Weekly shift distribution (Mon-Sun)
        Map<LocalDate, Long> weekDayCounts = new LinkedHashMap<>();
        for (int i = 0; i < 7; i++) {
            weekDayCounts.put(weekStart.plusDays(i), 0L);
        }
        Map<LocalDate, Long> weekNightCounts = new LinkedHashMap<>(weekDayCounts);
        for (ShiftAssignment a : weekRoster) {
            LocalDate d = a.getShift().getShiftDate();
            weekDayCounts.merge(d, 1L, Long::sum);
            if (a.getShift().isNightShift()) {
                weekNightCounts.merge(d, 1L, Long::sum);
            }
        }
        DateTimeFormatter dayFmt = DateTimeFormatter.ofPattern("EEE dd");
        List<DashboardDtos.ChartPointDto> weeklyDist = weekDayCounts.entrySet().stream()
                .map(e -> new DashboardDtos.ChartPointDto(
                        e.getKey().format(dayFmt),
                        e.getValue(),
                        weekNightCounts.getOrDefault(e.getKey(), 0L)))
                .toList();

        // Monthly shift distribution by ShiftType
        Map<ShiftType, Long> byType = new EnumMap<>(ShiftType.class);
        for (ShiftType st : ShiftType.values()) byType.put(st, 0L);
        for (ShiftAssignment a : monthRoster) {
            byType.merge(a.getShift().getShiftType(), 1L, Long::sum);
        }
        List<DashboardDtos.ChartPointDto> monthlyDist = byType.entrySet().stream()
                .map(e -> new DashboardDtos.ChartPointDto(e.getKey().name(), e.getValue(), 0))
                .toList();

        // Night shift & working hour analytics per employee
        Map<String, Double> hoursByEmp = new LinkedHashMap<>();
        Map<String, Long> nightsByEmp = new LinkedHashMap<>();
        for (ShiftAssignment a : monthRoster) {
            String name = a.getEmployee().getFullName();
            hoursByEmp.merge(name, a.getShift().getNetDurationMinutes() / 60.0, Double::sum);
            if (a.getShift().isNightShift()) {
                nightsByEmp.merge(name, 1L, Long::sum);
            }
        }
        List<DashboardDtos.ChartPointDto> nightDist = nightsByEmp.entrySet().stream()
                .map(e -> new DashboardDtos.ChartPointDto(e.getKey(), e.getValue(), 0))
                .limit(10)
                .toList();
        List<DashboardDtos.ChartPointDto> empHours = hoursByEmp.entrySet().stream()
                .map(e -> new DashboardDtos.ChartPointDto(e.getKey(), Math.round(e.getValue() * 10.0) / 10.0, 0))
                .limit(12)
                .toList();

        // Attendance analytics (On-Time vs Late vs Early Departure)
        List<AttendanceRecord> attRecords = attendanceRepository.findReport(monthStart, today, deptId);
        long onTime = attRecords.stream().filter(r -> !Boolean.TRUE.equals(r.getIsLate())).count();
        long late = attRecords.stream().filter(r -> Boolean.TRUE.equals(r.getIsLate())).count();
        long early = attRecords.stream().filter(r -> Boolean.TRUE.equals(r.getIsEarlyDeparture())).count();
        List<DashboardDtos.ChartPointDto> attAnalytics = List.of(
                new DashboardDtos.ChartPointDto("On-Time", onTime, 0),
                new DashboardDtos.ChartPointDto("Late Arrival", late, 0),
                new DashboardDtos.ChartPointDto("Early Departure", early, 0)
        );

        return new DashboardDtos.AdminDashboardResponse(
                totalEmployees,
                activeEmployees,
                todayScheduled,
                unassignedShifts,
                pendingLeaves,
                pendingSwaps,
                conflictsCount,
                deptHeadcount,
                weeklyDist,
                monthlyDist,
                nightDist,
                empHours,
                attAnalytics
        );
    }

    @Transactional(readOnly = true)
    public DashboardDtos.EmployeeDashboardResponse getMyEmployeeDashboard() {
        UserPrincipal p = accessControl.currentPrincipal();
        Long empId = p.getEmployeeId();
        if (empId == null) {
            throw new ResourceNotFoundException("No employee profile associated with this account");
        }
        Employee emp = employeeRepository.findById(empId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));

        LocalDate today = LocalDate.now();
        LocalDate weekStart = today.with(DayOfWeek.MONDAY);
        LocalDate weekEnd = weekStart.plusDays(6);
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate monthEnd = monthStart.withDayOfMonth(monthStart.lengthOfMonth());

        List<ShiftAssignment> monthAssigns = assignmentRepository.findActiveForEmployeeBetween(empId, monthStart, monthEnd);
        List<ShiftAssignment> upcomingAssigns = assignmentRepository.findActiveForEmployeeBetween(empId, today, today.plusDays(14));

        ShiftDtos.RosterItemResponse todaysShift = upcomingAssigns.stream()
                .filter(a -> a.getShift().getShiftDate().equals(today))
                .findFirst()
                .map(mapper::toRosterItem)
                .orElse(null);

        List<ShiftDtos.RosterItemResponse> upcoming = upcomingAssigns.stream()
                .map(mapper::toRosterItem)
                .toList();

        List<ShiftDtos.RosterItemResponse> weekly = monthAssigns.stream()
                .filter(a -> !a.getShift().getShiftDate().isBefore(weekStart) && !a.getShift().getShiftDate().isAfter(weekEnd))
                .map(mapper::toRosterItem)
                .toList();

        List<ShiftDtos.RosterItemResponse> monthly = monthAssigns.stream()
                .map(mapper::toRosterItem)
                .toList();

        double totalHours = Math.round((monthAssigns.stream().mapToInt(a -> a.getShift().getNetDurationMinutes()).sum() / 60.0) * 100.0) / 100.0;
        long nightCount = monthAssigns.stream().filter(a -> a.getShift().isNightShift()).count();

        List<LeaveDtos.LeaveBalanceResponse> balances = leaveService.getMyBalances(today.getYear());
        long pendingLeaves = leaveRequestRepository.findByEmployeeIdOrderByCreatedAtDesc(empId)
                .stream().filter(lr -> lr.getStatus() == RequestStatus.PENDING).count();
        long pendingSwaps = swapRequestRepository.findInvolvingEmployee(empId)
                .stream().filter(sr -> sr.getStatus() == RequestStatus.PENDING).count();
        long unreadNotifs = notificationService.getMyUnreadCount();

        AttendanceDtos.AttendanceSummaryDto attSummary = attendanceService.summarizeEmployee(empId, monthStart, today);

        return new DashboardDtos.EmployeeDashboardResponse(
                mapper.toEmployeeResponse(emp),
                todaysShift,
                upcoming,
                weekly,
                monthly,
                totalHours,
                nightCount,
                balances,
                pendingLeaves,
                pendingSwaps,
                unreadNotifs,
                attSummary
        );
    }
}
