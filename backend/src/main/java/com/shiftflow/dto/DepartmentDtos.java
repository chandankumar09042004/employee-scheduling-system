package com.shiftflow.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class DepartmentDtos {

    public record DepartmentRequest(
            @NotBlank @Size(max = 30) String code,
            @NotBlank @Size(max = 100) String name,
            String description,
            Long managerEmployeeId
    ) {}

    public record DepartmentResponse(
            Long id,
            String code,
            String name,
            String description,
            Long managerEmployeeId,
            String managerName,
            long employeeCount
    ) {}
}
