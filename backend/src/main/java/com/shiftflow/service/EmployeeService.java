package com.shiftflow.service;

import com.shiftflow.dto.EmployeeDtos;
import com.shiftflow.entity.*;
import com.shiftflow.entity.enums.*;
import com.shiftflow.exception.ConflictException;
import com.shiftflow.exception.ForbiddenException;
import com.shiftflow.exception.ResourceNotFoundException;
import com.shiftflow.mapper.EntityMapper;
import com.shiftflow.repository.*;
import com.shiftflow.security.AccessControlService;
import com.shiftflow.security.UserPrincipal;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final ShiftAssignmentRepository shiftAssignmentRepository;
    private final AttendanceRecordRepository attendanceRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccessControlService accessControl;
    private final EntityMapper mapper;

    public EmployeeService(EmployeeRepository employeeRepository,
                           UserRepository userRepository,
                           DepartmentRepository departmentRepository,
                           LeaveBalanceRepository leaveBalanceRepository,
                           ShiftAssignmentRepository shiftAssignmentRepository,
                           AttendanceRecordRepository attendanceRepository,
                           LeaveRequestRepository leaveRequestRepository,
                           PasswordEncoder passwordEncoder,
                           AccessControlService accessControl,
                           EntityMapper mapper) {
        this.employeeRepository = employeeRepository;
        this.userRepository = userRepository;
        this.departmentRepository = departmentRepository;
        this.leaveBalanceRepository = leaveBalanceRepository;
        this.shiftAssignmentRepository = shiftAssignmentRepository;
        this.attendanceRepository = attendanceRepository;
        this.leaveRequestRepository = leaveRequestRepository;
        this.passwordEncoder = passwordEncoder;
        this.accessControl = accessControl;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public Page<EmployeeDtos.EmployeeResponse> searchEmployees(
            String search,
            Long departmentId,
            String designation,
            String skill,
            EmploymentStatus status,
            Pageable pageable) {
        accessControl.requireManagerOrAdmin();
        Long effectiveDept = accessControl.resolveScopedDepartmentId(departmentId);

        Specification<Employee> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            query.distinct(true);

            if (effectiveDept != null) {
                predicates.add(cb.equal(root.get("department").get("id"), effectiveDept));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("employmentStatus"), status));
            }
            if (designation != null && !designation.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("designation")), designation.trim().toLowerCase()));
            }
            if (skill != null && !skill.isBlank()) {
                Join<Employee, EmployeeSkill> skillJoin = root.join("skills", JoinType.INNER);
                predicates.add(cb.like(cb.lower(skillJoin.get("skillName")), "%" + skill.trim().toLowerCase() + "%"));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("fullName")), pattern),
                        cb.like(cb.lower(root.get("email")), pattern),
                        cb.like(cb.lower(root.get("employeeCode")), pattern),
                        cb.like(cb.lower(root.get("designation")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return employeeRepository.findAll(spec, pageable).map(mapper::toEmployeeResponse);
    }

    @Transactional(readOnly = true)
    public List<EmployeeDtos.EmployeeSummaryDto> listColleaguesForSwap() {
        UserPrincipal p = accessControl.currentPrincipal();
        Long deptId = p.getDepartmentId();
        if (deptId == null) {
            return List.of();
        }
        return employeeRepository.findByDepartmentIdAndEmploymentStatus(deptId, EmploymentStatus.ACTIVE)
                .stream()
                .filter(e -> !e.getId().equals(p.getEmployeeId()))
                .map(mapper::toEmployeeSummary)
                .toList();
    }

    @Transactional(readOnly = true)
    public EmployeeDtos.EmployeeResponse getById(Long id) {
        Employee emp = employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
        accessControl.assertEmployeeReadAccess(emp);
        return mapper.toEmployeeResponse(emp);
    }

    @Transactional(readOnly = true)
    public EmployeeDtos.EmployeeResponse getMyProfile() {
        Long empId = accessControl.currentPrincipal().getEmployeeId();
        if (empId == null) {
            throw new ResourceNotFoundException("No employee profile linked to this account");
        }
        Employee emp = employeeRepository.findById(empId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee profile not found"));
        return mapper.toEmployeeResponse(emp);
    }

    @Transactional
    public EmployeeDtos.EmployeeResponse create(EmployeeDtos.EmployeeCreateRequest req) {
        accessControl.requireManagerOrAdmin();
        accessControl.assertDepartmentAccess(req.departmentId());

        String email = req.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email) || employeeRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Email already registered");
        }

        Department dept = departmentRepository.findById(req.departmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Department not found"));

        Role assignedRole = req.role() != null ? req.role() : Role.EMPLOYEE;
        if (assignedRole != Role.EMPLOYEE && !accessControl.isAdmin(accessControl.currentPrincipal())) {
            throw new ForbiddenException("Only administrators can assign MANAGER or ADMIN roles");
        }

        User user = new User();
        user.setEmail(email);
        String rawPassword = (req.password() != null && !req.password().isBlank()) ? req.password() : "Welcome@123";
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setRole(assignedRole);
        user.setIsActive(req.employmentStatus() == null || req.employmentStatus() == EmploymentStatus.ACTIVE);
        User savedUser = userRepository.save(user);

        Employee emp = new Employee();
        emp.setUser(savedUser);
        String code = (req.employeeCode() != null && !req.employeeCode().isBlank())
                ? req.employeeCode().trim().toUpperCase()
                : generateEmployeeCode();
        if (employeeRepository.existsByEmployeeCodeIgnoreCase(code)) {
            throw new ConflictException("Employee code already exists: " + code);
        }
        emp.setEmployeeCode(code);
        emp.setFullName(req.fullName().trim());
        emp.setEmail(email);
        emp.setPhoneNumber(req.phoneNumber());
        emp.setDepartment(dept);
        emp.setDesignation(req.designation().trim());
        emp.setJoiningDate(req.joiningDate() != null ? req.joiningDate() : LocalDate.now());
        emp.setEmploymentStatus(req.employmentStatus() != null ? req.employmentStatus() : EmploymentStatus.ACTIVE);
        emp.setShiftPreference(req.shiftPreference() != null ? req.shiftPreference() : ShiftPreference.ANY);
        emp.setWeeklyWorkingHours(req.weeklyWorkingHours() != null ? req.weeklyWorkingHours() : 40);
        emp.setProfilePictureUrl(req.profilePictureUrl());

        if (req.managerId() != null) {
            employeeRepository.findById(req.managerId()).ifPresent(emp::setManager);
        } else if (dept.getManagerEmployeeId() != null) {
            employeeRepository.findById(dept.getManagerEmployeeId()).ifPresent(emp::setManager);
        }

        applySkillsAndAvailability(emp, req.skills(), req.availabilities());
        Employee savedEmp = employeeRepository.save(emp);

        if (assignedRole == Role.MANAGER && dept.getManagerEmployeeId() == null) {
            dept.setManagerEmployeeId(savedEmp.getId());
            departmentRepository.save(dept);
        }

        initializeLeaveBalances(savedEmp, LocalDate.now().getYear());
        return mapper.toEmployeeResponse(savedEmp);
    }

    @Transactional
    public EmployeeDtos.EmployeeResponse update(Long id, EmployeeDtos.EmployeeUpdateRequest req) {
        Employee emp = employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
        accessControl.assertEmployeeManageAccess(emp);
        accessControl.assertDepartmentAccess(req.departmentId());

        Department dept = departmentRepository.findById(req.departmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Department not found"));

        emp.setFullName(req.fullName().trim());
        emp.setPhoneNumber(req.phoneNumber());
        emp.setDepartment(dept);
        emp.setDesignation(req.designation().trim());
        if (req.joiningDate() != null) emp.setJoiningDate(req.joiningDate());
        if (req.employmentStatus() != null) {
            emp.setEmploymentStatus(req.employmentStatus());
            emp.getUser().setIsActive(req.employmentStatus() == EmploymentStatus.ACTIVE || req.employmentStatus() == EmploymentStatus.ON_LEAVE);
        }
        if (req.shiftPreference() != null) emp.setShiftPreference(req.shiftPreference());
        if (req.weeklyWorkingHours() != null) emp.setWeeklyWorkingHours(req.weeklyWorkingHours());
        emp.setProfilePictureUrl(req.profilePictureUrl());

        if (req.managerId() != null) {
            employeeRepository.findById(req.managerId()).ifPresent(emp::setManager);
        }

        if (req.role() != null && req.role() != emp.getUser().getRole()) {
            accessControl.requireAdmin();
            emp.getUser().setRole(req.role());
        }

        if (req.skills() != null) {
            emp.getSkills().clear();
            for (EmployeeDtos.SkillDto s : req.skills()) {
                if (s.skillName() != null && !s.skillName().isBlank()) {
                    EmployeeSkill es = new EmployeeSkill();
                    es.setEmployee(emp);
                    es.setSkillName(s.skillName().trim());
                    es.setProficiencyLevel(s.proficiencyLevel() != null ? s.proficiencyLevel() : ProficiencyLevel.INTERMEDIATE);
                    emp.getSkills().add(es);
                }
            }
        }
        if (req.availabilities() != null) {
            emp.getAvailabilities().clear();
            for (EmployeeDtos.AvailabilityDto a : req.availabilities()) {
                EmployeeAvailability ea = new EmployeeAvailability();
                ea.setEmployee(emp);
                ea.setDayOfWeek(a.dayOfWeek());
                ea.setIsAvailable(a.isAvailable() != null ? a.isAvailable() : true);
                ea.setPreferredShiftType(a.preferredShiftType() != null ? a.preferredShiftType() : ShiftPreference.ANY);
                ea.setAvailableFrom(a.availableFrom());
                ea.setAvailableTo(a.availableTo());
                emp.getAvailabilities().add(ea);
            }
        }

        return mapper.toEmployeeResponse(employeeRepository.save(emp));
    }

    @Transactional
    public EmployeeDtos.EmployeeResponse updateSelf(EmployeeDtos.EmployeeSelfUpdateRequest req) {
        Long empId = accessControl.currentPrincipal().getEmployeeId();
        if (empId == null) {
            throw new ResourceNotFoundException("No employee profile associated with this account");
        }
        Employee emp = employeeRepository.findById(empId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));

        if (req.phoneNumber() != null) emp.setPhoneNumber(req.phoneNumber());
        if (req.shiftPreference() != null) emp.setShiftPreference(req.shiftPreference());
        if (req.profilePictureUrl() != null) emp.setProfilePictureUrl(req.profilePictureUrl());
        if (req.availabilities() != null) {
            emp.getAvailabilities().clear();
            for (EmployeeDtos.AvailabilityDto a : req.availabilities()) {
                EmployeeAvailability ea = new EmployeeAvailability();
                ea.setEmployee(emp);
                ea.setDayOfWeek(a.dayOfWeek());
                ea.setIsAvailable(a.isAvailable() != null ? a.isAvailable() : true);
                ea.setPreferredShiftType(a.preferredShiftType() != null ? a.preferredShiftType() : ShiftPreference.ANY);
                ea.setAvailableFrom(a.availableFrom());
                ea.setAvailableTo(a.availableTo());
                emp.getAvailabilities().add(ea);
            }
        }
        return mapper.toEmployeeResponse(employeeRepository.save(emp));
    }

    @Transactional
    public void deactivate(Long id) {
        Employee emp = employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
        accessControl.assertEmployeeManageAccess(emp);
        emp.setEmploymentStatus(EmploymentStatus.INACTIVE);
        emp.getUser().setIsActive(false);
        employeeRepository.save(emp);
    }

    @Transactional(readOnly = true)
    public EmployeeDtos.EmployeeStatsResponse getStats(Long id) {
        Employee emp = employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
        accessControl.assertEmployeeReadAccess(emp);

        LocalDate monthStart = LocalDate.now().withDayOfMonth(1);
        LocalDate monthEnd = monthStart.withDayOfMonth(monthStart.lengthOfMonth());
        LocalDate yearStart = LocalDate.now().withDayOfYear(1);
        LocalDate yearEnd = LocalDate.now().withMonth(12).withDayOfMonth(31);

        List<ShiftAssignment> monthAssigns = shiftAssignmentRepository.findActiveForEmployeeBetween(id, monthStart, monthEnd);
        double scheduledHours = monthAssigns.stream().mapToInt(a -> a.getShift().getNetDurationMinutes()).sum() / 60.0;
        long nightCount = monthAssigns.stream().filter(a -> a.getShift().isNightShift()).count();
        long completedShifts = monthAssigns.stream().filter(a -> a.getStatus() == AssignmentStatus.COMPLETED).count();

        List<AttendanceRecord> monthAttendance = attendanceRepository.findByEmployeeIdAndAttendanceDateBetweenOrderByAttendanceDateDesc(
                id, monthStart, monthEnd);
        double workedHours = monthAttendance.stream().mapToInt(AttendanceRecord::getWorkedMinutes).sum() / 60.0;
        long lateCheckIns = monthAttendance.stream().filter(a -> Boolean.TRUE.equals(a.getIsLate())).count();

        double approvedLeaveDays = leaveRequestRepository
                .findOverlappingByEmployee(id, RequestStatus.APPROVED, yearStart, yearEnd)
                .stream().mapToDouble(LeaveRequest::getTotalDays).sum();

        return new EmployeeDtos.EmployeeStatsResponse(
                emp.getId(),
                emp.getFullName(),
                monthAssigns.size(),
                completedShifts,
                nightCount,
                Math.round(scheduledHours * 100.0) / 100.0,
                Math.round(workedHours * 100.0) / 100.0,
                lateCheckIns,
                approvedLeaveDays
        );
    }

    @Transactional(readOnly = true)
    public List<String> listDesignations() {
        return employeeRepository.findAllDistinctDesignations();
    }

    private void applySkillsAndAvailability(Employee emp,
                                            List<EmployeeDtos.SkillDto> skills,
                                            List<EmployeeDtos.AvailabilityDto> availabilities) {
        if (skills != null) {
            for (EmployeeDtos.SkillDto s : skills) {
                if (s.skillName() != null && !s.skillName().isBlank()) {
                    EmployeeSkill es = new EmployeeSkill();
                    es.setEmployee(emp);
                    es.setSkillName(s.skillName().trim());
                    es.setProficiencyLevel(s.proficiencyLevel() != null ? s.proficiencyLevel() : ProficiencyLevel.INTERMEDIATE);
                    emp.getSkills().add(es);
                }
            }
        }
        if (availabilities != null && !availabilities.isEmpty()) {
            for (EmployeeDtos.AvailabilityDto a : availabilities) {
                EmployeeAvailability ea = new EmployeeAvailability();
                ea.setEmployee(emp);
                ea.setDayOfWeek(a.dayOfWeek());
                ea.setIsAvailable(a.isAvailable() != null ? a.isAvailable() : true);
                ea.setPreferredShiftType(a.preferredShiftType() != null ? a.preferredShiftType() : ShiftPreference.ANY);
                ea.setAvailableFrom(a.availableFrom());
                ea.setAvailableTo(a.availableTo());
                emp.getAvailabilities().add(ea);
            }
        } else {
            for (DayOfWeek day : DayOfWeek.values()) {
                EmployeeAvailability ea = new EmployeeAvailability();
                ea.setEmployee(emp);
                ea.setDayOfWeek(day);
                ea.setIsAvailable(true);
                ea.setPreferredShiftType(ShiftPreference.ANY);
                emp.getAvailabilities().add(ea);
            }
        }
    }

    private void initializeLeaveBalances(Employee emp, int year) {
        createBalance(emp, year, LeaveType.CASUAL, 12.0);
        createBalance(emp, year, LeaveType.SICK, 10.0);
        createBalance(emp, year, LeaveType.EARNED, 18.0);
        createBalance(emp, year, LeaveType.UNPAID, 30.0);
    }

    private void createBalance(Employee emp, int year, LeaveType type, double days) {
        LeaveBalance lb = new LeaveBalance();
        lb.setEmployee(emp);
        lb.setLeaveYear(year);
        lb.setLeaveType(type);
        lb.setTotalDays(days);
        lb.setUsedDays(0.0);
        lb.setPendingDays(0.0);
        leaveBalanceRepository.save(lb);
    }

    private String generateEmployeeCode() {
        long next = employeeRepository.count() + 1001;
        String code = "EMP-" + next;
        while (employeeRepository.existsByEmployeeCodeIgnoreCase(code)) {
            next++;
            code = "EMP-" + next;
        }
        return code;
    }
}
