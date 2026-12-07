package com.shiftflow.controller;

import com.shiftflow.dto.EmployeeDtos;
import com.shiftflow.entity.enums.EmploymentStatus;
import com.shiftflow.service.EmployeeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/employees")
@Tag(name = "Employees", description = "Employee CRUD, search, filtering, availability, and statistics")
public class EmployeeController {

    private final EmployeeService employeeService;

    public EmployeeController(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    @GetMapping
    @Operation(summary = "Search and filter employees with pagination")
    public ResponseEntity<Page<EmployeeDtos.EmployeeResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) String designation,
            @RequestParam(required = false) String skill,
            @RequestParam(required = false) EmploymentStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "fullName") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        Sort sort = "desc".equalsIgnoreCase(sortDir)
                ? Sort.by(sortBy).descending()
                : Sort.by(sortBy).ascending();
        Pageable pageable = PageRequest.of(page, size, sort);
        return ResponseEntity.ok(employeeService.searchEmployees(search, departmentId, designation, skill, status, pageable));
    }

    @GetMapping("/me")
    @Operation(summary = "Get current employee's own profile")
    public ResponseEntity<EmployeeDtos.EmployeeResponse> getMyProfile() {
        return ResponseEntity.ok(employeeService.getMyProfile());
    }

    @PutMapping("/me")
    @Operation(summary = "Update current employee's personal contact, shift preference, and weekly availability")
    public ResponseEntity<EmployeeDtos.EmployeeResponse> updateMyProfile(
            @Valid @RequestBody EmployeeDtos.EmployeeSelfUpdateRequest req) {
        return ResponseEntity.ok(employeeService.updateSelf(req));
    }

    @GetMapping("/colleagues")
    @Operation(summary = "List active department colleagues for shift swap selection")
    public ResponseEntity<List<EmployeeDtos.EmployeeSummaryDto>> listColleagues() {
        return ResponseEntity.ok(employeeService.listColleaguesForSwap());
    }

    @GetMapping("/designations")
    @Operation(summary = "List distinct employee designations")
    public ResponseEntity<List<String>> listDesignations() {
        return ResponseEntity.ok(employeeService.listDesignations());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get employee details (RBAC scoped)")
    public ResponseEntity<EmployeeDtos.EmployeeResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(employeeService.getById(id));
    }

    @GetMapping("/{id}/stats")
    @Operation(summary = "Get employee shift & performance statistics")
    public ResponseEntity<EmployeeDtos.EmployeeStatsResponse> getStats(@PathVariable Long id) {
        return ResponseEntity.ok(employeeService.getStats(id));
    }

    @PostMapping
    @Operation(summary = "Create a new employee (Admin/Manager scoped)")
    public ResponseEntity<EmployeeDtos.EmployeeResponse> create(
            @Valid @RequestBody EmployeeDtos.EmployeeCreateRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(employeeService.create(req));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update employee details (Admin/Manager scoped)")
    public ResponseEntity<EmployeeDtos.EmployeeResponse> update(
            @PathVariable Long id, @Valid @RequestBody EmployeeDtos.EmployeeUpdateRequest req) {
        return ResponseEntity.ok(employeeService.update(id, req));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Deactivate employee (Admin/Manager scoped)")
    public ResponseEntity<Void> deactivate(@PathVariable Long id) {
        employeeService.deactivate(id);
        return ResponseEntity.noContent().build();
    }
}
