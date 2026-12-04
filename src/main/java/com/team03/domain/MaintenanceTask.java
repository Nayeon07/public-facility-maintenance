package com.team03.domain;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class MaintenanceTask {
    private final String taskId;
    private final TaskKind kind;
    private final InspectionResult origin;
    private final List<WorkItem> items = new ArrayList<>();
    private final Map<Integer, CompletionReport> completionReports = new LinkedHashMap<>();
    private ReviewResult review;

    MaintenanceTask(String taskId, TaskKind kind, InspectionResult origin) {
        this.taskId = Values.text(taskId, "taskId");
        this.kind = Objects.requireNonNull(kind, "kind");
        this.origin = Objects.requireNonNull(origin, "origin");
        if (origin.verdict() != Verdict.ISSUE) {
            throw new IllegalArgumentException("A normal inspection cannot generate a task");
        }
    }

    public String taskId() { return taskId; }
    public TaskKind kind() { return kind; }
    public InspectionResult origin() { return origin; }

    public synchronized List<WorkItem> items() {
        return List.copyOf(items);
    }

    public synchronized Optional<ReviewResult> review() {
        return Optional.ofNullable(review);
    }

    public synchronized Map<Integer, CompletionReport> completionReports() {
        return Map.copyOf(completionReports);
    }

    public synchronized TaskState state() {
        return items.stream().map(WorkItem::state)
                .min(Comparator.naturalOrder()).orElse(TaskState.CREATED);
    }

    public synchronized WorkItem getItem(int itemNo) {
        if (itemNo < 1 || itemNo > items.size()) {
            throw new IllegalArgumentException("Unknown item " + itemNo + " in task " + taskId);
        }
        return items.get(itemNo - 1);
    }

    synchronized WorkItem addInitial(IssueInput input) {
        if (kind != TaskKind.INITIAL) {
            throw new IllegalStateException("Initial items require an initial task");
        }
        return addItem(input.part(), input.observation(), input.severity(), input.repairNeeded());
    }

    synchronized WorkItem addFollowUp(String part, RepairInput input) {
        if (kind != TaskKind.FOLLOW_UP) {
            throw new IllegalStateException("Follow-up items require a follow-up task");
        }
        return addItem(part, input.observation(), input.severity(), input.repairNeeded());
    }

    private WorkItem addItem(String part, String observation, Severity severity, String repairNeeded) {
        if (!completionReports.isEmpty()) {
            throw new IllegalStateException("Repair items cannot be added after reporting has begun");
        }
        WorkItem item = new WorkItem(taskId, items.size() + 1, part, observation, severity, repairNeeded);
        items.add(item);
        return item;
    }

    // ================= UC04 =================

    /**
     * 시설의 노후도와 누적 횟수를 한 번만 구해 아직 평가하지 않은 세부 작업마다 넘긴다.
     * 이미 평가한 항목은 건너뛰므로 두 번 불려도 결과가 같다.
     */
    public synchronized void evaluateRisk(LocalDateTime now, RiskCriteria criteria) {
        Objects.requireNonNull(now, "now");
        Objects.requireNonNull(criteria, "criteria");
        Facility facility = origin.facility();
        int age = facility.getAge(now.toLocalDate());
        int count = facility.getMaintenanceCount();
        for (WorkItem item : items) {
            if (item.state() == TaskState.CREATED) {
                item.evaluateRisk(age, count, criteria, now);
            }
        }
    }

    public synchronized List<WorkItem> getPendingItems() {
        return items.stream().filter(WorkItem::isPending).toList();
    }

    synchronized void recordCompletion(int itemNo, CompletionReport report) {
        WorkItem item = getItem(itemNo);
        Objects.requireNonNull(report, "report");
        CompletionReport previous = completionReports.putIfAbsent(itemNo, report);
        if (previous == null) {
            item.markReported();
        } else if (!previous.equals(report)) {
            throw new IllegalStateException("A different completion report already exists for item " + itemNo);
        }
    }

    synchronized void complete(ReviewResult confirmed) {
        Objects.requireNonNull(confirmed, "confirmed");
        if (confirmed.reviewedTask() != this) {
            throw new IllegalArgumentException("Review targets a different task");
        }
        if (review != null || state() != TaskState.PENDING_REVIEW) {
            throw new IllegalStateException("Task must be pending review: " + taskId);
        }
        for (WorkItem item : items) {
            item.complete();
        }
        review = confirmed;
    }
}
