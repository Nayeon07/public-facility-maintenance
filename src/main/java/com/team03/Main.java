package com.team03;

import com.team03.assignment.AssignController;
import com.team03.domain.Assigner;
import com.team03.domain.Assignment;
import com.team03.domain.Department;
import com.team03.domain.Facility;
import com.team03.domain.FacilityManager;
import com.team03.domain.IssueInput;
import com.team03.domain.JudgmentInput;
import com.team03.domain.MaintenanceTask;
import com.team03.domain.MaintenanceWorker;
import com.team03.domain.ReviewDecision;
import com.team03.domain.RiskCriteria;
import com.team03.domain.Severity;
import com.team03.domain.TaskLedger;
import com.team03.domain.WorkItem;
import com.team03.inspection.InspectionController;
import com.team03.inspection.SubmissionOutcome;
import com.team03.maintenance.MaintenanceController;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

public class Main {
    private static final ZoneId SERVICE_ZONE = ZoneId.of("Asia/Seoul");

    public static void main(String[] args) {
        Facility facility = new Facility("F-001", "중앙공원 보행등",
                LocalDate.of(2014, 3, 1), 1);
        FacilityManager manager = new FacilityManager("M-001", "시설 관리자");
        TaskLedger ledger = new TaskLedger();

        DayOfWeek tomorrow = LocalDate.now(SERVICE_ZONE).plusDays(1).getDayOfWeek();
        MaintenanceWorker worker = new MaintenanceWorker("W-001", "유지보수 담당자", tomorrow);
        Department department = new Department("D-001", "전기팀", List.of(worker));

        AssignController assignment = new AssignController(ledger, RiskCriteria.defaults(),
                List.of(department), new Assigner("배정자"));
        InspectionController inspection = new InspectionController(manager, List.of(facility),
                ledger, assignment);
        MaintenanceController maintenance = new MaintenanceController(ledger);

        SubmissionOutcome submission = inspection.reportIssues(facility.facilityId(), "R-001",
                List.of(new IssueInput("조명 배선", "점등되지 않음", Severity.SEVERE,
                        "배선 점검 및 교체")));
        MaintenanceTask task = ledger.findTask(submission.taskId());
        WorkItem item = assignment.showPendingItems().get(0);

        System.out.printf("[신고] 작업 %s / 위험도 %d / 등급 %d%n",
                task.taskId(), item.getRisk().getScore(), item.getRisk().getGrade());

        assignment.chooseDepartment(item.workItemId(), department.deptId());
        if (!assignment.assignItem(item.workItemId(), worker.workerId())) {
            throw new IllegalStateException("배정 가능한 담당자가 없습니다");
        }
        Assignment assigned = item.getAssignments().get(0);
        maintenance.acceptAssignment(assigned.getAssignmentId(), worker.workerId());
        maintenance.startWork(item.workItemId(), worker.workerId());
        maintenance.submitWorkReport(item.workItemId(), worker.workerId(), "노후 배선 교체 완료");

        System.out.printf("[완료 보고] 작업 상태 %s / 유지보수 누적 횟수 %d%n",
                task.state(), facility.getMaintenanceCount());

        inspection.confirmReview(task.taskId(),
                List.of(new JudgmentInput(item.itemNo(), ReviewDecision.PASS, null)));
        System.out.printf("[결과 검토] PASS / 최종 상태 %s%n", task.state());
    }
}
