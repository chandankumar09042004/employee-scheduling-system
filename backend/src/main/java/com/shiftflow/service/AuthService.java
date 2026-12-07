package com.shiftflow.service;

import com.shiftflow.dto.AuthDtos;
import com.shiftflow.entity.*;
import com.shiftflow.entity.enums.*;
import com.shiftflow.exception.BadRequestException;
import com.shiftflow.exception.ConflictException;
import com.shiftflow.exception.ResourceNotFoundException;
import com.shiftflow.repository.*;
import com.shiftflow.security.AccessControlService;
import com.shiftflow.security.JwtTokenProvider;
import com.shiftflow.security.UserPrincipal;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider tokenProvider;
    private final PasswordEncoder passwordEncoder;
    private final UserRepository userRepository;
    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final AccessControlService accessControl;

    public AuthService(AuthenticationManager authenticationManager,
                       JwtTokenProvider tokenProvider,
                       PasswordEncoder passwordEncoder,
                       UserRepository userRepository,
                       EmployeeRepository employeeRepository,
                       DepartmentRepository departmentRepository,
                       LeaveBalanceRepository leaveBalanceRepository,
                       AccessControlService accessControl) {
        this.authenticationManager = authenticationManager;
        this.tokenProvider = tokenProvider;
        this.passwordEncoder = passwordEncoder;
        this.userRepository = userRepository;
        this.employeeRepository = employeeRepository;
        this.departmentRepository = departmentRepository;
        this.leaveBalanceRepository = leaveBalanceRepository;
        this.accessControl = accessControl;
    }

    @Transactional
    public AuthDtos.AuthResponse login(AuthDtos.LoginRequest request) {
        Authentication auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email().trim().toLowerCase(), request.password())
        );
        UserPrincipal principal = (UserPrincipal) auth.getPrincipal();

        User user = userRepository.findById(principal.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        user.setLastLoginAt(LocalDateTime.now());
        userRepository.save(user);

        String token = tokenProvider.generateToken(principal);
        return new AuthDtos.AuthResponse(
                token,
                "Bearer",
                tokenProvider.getExpirationMs(),
                buildProfile(user)
        );
    }

    @Transactional
    public AuthDtos.AuthResponse register(AuthDtos.RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email) || employeeRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("An account with this email already exists");
        }
        Department dept = departmentRepository.findById(request.departmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Department not found"));

        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(Role.EMPLOYEE);
        user.setIsActive(true);
        user.setLastLoginAt(LocalDateTime.now());
        User savedUser = userRepository.save(user);

        Employee emp = new Employee();
        emp.setUser(savedUser);
        emp.setEmployeeCode(generateEmployeeCode());
        emp.setFullName(request.fullName().trim());
        emp.setEmail(email);
        emp.setPhoneNumber(request.phoneNumber());
        emp.setDepartment(dept);
        emp.setDesignation(request.designation() != null && !request.designation().isBlank()
                ? request.designation().trim() : "Operations Specialist");
        emp.setJoiningDate(LocalDate.now());
        emp.setEmploymentStatus(EmploymentStatus.ACTIVE);
        emp.setShiftPreference(ShiftPreference.ANY);
        emp.setWeeklyWorkingHours(40);
        if (dept.getManagerEmployeeId() != null) {
            employeeRepository.findById(dept.getManagerEmployeeId()).ifPresent(emp::setManager);
        }

        for (DayOfWeek day : DayOfWeek.values()) {
            EmployeeAvailability avail = new EmployeeAvailability();
            avail.setEmployee(emp);
            avail.setDayOfWeek(day);
            avail.setIsAvailable(true);
            avail.setPreferredShiftType(ShiftPreference.ANY);
            emp.getAvailabilities().add(avail);
        }

        Employee savedEmp = employeeRepository.save(emp);
        initializeAnnualLeaveBalances(savedEmp, LocalDate.now().getYear());

        UserPrincipal principal = new UserPrincipal(
                savedUser.getId(),
                savedUser.getEmail(),
                savedUser.getPasswordHash(),
                savedUser.getRole(),
                true,
                savedEmp.getId(),
                dept.getId()
        );
        String token = tokenProvider.generateToken(principal);
        return new AuthDtos.AuthResponse(token, "Bearer", tokenProvider.getExpirationMs(), buildProfile(savedUser));
    }

    @Transactional
    public AuthDtos.ForgotPasswordResponse forgotPassword(AuthDtos.ForgotPasswordRequest request) {
        User user = userRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> new ResourceNotFoundException("No account found for that email address"));
        String token = UUID.randomUUID().toString();
        user.setPasswordResetToken(token);
        user.setPasswordResetExpiresAt(LocalDateTime.now().plusMinutes(30));
        userRepository.save(user);
        return new AuthDtos.ForgotPasswordResponse(
                "Password reset token generated (valid for 30 minutes).",
                token
        );
    }

    @Transactional
    public void resetPassword(AuthDtos.ResetPasswordRequest request) {
        User user = userRepository.findByPasswordResetToken(request.token().trim())
                .orElseThrow(() -> new BadRequestException("Invalid or expired password reset token"));
        if (user.getPasswordResetExpiresAt() == null || user.getPasswordResetExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BadRequestException("Password reset token has expired");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setPasswordResetToken(null);
        user.setPasswordResetExpiresAt(null);
        userRepository.save(user);
    }

    @Transactional
    public void changePassword(AuthDtos.ChangePasswordRequest request) {
        Long userId = accessControl.currentPrincipal().getUserId();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public AuthDtos.UserProfileResponse getCurrentProfile() {
        Long userId = accessControl.currentPrincipal().getUserId();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return buildProfile(user);
    }

    private AuthDtos.UserProfileResponse buildProfile(User user) {
        Employee emp = employeeRepository.findByUserId(user.getId()).orElse(null);
        return new AuthDtos.UserProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getRole(),
                emp != null ? emp.getId() : null,
                emp != null ? emp.getEmployeeCode() : "ADMIN",
                emp != null ? emp.getFullName() : "System Administrator",
                emp != null && emp.getDepartment() != null ? emp.getDepartment().getId() : null,
                emp != null && emp.getDepartment() != null ? emp.getDepartment().getName() : "Administration",
                emp != null ? emp.getDesignation() : "System Administrator",
                emp != null ? emp.getJoiningDate() : LocalDate.now(),
                emp != null ? emp.getProfilePictureUrl() : null
        );
    }

    private void initializeAnnualLeaveBalances(Employee emp, int year) {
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
