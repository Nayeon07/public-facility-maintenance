package com.team03.inspection;

import com.team03.domain.ReviewResult;
import com.team03.domain.WorkItem;
import com.team03.domain.WorkReport;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public record ReviewView(String taskId, String resultId, List<WorkItem> items,
                         Map<Integer, WorkReport> reports, Optional<ReviewResult> review,
                         Optional<String> followUpTaskId) {
    public ReviewView {
        items = List.copyOf(items);
        reports = Map.copyOf(reports);
    }
}
