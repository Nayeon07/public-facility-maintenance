package com.team03.domain;

import java.time.LocalDateTime;
import java.util.Objects;

/** 세부 작업 하나의 위험도 평가 결과. 한 번 만들면 바뀌지 않는다. */
public final class RiskAssessment {
    private final int score;
    private final int grade;
    private final LocalDateTime assessedAt;
    private final int agePoints;
    private final int countPoints;

    RiskAssessment(int score, int grade, LocalDateTime assessedAt, int agePoints, int countPoints) {
        this.score = score;
        this.grade = grade;
        this.assessedAt = Objects.requireNonNull(assessedAt, "assessedAt");
        this.agePoints = agePoints;
        this.countPoints = countPoints;
    }

    public int getScore() { return score; }
    public int getGrade() { return grade; }
    public LocalDateTime getAssessedAt() { return assessedAt; }
    public int getAgePoints() { return agePoints; }
    public int getCountPoints() { return countPoints; }

    @Override
    public String toString() {
        return "RiskAssessment[score=" + score + ", grade=" + grade + ", at=" + assessedAt + "]";
    }
}
