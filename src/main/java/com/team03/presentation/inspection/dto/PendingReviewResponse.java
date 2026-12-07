package com.team03.presentation.inspection.dto;

import com.team03.domain.MaintenanceTask;

public record PendingReviewResponse(String taskId, String resultId, String facilityId,
                                    String facilityName, int itemCount) {
    public static PendingReviewResponse from(MaintenanceTask task) {
        return new PendingReviewResponse(task.taskId(), task.origin().resultId(),
                task.origin().facility().facilityId(), task.origin().facility().name(),
                task.items().size());
    }
}
