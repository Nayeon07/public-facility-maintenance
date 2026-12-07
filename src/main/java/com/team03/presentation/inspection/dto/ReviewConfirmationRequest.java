package com.team03.presentation.inspection.dto;

import com.team03.domain.JudgmentInput;
import com.team03.domain.RepairInput;
import com.team03.domain.ReviewDecision;
import com.team03.domain.Severity;
import java.util.List;

public record ReviewConfirmationRequest(List<Judgment> judgments) {
    public ReviewConfirmationRequest {
        judgments = judgments == null ? List.of() : List.copyOf(judgments);
    }

    public List<JudgmentInput> toInputs() {
        return judgments.stream().map(Judgment::toInput).toList();
    }

    public record Judgment(int itemNo, ReviewDecision decision, FollowUp followUp) {
        JudgmentInput toInput() {
            return new JudgmentInput(itemNo, decision,
                    followUp == null ? null : followUp.toInput());
        }
    }

    public record FollowUp(String observation, Severity severity, String repairNeeded) {
        RepairInput toInput() {
            return new RepairInput(observation, severity, repairNeeded);
        }
    }
}
