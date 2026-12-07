package com.shiftflow.controller;

import com.shiftflow.dto.AttendanceDtos;
import com.shiftflow.service.AttendanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/attendance")
@Tag(name = "Attendance", description = "Check-in, check-out, late/early detection, and attendance reports")
public class AttendanceController {

    private final AttendanceService attendanceService;

    public AttendanceController(AttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    @PostMapping("/check-in")
    @Operation(summary = "Check in to an assigned shift")
    public ResponseEntity<AttendanceDtos.AttendanceResponse> checkIn(@Valid @RequestBody AttendanceDtos.CheckInRequest req) {
        return ResponseEntity.ok(attendanceService.checkIn(req));
    }

    @PostMapping("/check-out")
    @Operation(summary = "Check out from an active shift")
    public ResponseEntity<AttendanceDtos.AttendanceResponse> checkOut(@Valid @RequestBody AttendanceDtos.CheckOutRequest req) {
        return ResponseEntity.ok(attendanceService.checkOut(req));
    }

    @GetMapping("/my")
    @Operation(summary = "Get current employee's attendance history")
    public ResponseEntity<List<AttendanceDtos.AttendanceResponse>> myAttendance(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ResponseEntity.ok(attendanceService.getMyAttendance(startDate, endDate));
    }

    @GetMapping("/report")
    @Operation(summary = "Get attendance report for department or company (Manager/Admin)")
    public ResponseEntity<List<AttendanceDtos.AttendanceResponse>> report(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Long departmentId) {
        return ResponseEntity.ok(attendanceService.getReport(startDate, endDate, departmentId));
    }
}
