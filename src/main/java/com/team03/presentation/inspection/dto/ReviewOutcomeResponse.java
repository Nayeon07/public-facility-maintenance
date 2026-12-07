package com.team03.presentation.inspection.dto;

import com.team03.inspection.ReviewOutcome;

public record ReviewOutcomeResponse(String reviewId, String followUpTaskId) {
    public static ReviewOutcomeResponse from(ReviewOutcome outcome) {
        return new ReviewOutcomeResponse(outcome.reviewId(),
                outcome.followUpTaskId().orElse(null));
    }
}
