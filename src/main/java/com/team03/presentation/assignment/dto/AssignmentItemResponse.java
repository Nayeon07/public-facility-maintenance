package com.team03.presentation.assignment.dto;

import com.team03.domain.Assignment;
import com.team03.domain.Department;
import com.team03.domain.ItemView;
import com.team03.domain.RejectType;
import com.team03.domain.Severity;
import com.team03.domain.TaskState;
import com.team03.domain.WorkItem;
import java.time.LocalDateTime;
import java.util.List;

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
        String departmentName,
        String lastRejectedDepartmentName,
        RejectType lastRejectType,
        String lastRejectReason) {

    public static AssignmentItemResponse from(WorkItem workItem, List<Department> departments) {
        ItemView item = workItem.getDetail();
        Assignment lastRejected = lastRejectedAssignment(workItem);
        String rejectedDepartmentName = lastRejected == null ? null : departments.stream()
                .filter(department -> department.hasWorker(lastRejected.getWorker().workerId()))
                .findFirst()
                .map(Department::getName)
                .orElse(null);
        return new AssignmentItemResponse(
                item.workItemId(), item.part(), item.observation(), item.severity(),
                item.repairNeeded(), item.state(), item.score(), item.grade(),
                item.assessedAt(), item.departmentName().orElse(null), rejectedDepartmentName,
                lastRejected == null ? null : lastRejected.getRejectType().orElse(null),
                lastRejected == null ? null : lastRejected.getRejectReason().orElse(null));
    }

    private static Assignment lastRejectedAssignment(WorkItem item) {
        List<Assignment> assignments = item.getAssignments();
        for (int index = assignments.size() - 1; index >= 0; index--) {
            Assignment assignment = assignments.get(index);
            if (assignment.getRejectedAt().isPresent()) {
                return assignment;
            }
        }
        return null;
    }
}
