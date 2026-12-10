package com.team03.domain;

import java.util.Comparator;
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

    // ================= UC04 =================

    /** 배정 대기 목록 정렬: 등급 높은(숫자 작은) 순 → 점수 높은 순 → 산정 일시 이른 순 (명세 4.2). */
    private static final Comparator<WorkItem> PRIORITY =
            Comparator.comparingInt((WorkItem item) -> item.getRisk().getGrade())
                    .thenComparing(item -> item.getRisk().getScore(), Comparator.reverseOrder())
                    .thenComparing(item -> item.getRisk().getAssessedAt());

    /** "T-301-1"처럼 작업 ID + "-" + 항목 번호로 세부 작업을 찾는다. */
    public synchronized WorkItem findWorkItem(String workItemId) {
        MaintenanceTask task = findTaskForWorkItem(workItemId);
        int cut = workItemId.lastIndexOf('-');
        int itemNo;
        try {
            itemNo = Integer.parseInt(workItemId.substring(cut + 1));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Malformed work item id: " + workItemId, e);
        }
        return task.getItem(itemNo);
    }

    /** 세부 작업 ID에서 소속 유지보수 작업을 찾기 */
    public synchronized MaintenanceTask findTaskForWorkItem(String workItemId) {
        Values.text(workItemId, "workItemId");
        int cut = workItemId.lastIndexOf('-');
        if (cut <= 0 || cut == workItemId.length() - 1) {
            throw new IllegalArgumentException("Malformed work item id: " + workItemId);
        }
        return findTask(workItemId.substring(0, cut));
    }

    /** 배정 ID로 그 배정이 속한 세부 작업을 찾는다. */
    public synchronized WorkItem findWorkItemByAssignment(String assignmentId) {
        String id = Values.text(assignmentId, "assignmentId");
        return tasks.values().stream()
                .flatMap(task -> task.items().stream())
                .filter(item -> item.getAssignments().stream()
                        .anyMatch(assignment -> assignment.getAssignmentId().equals(id)))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown assignment: " + id));
    }

    /** 모든 작업의 배정 대기 세부 작업을 우선순위 순으로. 순위가 완전히 같으면 등록 순서를 유지한다. */
    public synchronized List<WorkItem> getPendingItems() {
        return tasks.values().stream()
                .flatMap(task -> task.getPendingItems().stream())
                .sorted(PRIORITY)
                .toList();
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

    /** 배정자가 조회하는 전체 유지보수 작업 기록. */
    public synchronized List<MaintenanceTask> allTasks() {
        return List.copyOf(tasks.values());
    }

    /** 시설 관리자가 자신이 관리·점검한 시설에 대해 조회하는 유지보수 작업 기록. */
    public synchronized List<MaintenanceTask> tasksForManager(String managerId) {
        String id = Values.text(managerId, "managerId");
        return tasks.values().stream()
                .filter(task -> task.origin().manager().managerId().equals(id))
                .toList();
    }

    /** 유지보수 담당자가 현재 또는 과거에 한 번이라도 배정받은 작업 기록. */
    public synchronized List<MaintenanceTask> tasksForWorker(String workerId) {
        String id = Values.text(workerId, "workerId");
        return tasks.values().stream()
                .filter(task -> task.items().stream()
                        .flatMap(item -> item.getAssignments().stream())
                        .anyMatch(assignment -> assignment.getWorker().workerId().equals(id)))
                .toList();
    }

    /** 유지보수 담당자가 현재 처리할 수 있는 활성 배정의 세부 작업 목록. */
    public synchronized List<WorkItem> activeItemsForWorker(String workerId) {
        String id = Values.text(workerId, "workerId");
        return tasks.values().stream()
                .flatMap(task -> task.items().stream())
                .filter(item -> item.getAssignments().stream()
                        .anyMatch(assignment -> assignment.isActive()
                                && assignment.getWorker().workerId().equals(id)))
                .toList();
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
