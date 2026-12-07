package com.shiftflow.repository;

import com.shiftflow.entity.SchedulingRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SchedulingRuleRepository extends JpaRepository<SchedulingRule, Long> {
    Optional<SchedulingRule> findByDepartmentId(Long departmentId);
    Optional<SchedulingRule> findByDepartmentIsNull();
}
