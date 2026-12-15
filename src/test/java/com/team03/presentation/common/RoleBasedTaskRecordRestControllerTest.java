package com.team03.presentation.common;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.team03.domain.ReviewDecision;
import com.team03.domain.Severity;
import com.team03.presentation.assignment.dto.AssignmentRequest;
import com.team03.presentation.assignment.dto.DepartmentSelectionRequest;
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
class RoleBasedTaskRecordRestControllerTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void exposesTheSameRecordWithinEachRolesScope() throws Exception {
        String taskId = reportIssue();
        String workItemId = taskId + "-1";

        mvc.perform(get("/api/inspections/maintenance-records"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].taskId").value(taskId))
                .andExpect(jsonPath("$[0].managerId").value("M-001"))
                .andExpect(jsonPath("$[0].facilityId").value("F-001"));

        mvc.perform(get("/api/assignments/records"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].items[0].workItemId").value(workItemId));

        mvc.perform(get("/api/maintenance/workers/{workerId}/records", "W-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        Assigned assigned = assign(workItemId);
        WorkerRequest worker = new WorkerRequest(assigned.workerId());
        mvc.perform(post("/api/maintenance/assignments/{assignmentId}/accept",
                                assigned.assignmentId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(worker)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/maintenance/items/{workItemId}/start", workItemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(worker)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/maintenance/items/{workItemId}/report", workItemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new WorkReportRequest(assigned.workerId(), "볼트 교체 완료"))))
                .andExpect(status().isOk());

        mvc.perform(get("/api/maintenance/workers/{workerId}/records", assigned.workerId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].taskId").value(taskId))
                .andExpect(jsonPath("$[0].state").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$[0].items[0].assignments[0].workerId")
                        .value(assigned.workerId()))
                .andExpect(jsonPath("$[0].items[0].assignments[0].workReport.content")
                        .value("볼트 교체 완료"))
                .andExpect(jsonPath("$[0].items[0].assignments[0].workReport.reportedAt",
                        not(nullValue())))
                .andExpect(jsonPath("$[0].histories", hasSize(2)))
                .andExpect(jsonPath("$[0].histories[1].content").value("완료 보고"));
    }

    @Test
    void keepsTheCompletedRecordAndCreatesANewRecordAfterNonPass() throws Exception {
        String originalTaskId = reportIssue();
        String originalItemId = originalTaskId + "-1";
        Assigned assigned = assign(originalItemId);
        completeWork(assigned, "볼트 교체 후 작동 확인");

        ReviewConfirmationRequest nonPass = new ReviewConfirmationRequest(List.of(
                new ReviewConfirmationRequest.Judgment(
                        1, ReviewDecision.NON_PASS,
                        new ReviewConfirmationRequest.FollowUp(
                                "교체 후에도 흔들림이 남아 있음", Severity.MODERATE,
                                "연결부 전체 재조립"))));
        MvcResult reviewed = mvc.perform(
                        post("/api/inspections/reviews/{taskId}", originalTaskId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsBytes(nonPass)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.followUpTaskId", not(nullValue())))
                .andReturn();
        String followUpTaskId = objectMapper.readTree(
                        reviewed.getResponse().getContentAsByteArray())
                .get("followUpTaskId").asText();

        mvc.perform(get("/api/inspections/maintenance-records"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].taskId").value(originalTaskId))
                .andExpect(jsonPath("$[0].state").value("COMPLETED"))
                .andExpect(jsonPath("$[0].items[0].assignments[0].workReport.content")
                        .value("볼트 교체 후 작동 확인"))
                .andExpect(jsonPath("$[1].taskId").value(followUpTaskId))
                .andExpect(jsonPath("$[1].kind").value("FOLLOW_UP"))
                .andExpect(jsonPath("$[1].state").value("WAITING_ASSIGNMENT"))
                .andExpect(jsonPath("$[1].items[0].observation")
                        .value("교체 후에도 흔들림이 남아 있음"))
                .andExpect(jsonPath("$[1].items[0].assignments", hasSize(0)))
                // 추적 가능성: 후속 작업은 같은 점검 결과 · 시설 · 점검자 · 부위로 원 작업과 이어진다
                .andExpect(jsonPath("$[0].resultId").value("R-RECORD"))
                .andExpect(jsonPath("$[1].resultId").value("R-RECORD"))
                .andExpect(jsonPath("$[1].facilityId").value("F-001"))
                .andExpect(jsonPath("$[1].managerId").value("M-001"))
                .andExpect(jsonPath("$[1].items[0].part").value("그네 연결부"));

        mvc.perform(get("/api/assignments/records"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[1].taskId").value(followUpTaskId));

        mvc.perform(get("/api/maintenance/workers/{workerId}/records", assigned.workerId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].taskId").value(originalTaskId))
                .andExpect(jsonPath("$[0].state").value("COMPLETED"));

        // 추적 가능성: 검토가 끝난 뒤에도 원 작업의 판정과 후속 작업 ID를 다시 조회할 수 있다
        mvc.perform(get("/api/inspections/reviews/{taskId}", originalTaskId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultId").value("R-RECORD"))
                .andExpect(jsonPath("$.reviewId", not(nullValue())))
                .andExpect(jsonPath("$.items[0].decision").value("NON_PASS"))
                .andExpect(jsonPath("$.items[0].workContent").value("볼트 교체 후 작동 확인"))
                .andExpect(jsonPath("$.followUpTaskId").value(followUpTaskId));
    }

    private String reportIssue() throws Exception {
        IssueReportRequest request = new IssueReportRequest("F-001", "R-RECORD", List.of(
                new IssueReportRequest.IssueItem(
                        "그네 연결부", "고정 볼트가 풀려 흔들림", Severity.MODERATE,
                        "볼트 조임 및 손상 부품 교체")));
        MvcResult result = mvc.perform(post("/api/inspections/issues")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsByteArray())
                .get("taskId").asText();
    }

    private Assigned assign(String workItemId) throws Exception {
        MvcResult candidates = mvc.perform(post(
                                "/api/assignments/items/{workItemId}/department", workItemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new DepartmentSelectionRequest("D-002"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode candidateList = objectMapper.readTree(
                candidates.getResponse().getContentAsByteArray());
        String workerId = candidateList.get(0).get("workerId").asText();

        mvc.perform(post("/api/assignments/items/{workItemId}/assignee", workItemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(new AssignmentRequest(workerId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assigned").value(true));

        MvcResult activeItems = mvc.perform(
                        get("/api/maintenance/workers/{workerId}/items", workerId))
                .andExpect(status().isOk())
                .andReturn();
        String assignmentId = objectMapper.readTree(
                        activeItems.getResponse().getContentAsByteArray())
                .get(0).get("assignmentId").asText();
        return new Assigned(workItemId, assignmentId, workerId);
    }

    private void completeWork(Assigned assigned, String content) throws Exception {
        WorkerRequest worker = new WorkerRequest(assigned.workerId());
        mvc.perform(post("/api/maintenance/assignments/{assignmentId}/accept",
                                assigned.assignmentId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(worker)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/maintenance/items/{workItemId}/start",
                                assigned.workItemId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(worker)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/maintenance/items/{workItemId}/report",
                                assigned.workItemId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new WorkReportRequest(assigned.workerId(), content))))
                .andExpect(status().isOk());
    }

    private record Assigned(String workItemId, String assignmentId, String workerId) {
    }
}
