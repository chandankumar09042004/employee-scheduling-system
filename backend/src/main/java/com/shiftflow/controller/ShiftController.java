package com.shiftflow.controller;

import com.shiftflow.dto.ShiftDtos;
import com.shiftflow.entity.enums.ShiftStatus;
import com.shiftflow.entity.enums.ShiftType;
import com.shiftflow.service.ShiftService;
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
@RequestMapping("/api/shifts")
@Tag(name = "Shifts", description = "Shift CRUD, manual assignment, and conflict detection")
public class ShiftController {

    private final ShiftService shiftService;

    public ShiftController(ShiftService shiftService) {
        this.shiftService = shiftService;
    }

    @GetMapping
    @Operation(summary = "List shifts by date range, department, type, or status")
    public ResponseEntity<List<ShiftDtos.ShiftResponse>> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) ShiftType shiftType,
            @RequestParam(required = false) ShiftStatus status) {
        return ResponseEntity.ok(shiftService.listShifts(startDate, endDate, departmentId, shiftType, status));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get shift details")
    public ResponseEntity<ShiftDtos.ShiftResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(shiftService.getShift(id));
    }

    @PostMapping
    @Operation(summary = "Create a new shift")
    public ResponseEntity<ShiftDtos.ShiftResponse> create(@Valid @RequestBody ShiftDtos.ShiftCreateRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(shiftService.createShift(req));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an existing shift")
    public ResponseEntity<ShiftDtos.ShiftResponse> update(
            @PathVariable Long id, @Valid @RequestBody ShiftDtos.ShiftUpdateRequest req) {
        return ResponseEntity.ok(shiftService.updateShift(id, req));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a shift")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        shiftService.deleteShift(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/check-conflict")
    @Operation(summary = "Validate if assigning an employee to this shift causes any conflict")
    public ResponseEntity<ShiftDtos.ConflictCheckResponse> checkConflict(
            @PathVariable Long id, @RequestParam Long employeeId) {
        return ResponseEntity.ok(shiftService.checkAssignmentConflicts(id, employeeId));
    }

    @PostMapping("/{id}/assign")
    @Operation(summary = "Manually assign an employee to a shift with full conflict prevention")
    public ResponseEntity<ShiftDtos.ShiftResponse> assign(
            @PathVariable Long id, @Valid @RequestBody ShiftDtos.AssignEmployeeRequest req) {
        return ResponseEntity.ok(shiftService.assignEmployee(id, req));
    }

    @DeleteMapping("/assignments/{assignmentId}")
    @Operation(summary = "Remove a shift assignment")
    public ResponseEntity<Void> unassign(@PathVariable Long assignmentId) {
        shiftService.unassignEmployee(assignmentId);
        return ResponseEntity.noContent().build();
    }
}
