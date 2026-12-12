package com.shiftflow.dto;

import com.shiftflow.entity.enums.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public final class AuthDtos {

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password
    ) {}

    public record RegisterRequest(
            @NotBlank @Size(min = 2, max = 150) String fullName,
            @NotBlank @Email String email,
            @NotBlank @Size(min = 8, max = 100) String password,
            String phoneNumber,
            @NotNull Long departmentId,
            String designation
    ) {}

    public record AuthResponse(
            String accessToken,
            String tokenType,
            long expiresInMs,
            UserProfileResponse user
    ) {}

    public record RegisterResponse(
            String message,
            String email,
            String employeeCode,
            Role role
    ) {}

    public record UserProfileResponse(
            Long userId,
            String email,
            Role role,
            Long employeeId,
            String employeeCode,
            String fullName,
            Long departmentId,
            String departmentName,
            String designation,
            LocalDate joiningDate,
            String profilePictureUrl
    ) {}

    public record ForgotPasswordRequest(
            @NotBlank @Email String email
    ) {}

    public record ForgotPasswordResponse(
            String message,
            String resetTokenPreview
    ) {}

    public record ResetPasswordRequest(
            @NotBlank String token,
            @NotBlank @Size(min = 8, max = 100) String newPassword
    ) {}

    public record ChangePasswordRequest(
            @NotBlank String currentPassword,
            @NotBlank @Size(min = 8, max = 100) String newPassword
    ) {}
}
