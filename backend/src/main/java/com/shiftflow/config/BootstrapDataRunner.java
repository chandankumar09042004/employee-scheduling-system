package com.shiftflow.config;

import com.shiftflow.entity.*;
import com.shiftflow.entity.enums.*;
import com.shiftflow.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Component
public class BootstrapDataRunner implements CommandLineRunner {

    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final EmployeeRepository employeeRepository;
    private final SchedulingRuleRepository ruleRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final ShiftRepository shiftRepository;
    private final ShiftAssignmentRepository assignmentRepository;
    private final PasswordEncoder passwordEncoder;

    private final String adminEmail;
    private final String adminPassword;
    private final boolean demoSeed;

    public BootstrapDataRunner(
            UserRepository userRepository,
            DepartmentRepository departmentRepository,
            EmployeeRepository employeeRepository,
            SchedulingRuleRepository ruleRepository,
            LeaveBalanceRepository leaveBalanceRepository,
            ShiftRepository shiftRepository,
            ShiftAssignmentRepository assignmentRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.bootstrap.admin-email:admin@shiftflow.ai}") String adminEmail,
            @Value("${app.bootstrap.admin-password:Admin@12345}") String adminPassword,
            @Value("${app.bootstrap.demo-seed:true}") boolean demoSeed) {
        this.userRepository = userRepository;
        this.departmentRepository = departmentRepository;
        this.employeeRepository = employeeRepository;
        this.ruleRepository = ruleRepository;
        this.leaveBalanceRepository = leaveBalanceRepository;
        this.shiftRepository = shiftRepository;
        this.assignmentRepository = assignmentRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
        this.demoSeed = demoSeed;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (ruleRepository.findByDepartmentIsNull().isEmpty()) {
            SchedulingRule globalRule = new SchedulingRule();
            globalRule.setMinRestHoursBetweenShifts(11);
            globalRule.setMaxConsecutiveWorkDays(6);
            globalRule.setMaxNightShiftsPerWeek(2);
            globalRule.setMinWeeklyOffDays(1);
            globalRule.setEnforceSkillMatch(true);
            globalRule.setEnforceDepartmentMatch(true);
            globalRule.setFairnessWeight(10);
            globalRule.setPreferenceWeight(5);
            ruleRepository.save(globalRule);
        }

        if (userRepository.count() > 0) {
            return;
        }

        Department eng = ensureDept("ENG", "Engineering & SRE", "24/7 Platform Reliability & Cloud Ops");
        Department sup = ensureDept("SUP", "Customer Support", "Global Omnichannel Technical Support");
        Department hlt = ensureDept("HLT", "Clinical Care Unit", "24/7 Nursing, Triage & Patient Care");

        User adminUser = new User();
        adminUser.setEmail(adminEmail.trim().toLowerCase());
        adminUser.setPasswordHash(passwordEncoder.encode(adminPassword));
        adminUser.setRole(Role.ADMIN);
        adminUser.setIsActive(true);
        userRepository.save(adminUser);

        if (!demoSeed) {
            return;
        }

        // Seed realistic operational staff & shifts in MySQL for immediate verification
        Employee engMgr = createAccount("EMP-1001", "Priya Sharma", "manager.eng@shiftflow.ai", "Manager@123",
                Role.MANAGER, eng, "SRE Operations Manager", ShiftPreference.GENERAL, 40, null,
                List.of("Incident Lead", "Kubernetes", "Cloud Ops"));
        eng.setManagerEmployeeId(engMgr.getId());
        departmentRepository.save(eng);

        Employee supMgr = createAccount("EMP-1002", "Daniel Carter", "manager.sup@shiftflow.ai", "Manager@123",
                Role.MANAGER, sup, "Support Shift Lead", ShiftPreference.MORNING, 40, null,
                List.of("Escalation", "SLA Triage", "Billing"));
        sup.setManagerEmployeeId(supMgr.getId());
        departmentRepository.save(sup);

        Employee e1 = createAccount("EMP-1003", "Aarav Patel", "aarav.patel@shiftflow.ai", "Employee@123",
                Role.EMPLOYEE, eng, "Site Reliability Engineer", ShiftPreference.MORNING, 40, engMgr,
                List.of("Kubernetes", "Linux", "Cloud Ops"));
        Employee e2 = createAccount("EMP-1004", "Elena Rostova", "elena.rostova@shiftflow.ai", "Employee@123",
                Role.EMPLOYEE, eng, "Platform Engineer", ShiftPreference.EVENING, 40, engMgr,
                List.of("Kubernetes", "Incident Lead", "Observability"));
        Employee e3 = createAccount("EMP-1005", "Marcus Johnson", "marcus.johnson@shiftflow.ai", "Employee@123",
                Role.EMPLOYEE, eng, "Night Ops Specialist", ShiftPreference.NIGHT, 40, engMgr,
                List.of("Linux", "Incident Lead", "Cloud Ops"));
        Employee e4 = createAccount("EMP-1006", "Neha Verma", "neha.verma@shiftflow.ai", "Employee@123",
                Role.EMPLOYEE, eng, "DevOps Specialist", ShiftPreference.ANY, 40, engMgr,
                List.of("Kubernetes", "Linux", "Observability"));

        createAccount("EMP-1007", "Sophia Chen", "sophia.chen@shiftflow.ai", "Employee@123",
                Role.EMPLOYEE, sup, "Senior Support Analyst", ShiftPreference.MORNING, 40, supMgr,
                List.of("SLA Triage", "Billing"));
        createAccount("EMP-1008", "Liam O'Connor", "liam.oconnor@shiftflow.ai", "Employee@123",
                Role.EMPLOYEE, sup, "Technical Support Engineer", ShiftPreference.EVENING, 40, supMgr,
                List.of("Escalation", "SLA Triage"));

        createAccount("EMP-1009", "Dr. Maya Nair", "maya.nair@shiftflow.ai", "Employee@123",
                Role.EMPLOYEE, hlt, "Lead Triage Nurse", ShiftPreference.MORNING, 40, null,
                List.of("Triage", "ICU Care"));

        // Seed 7 days of shifts starting today so Calendar, Attendance Check-In, and AI Scheduler work out-of-the-box
        LocalDate today = LocalDate.now();
        for (int i = 0; i < 7; i++) {
            LocalDate d = today.plusDays(i);
            Shift m = createShift("SH-ENG-M-" + i, "SRE Morning Shift", ShiftType.MORNING, eng, d,
                    LocalTime.of(8, 0), LocalTime.of(16, 0), false, 1, List.of("Kubernetes"));
            Shift ev = createShift("SH-ENG-E-" + i, "SRE Evening Shift", ShiftType.EVENING, eng, d,
                    LocalTime.of(15, 30), LocalTime.of(23, 30), false, 1, List.of("Incident Lead"));
            Shift ni = createShift("SH-ENG-N-" + i, "SRE Night Watch", ShiftType.NIGHT, eng, d,
                    LocalTime.of(22, 0), LocalTime.of(6, 0), true, 1, List.of("Linux"));

            // Assign first 3 days so today has active check-in shifts, leave days 3..6 open for AI OR-Tools generation!
            if (i < 3) {
                assignPublished(m, i % 2 == 0 ? e1 : e4, adminUser);
                assignPublished(ev, e2, adminUser);
                assignPublished(ni, i % 2 == 0 ? e3 : e1, adminUser);
            }
        }
    }

    private Department ensureDept(String code, String name, String desc) {
        return departmentRepository.findByCodeIgnoreCase(code).orElseGet(() -> {
            Department d = new Department();
            d.setCode(code);
            d.setName(name);
            d.setDescription(desc);
            return departmentRepository.save(d);
        });
    }

    private Employee createAccount(String code, String fullName, String email, String rawPass,
                                   Role role, Department dept, String designation,
                                   ShiftPreference pref, int hours, Employee mgr, List<String> skills) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode(rawPass));
        u.setRole(role);
        u.setIsActive(true);
        userRepository.save(u);

        Employee e = new Employee();
        e.setUser(u);
        e.setEmployeeCode(code);
        e.setFullName(fullName);
        e.setEmail(email);
        e.setPhoneNumber("+1-555-01" + code.substring(code.length() - 2));
        e.setDepartment(dept);
        e.setDesignation(designation);
        e.setJoiningDate(LocalDate.now().minusMonths(6));
        e.setEmploymentStatus(EmploymentStatus.ACTIVE);
        e.setShiftPreference(pref);
        e.setWeeklyWorkingHours(hours);
        e.setManager(mgr);

        for (String sk : skills) {
            EmployeeSkill es = new EmployeeSkill();
            es.setEmployee(e);
            es.setSkillName(sk);
            es.setProficiencyLevel(ProficiencyLevel.EXPERT);
            e.getSkills().add(es);
        }
        for (DayOfWeek day : DayOfWeek.values()) {
            EmployeeAvailability ea = new EmployeeAvailability();
            ea.setEmployee(e);
            ea.setDayOfWeek(day);
            ea.setIsAvailable(true);
            ea.setPreferredShiftType(pref);
            e.getAvailabilities().add(ea);
        }

        Employee saved = employeeRepository.save(e);
        int year = LocalDate.now().getYear();
        for (LeaveType lt : LeaveType.values()) {
            LeaveBalance lb = new LeaveBalance();
            lb.setEmployee(saved);
            lb.setLeaveYear(year);
            lb.setLeaveType(lt);
            lb.setTotalDays(lt == LeaveType.EARNED ? 18.0 : lt == LeaveType.CASUAL ? 12.0 : lt == LeaveType.SICK ? 10.0 : 30.0);
            leaveBalanceRepository.save(lb);
        }
        return saved;
    }

    private Shift createShift(String code, String name, ShiftType type, Department dept, LocalDate date,
                              LocalTime start, LocalTime end, boolean crosses, int reqEmp, List<String> skills) {
        Shift s = new Shift();
        s.setShiftCode(code);
        s.setShiftName(name);
        s.setShiftType(type);
        s.setDepartment(dept);
        s.setShiftDate(date);
        s.setStartTime(start);
        s.setEndTime(end);
        s.setCrossesMidnight(crosses);
        s.setBreakDurationMinutes(30);
        s.setRequiredEmployees(reqEmp);
        s.setStatus(ShiftStatus.OPEN);
        for (String sk : skills) {
            ShiftRequiredSkill srs = new ShiftRequiredSkill();
            srs.setShift(s);
            srs.setSkillName(sk);
            s.getRequiredSkills().add(srs);
        }
        return shiftRepository.save(s);
    }

    private void assignPublished(Shift shift, Employee emp, User actor) {
        ShiftAssignment sa = new ShiftAssignment();
        sa.setShift(shift);
        sa.setEmployee(emp);
        sa.setAssignmentSource(AssignmentSource.MANUAL);
        sa.setStatus(AssignmentStatus.PUBLISHED);
        sa.setAssignedBy(actor);
        assignmentRepository.save(sa);
        shift.getAssignments().add(sa);
        shift.setStatus(ShiftStatus.FILLED);
        shiftRepository.save(shift);
    }
}
