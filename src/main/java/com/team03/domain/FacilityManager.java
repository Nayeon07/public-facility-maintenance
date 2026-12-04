package com.team03.domain;

public record FacilityManager(String managerId, String name) {
    public FacilityManager {
        Values.text(managerId, "managerId");
        Values.text(name, "name");
    }
}
