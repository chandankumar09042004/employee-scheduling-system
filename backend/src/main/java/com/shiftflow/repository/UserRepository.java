package com.shiftflow.repository;

import com.shiftflow.entity.User;
import com.shiftflow.entity.enums.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    Optional<User> findByPasswordResetToken(String token);
    List<User> findByRole(Role role);
}
