package com.shiftflow.controller;

import com.shiftflow.dto.SchedulingDtos;
import com.shiftflow.dto.ShiftDtos;
import com.shiftflow.service.AiSchedulingService;
import com.shiftflow.service.ShiftService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/scheduling")
@Tag(name = "AI Scheduling & Roster", description = "AI OR-Tools roster generation, approval, publishing, and roster views")
public class SchedulingController {

    private final AiSchedulingService aiSchedulingService;
    private final ShiftService shiftService;

    public SchedulingController(AiSchedulingService aiSchedulingService, ShiftService shiftService) {
        this.aiSchedulingService = aiSchedulingService;
        this.shiftService = shiftService;
    }

    @PostMapping("/generate")
    @Operation(summary = "Generate an optimized shift schedule using Python FastAPI OR-Tools engine")
    public ResponseEntity<SchedulingDtos.SchedulePeriodResponse> generate(
            @Valid @RequestBody SchedulingDtos.GenerateScheduleRequest req) {
        return ResponseEntity.ok(aiSchedulingService.generateSchedule(req));
    }

    @GetMapping("/periods")
    @Operation(summary = "List AI/manual schedule periods")
    public ResponseEntity<List<SchedulingDtos.SchedulePeriodResponse>> listPeriods() {
        return ResponseEntity.ok(aiSchedulingService.listPeriods());
    }

    @GetMapping("/periods/{id}")
    @Operation(summary = "Get schedule period preview, diagnostics, and approval history")
    public ResponseEntity<SchedulingDtos.SchedulePeriodResponse> getPeriod(@PathVariable Long id) {
        return ResponseEntity.ok(aiSchedulingService.getPeriod(id));
    }

    @PostMapping("/periods/{id}/approve")
    @Operation(summary = "Validate and save approved AI schedule assignments into MySQL")
    public ResponseEntity<SchedulingDtos.SchedulePeriodResponse> approve(
            @PathVariable Long id, @RequestBody(required = false) SchedulingDtos.ScheduleActionRequest req) {
        return ResponseEntity.ok(aiSchedulingService.approvePeriod(id, req));
    }

    @PostMapping("/periods/{id}/publish")
    @Operation(summary = "Publish approved schedule and notify all assigned employees in real time")
    public ResponseEntity<SchedulingDtos.SchedulePeriodResponse> publish(
            @PathVariable Long id, @RequestBody(required = false) SchedulingDtos.ScheduleActionRequest req) {
        return ResponseEntity.ok(aiSchedulingService.publishPeriod(id, req));
    }

    @GetMapping("/roster")
    @Operation(summary = "Query daily, weekly, monthly, employee-wise, or department-wise roster")
    public ResponseEntity<List<ShiftDtos.RosterItemResponse>> getRoster(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) Long employeeId) {
        return ResponseEntity.ok(shiftService.getRoster(startDate, endDate, departmentId, employeeId));
    }
}
