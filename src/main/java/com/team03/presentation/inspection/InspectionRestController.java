package com.team03.presentation.inspection;

import com.team03.inspection.InspectionController;
import com.team03.presentation.common.dto.TaskRecordResponse;
import com.team03.presentation.inspection.dto.InspectionResultResponse;
import com.team03.presentation.inspection.dto.IssueReportRequest;
import com.team03.presentation.inspection.dto.NormalInspectionRequest;
import com.team03.presentation.inspection.dto.PendingReviewResponse;
import com.team03.presentation.inspection.dto.ReviewConfirmationRequest;
import com.team03.presentation.inspection.dto.ReviewDetailResponse;
import com.team03.presentation.inspection.dto.ReviewOutcomeResponse;
import com.team03.presentation.inspection.dto.SubmissionResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/inspections")
public class InspectionRestController {
    private final InspectionController inspection;

    public InspectionRestController(InspectionController inspection) {
        this.inspection = inspection;
    }

    @PostMapping("/normal")
    @ResponseStatus(HttpStatus.CREATED)
    InspectionResultResponse recordNormal(@Valid @RequestBody NormalInspectionRequest request) {
        return InspectionResultResponse.from(
                inspection.recordNormal(request.facilityId(), request.resultId()));
    }

    @PostMapping("/issues")
    @ResponseStatus(HttpStatus.CREATED)
    SubmissionResponse reportIssues(@Valid @RequestBody IssueReportRequest request) {
        return SubmissionResponse.from(inspection.reportIssues(
                request.facilityId(), request.resultId(), request.toInputs()));
    }

    @GetMapping("/reviews")
    List<PendingReviewResponse> listPendingReviews() {
        return inspection.listPendingReviews().stream()
                .map(PendingReviewResponse::from)
                .toList();
    }

    @GetMapping("/maintenance-records")
    List<TaskRecordResponse> listMaintenanceRecords() {
        return inspection.listMaintenanceRecords().stream()
                .map(TaskRecordResponse::from)
                .toList();
    }

    @GetMapping("/reviews/{taskId}")
    ReviewDetailResponse openReview(@PathVariable String taskId) {
        return ReviewDetailResponse.from(inspection.openReview(taskId));
    }

    @PostMapping("/reviews/{taskId}")
    ReviewOutcomeResponse confirmReview(@PathVariable String taskId,
                                        @Valid @RequestBody ReviewConfirmationRequest request) {
        return ReviewOutcomeResponse.from(
                inspection.confirmReview(taskId, request.toInputs()));
    }
}
