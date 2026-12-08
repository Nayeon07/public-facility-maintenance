package com.team03.presentation.maintenance.dto;

import com.team03.domain.RejectType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record RejectionRequest(
        @NotBlank(message = "유지보수 담당자 ID는 필수입니다") String workerId,
        @NotNull(message = "반려 유형은 필수입니다") RejectType type,
        @NotBlank(message = "반려 사유는 필수입니다") String reason) {
}
