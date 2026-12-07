package com.shiftflow.service;

import com.shiftflow.dto.LeaveDtos;
import com.shiftflow.entity.Employee;
import com.shiftflow.entity.LeaveBalance;
import com.shiftflow.entity.LeaveRequest;
import com.shiftflow.entity.User;
import com.shiftflow.entity.enums.LeaveType;
import com.shiftflow.entity.enums.NotificationType;
import com.shiftflow.entity.enums.RequestStatus;
import com.shiftflow.entity.enums.Role;
import com.shiftflow.exception.BadRequestException;
import com.shiftflow.exception.ConflictException;
import com.shiftflow.exception.ForbiddenException;
import com.shiftflow.exception.ResourceNotFoundException;
import com.shiftflow.mapper.EntityMapper;
import com.shiftflow.repository.EmployeeRepository;
import com.shiftflow.repository.LeaveBalanceRepository;
import com.shiftflow.repository.LeaveRequestRepository;
import com.shiftflow.repository.UserRepository;
import com.shiftflow.security.AccessControlService;
import com.shiftflow.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class LeaveService {

    private final LeaveRequestRepository leaveRequestRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final EmployeeRepository employeeRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final AccessControlService accessControl;
    private final EntityMapper mapper;

    public LeaveService(LeaveRequestRepository leaveRequestRepository,
                        LeaveBalanceRepository leaveBalanceRepository,
                        EmployeeRepository employeeRepository,
                        UserRepository userRepository,
                        NotificationService notificationService,
                        AccessControlService accessControl,
                        EntityMapper mapper) {
        this.leaveRequestRepository = leaveRequestRepository;
        this.leaveBalanceRepository = leaveBalanceRepository;
        this.employeeRepository = employeeRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.accessControl = accessControl;
        this.mapper = mapper;
    }

    @Transactional
    public LeaveDtos.LeaveRequestResponse applyLeave(LeaveDtos.LeaveApplyRequest req) {
        Long empId = accessControl.currentPrincipal().getEmployeeId();
        if (empId == null) {
            throw new BadRequestException("Only employees with an employee profile can apply for leave");
        }
        if (req.endDate().isBefore(req.startDate())) {
            throw new BadRequestException("Leave end date must be on or after start date");
        }
        Employee emp = employeeRepository.findById(empId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));

        if (!leaveRequestRepository.findOverlappingByEmployee(empId, RequestStatus.PENDING, req.startDate(), req.endDate()).isEmpty()
                || !leaveRequestRepository.findOverlappingByEmployee(empId, RequestStatus.APPROVED, req.startDate(), req.endDate()).isEmpty()) {
            throw new ConflictException("You already have an overlapping pending or approved leave request");
        }

        double days = ChronoUnit.DAYS.between(req.startDate(), req.endDate()) + 1.0;
        int year = req.startDate().getYear();
        LeaveBalance balance = getOrCreateBalance(emp, year, req.leaveType());

        if (req.leaveType() != LeaveType.UNPAID && balance.getRemainingDays() < days) {
            throw new BadRequestException("Insufficient " + req.leaveType() + " balance (remaining: "
                    + balance.getRemainingDays() + ", requested: " + days + ")");
        }

        balance.setPendingDays(balance.getPendingDays() + days);
        leaveBalanceRepository.save(balance);

        LeaveRequest lr = new LeaveRequest();
        lr.setEmployee(emp);
        lr.setLeaveType(req.leaveType());
        lr.setStartDate(req.startDate());
        lr.setEndDate(req.endDate());
        lr.setTotalDays(days);
        lr.setReason(req.reason().trim());
        lr.setStatus(RequestStatus.PENDING);

        LeaveRequest saved = leaveRequestRepository.save(lr);

        if (emp.getManager() != null) {
            notificationService.notifyUser(
                    emp.getManager().getUser().getId(),
                    "New Leave Request",
                    emp.getFullName() + " requested " + (int) days + " day(s) of " + req.leaveType()
                            + " (" + req.startDate() + " to " + req.endDate() + ").",
                    NotificationType.LEAVE_STATUS,
                    "LEAVE",
                    saved.getId()
            );
        }
        return mapper.toLeaveResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<LeaveDtos.LeaveRequestResponse> getMyLeaves() {
        Long empId = accessControl.currentPrincipal().getEmployeeId();
        if (empId == null) {
            return List.of();
        }
        return leaveRequestRepository.findByEmployeeIdOrderByCreatedAtDesc(empId)
                .stream()
                .map(mapper::toLeaveResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<LeaveDtos.LeaveBalanceResponse> getMyBalances(Integer year) {
        Long empId = accessControl.currentPrincipal().getEmployeeId();
        if (empId == null) {
            return List.of();
        }
        int targetYear = year != null ? year : LocalDate.now().getYear();
        Employee emp = employeeRepository.findById(empId).orElseThrow();
        List<LeaveBalance> existing = leaveBalanceRepository.findByEmployeeIdAndLeaveYear(empId, targetYear);
        if (existing.isEmpty()) {
            for (LeaveType lt : LeaveType.values()) {
                getOrCreateBalance(emp, targetYear, lt);
            }
            existing = leaveBalanceRepository.findByEmployeeIdAndLeaveYear(empId, targetYear);
        }
        return existing.stream().map(mapper::toLeaveBalanceResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<LeaveDtos.LeaveRequestResponse> listDepartmentOrAllLeaves(RequestStatus status) {
        accessControl.requireManagerOrAdmin();
        Long scopedDept = accessControl.resolveScopedDepartmentId(null);
        List<LeaveRequest> requests = scopedDept != null
                ? leaveRequestRepository.findByEmployeeDepartmentIdOrderByCreatedAtDesc(scopedDept)
                : leaveRequestRepository.findAllByOrderByCreatedAtDesc();
        return requests.stream()
                .filter(lr -> status == null || lr.getStatus() == status)
                .map(mapper::toLeaveResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<LeaveDtos.LeaveRequestResponse> getApprovedLeaveCalendar(LocalDate start, LocalDate end, Long deptId) {
        UserPrincipal p = accessControl.currentPrincipal();
        LocalDate s = start != null ? start : LocalDate.now().withDayOfMonth(1);
        LocalDate e = end != null ? end : s.plusMonths(1);
        if (p.getRole() == Role.EMPLOYEE) {
            return leaveRequestRepository.findOverlappingByEmployee(p.getEmployeeId(), RequestStatus.APPROVED, s, e)
                    .stream().map(mapper::toLeaveResponse).toList();
        }
        Long scopedDept = accessControl.resolveScopedDepartmentId(deptId);
        return leaveRequestRepository.findApprovedLeavesInRange(s, e, scopedDept)
                .stream().map(mapper::toLeaveResponse).toList();
    }

    @Transactional
    public LeaveDtos.LeaveRequestResponse approveLeave(Long id, LeaveDtos.LeaveReviewRequest req) {
        return reviewLeave(id, RequestStatus.APPROVED, req != null ? req.comment() : null);
    }

    @Transactional
    public LeaveDtos.LeaveRequestResponse rejectLeave(Long id, LeaveDtos.LeaveReviewRequest req) {
        return reviewLeave(id, RequestStatus.REJECTED, req != null ? req.comment() : null);
    }

    private LeaveDtos.LeaveRequestResponse reviewLeave(Long id, RequestStatus decision, String comment) {
        accessControl.requireManagerOrAdmin();
        LeaveRequest lr = leaveRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Leave request not found"));
        accessControl.assertDepartmentAccess(lr.getEmployee().getDepartment().getId());

        if (lr.getStatus() != RequestStatus.PENDING) {
            throw new ConflictException("Leave request has already been processed (" + lr.getStatus() + ")");
        }

        User reviewer = userRepository.findById(accessControl.currentPrincipal().getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Reviewer not found"));

        LeaveBalance balance = getOrCreateBalance(lr.getEmployee(), lr.getStartDate().getYear(), lr.getLeaveType());
        balance.setPendingDays(Math.max(0.0, balance.getPendingDays() - lr.getTotalDays()));
        if (decision == RequestStatus.APPROVED) {
            balance.setUsedDays(balance.getUsedDays() + lr.getTotalDays());
        }
        leaveBalanceRepository.save(balance);

        lr.setStatus(decision);
        lr.setReviewedBy(reviewer);
        lr.setReviewComment(comment);
        lr.setReviewedAt(LocalDateTime.now());
        LeaveRequest saved = leaveRequestRepository.save(lr);

        notificationService.notifyUser(
                lr.getEmployee().getUser().getId(),
                "Leave Request " + decision.name(),
                "Your " + lr.getLeaveType() + " request (" + lr.getStartDate() + " to " + lr.getEndDate()
                        + ") was " + decision.name().toLowerCase() + ".",
                NotificationType.LEAVE_STATUS,
                "LEAVE",
                saved.getId()
        );
        return mapper.toLeaveResponse(saved);
    }

    @Transactional
    public LeaveDtos.LeaveRequestResponse cancelMyLeave(Long id) {
        Long empId = accessControl.currentPrincipal().getEmployeeId();
        LeaveRequest lr = leaveRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Leave request not found"));
        if (!lr.getEmployee().getId().equals(empId)) {
            throw new ForbiddenException("Cannot cancel another employee's leave request");
        }
        if (lr.getStatus() != RequestStatus.PENDING) {
            throw new ConflictException("Only PENDING leave requests can be cancelled");
        }
        LeaveBalance balance = getOrCreateBalance(lr.getEmployee(), lr.getStartDate().getYear(), lr.getLeaveType());
        balance.setPendingDays(Math.max(0.0, balance.getPendingDays() - lr.getTotalDays()));
        leaveBalanceRepository.save(balance);

        lr.setStatus(RequestStatus.CANCELLED);
        return mapper.toLeaveResponse(leaveRequestRepository.save(lr));
    }

    private LeaveBalance getOrCreateBalance(Employee emp, int year, LeaveType type) {
        return leaveBalanceRepository.findByEmployeeIdAndLeaveYearAndLeaveType(emp.getId(), year, type)
                .orElseGet(() -> {
                    LeaveBalance lb = new LeaveBalance();
                    lb.setEmployee(emp);
                    lb.setLeaveYear(year);
                    lb.setLeaveType(type);
                    lb.setTotalDays(switch (type) {
                        case CASUAL -> 12.0;
                        case SICK -> 10.0;
                        case EARNED -> 18.0;
                        case UNPAID -> 30.0;
                    });
                    lb.setUsedDays(0.0);
                    lb.setPendingDays(0.0);
                    return leaveBalanceRepository.save(lb);
                });
    }
}
