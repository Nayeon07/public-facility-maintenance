package com.team03.presentation.assignment.dto;

import com.team03.domain.MaintenanceWorker;
import java.time.DayOfWeek;

public record CandidateResponse(
        String workerId,
        String name,
        DayOfWeek regularDayOff,
        int workload) {

    public static CandidateResponse from(MaintenanceWorker worker) {
        return new CandidateResponse(
                worker.workerId(), worker.name(), worker.dayOff(), worker.getWorkload());
    }
}
