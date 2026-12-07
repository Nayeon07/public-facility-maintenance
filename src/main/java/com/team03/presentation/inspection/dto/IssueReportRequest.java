package com.team03.presentation.inspection.dto;

import com.team03.domain.IssueInput;
import com.team03.domain.Severity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record IssueReportRequest(
        @NotBlank(message = "시설 ID는 필수입니다") String facilityId,
        @NotBlank(message = "점검 결과 ID는 필수입니다") String resultId,
        @NotEmpty(message = "문제 항목은 한 건 이상 필요합니다")
        List<@Valid IssueItem> items) {
    public IssueReportRequest {
        items = items == null ? List.of() : List.copyOf(items);
    }

    public List<IssueInput> toInputs() {
        return items.stream().map(IssueItem::toInput).toList();
    }

    public record IssueItem(
            @NotBlank(message = "발견 부분은 필수입니다") String part,
            @NotBlank(message = "관찰한 문제는 필수입니다") String observation,
            @NotNull(message = "손상 정도는 필수입니다") Severity severity,
            @NotBlank(message = "보수 필요 내용은 필수입니다") String repairNeeded) {
        IssueInput toInput() {
            return new IssueInput(part, observation, severity, repairNeeded);
        }
    }
}
