package com.team03.presentation.maintenance;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.team03.domain.RejectType;
import com.team03.domain.Severity;
import com.team03.presentation.assignment.dto.AssignmentRequest;
import com.team03.presentation.assignment.dto.DepartmentSelectionRequest;
import com.team03.presentation.inspection.dto.IssueReportRequest;
import com.team03.presentation.maintenance.dto.RejectionRequest;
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
class MaintenanceRestControllerTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void acceptsStartsAndReportsAssignedWork() throws Exception {
        Assigned assigned = createAssignedWork("R-MAINTAIN");

        mvc.perform(get("/api/maintenance/workers/{workerId}/items", assigned.workerId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].assignmentId").value(assigned.assignmentId()))
                .andExpect(jsonPath("$[0].workItemId").value(assigned.workItemId()))
                .andExpect(jsonPath("$[0].observation").value("고정 볼트가 풀려 흔들림"))
                .andExpect(jsonPath("$[0].state").value("ASSIGNED"));

        WorkerRequest worker = new WorkerRequest(assigned.workerId());
        mvc.perform(post("/api/maintenance/assignments/{assignmentId}/accept",
                                assigned.assignmentId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(worker)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workItemId").value(assigned.workItemId()))
                .andExpect(jsonPath("$.state").value("ASSIGNED"));

        mvc.perform(get("/api/maintenance/workers/{workerId}/items", assigned.workerId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].acceptedAt", not(nullValue())));

        mvc.perform(post("/api/maintenance/items/{workItemId}/start", assigned.workItemId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(worker)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("IN_PROGRESS"));

        mvc.perform(get("/api/maintenance/workers/{workerId}/items", assigned.workerId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].startedAt", not(nullValue())))
                .andExpect(jsonPath("$[0].state").value("IN_PROGRESS"));

        WorkReportRequest report =
                new WorkReportRequest(assigned.workerId(), "연결부 볼트 교체 완료");
        mvc.perform(post("/api/maintenance/items/{workItemId}/report", assigned.workItemId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(report)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("PENDING_REVIEW"));

        mvc.perform(get("/api/maintenance/workers/{workerId}/items", assigned.workerId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mvc.perform(get("/api/inspections/reviews"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void rejectsAssignmentAndReturnsItemToPendingList() throws Exception {
        Assigned assigned = createAssignedWork("R-REJECT");
        RejectionRequest rejection = new RejectionRequest(
                assigned.workerId(), RejectType.PERSONAL_SCHEDULE, "개인 일정");

        mvc.perform(post("/api/maintenance/assignments/{assignmentId}/reject",
                                assigned.assignmentId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(rejection)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workItemId").value(assigned.workItemId()))
                .andExpect(jsonPath("$.state").value("WAITING_ASSIGNMENT"));

        mvc.perform(get("/api/maintenance/workers/{workerId}/items", assigned.workerId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mvc.perform(get("/api/assignments/pending-items"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].workItemId").value(assigned.workItemId()));
    }

    @Test
    void showsDepartmentMismatchRejectionInAssignmentDetail() throws Exception {
        Assigned assigned = createAssignedWork("R-DEPARTMENT-MISMATCH");
        RejectionRequest rejection = new RejectionRequest(
                assigned.workerId(), RejectType.DEPARTMENT_MISMATCH,
                "전기 작업이 필요한 것으로 확인됨");

        mvc.perform(post("/api/maintenance/assignments/{assignmentId}/reject",
                                assigned.assignmentId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(rejection)))
                .andExpect(status().isOk());

        mvc.perform(get("/api/assignments/items/{workItemId}", assigned.workItemId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.departmentName").doesNotExist())
                .andExpect(jsonPath("$.lastRejectedDepartmentName").value("기구팀"))
                .andExpect(jsonPath("$.lastRejectType").value("DEPARTMENT_MISMATCH"))
                .andExpect(jsonPath("$.lastRejectReason")
                        .value("전기 작업이 필요한 것으로 확인됨"));
    }

    private Assigned createAssignedWork(String resultId) throws Exception {
        IssueReportRequest issue = new IssueReportRequest("F-001", resultId, List.of(
                new IssueReportRequest.IssueItem(
                        "그네 연결부", "고정 볼트가 풀려 흔들림", Severity.MODERATE,
                        "볼트 조임 및 손상 부품 교체")));
        MvcResult submitted = mvc.perform(post("/api/inspections/issues")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(issue)))
                .andExpect(status().isCreated())
                .andReturn();
        String taskId = objectMapper.readTree(submitted.getResponse().getContentAsByteArray())
                .get("taskId").asText();
        String workItemId = taskId + "-1";

        DepartmentSelectionRequest department = new DepartmentSelectionRequest("D-002");
        MvcResult candidates = mvc.perform(post(
                                "/api/assignments/items/{workItemId}/department", workItemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(department)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode candidateList = objectMapper.readTree(
                candidates.getResponse().getContentAsByteArray());
        String workerId = candidateList.get(0).get("workerId").asText();

        AssignmentRequest assignment = new AssignmentRequest(workerId);
        mvc.perform(post("/api/assignments/items/{workItemId}/assignee", workItemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(assignment)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assigned").value(true));

        MvcResult assignedItems = mvc.perform(
                        get("/api/maintenance/workers/{workerId}/items", workerId))
                .andExpect(status().isOk())
                .andReturn();
        String assignmentId = objectMapper.readTree(
                        assignedItems.getResponse().getContentAsByteArray())
                .get(0).get("assignmentId").asText();

        return new Assigned(workItemId, assignmentId, workerId);
    }

    private record Assigned(String workItemId, String assignmentId, String workerId) {
    }
}
