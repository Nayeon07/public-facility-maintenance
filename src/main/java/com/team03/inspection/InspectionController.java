package com.team03.inspection;

import com.team03.domain.Facility;
import com.team03.domain.FacilityManager;
import com.team03.domain.InspectionResult;
import com.team03.domain.IssueInput;
import com.team03.domain.JudgmentInput;
import com.team03.domain.MaintenanceTask;
import com.team03.domain.TaskLedger;
import com.team03.domain.Verdict;

import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

public final class InspectionController {
    private final FacilityManager manager;
    private final FacilityCatalog catalog;
    private final TaskLedger ledger;
    private final RiskEvaluation riskEvaluation;
    private final ReviewService reviews;
    private final Clock clock;

    public InspectionController(FacilityManager currentManager, Collection<Facility> facilities,
                                TaskLedger ledger, RiskEvaluation riskEvaluation, Clock clock) {
        this.manager = Objects.requireNonNull(currentManager, "currentManager");
        this.catalog = new FacilityCatalog(facilities);
        this.ledger = Objects.requireNonNull(ledger, "ledger");
        this.riskEvaluation = Objects.requireNonNull(riskEvaluation, "riskEvaluation");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.reviews = new ReviewService(ledger, manager, clock);
    }

    public InspectionController(FacilityManager currentManager, Collection<Facility> facilities,
                                TaskLedger ledger, RiskEvaluation riskEvaluation) {
        this(currentManager, facilities, ledger, riskEvaluation, Clock.systemUTC());
    }

    public Facility selectFacility(String facilityId) {
        return catalog.get(facilityId);
    }

    public InspectionResult recordNormal(String facilityId, String resultId) {
        Facility facility = selectFacility(facilityId);
        return ledger.registerNormal(facility.recordResult(resultId, manager, Verdict.NORMAL, clock.instant()));
    }

    public SubmissionOutcome reportIssues(String facilityId, String resultId, List<IssueInput> items) {
        Facility facility = selectFacility(facilityId);
        InspectionResult origin = facility.recordResult(resultId, manager, Verdict.ISSUE, clock.instant());
        MaintenanceTask task = ledger.registerInitial(origin, items);
        ledger.sendPendingEvaluation(task.taskId(), riskEvaluation::evaluateRisk);
        return new SubmissionOutcome(task.origin().resultId(), task.taskId());
    }

    public List<MaintenanceTask> listPendingReviews() {
        return reviews.listPendingReviews();
    }

    /** 현재 시설 관리자가 등록한 점검 결과를 근거로 생성된 유지보수 작업 기록. */
    public List<MaintenanceTask> listMaintenanceRecords() {
        return ledger.tasksForManager(manager.managerId());
    }

    public ReviewView openReview(String taskId) {
        return reviews.openReview(taskId);
    }

    public ReviewOutcome confirmReview(String taskId, List<JudgmentInput> judgments) {
        ReviewOutcome outcome = reviews.confirmOnce(taskId, judgments);
        outcome.followUpTaskId().ifPresent(id -> ledger.sendPendingEvaluation(id, riskEvaluation::evaluateRisk));
        return outcome;
    }
}
