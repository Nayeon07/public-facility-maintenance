package com.team03.domain;

/**
 * 위험도 산정 정책 (Strategy).
 * 세부 작업은 이 인터페이스만 알고, 어떤 정책을 쓸지는 조립 코드가 정한다.
 */
public interface RiskCriteria {

    /** 각 항목을 0~100점으로 바꾼 값. */
    record Points(int inspection, int age, int count, int users) {
        /** 이용자 수 항목이 없던 기존 호출용. */
        public Points(int inspection, int age, int count) {
            this(inspection, age, count, 0);
        }
    }

    /** 산정 결과: 항목별 점수, 위험도 점수(0~100), 등급(1 긴급 ~ 4 낮음). */
    record Result(Points points, int score, int grade) {}

    Result evaluate(Severity severity, int age, int count, int dailyUsers);

    /** 명세 3.2의 기본 정책: 0.5 / 0.3 / 0.2 가중합. */
    static RiskCriteria defaults() {
        return WeightedRiskCriteria.defaults();
    }
}
