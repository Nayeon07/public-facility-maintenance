package com.team03.presentation.maintenance.dto;

import com.team03.domain.Assignment;
import com.team03.domain.Severity;
import com.team03.domain.TaskState;
import com.team03.domain.WorkItem;
import com.team03.domain.WorkReport;
import java.time.LocalDateTime;

public record WorkerItemsResponse(
        String assignmentId,
        String workItemId,
        String part,
        String observation,
        Severity severity,
        String repairNeeded,
        TaskState state,
        String departmentName,
        LocalDateTime assignedAt,
        LocalDateTime acceptedAt,
        LocalDateTime startedAt) {

    public static WorkerItemsResponse from(WorkItem item, String workerId) {
        Assignment assignment = item.getAssignments().stream()
                .filter(Assignment::isActive)
                .filter(candidate -> candidate.getWorker().workerId().equals(workerId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Worker has no active assignment for " + item.workItemId()));
        WorkReport report = assignment.getWorkReport().orElse(null);

        return new WorkerItemsResponse(
                assignment.getAssignmentId(), item.workItemId(), item.part(),
                item.observation(), item.severity(), item.repairNeeded(), item.state(),
                item.getDepartment().map(department -> department.getName()).orElse(null),
                assignment.getAssignedAt(), assignment.getAcceptedAt().orElse(null),
                report == null ? null : report.getStartedAt());
    }
}
