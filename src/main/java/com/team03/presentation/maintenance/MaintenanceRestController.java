package com.team03.presentation.maintenance;

import com.team03.domain.Assignment;
import com.team03.domain.TaskState;
import com.team03.domain.WorkItem;
import com.team03.maintenance.MaintenanceController;
import com.team03.presentation.common.dto.TaskRecordResponse;
import com.team03.presentation.maintenance.dto.MaintenanceActionResponse;
import com.team03.presentation.maintenance.dto.RejectionRequest;
import com.team03.presentation.maintenance.dto.WorkReportRequest;
import com.team03.presentation.maintenance.dto.WorkerItemsResponse;
import com.team03.presentation.maintenance.dto.WorkerRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/maintenance")
public class MaintenanceRestController {
    private final MaintenanceController maintenance;

    public MaintenanceRestController(MaintenanceController maintenance) {
        this.maintenance = maintenance;
    }

    @GetMapping("/workers/{workerId}/items")
    public List<WorkerItemsResponse> showAssignedItems(@PathVariable String workerId) {
        return maintenance.showAssignedItems(workerId).stream()
                .map(item -> WorkerItemsResponse.from(item, workerId))
                .toList();
    }

    @GetMapping("/workers/{workerId}/records")
    public List<TaskRecordResponse> showTaskRecords(@PathVariable String workerId) {
        return maintenance.showTaskRecords(workerId).stream()
                .map(TaskRecordResponse::from)
                .toList();
    }

    @PostMapping("/assignments/{assignmentId}/accept")
    public MaintenanceActionResponse acceptAssignment(
            @PathVariable String assignmentId,
            @Valid @RequestBody WorkerRequest request) {
        String workItemId = findAssignedItem(assignmentId, request.workerId()).workItemId();
        maintenance.acceptAssignment(assignmentId, request.workerId());
        return new MaintenanceActionResponse(
                assignmentId, workItemId, TaskState.ASSIGNED);
    }

    @PostMapping("/items/{workItemId}/start")
    public MaintenanceActionResponse startWork(
            @PathVariable String workItemId,
            @Valid @RequestBody WorkerRequest request) {
        maintenance.startWork(workItemId, request.workerId());
        return new MaintenanceActionResponse(null, workItemId, TaskState.IN_PROGRESS);
    }

    @PostMapping("/items/{workItemId}/report")
    public MaintenanceActionResponse submitWorkReport(
            @PathVariable String workItemId,
            @Valid @RequestBody WorkReportRequest request) {
        maintenance.submitWorkReport(workItemId, request.workerId(), request.content());
        return new MaintenanceActionResponse(null, workItemId, TaskState.PENDING_REVIEW);
    }

    @PostMapping("/assignments/{assignmentId}/reject")
    public MaintenanceActionResponse rejectAssignment(
            @PathVariable String assignmentId,
            @Valid @RequestBody RejectionRequest request) {
        String workItemId = findAssignedItem(assignmentId, request.workerId()).workItemId();
        maintenance.rejectAssignment(
                assignmentId, request.workerId(), request.type(), request.reason());
        return new MaintenanceActionResponse(
                assignmentId, workItemId, TaskState.WAITING_ASSIGNMENT);
    }

    private WorkItem findAssignedItem(String assignmentId, String workerId) {
        return maintenance.showAssignedItems(workerId).stream()
                .filter(item -> item.getAssignments().stream()
                        .map(Assignment::getAssignmentId)
                        .anyMatch(assignmentId::equals))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unknown active assignment: " + assignmentId));
    }
}
