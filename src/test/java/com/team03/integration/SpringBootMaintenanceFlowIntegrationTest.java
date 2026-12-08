package com.team03.integration;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.team03.domain.Facility;
import com.team03.domain.MaintenanceTask;
import com.team03.domain.ReviewDecision;
import com.team03.domain.Severity;
import com.team03.domain.TaskKind;
import com.team03.domain.TaskLedger;
import com.team03.domain.TaskState;
import com.team03.presentation.assignment.dto.AssignmentRequest;
import com.team03.presentation.assignment.dto.DepartmentSelectionRequest;
import com.team03.presentation.config.DemoDataConfig;
import com.team03.presentation.inspection.dto.IssueReportRequest;
import com.team03.presentation.inspection.dto.ReviewConfirmationRequest;
import com.team03.presentation.maintenance.dto.WorkReportRequest;
import com.team03.presentation.maintenance.dto.WorkerRequest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class SpringBootMaintenanceFlowIntegrationTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private TaskLedger ledger;
    @Autowired private DemoDataConfig.DemoData demoData;

    @Test
    void completesPassFlowAndReflectsMaintenanceCountOnce() throws Exception {
        Facility facility = facility("F-001");
        int countBefore = facility.getMaintenanceCount();
        String taskId = reportIssues("R-E2E-PASS", List.of(
                new IssueReportRequest.IssueItem(
                        "조명 배선", "피복이 벗겨져 전선이 노출됨", Severity.SEVERE,
                        "손상 배선 교체"),
                new IssueReportRequest.IssueItem(
                        "그네 연결부", "고정 볼트가 풀려 흔들림", Severity.MODERATE,
                        "볼트 조임 및 손상 부품 교체")));

        assertEquals(TaskState.WAITING_ASSIGNMENT, ledger.findTask(taskId).state());

        AssignedWork electrical = assign(taskId + "-1", "D-001");
        AssignedWork equipment = assign(taskId + "-2", "D-002");

        completeWork(electrical, "손상 배선을 새 배선으로 교체");
        assertEquals(countBefore, facility.getMaintenanceCount());
        assertNotEquals(TaskState.PENDING_REVIEW, ledger.findTask(taskId).state());

        completeWork(equipment, "연결부 볼트와 손상 부품 교체");
        MaintenanceTask pendingReview = ledger.findTask(taskId);
        assertEquals(TaskState.PENDING_REVIEW, pendingReview.state());
        assertEquals(countBefore + 1, facility.getMaintenanceCount());
        assertTrue(pendingReview.isMaintenanceCountReflected());

        ReviewConfirmationRequest review = new ReviewConfirmationRequest(List.of(
                new ReviewConfirmationRequest.Judgment(1, ReviewDecision.PASS, null),
                new ReviewConfirmationRequest.Judgment(2, ReviewDecision.PASS, null)));

        mvc.perform(post("/api/inspections/reviews/{taskId}", taskId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(review)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewId").isNotEmpty())
                .andExpect(jsonPath("$.followUpTaskId").value(nullValue()));

        assertEquals(TaskState.COMPLETED, pendingReview.state());
        assertEquals(countBefore + 1, facility.getMaintenanceCount());
        mvc.perform(get("/api/inspections/reviews"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void createsNewEvaluatedTaskAfterNonPass() throws Exception {
        Facility facility = facility("F-001");
        int countBefore = facility.getMaintenanceCount();
        String taskId = reportIssues("R-E2E-NON-PASS", List.of(
                new IssueReportRequest.IssueItem(
                        "그네 연결부", "고정 볼트가 풀려 흔들림", Severity.MODERATE,
                        "볼트 조임 및 손상 부품 교체")));

        AssignedWork assigned = assign(taskId + "-1", "D-002");
        completeWork(assigned, "연결부 볼트 교체");
        assertEquals(countBefore + 1, facility.getMaintenanceCount());

        ReviewConfirmationRequest review = new ReviewConfirmationRequest(List.of(
                new ReviewConfirmationRequest.Judgment(
                        1, ReviewDecision.NON_PASS,
                        new ReviewConfirmationRequest.FollowUp(
                                "교체 후에도 흔들림이 남아 있음", Severity.MODERATE,
                                "연결부 전체 재조립"))));

        MvcResult reviewed = mvc.perform(post("/api/inspections/reviews/{taskId}", taskId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(review)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.followUpTaskId").isNotEmpty())
                .andReturn();
        String followUpTaskId = objectMapper
                .readTree(reviewed.getResponse().getContentAsByteArray())
                .get("followUpTaskId").asText();

        MaintenanceTask original = ledger.findTask(taskId);
        MaintenanceTask followUp = ledger.findTask(followUpTaskId);
        assertEquals(TaskState.COMPLETED, original.state());
        assertEquals(TaskKind.FOLLOW_UP, followUp.kind());
        assertEquals(TaskState.WAITING_ASSIGNMENT, followUp.state());
        assertNotEquals(original.taskId(), followUp.taskId());
        assertNotEquals(original.getItem(1).workItemId(), followUp.getItem(1).workItemId());
        assertEquals("그네 연결부", followUp.getItem(1).part());
        assertEquals("교체 후에도 흔들림이 남아 있음", followUp.getItem(1).observation());
        assertEquals("연결부 전체 재조립", followUp.getItem(1).repairNeeded());
        assertEquals(countBefore + 1, facility.getMaintenanceCount());

        mvc.perform(get("/api/assignments/pending-items"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].workItemId")
                        .value(followUp.getItem(1).workItemId()))
                .andExpect(jsonPath("$[0].riskScore").isNumber())
                .andExpect(jsonPath("$[0].priorityGrade").isNumber());
    }

    private String reportIssues(
            String resultId, List<IssueReportRequest.IssueItem> items) throws Exception {
        IssueReportRequest request = new IssueReportRequest("F-001", resultId, items);
        MvcResult submitted = mvc.perform(post("/api/inspections/issues")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.taskId").isNotEmpty())
                .andReturn();
        return objectMapper.readTree(submitted.getResponse().getContentAsByteArray())
                .get("taskId").asText();
    }

    private AssignedWork assign(String workItemId, String departmentId) throws Exception {
        DepartmentSelectionRequest department = new DepartmentSelectionRequest(departmentId);
        MvcResult recommended = mvc.perform(post(
                                "/api/assignments/items/{workItemId}/department", workItemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(department)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].workerId").isNotEmpty())
                .andReturn();
        String workerId = objectMapper
                .readTree(recommended.getResponse().getContentAsByteArray())
                .get(0).get("workerId").asText();

        mvc.perform(post("/api/assignments/items/{workItemId}/assignee", workItemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(new AssignmentRequest(workerId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assigned").value(true));

        MvcResult assignedItems = mvc.perform(
                        get("/api/maintenance/workers/{workerId}/items", workerId))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode items = objectMapper.readTree(
                assignedItems.getResponse().getContentAsByteArray());
        for (JsonNode item : items) {
            if (workItemId.equals(item.get("workItemId").asText())) {
                return new AssignedWork(
                        workItemId, item.get("assignmentId").asText(), workerId);
            }
        }
        throw new AssertionError("Assigned work item was not returned: " + workItemId);
    }

    private void completeWork(AssignedWork assigned, String content) throws Exception {
        WorkerRequest worker = new WorkerRequest(assigned.workerId());
        mvc.perform(post("/api/maintenance/assignments/{assignmentId}/accept",
                                assigned.assignmentId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(worker)))
                .andExpect(status().isOk());

        mvc.perform(post("/api/maintenance/items/{workItemId}/start", assigned.workItemId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(worker)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("IN_PROGRESS"));

        WorkReportRequest report = new WorkReportRequest(assigned.workerId(), content);
        mvc.perform(post("/api/maintenance/items/{workItemId}/report", assigned.workItemId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(report)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("PENDING_REVIEW"));
    }

    private Facility facility(String facilityId) {
        return demoData.facilities().stream()
                .filter(facility -> facility.facilityId().equals(facilityId))
                .findFirst()
                .orElseThrow();
    }

    private record AssignedWork(String workItemId, String assignmentId, String workerId) {
    }
}
