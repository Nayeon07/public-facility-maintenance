package com.team03.presentation.assignment.dto;

import com.team03.domain.TaskState;

public record AssignmentResponse(
        String workItemId,
        String workerId,
        boolean assigned,
        TaskState state) {
}
