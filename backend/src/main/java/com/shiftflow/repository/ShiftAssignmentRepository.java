package com.shiftflow.repository;

import com.shiftflow.entity.ShiftAssignment;
import com.shiftflow.entity.enums.AssignmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ShiftAssignmentRepository extends JpaRepository<ShiftAssignment, Long> {
    boolean existsByShiftIdAndEmployeeIdAndStatusNot(Long shiftId, Long employeeId, AssignmentStatus excluded);

    Optional<ShiftAssignment> findByShiftIdAndEmployeeId(Long shiftId, Long employeeId);

    List<ShiftAssignment> findByShiftIdAndStatusNot(Long shiftId, AssignmentStatus excluded);

    List<ShiftAssignment> findBySchedulePeriodId(Long schedulePeriodId);

    void deleteBySchedulePeriodIdAndStatus(Long schedulePeriodId, AssignmentStatus status);

    @Query("SELECT sa FROM ShiftAssignment sa JOIN FETCH sa.shift s JOIN FETCH sa.employee e " +
           "WHERE e.id = :empId AND sa.status <> com.shiftflow.entity.enums.AssignmentStatus.CANCELLED " +
           "AND s.shiftDate BETWEEN :start AND :end ORDER BY s.shiftDate, s.startTime")
    List<ShiftAssignment> findActiveForEmployeeBetween(@Param("empId") Long empId,
                                                       @Param("start") LocalDate start,
                                                       @Param("end") LocalDate end);

    @Query("SELECT sa FROM ShiftAssignment sa JOIN FETCH sa.shift s JOIN FETCH sa.employee e " +
           "WHERE sa.status IN :statuses AND s.shiftDate BETWEEN :start AND :end " +
           "AND (:deptId IS NULL OR s.department.id = :deptId) ORDER BY s.shiftDate, s.startTime")
    List<ShiftAssignment> findRoster(@Param("statuses") Collection<AssignmentStatus> statuses,
                                     @Param("start") LocalDate start,
                                     @Param("end") LocalDate end,
                                     @Param("deptId") Long deptId);

    @Query("SELECT COUNT(DISTINCT sa.employee.id) FROM ShiftAssignment sa " +
           "WHERE sa.shift.shiftDate = :date AND sa.status IN :statuses " +
           "AND (:deptId IS NULL OR sa.shift.department.id = :deptId)")
    long countScheduledEmployeesOnDate(@Param("date") LocalDate date,
                                       @Param("statuses") Collection<AssignmentStatus> statuses,
                                       @Param("deptId") Long deptId);
}
