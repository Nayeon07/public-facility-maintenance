package com.team03.presentation.common.dto;

import com.team03.domain.Assignment;
import com.team03.domain.MaintenanceTask;
import com.team03.domain.RejectType;
import com.team03.domain.Severity;
import com.team03.domain.TaskHistory;
import com.team03.domain.TaskKind;
import com.team03.domain.TaskState;
import com.team03.domain.WorkItem;
import com.team03.domain.WorkReport;
import java.time.LocalDateTime;
import java.util.List;

/** 역할별 화면에서 공통으로 사용하는 유지보수 작업 기록 응답. */
public record TaskRecordResponse(
        String taskId,
        TaskKind kind,
        TaskState state,
        String resultId,
        String facilityId,
        String facilityName,
        String managerId,
        List<WorkItemRecord> items,
        List<HistoryRecord> histories) {

    public static TaskRecordResponse from(MaintenanceTask task) {
        return new TaskRecordResponse(
                task.taskId(), task.kind(), task.state(), task.origin().resultId(),
                task.origin().facility().facilityId(), task.origin().facility().name(),
                task.origin().manager().managerId(),
                task.items().stream().map(WorkItemRecord::from).toList(),
                task.histories().stream().map(HistoryRecord::from).toList());
    }

    public record WorkItemRecord(
            String workItemId,
            String part,
            String observation,
            Severity severity,
            String repairNeeded,
            TaskState state,
            String departmentId,
            String departmentName,
            List<AssignmentRecord> assignments) {

        static WorkItemRecord from(WorkItem item) {
            return new WorkItemRecord(
                    item.workItemId(), item.part(), item.observation(), item.severity(),
                    item.repairNeeded(), item.state(),
                    item.getDepartment().map(department -> department.deptId()).orElse(null),
                    item.getDepartment().map(department -> department.getName()).orElse(null),
                    item.getAssignments().stream().map(AssignmentRecord::from).toList());
        }
    }

    public record AssignmentRecord(
            String assignmentId,
            String workerId,
            String workerName,
            LocalDateTime assignedAt,
            LocalDateTime acceptedAt,
            LocalDateTime rejectedAt,
            RejectType rejectType,
            String rejectReason,
            WorkReportRecord workReport) {

        static AssignmentRecord from(Assignment assignment) {
            return new AssignmentRecord(
                    assignment.getAssignmentId(), assignment.getWorker().workerId(),
                    assignment.getWorker().name(), assignment.getAssignedAt(),
                    assignment.getAcceptedAt().orElse(null),
                    assignment.getRejectedAt().orElse(null),
                    assignment.getRejectType().orElse(null),
                    assignment.getRejectReason().orElse(null),
                    assignment.getWorkReport().map(WorkReportRecord::from).orElse(null));
        }
    }

    public record WorkReportRecord(
            String content,
            LocalDateTime startedAt,
            LocalDateTime reportedAt) {

        static WorkReportRecord from(WorkReport report) {
            return new WorkReportRecord(
                    report.getContent().orElse(null), report.getStartedAt(),
                    report.getReportedAt().orElse(null));
        }
    }

    public record HistoryRecord(
            LocalDateTime at,
            String workItemId,
            TaskState before,
            TaskState after,
            String content) {

        static HistoryRecord from(TaskHistory history) {
            return new HistoryRecord(
                    history.at(), history.item().map(WorkItem::workItemId).orElse(null),
                    history.before(), history.after(), history.content());
        }
    }
}
