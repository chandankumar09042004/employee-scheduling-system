package com.shiftflow.service;

import com.shiftflow.dto.SchedulingDtos;
import com.shiftflow.entity.Department;
import com.shiftflow.entity.SchedulingRule;
import com.shiftflow.exception.ResourceNotFoundException;
import com.shiftflow.repository.DepartmentRepository;
import com.shiftflow.repository.SchedulingRuleRepository;
import com.shiftflow.security.AccessControlService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class SchedulingRuleService {

    private final SchedulingRuleRepository ruleRepository;
    private final DepartmentRepository departmentRepository;
    private final AccessControlService accessControl;

    public SchedulingRuleService(SchedulingRuleRepository ruleRepository,
                                 DepartmentRepository departmentRepository,
                                 AccessControlService accessControl) {
        this.ruleRepository = ruleRepository;
        this.departmentRepository = departmentRepository;
        this.accessControl = accessControl;
    }

    @Transactional(readOnly = true)
    public SchedulingRule resolveEffectiveRule(Long departmentId) {
        if (departmentId != null) {
            var deptRule = ruleRepository.findByDepartmentId(departmentId);
            if (deptRule.isPresent()) {
                return deptRule.get();
            }
        }
        return ruleRepository.findByDepartmentIsNull().orElseGet(SchedulingRule::new);
    }

    @Transactional(readOnly = true)
    public List<SchedulingDtos.SchedulingRuleDto> listRules() {
        accessControl.requireManagerOrAdmin();
        Long scopedDept = accessControl.resolveScopedDepartmentId(null);
        return ruleRepository.findAll().stream()
                .filter(r -> scopedDept == null || r.getDepartment() == null || r.getDepartment().getId().equals(scopedDept))
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public SchedulingDtos.SchedulingRuleDto getEffectiveRuleDto(Long departmentId) {
        return toDto(resolveEffectiveRule(departmentId));
    }

    @Transactional
    public SchedulingDtos.SchedulingRuleDto upsertRule(SchedulingDtos.SchedulingRuleDto req) {
        if (req.departmentId() == null) {
            accessControl.requireAdmin();
        } else {
            accessControl.assertDepartmentAccess(req.departmentId());
        }

        SchedulingRule rule;
        if (req.departmentId() == null) {
            rule = ruleRepository.findByDepartmentIsNull().orElseGet(SchedulingRule::new);
            rule.setDepartment(null);
        } else {
            Department dept = departmentRepository.findById(req.departmentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Department not found"));
            rule = ruleRepository.findByDepartmentId(req.departmentId()).orElseGet(SchedulingRule::new);
            rule.setDepartment(dept);
        }

        if (req.minRestHoursBetweenShifts() != null) rule.setMinRestHoursBetweenShifts(req.minRestHoursBetweenShifts());
        if (req.maxConsecutiveWorkDays() != null) rule.setMaxConsecutiveWorkDays(req.maxConsecutiveWorkDays());
        if (req.maxNightShiftsPerWeek() != null) rule.setMaxNightShiftsPerWeek(req.maxNightShiftsPerWeek());
        if (req.minWeeklyOffDays() != null) rule.setMinWeeklyOffDays(req.minWeeklyOffDays());
        if (req.enforceSkillMatch() != null) rule.setEnforceSkillMatch(req.enforceSkillMatch());
        if (req.enforceDepartmentMatch() != null) rule.setEnforceDepartmentMatch(req.enforceDepartmentMatch());
        if (req.fairnessWeight() != null) rule.setFairnessWeight(req.fairnessWeight());
        if (req.preferenceWeight() != null) rule.setPreferenceWeight(req.preferenceWeight());

        return toDto(ruleRepository.save(rule));
    }

    public SchedulingDtos.SchedulingRuleDto toDto(SchedulingRule r) {
        return new SchedulingDtos.SchedulingRuleDto(
                r.getId(),
                r.getDepartment() != null ? r.getDepartment().getId() : null,
                r.getDepartment() != null ? r.getDepartment().getName() : "Global Default",
                r.getMinRestHoursBetweenShifts(),
                r.getMaxConsecutiveWorkDays(),
                r.getMaxNightShiftsPerWeek(),
                r.getMinWeeklyOffDays(),
                r.getEnforceSkillMatch(),
                r.getEnforceDepartmentMatch(),
                r.getFairnessWeight(),
                r.getPreferenceWeight()
        );
    }
}
