package com.team03.presentation.maintenance.dto;

import com.team03.domain.TaskState;

public record MaintenanceActionResponse(
        String assignmentId,
        String workItemId,
        TaskState state) {
}
