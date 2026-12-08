package com.team03.presentation.maintenance.dto;

import jakarta.validation.constraints.NotBlank;

public record WorkReportRequest(
        @NotBlank(message = "유지보수 담당자 ID는 필수입니다") String workerId,
        @NotBlank(message = "처리 내용은 필수입니다") String content) {
}
