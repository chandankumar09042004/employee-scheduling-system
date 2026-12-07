package com.shiftflow.repository;

import com.shiftflow.entity.AttendanceRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, Long> {
    Optional<AttendanceRecord> findByShiftAssignmentId(Long shiftAssignmentId);
    List<AttendanceRecord> findByEmployeeIdAndAttendanceDateBetweenOrderByAttendanceDateDesc(
            Long employeeId, LocalDate start, LocalDate end);
    List<AttendanceRecord> findByEmployeeIdOrderByAttendanceDateDesc(Long employeeId);

    @Query("SELECT a FROM AttendanceRecord a JOIN FETCH a.employee e JOIN FETCH a.shiftAssignment sa JOIN FETCH sa.shift s " +
           "WHERE a.attendanceDate BETWEEN :start AND :end " +
           "AND (:deptId IS NULL OR e.department.id = :deptId) ORDER BY a.attendanceDate DESC, a.checkInTime DESC")
    List<AttendanceRecord> findReport(@Param("start") LocalDate start,
                                      @Param("end") LocalDate end,
                                      @Param("deptId") Long deptId);
}
