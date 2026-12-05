package com.team03.domain;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

/**
 * 유지보수 작업의 시작과 완료 보고를 나타내며, 작업 시작 시 생성되고 완료 보고 시 처리 내용과 보고 일시가 채워진다.
 */
public final class WorkReport {
    private String content;
    private final LocalDateTime startedAt;
    private LocalDateTime reportedAt;

    WorkReport(LocalDateTime startedAt) {
        this.startedAt = Objects.requireNonNull(startedAt, "startedAt");
    }

    public synchronized Optional<String> getContent() {
        return Optional.ofNullable(content);
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public synchronized Optional<LocalDateTime> getReportedAt() {
        return Optional.ofNullable(reportedAt);
    }

    public synchronized boolean isCompleted() {
        return reportedAt != null;
    }

    //처리 내용과 완료 보고 일시 기록
    public synchronized void complete(String content, LocalDateTime now) {
        String validatedContent = Values.text(content, "content");
        Objects.requireNonNull(now, "now");
        if (reportedAt != null) {
            throw new IllegalStateException("The work report has already been completed");
        }
        if (now.isBefore(startedAt)) {
            throw new IllegalArgumentException("reportedAt must not be before startedAt");
        }
        this.content = validatedContent;
        this.reportedAt = now;
    }
}
