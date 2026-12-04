package com.team03.domain;

import java.util.Objects;

public final class WorkItem {
    private final int itemNo;
    private final String part;
    private final String observation;
    private final Severity severity;
    private final String repairNeeded;
    private volatile TaskState state = TaskState.CREATED;

    WorkItem(int itemNo, String part, String observation, Severity severity, String repairNeeded) {
        if (itemNo < 1) {
            throw new IllegalArgumentException("itemNo must be positive");
        }
        this.itemNo = itemNo;
        this.part = Values.text(part, "part");
        this.observation = Values.text(observation, "observation");
        this.severity = Objects.requireNonNull(severity, "severity");
        this.repairNeeded = Values.text(repairNeeded, "repairNeeded");
    }

    public int itemNo() { return itemNo; }
    public String part() { return part; }
    public String observation() { return observation; }
    public Severity severity() { return severity; }
    public String repairNeeded() { return repairNeeded; }
    public TaskState state() { return state; }

    void markReported() {
        state = TaskState.PENDING_REVIEW;
    }

    void complete() {
        state = TaskState.COMPLETED;
    }
}
