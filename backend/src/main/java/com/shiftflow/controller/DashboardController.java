package com.shiftflow.controller;

import com.shiftflow.dto.DashboardDtos;
import com.shiftflow.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
@Tag(name = "Dashboards", description = "Live database analytics for Admin, Manager, and Employee dashboards")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/admin")
    @Operation(summary = "Get live Admin/Manager analytics dashboard")
    public ResponseEntity<DashboardDtos.AdminDashboardResponse> adminDashboard(
            @RequestParam(required = false) Long departmentId) {
        return ResponseEntity.ok(dashboardService.getAdminOrManagerDashboard(departmentId));
    }

    @GetMapping("/employee")
    @Operation(summary = "Get personalized Employee dashboard")
    public ResponseEntity<DashboardDtos.EmployeeDashboardResponse> employeeDashboard() {
        return ResponseEntity.ok(dashboardService.getMyEmployeeDashboard());
    }
}
