package com.team03.inspection;

import com.team03.domain.CompletionReport;
import com.team03.domain.ReviewResult;
import com.team03.domain.WorkItem;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public record ReviewView(String taskId, String resultId, List<WorkItem> items,
                         Map<Integer, CompletionReport> reports, Optional<ReviewResult> review,
                         Optional<String> followUpTaskId) {
    public ReviewView {
        items = List.copyOf(items);
        reports = Map.copyOf(reports);
    }
}
