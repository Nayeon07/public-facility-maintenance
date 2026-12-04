package com.team03.domain;

import java.time.Instant;

public record Facility(String facilityId, String name) {
    public Facility {
        Values.text(facilityId, "facilityId");
        Values.text(name, "name");
    }

    public InspectionResult recordResult(String resultId, FacilityManager manager,
                                         Verdict verdict, Instant at) {
        return new InspectionResult(resultId, this, manager, verdict, at);
    }
}
