package com.team03.inspection;

import com.team03.domain.Facility;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

public final class FacilityCatalog {
    private final Map<String, Facility> byId = new LinkedHashMap<>();

    public FacilityCatalog(Collection<Facility> facilities) {
        for (Facility facility : facilities) {
            if (byId.putIfAbsent(facility.facilityId(), facility) != null) {
                throw new IllegalArgumentException("Duplicate facility: " + facility.facilityId());
            }
        }
    }

    public Facility get(String facilityId) {
        Facility facility = byId.get(facilityId);
        if (facility == null) {
            throw new IllegalArgumentException("Unknown facility: " + facilityId);
        }
        return facility;
    }
}
