package com.team03.presentation.inspection.dto;

import com.team03.domain.IssueInput;
import com.team03.domain.Severity;
import java.util.List;

public record IssueReportRequest(String facilityId, String resultId, List<IssueItem> items) {
    public IssueReportRequest {
        items = items == null ? List.of() : List.copyOf(items);
    }

    public List<IssueInput> toInputs() {
        return items.stream().map(IssueItem::toInput).toList();
    }

    public record IssueItem(String part, String observation, Severity severity,
                            String repairNeeded) {
        IssueInput toInput() {
            return new IssueInput(part, observation, severity, repairNeeded);
        }
    }
}
