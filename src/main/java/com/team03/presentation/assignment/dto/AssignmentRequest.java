package com.team03.presentation.assignment.dto;

import jakarta.validation.constraints.NotBlank;

public record AssignmentRequest(
        @NotBlank(message = "유지보수 담당자 ID는 필수입니다") String workerId) {
}
