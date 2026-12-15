package com.team03.presentation.assignment;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.team03.domain.Severity;
import com.team03.presentation.assignment.dto.AssignmentRequest;
import com.team03.presentation.assignment.dto.DepartmentSelectionRequest;
import com.team03.presentation.inspection.dto.IssueReportRequest;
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
class AssignmentRestControllerTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void evaluatesListsRecommendsAndAssignsWorkItem() throws Exception {
        String workItemId = reportIssueAndGetWorkItemId();

        mvc.perform(get("/api/assignments/pending-items"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].workItemId").value(workItemId))
                .andExpect(jsonPath("$[0].part").value("그네 연결부"))
                .andExpect(jsonPath("$[0].observation").value("고정 볼트가 풀려 흔들림"))
                .andExpect(jsonPath("$[0].riskScore").isNumber())
                .andExpect(jsonPath("$[0].priorityGrade").isNumber())
                .andExpect(jsonPath("$[0].assessedAt", not(nullValue())));

        mvc.perform(get("/api/assignments/items/{workItemId}", workItemId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.repairNeeded").value("볼트 조임 및 손상 부품 교체"))
                .andExpect(jsonPath("$.state").value("WAITING_ASSIGNMENT"))
                .andExpect(jsonPath("$.departmentName").doesNotExist());

        mvc.perform(get("/api/assignments/departments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[1].departmentId").value("D-002"))
                .andExpect(jsonPath("$[1].name").value("기구팀"));

        DepartmentSelectionRequest department = new DepartmentSelectionRequest("D-002");
        MvcResult candidates = mvc.perform(post(
                                "/api/assignments/items/{workItemId}/department", workItemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(department)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].workerId", not(nullValue())))
                .andExpect(jsonPath("$[0].name", not(nullValue())))
                .andExpect(jsonPath("$[0].regularDayOff", not(nullValue())))
                .andExpect(jsonPath("$[0].workload").value(0))
                .andReturn();

        JsonNode candidateList = objectMapper.readTree(
                candidates.getResponse().getContentAsByteArray());
        String workerId = candidateList.get(0).get("workerId").asText();

        AssignmentRequest assignment = new AssignmentRequest(workerId);
        mvc.perform(post("/api/assignments/items/{workItemId}/assignee", workItemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(assignment)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workItemId").value(workItemId))
                .andExpect(jsonPath("$.workerId").value(workerId))
                .andExpect(jsonPath("$.assigned").value(true))
                .andExpect(jsonPath("$.state").value("ASSIGNED"));

        mvc.perform(get("/api/assignments/pending-items"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void canChangeDepartmentBeforeAssignment() throws Exception {
        String workItemId = reportIssueAndGetWorkItemId();

        mvc.perform(post("/api/assignments/items/{workItemId}/department", workItemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new DepartmentSelectionRequest("D-001"))))
                .andExpect(status().isOk());

        mvc.perform(post("/api/assignments/items/{workItemId}/department", workItemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(
                                new DepartmentSelectionRequest("D-002"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name", not(nullValue())));

        mvc.perform(get("/api/assignments/items/{workItemId}", workItemId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.departmentName").value("기구팀"));
    }

    private String reportIssueAndGetWorkItemId() throws Exception {
        IssueReportRequest request = new IssueReportRequest("F-001", "R-ASSIGN", List.of(
                new IssueReportRequest.IssueItem(
                        "그네 연결부", "고정 볼트가 풀려 흔들림", Severity.MODERATE,
                        "볼트 조임 및 손상 부품 교체")));

        MvcResult result = mvc.perform(post("/api/inspections/issues")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request)))
                .andExpect(status().isCreated())
                .andReturn();

        String taskId = objectMapper.readTree(result.getResponse().getContentAsByteArray())
                .get("taskId").asText();
        return taskId + "-1";
    }
}
