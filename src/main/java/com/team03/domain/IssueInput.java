package com.team03.domain;

import java.util.Objects;

public record IssueInput(String part, String observation, Severity severity, String repairNeeded) {
    public IssueInput {
        Values.text(part, "part");
        Values.text(observation, "observation");
        Objects.requireNonNull(severity, "severity");
        Values.text(repairNeeded, "repairNeeded");
    }
}
