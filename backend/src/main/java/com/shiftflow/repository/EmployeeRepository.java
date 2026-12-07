package com.shiftflow.repository;

import com.shiftflow.entity.Employee;
import com.shiftflow.entity.enums.EmploymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EmployeeRepository extends JpaRepository<Employee, Long>, JpaSpecificationExecutor<Employee> {
    Optional<Employee> findByUserId(Long userId);
    Optional<Employee> findByEmailIgnoreCase(String email);
    Optional<Employee> findByEmployeeCodeIgnoreCase(String employeeCode);
    boolean existsByEmployeeCodeIgnoreCase(String employeeCode);
    boolean existsByEmailIgnoreCase(String email);
    List<Employee> findByDepartmentId(Long departmentId);
    List<Employee> findByDepartmentIdAndEmploymentStatus(Long departmentId, EmploymentStatus status);
    long countByEmploymentStatus(EmploymentStatus status);
    long countByDepartmentId(Long departmentId);
    long countByDepartmentIdAndEmploymentStatus(Long departmentId, EmploymentStatus status);

    @Query("SELECT DISTINCT e.designation FROM Employee e ORDER BY e.designation")
    List<String> findAllDistinctDesignations();

    @Query("SELECT d.name, COUNT(e) FROM Employee e JOIN e.department d GROUP BY d.name")
    List<Object[]> countEmployeesByDepartment();

    @Query("SELECT e FROM Employee e LEFT JOIN FETCH e.skills LEFT JOIN FETCH e.department WHERE e.id = :id")
    Optional<Employee> findDetailedById(@Param("id") Long id);
}
