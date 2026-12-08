package com.team03.presentation.inspection.dto;

import com.team03.domain.InspectionResult;
import com.team03.domain.Verdict;
import java.time.Instant;

public record InspectionResultResponse(String resultId, String facilityId,
                                       Verdict verdict, Instant recordedAt) {
    public static InspectionResultResponse from(InspectionResult result) {
        return new InspectionResultResponse(result.resultId(), result.facility().facilityId(),
                result.verdict(), result.recordedAt());
    }
}
