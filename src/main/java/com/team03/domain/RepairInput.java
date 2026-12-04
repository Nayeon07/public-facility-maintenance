package com.team03.domain;

import java.util.Objects;

public record RepairInput(String observation, Severity severity, String repairNeeded) {
    public RepairInput {
        Values.text(observation, "observation");
        Objects.requireNonNull(severity, "severity");
        Values.text(repairNeeded, "repairNeeded");
    }
}
