package com.team03.presentation.common;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.team03.assignment.AssignController;
import com.team03.domain.IssueInput;
import com.team03.domain.MaintenanceWorker;
import com.team03.domain.Severity;
import com.team03.inspection.InspectionController;
import com.team03.inspection.SubmissionOutcome;
import com.team03.presentation.inspection.dto.NormalInspectionRequest;
import com.team03.presentation.maintenance.dto.WorkerRequest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ApiExceptionHandlerTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private InspectionController inspection;
    @Autowired private AssignController assignment;

    @Test
    void returnsBadRequestWithValidationDetails() throws Exception {
        Map<String, Object> invalid = Map.of(
                "facilityId", " ",
                "resultId", "",
                "items", java.util.List.of());

        mvc.perform(post("/api/inspections/issues")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.path").value("/api/inspections/issues"))
                .andExpect(jsonPath("$.timestamp", not(nullValue())))
                .andExpect(jsonPath("$.violations.facilityId", not(nullValue())))
                .andExpect(jsonPath("$.violations.resultId", not(nullValue())))
                .andExpect(jsonPath("$.violations.items", not(nullValue())));
    }

    @Test
    void returnsBadRequestForMalformedEnum() throws Exception {
        String invalidJson = """
                {
                  "facilityId": "F-001",
                  "resultId": "R-BAD-ENUM",
                  "items": [{
                    "part": "그네 연결부",
                    "observation": "볼트 풀림",
                    "severity": "UNKNOWN",
                    "repairNeeded": "볼트 교체"
                  }]
                }
                """;

        mvc.perform(post("/api/inspections/issues")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("JSON 요청 형식이 올바르지 않습니다"));
    }

    @Test
    void returnsConflictWhenResultIdIsReusedForDifferentSubmission() throws Exception {
        NormalInspectionRequest first = new NormalInspectionRequest("F-001", "R-DUPLICATE");
        NormalInspectionRequest second = new NormalInspectionRequest("F-002", "R-DUPLICATE");

        mvc.perform(post("/api/inspections/normal")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(first)))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/inspections/normal")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(second)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message", not(nullValue())));
    }

    @Test
    void returnsForbiddenWhenAnotherWorkerStartsAssignedItem() throws Exception {
        SubmissionOutcome submitted = inspection.reportIssues(
                "F-001", "R-FORBIDDEN", List.of(new IssueInput(
                        "그네 연결부", "볼트 풀림", Severity.MODERATE, "볼트 교체")));
        String workItemId = submitted.taskId() + "-1";
        MaintenanceWorker assigned = assignment.chooseDepartment(workItemId, "D-002").get(0);
        assertTrue(assignment.assignItem(workItemId, assigned.workerId()));

        WorkerRequest intruder = new WorkerRequest("W-NOT-ASSIGNED");
        mvc.perform(post("/api/maintenance/items/{workItemId}/start", workItemId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(intruder)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.path")
                        .value("/api/maintenance/items/" + workItemId + "/start"));
    }
}
