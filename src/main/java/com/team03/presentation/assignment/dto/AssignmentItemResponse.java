package com.team03.presentation.assignment.dto;

import com.team03.domain.ItemView;
import com.team03.domain.Severity;
import com.team03.domain.TaskState;
import java.time.LocalDateTime;

public record AssignmentItemResponse(
        String workItemId,
        String part,
        String observation,
        Severity severity,
        String repairNeeded,
        TaskState state,
        int riskScore,
        int priorityGrade,
        LocalDateTime assessedAt,
        String departmentName) {

    public static AssignmentItemResponse from(ItemView item) {
        return new AssignmentItemResponse(
                item.workItemId(), item.part(), item.observation(), item.severity(),
                item.repairNeeded(), item.state(), item.score(), item.grade(),
                item.assessedAt(), item.departmentName().orElse(null));
    }
}
