package com.shiftflow.controller;

import com.shiftflow.dto.LeaveDtos;
import com.shiftflow.entity.enums.RequestStatus;
import com.shiftflow.service.LeaveService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/leaves")
@Tag(name = "Leave Management", description = "Leave requests, balances, calendar, and manager approval workflow")
public class LeaveController {

    private final LeaveService leaveService;

    public LeaveController(LeaveService leaveService) {
        this.leaveService = leaveService;
    }

    @PostMapping
    @Operation(summary = "Apply for leave")
    public ResponseEntity<LeaveDtos.LeaveRequestResponse> apply(@Valid @RequestBody LeaveDtos.LeaveApplyRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(leaveService.applyLeave(req));
    }

    @GetMapping("/my")
    @Operation(summary = "Get current employee's leave history")
    public ResponseEntity<List<LeaveDtos.LeaveRequestResponse>> myLeaves() {
        return ResponseEntity.ok(leaveService.getMyLeaves());
    }

    @GetMapping("/balances")
    @Operation(summary = "Get current employee's leave balances")
    public ResponseEntity<List<LeaveDtos.LeaveBalanceResponse>> myBalances(@RequestParam(required = false) Integer year) {
        return ResponseEntity.ok(leaveService.getMyBalances(year));
    }

    @GetMapping("/calendar")
    @Operation(summary = "Get approved leaves for calendar view")
    public ResponseEntity<List<LeaveDtos.LeaveRequestResponse>> calendar(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Long departmentId) {
        return ResponseEntity.ok(leaveService.getApprovedLeaveCalendar(startDate, endDate, departmentId));
    }

    @GetMapping
    @Operation(summary = "List leave requests (Manager/Admin scoped)")
    public ResponseEntity<List<LeaveDtos.LeaveRequestResponse>> listAll(@RequestParam(required = false) RequestStatus status) {
        return ResponseEntity.ok(leaveService.listDepartmentOrAllLeaves(status));
    }

    @PutMapping("/{id}/approve")
    @Operation(summary = "Approve a leave request")
    public ResponseEntity<LeaveDtos.LeaveRequestResponse> approve(
            @PathVariable Long id, @RequestBody(required = false) LeaveDtos.LeaveReviewRequest req) {
        return ResponseEntity.ok(leaveService.approveLeave(id, req));
    }

    @PutMapping("/{id}/reject")
    @Operation(summary = "Reject a leave request")
    public ResponseEntity<LeaveDtos.LeaveRequestResponse> reject(
            @PathVariable Long id, @RequestBody(required = false) LeaveDtos.LeaveReviewRequest req) {
        return ResponseEntity.ok(leaveService.rejectLeave(id, req));
    }

    @PutMapping("/{id}/cancel")
    @Operation(summary = "Cancel own pending leave request")
    public ResponseEntity<LeaveDtos.LeaveRequestResponse> cancel(@PathVariable Long id) {
        return ResponseEntity.ok(leaveService.cancelMyLeave(id));
    }
}
