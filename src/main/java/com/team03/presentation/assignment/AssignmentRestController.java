package com.team03.presentation.assignment;

import com.team03.assignment.AssignController;
import com.team03.domain.TaskState;
import com.team03.presentation.common.dto.TaskRecordResponse;
import com.team03.presentation.assignment.dto.AssignmentItemResponse;
import com.team03.presentation.assignment.dto.AssignmentRequest;
import com.team03.presentation.assignment.dto.AssignmentResponse;
import com.team03.presentation.assignment.dto.CandidateResponse;
import com.team03.presentation.assignment.dto.DepartmentResponse;
import com.team03.presentation.assignment.dto.DepartmentSelectionRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/assignments")
public class AssignmentRestController {
    private final AssignController assignment;

    public AssignmentRestController(AssignController assignment) {
        this.assignment = assignment;
    }

    @GetMapping("/pending-items")
    public List<AssignmentItemResponse> showPendingItems() {
        var departments = assignment.listDepartments();
        return assignment.showPendingItems().stream()
                .map(item -> AssignmentItemResponse.from(item, departments))
                .toList();
    }

    @GetMapping("/records")
    public List<TaskRecordResponse> showTaskRecords() {
        return assignment.showTaskRecords().stream()
                .map(TaskRecordResponse::from)
                .toList();
    }

    @GetMapping("/items/{workItemId}")
    public AssignmentItemResponse selectItem(@PathVariable String workItemId) {
        return AssignmentItemResponse.from(
                assignment.selectPendingItem(workItemId), assignment.listDepartments());
    }

    @GetMapping("/departments")
    public List<DepartmentResponse> listDepartments() {
        return assignment.listDepartments().stream()
                .map(DepartmentResponse::from)
                .toList();
    }

    @PostMapping("/items/{workItemId}/department")
    public List<CandidateResponse> chooseDepartment(
            @PathVariable String workItemId,
            @Valid @RequestBody DepartmentSelectionRequest request) {
        return assignment.chooseDepartment(workItemId, request.departmentId()).stream()
                .map(CandidateResponse::from)
                .toList();
    }

    @PostMapping("/items/{workItemId}/assignee")
    public AssignmentResponse assignItem(
            @PathVariable String workItemId,
            @Valid @RequestBody AssignmentRequest request) {
        boolean assigned = assignment.assignItem(workItemId, request.workerId());
        return new AssignmentResponse(workItemId, request.workerId(), assigned,
                assigned ? TaskState.ASSIGNED : TaskState.WAITING_ASSIGNMENT);
    }
}
