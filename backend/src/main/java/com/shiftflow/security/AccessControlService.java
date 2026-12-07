package com.shiftflow.security;

import com.shiftflow.entity.Employee;
import com.shiftflow.entity.enums.Role;
import com.shiftflow.exception.ForbiddenException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class AccessControlService {

    public UserPrincipal currentPrincipal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof UserPrincipal principal)) {
            throw new ForbiddenException("Authentication required");
        }
        return principal;
    }

    public boolean isAdmin(UserPrincipal p) {
        return p.getRole() == Role.ADMIN;
    }

    public boolean isManager(UserPrincipal p) {
        return p.getRole() == Role.MANAGER;
    }

    public boolean isEmployee(UserPrincipal p) {
        return p.getRole() == Role.EMPLOYEE;
    }

    public void requireAdmin() {
        if (!isAdmin(currentPrincipal())) {
            throw new ForbiddenException("Administrator access required");
        }
    }

    public void requireManagerOrAdmin() {
        UserPrincipal p = currentPrincipal();
        if (p.getRole() != Role.ADMIN && p.getRole() != Role.MANAGER) {
            throw new ForbiddenException("Manager or Administrator access required");
        }
    }

    public void assertDepartmentAccess(Long departmentId) {
        UserPrincipal p = currentPrincipal();
        if (p.getRole() == Role.ADMIN) {
            return;
        }
        if (p.getRole() == Role.MANAGER) {
            if (departmentId == null || !departmentId.equals(p.getDepartmentId())) {
                throw new ForbiddenException("Managers can only manage their assigned department");
            }
            return;
        }
        throw new ForbiddenException("Insufficient permissions for department management");
    }

    public void assertEmployeeReadAccess(Employee target) {
        UserPrincipal p = currentPrincipal();
        if (p.getRole() == Role.ADMIN) {
            return;
        }
        if (p.getRole() == Role.MANAGER) {
            if (!target.getDepartment().getId().equals(p.getDepartmentId())) {
                throw new ForbiddenException("Managers can only access employees in their assigned department");
            }
            return;
        }
        if (!target.getId().equals(p.getEmployeeId())) {
            throw new ForbiddenException("Employees can only access their own personal records");
        }
    }

    public void assertEmployeeManageAccess(Employee target) {
        UserPrincipal p = currentPrincipal();
        if (p.getRole() == Role.ADMIN) {
            return;
        }
        if (p.getRole() == Role.MANAGER) {
            if (!target.getDepartment().getId().equals(p.getDepartmentId())) {
                throw new ForbiddenException("Managers can only modify employees in their assigned department");
            }
            return;
        }
        throw new ForbiddenException("Employees cannot modify employee master records");
    }

    public Long resolveScopedDepartmentId(Long requestedDepartmentId) {
        UserPrincipal p = currentPrincipal();
        if (p.getRole() == Role.ADMIN) {
            return requestedDepartmentId;
        }
        if (p.getRole() == Role.MANAGER) {
            if (requestedDepartmentId != null && !requestedDepartmentId.equals(p.getDepartmentId())) {
                throw new ForbiddenException("Managers cannot query outside their assigned department");
            }
            return p.getDepartmentId();
        }
        return p.getDepartmentId();
    }
}
