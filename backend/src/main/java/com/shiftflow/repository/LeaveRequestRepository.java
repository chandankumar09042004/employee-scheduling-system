package com.shiftflow.repository;

import com.shiftflow.entity.LeaveRequest;
import com.shiftflow.entity.enums.RequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {
    List<LeaveRequest> findByEmployeeIdOrderByCreatedAtDesc(Long employeeId);
    List<LeaveRequest> findAllByOrderByCreatedAtDesc();
    List<LeaveRequest> findByEmployeeDepartmentIdOrderByCreatedAtDesc(Long departmentId);
    long countByStatus(RequestStatus status);
    long countByEmployeeDepartmentIdAndStatus(Long departmentId, RequestStatus status);

    @Query("SELECT lr FROM LeaveRequest lr WHERE lr.employee.id = :empId AND lr.status = :status " +
           "AND lr.startDate <= :endDate AND lr.endDate >= :startDate")
    List<LeaveRequest> findOverlappingByEmployee(@Param("empId") Long empId,
                                                 @Param("status") RequestStatus status,
                                                 @Param("startDate") LocalDate startDate,
                                                 @Param("endDate") LocalDate endDate);

    @Query("SELECT lr FROM LeaveRequest lr WHERE lr.status = com.shiftflow.entity.enums.RequestStatus.APPROVED " +
           "AND lr.startDate <= :endDate AND lr.endDate >= :startDate " +
           "AND (:deptId IS NULL OR lr.employee.department.id = :deptId) ORDER BY lr.startDate")
    List<LeaveRequest> findApprovedLeavesInRange(@Param("startDate") LocalDate startDate,
                                                 @Param("endDate") LocalDate endDate,
                                                 @Param("deptId") Long deptId);
}
