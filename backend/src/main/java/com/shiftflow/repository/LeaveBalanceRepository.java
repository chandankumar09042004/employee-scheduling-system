package com.shiftflow.repository;

import com.shiftflow.entity.LeaveBalance;
import com.shiftflow.entity.enums.LeaveType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LeaveBalanceRepository extends JpaRepository<LeaveBalance, Long> {
    List<LeaveBalance> findByEmployeeIdAndLeaveYear(Long employeeId, Integer leaveYear);
    Optional<LeaveBalance> findByEmployeeIdAndLeaveYearAndLeaveType(Long employeeId, Integer leaveYear, LeaveType leaveType);
}
