package com.team03.domain;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public record ReviewResult(String reviewId, MaintenanceTask reviewedTask, FacilityManager reviewer,
                           Instant confirmedAt, List<ItemJudgment> judgments) {
    public ReviewResult {
        Values.text(reviewId, "reviewId");
        Objects.requireNonNull(reviewedTask, "reviewedTask");
        Objects.requireNonNull(reviewer, "reviewer");
        Objects.requireNonNull(confirmedAt, "confirmedAt");
        judgments = List.copyOf(judgments);
        if (!reviewedTask.origin().manager().managerId().equals(reviewer.managerId())) {
            throw new IllegalArgumentException("The reviewer must be the original inspector");
        }
        Set<WorkItem> remaining = new HashSet<>(reviewedTask.items());
        for (ItemJudgment judgment : judgments) {
            if (!remaining.remove(judgment.item())) {
                throw new IllegalArgumentException("Duplicate or unrelated item in review");
            }
        }
        if (!remaining.isEmpty()) {
            throw new IllegalArgumentException("A review must include every item");
        }
    }

    public List<ItemJudgment> failedItems() {
        return judgments.stream()
                .filter(judgment -> judgment.decision() == ReviewDecision.NON_PASS)
                .toList();
    }
}
