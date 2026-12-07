package com.shiftflow.controller;

import com.shiftflow.dto.SwapDtos;
import com.shiftflow.entity.enums.RequestStatus;
import com.shiftflow.service.ShiftSwapService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/shift-swaps")
@Tag(name = "Shift Swaps", description = "Shift swap proposals, constraint validation, and manager approvals")
public class ShiftSwapController {

    private final ShiftSwapService swapService;

    public ShiftSwapController(ShiftSwapService swapService) {
        this.swapService = swapService;
    }

    @PostMapping
    @Operation(summary = "Submit a shift swap request with automated constraint validation")
    public ResponseEntity<SwapDtos.SwapRequestResponse> create(@Valid @RequestBody SwapDtos.SwapCreateRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(swapService.createSwap(req));
    }

    @GetMapping
    @Operation(summary = "List shift swap requests (scoped by role)")
    public ResponseEntity<List<SwapDtos.SwapRequestResponse>> list(@RequestParam(required = false) RequestStatus status) {
        return ResponseEntity.ok(swapService.listSwaps(status));
    }

    @PutMapping("/{id}/approve")
    @Operation(summary = "Approve a validated shift swap request")
    public ResponseEntity<SwapDtos.SwapRequestResponse> approve(
            @PathVariable Long id, @RequestBody(required = false) SwapDtos.SwapReviewRequest req) {
        return ResponseEntity.ok(swapService.approveSwap(id, req));
    }

    @PutMapping("/{id}/reject")
    @Operation(summary = "Reject a shift swap request")
    public ResponseEntity<SwapDtos.SwapRequestResponse> reject(
            @PathVariable Long id, @RequestBody(required = false) SwapDtos.SwapReviewRequest req) {
        return ResponseEntity.ok(swapService.rejectSwap(id, req));
    }
}
