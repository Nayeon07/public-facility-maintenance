package com.team03.assignment;

import com.team03.domain.RiskCriteria;
import com.team03.domain.Severity;

import java.util.Objects;

/**
 * 실험용 대체 정책: 중대(SEVERE) 결함은 점수와 관계없이 1등급(긴급)으로 올린다.
 * 점수 계산은 감싼 정책에 맡기고 등급만 바꾼다 (Decorator).
 */
public final class SevereFirstRiskCriteria implements RiskCriteria {
    private final RiskCriteria base;

    public SevereFirstRiskCriteria(RiskCriteria base) {
        this.base = Objects.requireNonNull(base, "base");
    }

    @Override
    public Result evaluate(Severity severity, int age, int count, int dailyUsers) {
        Result result = base.evaluate(severity, age, count, dailyUsers);
        if (severity == Severity.SEVERE) {
            return new Result(result.points(), result.score(), 1);
        }
        return result;
    }
}
