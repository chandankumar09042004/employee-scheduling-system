package com.shiftflow.service;

import com.shiftflow.dto.SwapDtos;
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

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class ShiftSwapService {

    private final ShiftSwapRequestRepository swapRepository;
    private final ShiftAssignmentRepository assignmentRepository;
    private final EmployeeRepository employeeRepository;
    private final UserRepository userRepository;
    private final ShiftService shiftService;
    private final NotificationService notificationService;
    private final AccessControlService accessControl;
    private final EntityMapper mapper;

    public ShiftSwapService(ShiftSwapRequestRepository swapRepository,
                            ShiftAssignmentRepository assignmentRepository,
                            EmployeeRepository employeeRepository,
                            UserRepository userRepository,
                            ShiftService shiftService,
                            NotificationService notificationService,
                            AccessControlService accessControl,
                            EntityMapper mapper) {
        this.swapRepository = swapRepository;
        this.assignmentRepository = assignmentRepository;
        this.employeeRepository = employeeRepository;
        this.userRepository = userRepository;
        this.shiftService = shiftService;
        this.notificationService = notificationService;
        this.accessControl = accessControl;
        this.mapper = mapper;
    }

    @Transactional
    public SwapDtos.SwapRequestResponse createSwap(SwapDtos.SwapCreateRequest req) {
        Long empId = accessControl.currentPrincipal().getEmployeeId();
        if (empId == null) {
            throw new BadRequestException("Only employees can request shift swaps");
        }
        Employee requester = employeeRepository.findById(empId)
                .orElseThrow(() -> new ResourceNotFoundException("Requester employee not found"));

        ShiftAssignment reqAssign = assignmentRepository.findById(req.requesterAssignmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Shift assignment not found"));
        if (!reqAssign.getEmployee().getId().equals(requester.getId())) {
            throw new ForbiddenException("You can only swap your own assigned shifts");
        }
        if (reqAssign.getStatus() == AssignmentStatus.COMPLETED || reqAssign.getStatus() == AssignmentStatus.CANCELLED) {
            throw new ConflictException("Completed or cancelled shifts cannot be swapped");
        }

        Employee target = employeeRepository.findById(req.targetEmployeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Target employee not found"));
        if (target.getId().equals(requester.getId())) {
            throw new BadRequestException("Cannot swap a shift with yourself");
        }

        ShiftAssignment tgtAssign = null;
        if (req.targetAssignmentId() != null) {
            tgtAssign = assignmentRepository.findById(req.targetAssignmentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Target shift assignment not found"));
            if (!tgtAssign.getEmployee().getId().equals(target.getId())) {
                throw new BadRequestException("Target assignment does not belong to the selected colleague");
            }
        }

        List<String> validationErrors = validateSwap(requester, reqAssign, target, tgtAssign);
        if (!validationErrors.isEmpty()) {
            throw new ConflictException("Swap validation failed: " + String.join("; ", validationErrors));
        }

        ShiftSwapRequest swap = new ShiftSwapRequest();
        swap.setRequesterEmployee(requester);
        swap.setTargetEmployee(target);
        swap.setRequesterAssignment(reqAssign);
        swap.setTargetAssignment(tgtAssign);
        swap.setReason(req.reason().trim());
        swap.setStatus(RequestStatus.PENDING);
        swap.setValidationSummary("Validated: availability, skills, working hours, leaves, and rest constraints satisfied.");

        ShiftSwapRequest saved = swapRepository.save(swap);

        notificationService.notifyUser(
                target.getUser().getId(),
                "Shift Swap Proposed",
                requester.getFullName() + " requested a shift swap for '" + reqAssign.getShift().getShiftName()
                        + "' on " + reqAssign.getShift().getShiftDate() + ".",
                NotificationType.SWAP_STATUS,
                "SHIFT_SWAP",
                saved.getId()
        );
        if (requester.getManager() != null) {
            notificationService.notifyUser(
                    requester.getManager().getUser().getId(),
                    "Shift Swap Pending Approval",
                    requester.getFullName() + " and " + target.getFullName() + " have a shift swap awaiting review.",
                    NotificationType.SWAP_STATUS,
                    "SHIFT_SWAP",
                    saved.getId()
            );
        }
        return mapper.toSwapResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<SwapDtos.SwapRequestResponse> listSwaps(RequestStatus status) {
        UserPrincipal p = accessControl.currentPrincipal();
        List<ShiftSwapRequest> list;
        if (p.getRole() == Role.EMPLOYEE) {
            list = swapRepository.findInvolvingEmployee(p.getEmployeeId());
        } else if (p.getRole() == Role.MANAGER) {
            list = swapRepository.findByDepartmentId(p.getDepartmentId());
        } else {
            list = swapRepository.findAllByOrderByCreatedAtDesc();
        }
        return list.stream()
                .filter(s -> status == null || s.getStatus() == status)
                .map(mapper::toSwapResponse)
                .toList();
    }

    @Transactional
    public SwapDtos.SwapRequestResponse approveSwap(Long id, SwapDtos.SwapReviewRequest req) {
        accessControl.requireManagerOrAdmin();
        ShiftSwapRequest swap = swapRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Swap request not found"));
        accessControl.assertDepartmentAccess(swap.getRequesterEmployee().getDepartment().getId());

        if (swap.getStatus() != RequestStatus.PENDING) {
            throw new ConflictException("Swap request is already " + swap.getStatus());
        }

        List<String> errors = validateSwap(
                swap.getRequesterEmployee(),
                swap.getRequesterAssignment(),
                swap.getTargetEmployee(),
                swap.getTargetAssignment()
        );
        if (!errors.isEmpty()) {
            throw new ConflictException("Swap no longer satisfies scheduling constraints: " + String.join("; ", errors));
        }

        ShiftAssignment reqAssign = swap.getRequesterAssignment();
        ShiftAssignment tgtAssign = swap.getTargetAssignment();
        Employee requester = swap.getRequesterEmployee();
        Employee target = swap.getTargetEmployee();

        reqAssign.setEmployee(target);
        reqAssign.setAssignmentSource(AssignmentSource.SWAP);
        assignmentRepository.save(reqAssign);

        if (tgtAssign != null) {
            tgtAssign.setEmployee(requester);
            tgtAssign.setAssignmentSource(AssignmentSource.SWAP);
            assignmentRepository.save(tgtAssign);
        }

        User reviewer = userRepository.findById(accessControl.currentPrincipal().getUserId()).orElseThrow();
        swap.setStatus(RequestStatus.APPROVED);
        swap.setReviewedBy(reviewer);
        swap.setReviewComment(req != null ? req.comment() : null);
        swap.setReviewedAt(LocalDateTime.now());
        ShiftSwapRequest saved = swapRepository.save(swap);

        notificationService.notifyUser(
                requester.getUser().getId(),
                "Shift Swap Approved",
                "Your shift swap with " + target.getFullName() + " has been approved.",
                NotificationType.SWAP_STATUS,
                "SHIFT_SWAP",
                saved.getId()
        );
        notificationService.notifyUser(
                target.getUser().getId(),
                "Shift Swap Approved",
                "Your shift swap with " + requester.getFullName() + " has been approved.",
                NotificationType.SWAP_STATUS,
                "SHIFT_SWAP",
                saved.getId()
        );
        notificationService.pushScheduleUpdateEvent(requester.getUser().getId(), "schedule_updated", Map.of("swapId", saved.getId()));
        notificationService.pushScheduleUpdateEvent(target.getUser().getId(), "schedule_updated", Map.of("swapId", saved.getId()));

        return mapper.toSwapResponse(saved);
    }

    @Transactional
    public SwapDtos.SwapRequestResponse rejectSwap(Long id, SwapDtos.SwapReviewRequest req) {
        accessControl.requireManagerOrAdmin();
        ShiftSwapRequest swap = swapRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Swap request not found"));
        accessControl.assertDepartmentAccess(swap.getRequesterEmployee().getDepartment().getId());

        if (swap.getStatus() != RequestStatus.PENDING) {
            throw new ConflictException("Swap request is already " + swap.getStatus());
        }

        User reviewer = userRepository.findById(accessControl.currentPrincipal().getUserId()).orElseThrow();
        swap.setStatus(RequestStatus.REJECTED);
        swap.setReviewedBy(reviewer);
        swap.setReviewComment(req != null ? req.comment() : null);
        swap.setReviewedAt(LocalDateTime.now());
        ShiftSwapRequest saved = swapRepository.save(swap);

        notificationService.notifyUser(
                swap.getRequesterEmployee().getUser().getId(),
                "Shift Swap Rejected",
                "Your shift swap request with " + swap.getTargetEmployee().getFullName() + " was rejected.",
                NotificationType.SWAP_STATUS,
                "SHIFT_SWAP",
                saved.getId()
        );
        return mapper.toSwapResponse(saved);
    }

    private List<String> validateSwap(Employee requester, ShiftAssignment reqAssign,
                                      Employee target, ShiftAssignment tgtAssign) {
        List<String> errors = new ArrayList<>();
        if (!requester.getDepartment().getId().equals(target.getDepartment().getId())) {
            errors.add("Both employees must belong to the same department");
        }
        // Validate target taking requester's shift (ignoring tgtAssign if swapping 2-way)
        errors.addAll(shiftService.detectAssignmentConflicts(
                reqAssign.getShift(),
                target,
                tgtAssign != null ? tgtAssign.getId() : null
        ));
        if (tgtAssign != null) {
            errors.addAll(shiftService.detectAssignmentConflicts(
                    tgtAssign.getShift(),
                    requester,
                    reqAssign.getId()
            ));
        }
        return errors;
    }
}
