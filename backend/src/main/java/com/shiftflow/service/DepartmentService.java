package com.shiftflow.service;

import com.shiftflow.dto.DepartmentDtos;
import com.shiftflow.entity.Department;
import com.shiftflow.entity.Employee;
import com.shiftflow.exception.ConflictException;
import com.shiftflow.exception.ResourceNotFoundException;
import com.shiftflow.repository.DepartmentRepository;
import com.shiftflow.repository.EmployeeRepository;
import com.shiftflow.security.AccessControlService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class DepartmentService {

    private final DepartmentRepository departmentRepository;
    private final EmployeeRepository employeeRepository;
    private final AccessControlService accessControl;

    public DepartmentService(DepartmentRepository departmentRepository,
                             EmployeeRepository employeeRepository,
                             AccessControlService accessControl) {
        this.departmentRepository = departmentRepository;
        this.employeeRepository = employeeRepository;
        this.accessControl = accessControl;
    }

    @Transactional(readOnly = true)
    public List<DepartmentDtos.DepartmentResponse> listAll() {
        return departmentRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public DepartmentDtos.DepartmentResponse getById(Long id) {
        Department dept = departmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Department not found"));
        return toResponse(dept);
    }

    @Transactional
    public DepartmentDtos.DepartmentResponse create(DepartmentDtos.DepartmentRequest request) {
        accessControl.requireAdmin();
        if (departmentRepository.existsByCodeIgnoreCase(request.code().trim()) ||
            departmentRepository.existsByNameIgnoreCase(request.name().trim())) {
            throw new ConflictException("Department code or name already exists");
        }
        Department dept = new Department();
        dept.setCode(request.code().trim().toUpperCase());
        dept.setName(request.name().trim());
        dept.setDescription(request.description());
        dept.setManagerEmployeeId(request.managerEmployeeId());
        return toResponse(departmentRepository.save(dept));
    }

    @Transactional
    public DepartmentDtos.DepartmentResponse update(Long id, DepartmentDtos.DepartmentRequest request) {
        accessControl.requireAdmin();
        Department dept = departmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Department not found"));
        dept.setCode(request.code().trim().toUpperCase());
        dept.setName(request.name().trim());
        dept.setDescription(request.description());
        dept.setManagerEmployeeId(request.managerEmployeeId());
        return toResponse(departmentRepository.save(dept));
    }

    @Transactional
    public void delete(Long id) {
        accessControl.requireAdmin();
        Department dept = departmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Department not found"));
        if (employeeRepository.countByDepartmentId(id) > 0) {
            throw new ConflictException("Cannot delete department while employees are assigned to it");
        }
        departmentRepository.delete(dept);
    }

    private DepartmentDtos.DepartmentResponse toResponse(Department d) {
        String mgrName = null;
        if (d.getManagerEmployeeId() != null) {
            mgrName = employeeRepository.findById(d.getManagerEmployeeId())
                    .map(Employee::getFullName)
                    .orElse(null);
        }
        long count = employeeRepository.countByDepartmentId(d.getId());
        return new DepartmentDtos.DepartmentResponse(
                d.getId(),
                d.getCode(),
                d.getName(),
                d.getDescription(),
                d.getManagerEmployeeId(),
                mgrName,
                count
        );
    }
}
