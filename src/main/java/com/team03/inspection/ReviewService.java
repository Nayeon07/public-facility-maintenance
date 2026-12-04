package com.team03.inspection;

import com.team03.domain.FacilityManager;
import com.team03.domain.ItemJudgment;
import com.team03.domain.JudgmentInput;
import com.team03.domain.MaintenanceTask;
import com.team03.domain.ReviewResult;
import com.team03.domain.TaskLedger;
import com.team03.domain.TaskState;
import com.team03.domain.WorkItem;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

final class ReviewService {
    private final TaskLedger ledger;
    private final FacilityManager manager;
    private final Clock clock;

    ReviewService(TaskLedger ledger, FacilityManager manager, Clock clock) {
        this.ledger = ledger;
        this.manager = manager;
        this.clock = clock;
    }

    List<MaintenanceTask> listPendingReviews() {
        return ledger.pendingReviews(manager.managerId());
    }

    ReviewView openReview(String taskId) {
        synchronized (ledger) {
            MaintenanceTask task = ownedTask(taskId);
            Optional<ReviewResult> review = task.review();
            if (review.isEmpty()) {
                requireAllReports(task);
            }
            return new ReviewView(task.taskId(), task.origin().resultId(), task.items(),
                    task.completionReports(), review, review.flatMap(ledger::followUpTaskId));
        }
    }

    ReviewOutcome confirmOnce(String taskId, List<JudgmentInput> inputs) {
        synchronized (ledger) {
            MaintenanceTask task = ownedTask(taskId);
            List<ItemJudgment> judgments = matchItems(task, inputs);
            Optional<ReviewResult> previous = task.review();
            if (previous.isPresent()) {
                ReviewResult review = previous.get();
                if (!review.judgments().equals(judgments)) {
                    throw new IllegalStateException("The task was confirmed with different judgments");
                }
                return new ReviewOutcome(review.reviewId(), ledger.followUpTaskId(review));
            }
            requireAllReports(task);
            ReviewResult review = new ReviewResult("V-" + UUID.randomUUID(), task, manager,
                    clock.instant(), judgments);
            return new ReviewOutcome(review.reviewId(), ledger.registerFollowUp(review));
        }
    }

    private MaintenanceTask ownedTask(String taskId) {
        MaintenanceTask task = ledger.findTask(taskId);
        if (!task.origin().manager().managerId().equals(manager.managerId())) {
            throw new SecurityException("Only the original inspector may review this task");
        }
        return task;
    }

    private static void requireAllReports(MaintenanceTask task) {
        if (task.state() != TaskState.PENDING_REVIEW) {
            throw new IllegalStateException("Every item must have a final completion report");
        }
    }

    private static List<ItemJudgment> matchItems(MaintenanceTask task, List<JudgmentInput> inputs) {
        Map<Integer, JudgmentInput> byItem = new HashMap<>();
        for (JudgmentInput input : List.copyOf(inputs)) {
            if (byItem.putIfAbsent(input.itemNo(), input) != null) {
                throw new IllegalArgumentException("Duplicate item number: " + input.itemNo());
            }
        }
        List<WorkItem> items = task.items();
        if (byItem.size() != items.size()) {
            throw new IllegalArgumentException("Provide exactly one judgment for each item");
        }
        List<ItemJudgment> judgments = new ArrayList<>();
        for (WorkItem item : items) {
            JudgmentInput input = byItem.get(item.itemNo());
            if (input == null) {
                throw new IllegalArgumentException("Missing judgment for item " + item.itemNo());
            }
            judgments.add(new ItemJudgment(item, input.decision(), input.followUpInput()));
        }
        return judgments;
    }
}
