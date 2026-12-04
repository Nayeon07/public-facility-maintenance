package com.team03.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** 유지보수 담당자. 받은 배정을 양방향으로 안다 (MaintenanceWorker ↔ Assignment). */
public final class MaintenanceWorker {
    /** R1: 진행 중 배정이 이 수 이상이면 후보에서 뺀다. */
    public static final int MAX_ACTIVE_ASSIGNMENTS = 3;

    private final String workerId;
    private final String name;
    private final DayOfWeek dayOff;
    private final List<Assignment> assignments = new ArrayList<>();

    public MaintenanceWorker(String workerId, String name, DayOfWeek dayOff) {
        this.workerId = Values.text(workerId, "workerId");
        this.name = Values.text(name, "name");
        this.dayOff = Objects.requireNonNull(dayOff, "dayOff");
    }

    public String workerId() { return workerId; }
    public String name() { return name; }
    public DayOfWeek dayOff() { return dayOff; }

    /** 제외 조건 R1 · R2 · R4에 하나도 걸리지 않으면 true. R3(부서)는 부서 안에서만 찾으므로 자동 충족. */
    public synchronized boolean isEligible(LocalDate today) {
        Objects.requireNonNull(today, "today");
        return !hasFullWorkload() && !rejectedPersonallyOn(today) && !isDayOff(today);
    }

    /** 진행 중 배정 수. 후보 정렬 기준이자 R1의 기준. */
    public synchronized int getWorkload() {
        return (int) assignments.stream().filter(Assignment::isActive).count();
    }

    /** WorkItem.assign()이 배정을 만든 직후 부른다. 반대쪽 끝(Assignment.worker)과 같은 사람이어야 한다. */
    synchronized void addAssignment(Assignment assignment) {
        Objects.requireNonNull(assignment, "assignment");
        if (assignment.getWorker() != this) {
            throw new IllegalArgumentException("The assignment belongs to another worker");
        }
        if (!assignments.contains(assignment)) {
            assignments.add(assignment);
        }
    }

    public synchronized List<Assignment> getAssignments() {
        return List.copyOf(assignments);
    }

    // R1
    private boolean hasFullWorkload() {
        return getWorkload() >= MAX_ACTIVE_ASSIGNMENTS;
    }

    // R2
    private boolean rejectedPersonallyOn(LocalDate today) {
        return assignments.stream().anyMatch(a -> a.isPersonalRejectedOn(today));
    }

    // R4
    private boolean isDayOff(LocalDate today) {
        return today.getDayOfWeek() == dayOff;
    }

    @Override
    public String toString() {
        return "MaintenanceWorker[" + workerId + ", " + name + "]";
    }
}
