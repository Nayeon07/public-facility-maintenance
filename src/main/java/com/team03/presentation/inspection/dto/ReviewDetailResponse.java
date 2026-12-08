package com.team03.presentation.inspection.dto;

import com.team03.domain.ItemJudgment;
import com.team03.domain.ReviewDecision;
import com.team03.domain.ReviewResult;
import com.team03.domain.Severity;
import com.team03.domain.TaskState;
import com.team03.domain.WorkItem;
import com.team03.domain.WorkReport;
import com.team03.inspection.ReviewView;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public record ReviewDetailResponse(String taskId, String resultId, List<Item> items,
                                   String reviewId, Instant confirmedAt,
                                   String followUpTaskId) {
    public ReviewDetailResponse {
        items = List.copyOf(items);
    }

    public static ReviewDetailResponse from(ReviewView view) {
        ReviewResult review = view.review().orElse(null);
        Map<Integer, ItemJudgment> judgments = review == null ? Map.of()
                : review.judgments().stream().collect(Collectors.toMap(
                        judgment -> judgment.item().itemNo(), Function.identity()));

        List<Item> items = view.items().stream()
                .map(item -> Item.from(item, view.reports().get(item.itemNo()),
                        judgments.get(item.itemNo())))
                .toList();

        return new ReviewDetailResponse(view.taskId(), view.resultId(), items,
                review == null ? null : review.reviewId(),
                review == null ? null : review.confirmedAt(),
                view.followUpTaskId().orElse(null));
    }

    public record Item(int itemNo, String part, String observation, Severity severity,
                       String repairNeeded, TaskState state, String workContent,
                       LocalDateTime startedAt, LocalDateTime reportedAt,
                       ReviewDecision decision) {
        static Item from(WorkItem item, WorkReport report, ItemJudgment judgment) {
            return new Item(item.itemNo(), item.part(), item.observation(), item.severity(),
                    item.repairNeeded(), item.state(),
                    report == null ? null : report.getContent().orElse(null),
                    report == null ? null : report.getStartedAt(),
                    report == null ? null : report.getReportedAt().orElse(null),
                    judgment == null ? null : judgment.decision());
        }
    }
}
