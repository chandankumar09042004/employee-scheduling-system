package com.shiftflow.controller;

import com.shiftflow.dto.SchedulingDtos;
import com.shiftflow.service.SchedulingRuleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/rules")
@Tag(name = "Scheduling Rules", description = "Configure global and department-level AI scheduling constraints")
public class SchedulingRuleController {

    private final SchedulingRuleService ruleService;

    public SchedulingRuleController(SchedulingRuleService ruleService) {
        this.ruleService = ruleService;
    }

    @GetMapping
    @Operation(summary = "List scheduling rules")
    public ResponseEntity<List<SchedulingDtos.SchedulingRuleDto>> list() {
        return ResponseEntity.ok(ruleService.listRules());
    }

    @GetMapping("/effective")
    @Operation(summary = "Get effective scheduling rules for a department")
    public ResponseEntity<SchedulingDtos.SchedulingRuleDto> effective(@RequestParam(required = false) Long departmentId) {
        return ResponseEntity.ok(ruleService.getEffectiveRuleDto(departmentId));
    }

    @PutMapping
    @Operation(summary = "Create or update scheduling rules")
    public ResponseEntity<SchedulingDtos.SchedulingRuleDto> upsert(
            @Valid @RequestBody SchedulingDtos.SchedulingRuleDto req) {
        return ResponseEntity.ok(ruleService.upsertRule(req));
    }
}
