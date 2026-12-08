package com.team03.domain;

import java.time.Instant;
import java.util.Objects;

public record InspectionResult(String resultId, Facility facility, FacilityManager manager,
                               Verdict verdict, Instant recordedAt) {
    public InspectionResult {
        Values.text(resultId, "resultId");
        Objects.requireNonNull(facility, "facility");
        Objects.requireNonNull(manager, "manager");
        Objects.requireNonNull(verdict, "verdict");
        Objects.requireNonNull(recordedAt, "recordedAt");
    }
}
