package com.team03.domain;

import java.util.Objects;

public record JudgmentInput(int itemNo, ReviewDecision decision, RepairInput followUpInput) {
    public JudgmentInput {
        if (itemNo < 1) {
            throw new IllegalArgumentException("itemNo must be positive");
        }
        Objects.requireNonNull(decision, "decision").validateFollowUp(followUpInput);
    }
}
