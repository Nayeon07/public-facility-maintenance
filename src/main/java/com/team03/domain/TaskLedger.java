package com.team03.domain;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

public final class TaskLedger {
    private record Registration(InspectionResult result, List<IssueInput> issues,
                                Optional<MaintenanceTask> initialTask) {}

    private final Map<String, Registration> registrations = new HashMap<>();
    private final Map<String, MaintenanceTask> tasks = new LinkedHashMap<>();
    private final Map<String, String> followUpByReview = new HashMap<>();
    private final Map<String, Object> pendingEvaluation = new HashMap<>();

    public synchronized InspectionResult registerNormal(InspectionResult result) {
        if (result.verdict() != Verdict.NORMAL) {
            throw new IllegalArgumentException("A normal registration needs a normal result");
        }
        Registration existing = sameSubmission(result, List.of());
        if (existing != null) {
            return existing.result();
        }
        registrations.put(result.resultId(), new Registration(result, List.of(), Optional.empty()));
        return result;
    }

    public synchronized MaintenanceTask registerInitial(InspectionResult origin, List<IssueInput> items) {
        List<IssueInput> issues = List.copyOf(items);
        if (issues.isEmpty()) {
            throw new IllegalArgumentException("An issue report needs at least one item");
        }
        Registration existing = sameSubmission(origin, issues);
        if (existing != null) {
            return existing.initialTask().orElseThrow();
        }

        MaintenanceTask task = newTask(TaskKind.INITIAL, origin);
        issues.forEach(task::addInitial);
        registrations.put(origin.resultId(), new Registration(origin, issues, Optional.of(task)));
        addTask(task);
        return task;
    }

    private Registration sameSubmission(InspectionResult result, List<IssueInput> issues) {
        Registration existing = registrations.get(result.resultId());
        if (existing == null) {
            return null;
        }
        InspectionResult first = existing.result();
        if (!first.facility().facilityId().equals(result.facility().facilityId())
                || !first.manager().managerId().equals(result.manager().managerId())
                || first.verdict() != result.verdict() || !existing.issues().equals(issues)) {
            throw new IllegalStateException("Result ID already used for a different submission");
        }
        return existing;
    }

    private MaintenanceTask newTask(TaskKind kind, InspectionResult origin) {
        return new MaintenanceTask("T-" + UUID.randomUUID(), kind, origin);
    }

    private void addTask(MaintenanceTask task) {
        tasks.put(task.taskId(), task);
        pendingEvaluation.put(task.taskId(), new Object());
    }

    public synchronized Optional<String> registerFollowUp(ReviewResult review) {
        MaintenanceTask reviewedTask = review.reviewedTask();
        if (tasks.get(reviewedTask.taskId()) != reviewedTask) {
            throw new IllegalArgumentException("The reviewed task is not registered in this ledger");
        }
        Optional<ReviewResult> confirmed = reviewedTask.review();
        if (confirmed.isPresent()) {
            if (!confirmed.get().equals(review)) {
                throw new IllegalStateException("The task already has a different confirmed review");
            }
            return followUpTaskId(review);
        }
        List<ItemJudgment> failed = review.failedItems();
        if (failed.isEmpty()) {
            reviewedTask.complete(review);
            return Optional.empty();
        }
        MaintenanceTask followUp = newTask(TaskKind.FOLLOW_UP, reviewedTask.origin());
        for (ItemJudgment judgment : failed) {
            followUp.addFollowUp(judgment.item().part(), judgment.followUpInput());
        }
        reviewedTask.complete(review);
        addTask(followUp);
        followUpByReview.put(review.reviewId(), followUp.taskId());
        return Optional.of(followUp.taskId());
    }

    public synchronized Optional<String> followUpTaskId(ReviewResult review) {
        return Optional.ofNullable(followUpByReview.get(review.reviewId()));
    }

    public synchronized MaintenanceTask findTask(String taskId) {
        MaintenanceTask task = tasks.get(taskId);
        if (task == null) {
            throw new IllegalArgumentException("Unknown task: " + taskId);
        }
        return task;
    }

    public synchronized List<MaintenanceTask> tasksForResult(String resultId) {
        return tasks.values().stream()
                .filter(task -> task.origin().resultId().equals(resultId))
                .toList();
    }

    public synchronized List<MaintenanceTask> pendingReviews(String managerId) {
        return tasks.values().stream()
                .filter(task -> task.origin().manager().managerId().equals(managerId))
                .filter(task -> task.state() == TaskState.PENDING_REVIEW)
                .toList();
    }

    public synchronized void receiveCompletion(String taskId, int itemNo, CompletionReport report) {
        findTask(taskId).recordCompletion(itemNo, report);
    }

    public void sendPendingEvaluation(String taskId, Consumer<String> send) {
        Object ticket;
        synchronized (this) {
            ticket = pendingEvaluation.get(taskId);
        }
        if (ticket == null) {
            return;
        }
        synchronized (ticket) {
            synchronized (this) {
                if (pendingEvaluation.get(taskId) != ticket) {
                    return;
                }
            }
            send.accept(taskId);
            synchronized (this) {
                pendingEvaluation.remove(taskId, ticket);
            }
        }
    }
}
