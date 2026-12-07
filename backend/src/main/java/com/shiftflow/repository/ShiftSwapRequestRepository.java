package com.shiftflow.repository;

import com.shiftflow.entity.ShiftSwapRequest;
import com.shiftflow.entity.enums.RequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ShiftSwapRequestRepository extends JpaRepository<ShiftSwapRequest, Long> {
    @Query("SELECT s FROM ShiftSwapRequest s WHERE s.requesterEmployee.id = :empId OR s.targetEmployee.id = :empId ORDER BY s.createdAt DESC")
    List<ShiftSwapRequest> findInvolvingEmployee(@Param("empId") Long empId);

    @Query("SELECT s FROM ShiftSwapRequest s WHERE s.requesterEmployee.department.id = :deptId ORDER BY s.createdAt DESC")
    List<ShiftSwapRequest> findByDepartmentId(@Param("deptId") Long deptId);

    List<ShiftSwapRequest> findAllByOrderByCreatedAtDesc();
    long countByStatus(RequestStatus status);
    long countByRequesterEmployeeDepartmentIdAndStatus(Long departmentId, RequestStatus status);
}
