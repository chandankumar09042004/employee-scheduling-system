package com.shiftflow.repository;

import com.shiftflow.entity.ScheduleApproval;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ScheduleApprovalRepository extends JpaRepository<ScheduleApproval, Long> {
    List<ScheduleApproval> findBySchedulePeriodIdOrderByActedAtDesc(Long schedulePeriodId);
}
