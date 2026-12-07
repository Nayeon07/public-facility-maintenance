package com.team03.presentation.assignment.dto;

import jakarta.validation.constraints.NotBlank;

public record DepartmentSelectionRequest(
        @NotBlank(message = "부서 ID는 필수입니다") String departmentId) {
}
