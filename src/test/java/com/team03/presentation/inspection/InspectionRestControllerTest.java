package com.team03.presentation.inspection;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.team03.assignment.AssignController;
import com.team03.domain.Assignment;
import com.team03.domain.MaintenanceWorker;
import com.team03.domain.ReviewDecision;
import com.team03.domain.Severity;
import com.team03.domain.TaskLedger;
import com.team03.domain.TaskState;
import com.team03.domain.WorkItem;
import com.team03.maintenance.MaintenanceController;
import com.team03.presentation.inspection.dto.IssueReportRequest;
import com.team03.presentation.inspection.dto.NormalInspectionRequest;
import com.team03.presentation.inspection.dto.ReviewConfirmationRequest;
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
class InspectionRestControllerTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private TaskLedger ledger;
    @Autowired private AssignController assignment;
    @Autowired private MaintenanceController maintenance;

    @Test
    void recordsNormalInspection() throws Exception {
        NormalInspectionRequest request = new NormalInspectionRequest("F-001", "R-NORMAL");

        mvc.perform(post("/api/inspections/normal")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.resultId").value("R-NORMAL"))
                .andExpect(jsonPath("$.facilityId").value("F-001"))
                .andExpect(jsonPath("$.verdict").value("NORMAL"))
                .andExpect(jsonPath("$.recordedAt", not(nullValue())));
    }

    @Test
    void reportsIssueAndCreatesFollowUpAfterNonPass() throws Exception {
        IssueReportRequest report = new IssueReportRequest("F-001", "R-ISSUE", List.of(
                new IssueReportRequest.IssueItem(
                        "그네 연결부", "고정 볼트가 풀려 흔들림", Severity.MODERATE,
                        "볼트 조임 및 손상 부품 교체")));

        MvcResult submitted = mvc.perform(post("/api/inspections/issues")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(report)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.resultId").value("R-ISSUE"))
                .andExpect(jsonPath("$.taskId", not(nullValue())))
                .andReturn();

        String taskId = objectMapper.readTree(submitted.getResponse().getContentAsByteArray())
                .get("taskId").asText();
        String itemId = taskId + "-1";
        WorkItem item = ledger.findWorkItem(itemId);
        assertEquals("그네 연결부", item.part());
        assertEquals("고정 볼트가 풀려 흔들림", item.observation());
        assertEquals(TaskState.WAITING_ASSIGNMENT, item.state());

        MaintenanceWorker worker = assignment.chooseDepartment(itemId, "D-002").get(0);
        assertTrue(assignment.assignItem(itemId, worker.workerId()));
        Assignment assigned = item.getAssignments().get(0);
        maintenance.acceptAssignment(assigned.getAssignmentId(), worker.workerId());
        maintenance.startWork(itemId, worker.workerId());
        maintenance.submitWorkReport(itemId, worker.workerId(), "연결부 볼트 교체 완료");

        mvc.perform(get("/api/inspections/reviews"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].taskId").value(taskId));

        mvc.perform(get("/api/inspections/reviews/{taskId}", taskId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].part").value("그네 연결부"))
                .andExpect(jsonPath("$.items[0].workContent").value("연결부 볼트 교체 완료"));

        ReviewConfirmationRequest review = new ReviewConfirmationRequest(List.of(
                new ReviewConfirmationRequest.Judgment(1, ReviewDecision.NON_PASS,
                        new ReviewConfirmationRequest.FollowUp(
                                "교체 후에도 흔들림이 남아 있음", Severity.MODERATE,
                                "연결부 전체 재조립"))));

        MvcResult confirmed = mvc.perform(post("/api/inspections/reviews/{taskId}", taskId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(review)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewId", not(nullValue())))
                .andExpect(jsonPath("$.followUpTaskId", not(nullValue())))
                .andReturn();

        JsonNode response = objectMapper.readTree(confirmed.getResponse().getContentAsByteArray());
        String followUpTaskId = response.get("followUpTaskId").asText();
        assertEquals(TaskState.COMPLETED, ledger.findTask(taskId).state());
        assertEquals(TaskState.WAITING_ASSIGNMENT, ledger.findTask(followUpTaskId).state());
        assertEquals("교체 후에도 흔들림이 남아 있음",
                ledger.findTask(followUpTaskId).getItem(1).observation());
    }
}
