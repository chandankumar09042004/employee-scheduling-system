package com.shiftflow.repository;

import com.shiftflow.entity.SchedulePeriod;
import com.shiftflow.entity.enums.SchedulePeriodStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SchedulePeriodRepository extends JpaRepository<SchedulePeriod, Long> {
    List<SchedulePeriod> findByDepartmentIdOrderByCreatedAtDesc(Long departmentId);
    List<SchedulePeriod> findAllByOrderByCreatedAtDesc();
    List<SchedulePeriod> findByStatusOrderByCreatedAtDesc(SchedulePeriodStatus status);
}
