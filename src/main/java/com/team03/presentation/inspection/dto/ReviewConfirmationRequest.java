package com.team03.presentation.inspection.dto;

import com.team03.domain.JudgmentInput;
import com.team03.domain.RepairInput;
import com.team03.domain.ReviewDecision;
import com.team03.domain.Severity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;

public record ReviewConfirmationRequest(
        @NotEmpty(message = "검토 판정은 한 건 이상 필요합니다")
        List<@Valid Judgment> judgments) {
    public ReviewConfirmationRequest {
        judgments = judgments == null ? List.of() : List.copyOf(judgments);
    }

    public List<JudgmentInput> toInputs() {
        return judgments.stream().map(Judgment::toInput).toList();
    }

    public record Judgment(
            @Positive(message = "세부 작업 번호는 양수여야 합니다") int itemNo,
            @NotNull(message = "검토 판정은 필수입니다") ReviewDecision decision,
            @Valid FollowUp followUp) {
        JudgmentInput toInput() {
            return new JudgmentInput(itemNo, decision,
                    followUp == null ? null : followUp.toInput());
        }
    }

    public record FollowUp(
            @NotBlank(message = "재작업 관찰 내용은 필수입니다") String observation,
            @NotNull(message = "재작업 손상 정도는 필수입니다") Severity severity,
            @NotBlank(message = "재작업 보수 내용은 필수입니다") String repairNeeded) {
        RepairInput toInput() {
            return new RepairInput(observation, severity, repairNeeded);
        }
    }
}
