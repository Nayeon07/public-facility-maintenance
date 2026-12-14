package com.team03.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RiskCriteriaTest {
    private final WeightedRiskCriteria criteria = WeightedRiskCriteria.defaults();

    @ParameterizedTest(name = "경과 {0}년 → {1}점")
    @CsvSource({"0,20", "4,20", "5,40", "9,40", "10,60", "14,60", "15,80", "19,80", "20,100", "45,100"})
    void agePointBoundaries(int age, int expected) {
        assertEquals(expected, criteria.toPoints(Severity.MINOR, age, 0).age());
    }

    @ParameterizedTest(name = "누적 {0}회 → {1}점")
    @CsvSource({"0,0", "1,30", "2,60", "3,100", "10,100"})
    void countPoints(int count, int expected) {
        assertEquals(expected, criteria.toPoints(Severity.MINOR, 0, count).count());
    }

    @ParameterizedTest(name = "{0} → {1}점")
    @CsvSource({"MINOR,30", "MODERATE,60", "SEVERE,100"})
    void inspectionPoints(Severity severity, int expected) {
        assertEquals(expected, criteria.toPoints(severity, 0, 0).inspection());
    }

    @Test
    @DisplayName("명세 3.3 사례 A: 심각 · 12년 · 2회 = 50 + 18 + 12 = 80")
    void specExampleA() {
        assertEquals(80, criteria.weightedSum(criteria.toPoints(Severity.SEVERE, 12, 2)));
    }

    @Test
    @DisplayName("명세 3.3 사례 B: 경미 · 3년 · 0회 = 15 + 6 + 0 = 21")
    void specExampleB() {
        assertEquals(21, criteria.weightedSum(criteria.toPoints(Severity.MINOR, 3, 0)));
    }

    @Test
    @DisplayName("기본 가중치에서 모든 점수 조합이 정확한 정수로 나온다 (실수 오차 없음)")
    void everyCombinationIsExact() {
        int[] inspection = {30, 60, 100};
        int[] age = {20, 40, 60, 80, 100};
        int[] count = {0, 30, 60, 100};
        for (int i : inspection) {
            for (int a : age) {
                for (int c : count) {
                    int expected = (50 * i + 30 * a + 20 * c) / 100;
                    assertEquals(0, (50 * i + 30 * a + 20 * c) % 100);
                    assertEquals(expected, criteria.weightedSum(new RiskCriteria.Points(i, a, c)));
                }
            }
        }
    }

    @ParameterizedTest(name = "{0}점 → {1}등급")
    @CsvSource({"100,1", "80,1", "79,2", "60,2", "59,3", "40,3", "39,4", "0,4"})
    void gradeBoundaries(int score, int grade) {
        assertEquals(grade, criteria.decideGrade(score));
    }

    @ParameterizedTest(name = "일일 이용자 {0}명 → {1}점")
    @CsvSource({"0,20", "99,20", "100,40", "299,40", "300,60", "599,60", "600,80", "999,80", "1000,100"})
    void usersPoints(int users, int expected) {
        assertEquals(expected, criteria.toPoints(Severity.MINOR, 0, 0, users).users());
    }

    @Test
    @DisplayName("기본 가중치는 이용자 수를 반영하지 않고, 가중치를 주면 반영한다")
    void usersWeight() {
        assertEquals(80, criteria.evaluate(Severity.SEVERE, 12, 2, 5000).score());
        // 40/30/20/10: 100×0.4 + 60×0.3 + 60×0.2 + 100×0.1 = 40 + 18 + 12 + 10 = 80
        WeightedRiskCriteria withUsers = new WeightedRiskCriteria(40, 30, 20, 10);
        assertEquals(80, withUsers.evaluate(Severity.SEVERE, 12, 2, 5000).score());
        // 이용자가 적으면 낮아진다: 40 + 18 + 12 + 2 = 72
        assertEquals(72, withUsers.evaluate(Severity.SEVERE, 12, 2, 10).score());
    }

    @Test
    void weightsMustAddUpTo100() {
        assertThrows(IllegalArgumentException.class, () -> new WeightedRiskCriteria(50, 30, 30));
        assertThrows(IllegalArgumentException.class, () -> new WeightedRiskCriteria(110, -10, 0));
    }

    @Test
    void rejectsOutOfRangeInput() {
        assertThrows(IllegalArgumentException.class, () -> criteria.toPoints(Severity.MINOR, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> criteria.decideGrade(101));
    }
}
