package com.shiftflow.controller;

import com.shiftflow.dto.DepartmentDtos;
import com.shiftflow.service.DepartmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/departments")
@Tag(name = "Departments", description = "Department management endpoints")
public class DepartmentController {

    private final DepartmentService departmentService;

    public DepartmentController(DepartmentService departmentService) {
        this.departmentService = departmentService;
    }

    @GetMapping("/public")
    @Operation(summary = "List departments for registration")
    public ResponseEntity<List<DepartmentDtos.DepartmentResponse>> listPublic() {
        return ResponseEntity.ok(departmentService.listAll());
    }

    @GetMapping
    @Operation(summary = "List all departments")
    public ResponseEntity<List<DepartmentDtos.DepartmentResponse>> listAll() {
        return ResponseEntity.ok(departmentService.listAll());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get department by ID")
    public ResponseEntity<DepartmentDtos.DepartmentResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(departmentService.getById(id));
    }

    @PostMapping
    @Operation(summary = "Create department (Admin only)")
    public ResponseEntity<DepartmentDtos.DepartmentResponse> create(@Valid @RequestBody DepartmentDtos.DepartmentRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(departmentService.create(req));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update department (Admin only)")
    public ResponseEntity<DepartmentDtos.DepartmentResponse> update(
            @PathVariable Long id, @Valid @RequestBody DepartmentDtos.DepartmentRequest req) {
        return ResponseEntity.ok(departmentService.update(id, req));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete department (Admin only)")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        departmentService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
