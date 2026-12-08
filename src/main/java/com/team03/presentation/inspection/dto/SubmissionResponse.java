package com.team03.presentation.inspection.dto;

import com.team03.inspection.SubmissionOutcome;

public record SubmissionResponse(String resultId, String taskId) {
    public static SubmissionResponse from(SubmissionOutcome outcome) {
        return new SubmissionResponse(outcome.resultId(), outcome.taskId());
    }
}
