package com.team03.assignment;

import com.team03.domain.RiskCriteria;
import com.team03.domain.Severity;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SevereFirstRiskCriteriaTest {
    private final RiskCriteria base = RiskCriteria.defaults();
    private final RiskCriteria policy = new SevereFirstRiskCriteria(base);

    @Test
    void severeDefectIsAlwaysUrgentButKeepsItsScore() {
        // 기본 정책: 중대 + 신설(1년) + 이력 없음 = 100×0.5 + 20×0.3 + 0 = 56점 → 3등급
        RiskCriteria.Result standard = base.evaluate(Severity.SEVERE, 1, 0, 0);
        assertEquals(56, standard.score());
        assertEquals(3, standard.grade());

        RiskCriteria.Result result = policy.evaluate(Severity.SEVERE, 1, 0, 0);
        assertEquals(56, result.score());
        assertEquals(1, result.grade());
    }

    @Test
    void otherSeveritiesFollowTheBasePolicy() {
        assertEquals(base.evaluate(Severity.MODERATE, 12, 2, 0), policy.evaluate(Severity.MODERATE, 12, 2, 0));
        assertEquals(base.evaluate(Severity.MINOR, 3, 0, 0), policy.evaluate(Severity.MINOR, 3, 0, 0));
    }
}
