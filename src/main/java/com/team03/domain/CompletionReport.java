package com.team03.domain;

import java.time.Instant;
import java.util.Objects;

public record CompletionReport(String content, Instant reportedAt) {
    public CompletionReport {
        Values.text(content, "content");
        Objects.requireNonNull(reportedAt, "reportedAt");
    }
}
