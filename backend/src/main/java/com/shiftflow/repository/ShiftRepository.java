package com.shiftflow.repository;

import com.shiftflow.entity.Shift;
import com.shiftflow.entity.enums.ShiftStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface ShiftRepository extends JpaRepository<Shift, Long>, JpaSpecificationExecutor<Shift> {
    boolean existsByShiftCodeIgnoreCase(String shiftCode);

    @Query("SELECT s FROM Shift s WHERE s.shiftDate BETWEEN :start AND :end " +
           "AND (:deptId IS NULL OR s.department.id = :deptId) ORDER BY s.shiftDate, s.startTime")
    List<Shift> findInDateRange(@Param("start") LocalDate start,
                                @Param("end") LocalDate end,
                                @Param("deptId") Long deptId);

    List<Shift> findBySchedulePeriodIdOrderByShiftDateAscStartTimeAsc(Long schedulePeriodId);

    long countByStatusInAndShiftDateGreaterThanEqual(List<ShiftStatus> statuses, LocalDate fromDate);
    long countByDepartmentIdAndStatusInAndShiftDateGreaterThanEqual(Long departmentId, List<ShiftStatus> statuses, LocalDate fromDate);
}
