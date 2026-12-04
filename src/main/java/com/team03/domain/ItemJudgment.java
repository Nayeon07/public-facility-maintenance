package com.team03.domain;

import java.util.Objects;

public record ItemJudgment(WorkItem item, ReviewDecision decision, RepairInput followUpInput) {
    public ItemJudgment {
        Objects.requireNonNull(item, "item");
        Objects.requireNonNull(decision, "decision").validateFollowUp(followUpInput);
    }
}
