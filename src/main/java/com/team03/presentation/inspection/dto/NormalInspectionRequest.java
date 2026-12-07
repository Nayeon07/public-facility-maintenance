package com.team03.presentation.inspection.dto;

import jakarta.validation.constraints.NotBlank;

public record NormalInspectionRequest(
        @NotBlank(message = "시설 ID는 필수입니다") String facilityId,
        @NotBlank(message = "점검 결과 ID는 필수입니다") String resultId) {
}
