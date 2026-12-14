package com.team03.domain;

import java.util.Objects;

/**
 * 기본 위험도 산정 정책: 세 항목의 가중합 (명세 3~4장).
 * 위험도 = 점검 결과 × 0.5 + 노후도 × 0.3 + 유지보수 횟수 × 0.2, 각 항목 0~100점.
 *
 * <p>가중치는 정수 퍼센트(50/30/20)로 들고 정수로만 계산한다.
 * double로 0.3 × 60 같은 계산을 하면 59.99999…가 나와 등급 경계(60)가 틀어질 수 있기 때문이다.
 */
public final class WeightedRiskCriteria implements RiskCriteria {

    private final int inspectionWeight;
    private final int ageWeight;
    private final int countWeight;
    private final int usersWeight;

    /** 가중치는 퍼센트. 세 값의 합이 100이어야 한다. */
    public WeightedRiskCriteria(int inspectionWeight, int ageWeight, int countWeight) {
        this(inspectionWeight, ageWeight, countWeight, 0);
    }

    /** 일일 이용자 수 가중치까지 받는다. 네 값의 합이 100이어야 한다. */
    public WeightedRiskCriteria(int inspectionWeight, int ageWeight, int countWeight, int usersWeight) {
        if (inspectionWeight < 0 || ageWeight < 0 || countWeight < 0 || usersWeight < 0) {
            throw new IllegalArgumentException("weights must not be negative");
        }
        if (inspectionWeight + ageWeight + countWeight + usersWeight != 100) {
            throw new IllegalArgumentException("weights must add up to 100");
        }
        this.inspectionWeight = inspectionWeight;
        this.ageWeight = ageWeight;
        this.countWeight = countWeight;
        this.usersWeight = usersWeight;
    }

    /** 명세 3.2의 기본값 0.5 / 0.3 / 0.2. */
    public static WeightedRiskCriteria defaults() {
        return new WeightedRiskCriteria(50, 30, 20);
    }

    @Override
    public Result evaluate(Severity severity, int age, int count, int dailyUsers) {
        Points points = toPoints(severity, age, count, dailyUsers);
        int score = weightedSum(points);
        return new Result(points, score, decideGrade(score));
    }

    public Points toPoints(Severity severity, int age, int count) {
        Objects.requireNonNull(severity, "severity");
        if (age < 0 || count < 0) {
            throw new IllegalArgumentException("age and count must not be negative");
        }
        return toPoints(severity, age, count, 0);
    }

    public Points toPoints(Severity severity, int age, int count, int dailyUsers) {
        Objects.requireNonNull(severity, "severity");
        if (age < 0 || count < 0 || dailyUsers < 0) {
            throw new IllegalArgumentException("age, count and dailyUsers must not be negative");
        }
        return new Points(inspectionPoints(severity), agePoints(age), countPoints(count),
                usersPoints(dailyUsers));
    }

    /** 가중합을 정수로 반올림한다. 기본 가중치에서는 항상 나누어떨어진다. */
    public int weightedSum(Points points) {
        int sum = inspectionWeight * points.inspection()
                + ageWeight * points.age()
                + countWeight * points.count()
                + usersWeight * points.users();
        return (sum + 50) / 100;
    }

    /** 80↑ 1(긴급), 60↑ 2(높음), 40↑ 3(보통), 그 미만 4(낮음). */
    public int decideGrade(int score) {
        if (score < 0 || score > 100) {
            throw new IllegalArgumentException("score must be between 0 and 100: " + score);
        }
        if (score >= 80) return 1;
        if (score >= 60) return 2;
        if (score >= 40) return 3;
        return 4;
    }

    private static int inspectionPoints(Severity severity) {
        return switch (severity) {
            case MINOR -> 30;
            case MODERATE -> 60;
            case SEVERE -> 100;
        };
    }

    private static int agePoints(int age) {
        if (age < 5) return 20;
        if (age < 10) return 40;
        if (age < 15) return 60;
        if (age < 20) return 80;
        return 100;
    }

    private static int usersPoints(int dailyUsers) {
        if (dailyUsers < 100) return 20;
        if (dailyUsers < 300) return 40;
        if (dailyUsers < 600) return 60;
        if (dailyUsers < 1000) return 80;
        return 100;
    }

    private static int countPoints(int count) {
        if (count == 0) return 0;
        if (count == 1) return 30;
        if (count == 2) return 60;
        return 100;
    }
}
