package com.shiftflow.security;

import com.shiftflow.entity.enums.Role;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

public class UserPrincipal implements UserDetails {
    private final Long userId;
    private final String email;
    private final String passwordHash;
    private final Role role;
    private final boolean active;
    private final Long employeeId;
    private final Long departmentId;

    public UserPrincipal(Long userId, String email, String passwordHash, Role role, boolean active,
                         Long employeeId, Long departmentId) {
        this.userId = userId;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.active = active;
        this.employeeId = employeeId;
        this.departmentId = departmentId;
    }

    public Long getUserId() { return userId; }
    public String getEmail() { return email; }
    public Role getRole() { return role; }
    public Long getEmployeeId() { return employeeId; }
    public Long getDepartmentId() { return departmentId; }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() { return passwordHash; }

    @Override
    public String getUsername() { return email; }

    @Override
    public boolean isAccountNonExpired() { return true; }

    @Override
    public boolean isAccountNonLocked() { return active; }

    @Override
    public boolean isCredentialsNonExpired() { return true; }

    @Override
    public boolean isEnabled() { return active; }
}
