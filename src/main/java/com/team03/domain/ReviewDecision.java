package com.team03.domain;

public enum ReviewDecision {
    PASS, NON_PASS;

    void validateFollowUp(RepairInput input) {
        if (this == NON_PASS && input == null) {
            throw new IllegalArgumentException("A Non-Pass judgment needs new repair details");
        }
        if (this == PASS && input != null) {
            throw new IllegalArgumentException("A Pass judgment cannot request further repair");
        }
    }
}
