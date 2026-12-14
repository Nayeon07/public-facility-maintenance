package com.team03.presentation.config;

import com.team03.assignment.AssignController;
import com.team03.domain.Assignment;
import com.team03.domain.IssueInput;
import com.team03.domain.JudgmentInput;
import com.team03.domain.MaintenanceWorker;
import com.team03.domain.ReviewDecision;
import com.team03.domain.Severity;
import com.team03.domain.TaskLedger;
import com.team03.domain.WorkItem;
import com.team03.inspection.InspectionController;
import com.team03.maintenance.MaintenanceController;
import java.util.List;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 웹 시연에서 역할별 화면과 상태 전이를 바로 확인할 수 있도록 작업 예시를 준비한다. */
@Configuration(proxyBeanMethods = false)
public class DemoScenarioConfig {

    @Bean
    @ConditionalOnProperty(name = "app.demo-data.enabled", havingValue = "true")
    ApplicationRunner demoScenarioSeeder(
            InspectionController inspection,
            AssignController assignment,
            MaintenanceController maintenance,
            TaskLedger ledger) {
        return args -> {
            if (!ledger.allTasks().isEmpty()) {
                return;
            }

            createIssue(inspection, "F-001", "R-DEMO-PENDING",
                    "미끄럼틀 발판", "발판 고정 나사가 느슨함", Severity.MODERATE,
                    "고정 나사 조임 및 마모 상태 확인");

            String assignedTask = createIssue(inspection, "F-002", "R-DEMO-ASSIGNED",
                    "가로등 점검함", "점검함 잠금장치가 파손됨", Severity.MINOR,
                    "잠금장치 교체");
            assign(assignment, ledger, assignedTask, "D-001", "W-001");

            String inProgressTask = createIssue(inspection, "F-002", "R-DEMO-IN-PROGRESS",
                    "가로등 배선", "피복 손상으로 내부 배선이 노출됨", Severity.SEVERE,
                    "손상 배선 교체 및 절연 처리");
            Assigned inProgress = assign(
                    assignment, ledger, inProgressTask, "D-001", "W-002");
            maintenance.acceptAssignment(inProgress.assignmentId(), inProgress.workerId());
            maintenance.startWork(inProgress.workItemId(), inProgress.workerId());

            String pendingReviewTask = createIssue(
                    inspection, "F-001", "R-DEMO-PENDING-REVIEW",
                    "그네 연결부", "연결 볼트가 풀려 좌석이 흔들림", Severity.MODERATE,
                    "연결 볼트와 마모 부품 교체");
            Assigned pendingReview = assign(
                    assignment, ledger, pendingReviewTask, "D-002", "W-003");
            completeWork(maintenance, pendingReview, "연결 볼트와 마모 부품 교체 완료");

            String completedTask = createIssue(inspection, "F-001", "R-DEMO-COMPLETED",
                    "안전 펜스", "펜스 연결부가 벌어져 있음", Severity.MINOR,
                    "연결부 재고정");
            Assigned completed = assign(
                    assignment, ledger, completedTask, "D-002", "W-004");
            completeWork(maintenance, completed, "연결부 재고정 및 안전 확인 완료");
            inspection.confirmReview(completedTask, List.of(
                    new JudgmentInput(1, ReviewDecision.PASS, null)));
        };
    }

    private static String createIssue(
            InspectionController inspection,
            String facilityId,
            String resultId,
            String part,
            String observation,
            Severity severity,
            String repairNeeded) {
        return inspection.reportIssues(facilityId, resultId, List.of(
                new IssueInput(part, observation, severity, repairNeeded))).taskId();
    }

    private static Assigned assign(
            AssignController assignment,
            TaskLedger ledger,
            String taskId,
            String departmentId,
            String workerId) {
        String workItemId = taskId + "-1";
        List<MaintenanceWorker> candidates = assignment.chooseDepartment(workItemId, departmentId);
        String selectedWorkerId = candidates.stream()
                .filter(worker -> worker.workerId().equals(workerId))
                .findFirst()
                .or(() -> candidates.stream().findFirst())
                .map(MaintenanceWorker::workerId)
                .orElseThrow(() -> new IllegalStateException("데모 작업을 배정할 후보가 없습니다"));
        if (!assignment.assignItem(workItemId, selectedWorkerId)) {
            throw new IllegalStateException("Cannot seed assignment for " + workItemId);
        }
        WorkItem item = ledger.findWorkItem(workItemId);
        Assignment assigned = item.getAssignments().get(item.getAssignments().size() - 1);
        return new Assigned(workItemId, assigned.getAssignmentId(), selectedWorkerId);
    }

    private static void completeWork(MaintenanceController maintenance, Assigned assigned,
                                     String content) {
        maintenance.acceptAssignment(assigned.assignmentId(), assigned.workerId());
        maintenance.startWork(assigned.workItemId(), assigned.workerId());
        maintenance.submitWorkReport(assigned.workItemId(), assigned.workerId(), content);
    }

    private record Assigned(String workItemId, String assignmentId, String workerId) {
    }
}
