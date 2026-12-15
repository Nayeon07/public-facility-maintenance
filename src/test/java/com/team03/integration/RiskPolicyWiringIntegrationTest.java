package com.team03.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.team03.domain.Severity;
import com.team03.presentation.inspection.dto.IssueReportRequest;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 실제 서버 조립(ApplicationConfig)에 명세의 기본 위험도 정책이 연결돼 있는지 확인한다.
 *
 * <p>단위 테스트는 정책 클래스를 직접 만들어 검증하므로, 조립 코드에서 다른 정책을 끼워도 알아채지 못한다.
 * 이 테스트는 REST로 신고해 산정 결과를 보므로 가중치 변경이나 등급 규칙 교체를 잡아낸다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class RiskPolicyWiringIntegrationTest {

    /** 시연 시설 기준 날짜를 고정한다. F-001(2016-01-01 설치) 12년, F-002(2021-03-15 설치) 7년. */
    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock fixedClock() {
            ZoneId zone = ZoneId.of("Asia/Seoul");
            return Clock.fixed(LocalDateTime.of(2028, 6, 1, 9, 0).atZone(zone).toInstant(), zone);
        }
    }

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;

    @Test
    @DisplayName("명세 사례 A: 중대 · 12년 · 누적 2회 → 100×0.5 + 60×0.3 + 60×0.2 = 80점, 1등급")
    void serverUsesSpecWeights() throws Exception {
        String workItemId = report("F-001", "R-POLICY-A") + "-1";

        JsonNode item = pendingItem(workItemId);
        assertEquals(80, item.get("riskScore").asInt());
        assertEquals(1, item.get("priorityGrade").asInt());
    }

    @Test
    @DisplayName("등급은 점수로만 정한다: 중대 · 7년 · 누적 0회 → 50 + 12 + 0 = 62점, 2등급")
    void serverDecidesGradeByScoreOnly() throws Exception {
        String workItemId = report("F-002", "R-POLICY-G") + "-1";

        JsonNode item = pendingItem(workItemId);
        assertEquals(62, item.get("riskScore").asInt());
        assertEquals(2, item.get("priorityGrade").asInt());
    }

    private String report(String facilityId, String resultId) throws Exception {
        IssueReportRequest request = new IssueReportRequest(facilityId, resultId, List.of(
                new IssueReportRequest.IssueItem(
                        "조명 배선", "피복이 벗겨져 전선이 노출됨", Severity.SEVERE, "손상 배선 교체")));
        byte[] body = mvc.perform(post("/api/inspections/issues")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request)))
                .andExpect(status().is2xxSuccessful())
                .andReturn().getResponse().getContentAsByteArray();
        return objectMapper.readTree(body).get("taskId").asText();
    }

    private JsonNode pendingItem(String workItemId) throws Exception {
        byte[] body = mvc.perform(get("/api/assignments/pending-items"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        for (JsonNode item : objectMapper.readTree(body)) {
            if (workItemId.equals(item.get("workItemId").asText())) {
                return item;
            }
        }
        throw new AssertionError("Pending item not found: " + workItemId);
    }
}
