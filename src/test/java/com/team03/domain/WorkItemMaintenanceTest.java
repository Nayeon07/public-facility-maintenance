package com.team03.domain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkItemMaintenanceTest {
    private static final LocalDateTime EVALUATED_AT = LocalDateTime.of(2026, 12, 5, 8, 0);
    private static final LocalDateTime ASSIGNED_AT = EVALUATED_AT.plusHours(1);
    private static final LocalDateTime ACCEPTED_AT = ASSIGNED_AT.plusMinutes(5);
    private static final LocalDateTime STARTED_AT = ACCEPTED_AT.plusMinutes(10);
    private static final LocalDateTime REPORTED_AT = STARTED_AT.plusHours(1);

    private MaintenanceWorker worker;
    private MaintenanceWorker otherWorker;
    private Department department;
    private WorkItem item;
    private Assignment assignment;

    @BeforeEach
    void setUp() {
        worker = new MaintenanceWorker("W-1", "김담당", DayOfWeek.MONDAY);
        otherWorker = new MaintenanceWorker("W-2", "이담당", DayOfWeek.MONDAY);
        department = new Department("D-1", "전기팀", List.of(worker, otherWorker));

        item = new WorkItem("T-1", 1, "조명", "배선 손상", Severity.SEVERE, "배선 교체");
        item.evaluateRisk(10, 0, RiskCriteria.defaults(), EVALUATED_AT);
        item.setDepartment(department);
        assertTrue(item.assign(worker.workerId(), new Assigner("배정자"), ASSIGNED_AT));
        assignment = item.getAssignments().get(0);
    }

    @Test
    @DisplayName("배정 수락은 수락 일시를 기록하고 ASSIGNED 상태를 유지한다")
    void acceptKeepsAssignedState() {
        item.acceptAssignment(worker.workerId(), ACCEPTED_AT);

        assertEquals(TaskState.ASSIGNED, item.state());
        assertEquals(ACCEPTED_AT, assignment.getAcceptedAt().orElseThrow());
        assertTrue(assignment.getWorkReport().isEmpty());
    }

    @Test
    @DisplayName("수락한 담당자가 작업을 시작하면 WorkReport가 생성되고 IN_PROGRESS가 된다")
    void startCreatesReportAndChangesState() {
        item.acceptAssignment(worker.workerId(), ACCEPTED_AT);

        item.startWork(worker.workerId(), STARTED_AT);

        WorkReport report = assignment.getWorkReport().orElseThrow();
        assertEquals(STARTED_AT, report.getStartedAt());
        assertFalse(report.isCompleted());
        assertEquals(TaskState.IN_PROGRESS, item.state());
    }

    @Test
    @DisplayName("완료 보고는 처리 내용을 저장하고 PENDING_REVIEW로 변경한다")
    void submitCompletesReportAndWaitsForReview() {
        item.acceptAssignment(worker.workerId(), ACCEPTED_AT);
        item.startWork(worker.workerId(), STARTED_AT);

        item.submitWorkReport(worker.workerId(), "조명 배선 교체 완료", REPORTED_AT);

        WorkReport report = assignment.getWorkReport().orElseThrow();
        assertTrue(report.isCompleted());
        assertEquals("조명 배선 교체 완료", report.getContent().orElseThrow());
        assertEquals(REPORTED_AT, report.getReportedAt().orElseThrow());
        assertEquals(TaskState.PENDING_REVIEW, item.state());
        assertFalse(assignment.isActive());
    }

    @Test
    @DisplayName("수락 전에 작업을 시작하거나 작업 시작 전에 완료 보고할 수 없다")
    void operationsMustFollowLifecycleOrder() {
        assertThrows(IllegalStateException.class,
                () -> item.startWork(worker.workerId(), STARTED_AT));
        assertThrows(IllegalStateException.class,
                () -> item.submitWorkReport(worker.workerId(), "처리 완료", REPORTED_AT));
    }

    @Test
    @DisplayName("수락·작업 시작·완료 보고를 중복 수행할 수 없다")
    void operationsCannotBeRepeated() {
        item.acceptAssignment(worker.workerId(), ACCEPTED_AT);
        assertThrows(IllegalStateException.class,
                () -> item.acceptAssignment(worker.workerId(), ACCEPTED_AT.plusMinutes(1)));

        item.startWork(worker.workerId(), STARTED_AT);
        assertThrows(IllegalStateException.class,
                () -> item.startWork(worker.workerId(), STARTED_AT.plusMinutes(1)));

        item.submitWorkReport(worker.workerId(), "처리 완료", REPORTED_AT);
        assertThrows(IllegalStateException.class,
                () -> item.submitWorkReport(worker.workerId(), "다시 보고", REPORTED_AT.plusMinutes(1)));
    }

    @Test
    @DisplayName("배정받지 않은 담당자는 수락·시작·완료 보고를 할 수 없다")
    void onlyAssignedWorkerCanProcessItem() {
        assertThrows(SecurityException.class,
                () -> item.acceptAssignment(otherWorker.workerId(), ACCEPTED_AT));

        item.acceptAssignment(worker.workerId(), ACCEPTED_AT);
        assertThrows(SecurityException.class,
                () -> item.startWork(otherWorker.workerId(), STARTED_AT));

        item.startWork(worker.workerId(), STARTED_AT);
        assertThrows(SecurityException.class,
                () -> item.submitWorkReport(otherWorker.workerId(), "처리 완료", REPORTED_AT));
    }

    @Test
    @DisplayName("빈 처리 내용은 완료 보고할 수 없고 작업 상태도 유지한다")
    void emptyContentDoesNotCompleteWork() {
        item.acceptAssignment(worker.workerId(), ACCEPTED_AT);
        item.startWork(worker.workerId(), STARTED_AT);

        assertThrows(IllegalArgumentException.class,
                () -> item.submitWorkReport(worker.workerId(), " ", REPORTED_AT));

        assertEquals(TaskState.IN_PROGRESS, item.state());
        assertFalse(assignment.getWorkReport().orElseThrow().isCompleted());
    }

    @Test
    @DisplayName("개인 일정 반려는 부서를 유지하고 당일 담당자를 후보에서 제외한다")
    void personalScheduleRejectionKeepsDepartment() {
        item.acceptAssignment(worker.workerId(), ACCEPTED_AT);

        item.rejectAssignment(worker.workerId(), RejectType.PERSONAL_SCHEDULE,
                "병원 진료", STARTED_AT);

        assertEquals(TaskState.WAITING_ASSIGNMENT, item.state());
        assertEquals(department, item.getDepartment().orElseThrow());
        assertEquals(RejectType.PERSONAL_SCHEDULE, assignment.getRejectType().orElseThrow());
        assertEquals("병원 진료", assignment.getRejectReason().orElseThrow());
        assertEquals(STARTED_AT, assignment.getRejectedAt().orElseThrow());
        assertFalse(worker.isEligible(STARTED_AT.toLocalDate()));
        assertEquals(0, worker.getWorkload());
    }

    @Test
    @DisplayName("개인 일정으로 처리 중 작업을 반려하면 미완료 보고서를 보존한다")
    void personalScheduleRejectionKeepsUnfinishedReport() {
        item.acceptAssignment(worker.workerId(), ACCEPTED_AT);
        item.startWork(worker.workerId(), STARTED_AT);
        WorkReport report = assignment.getWorkReport().orElseThrow();

        item.rejectAssignment(worker.workerId(), RejectType.PERSONAL_SCHEDULE,
                "긴급 일정", STARTED_AT.plusMinutes(10));

        assertEquals(report, assignment.getWorkReport().orElseThrow());
        assertFalse(report.isCompleted());
        assertEquals(TaskState.WAITING_ASSIGNMENT, item.state());
    }

    @Test
    @DisplayName("부서 불일치 반려는 부서와 미완료 보고서를 제거한다")
    void departmentMismatchClearsDepartmentAndReport() {
        item.acceptAssignment(worker.workerId(), ACCEPTED_AT);
        item.startWork(worker.workerId(), STARTED_AT);

        item.rejectAssignment(worker.workerId(), RejectType.DEPARTMENT_MISMATCH,
                "도장 작업으로 확인", STARTED_AT.plusMinutes(10));

        assertEquals(TaskState.WAITING_ASSIGNMENT, item.state());
        assertTrue(item.getDepartment().isEmpty());
        assertTrue(assignment.getWorkReport().isEmpty());
        assertEquals(RejectType.DEPARTMENT_MISMATCH, assignment.getRejectType().orElseThrow());
        assertTrue(worker.isEligible(STARTED_AT.toLocalDate()));
        assertEquals(0, worker.getWorkload());
    }

    @Test
    @DisplayName("개인 일정 반려 후에는 기존 부서에서 다른 담당자에게 재배정할 수 있다")
    void personalRejectionCanBeReassignedInSameDepartment() {
        item.rejectAssignment(worker.workerId(), RejectType.PERSONAL_SCHEDULE,
                "개인 일정", ACCEPTED_AT);

        MaintenanceWorker painter =
                new MaintenanceWorker("W-3", "박도장", DayOfWeek.MONDAY);
        Department paint = new Department("D-2", "도장팀", List.of(painter));
        assertThrows(IllegalStateException.class, () -> item.setDepartment(paint));

        assertTrue(item.assign(otherWorker.workerId(), new Assigner("배정자"), STARTED_AT));
        assertEquals(TaskState.ASSIGNED, item.state());
        assertEquals(otherWorker, item.getAssignments().get(1).getWorker());
        assertEquals(department, item.getDepartment().orElseThrow());
    }

    @Test
    @DisplayName("부서 불일치 반려 후에는 부서를 다시 지정해야 재배정할 수 있다")
    void departmentMismatchRequiresNewDepartment() {
        item.rejectAssignment(worker.workerId(), RejectType.DEPARTMENT_MISMATCH,
                "도장 작업", ACCEPTED_AT);

        assertThrows(IllegalStateException.class,
                () -> item.assign(otherWorker.workerId(), new Assigner("배정자"), STARTED_AT));

        MaintenanceWorker painter =
                new MaintenanceWorker("W-3", "박도장", DayOfWeek.MONDAY);
        Department paint = new Department("D-2", "도장팀", List.of(painter));
        item.setDepartment(paint);

        assertTrue(item.assign(painter.workerId(), new Assigner("배정자"), STARTED_AT));
        assertEquals(paint, item.getDepartment().orElseThrow());
    }

    @Test
    @DisplayName("배정받지 않은 담당자는 반려할 수 없다")
    void onlyAssignedWorkerCanReject() {
        assertThrows(SecurityException.class,
                () -> item.rejectAssignment(otherWorker.workerId(), RejectType.PERSONAL_SCHEDULE,
                        "개인 일정", ACCEPTED_AT));

        assertEquals(TaskState.ASSIGNED, item.state());
        assertTrue(assignment.getRejectedAt().isEmpty());
    }

    @Test
    @DisplayName("검토 대기 상태와 이미 반려된 배정은 다시 반려할 수 없다")
    void rejectionRequiresAssignedOrInProgressState() {
        item.acceptAssignment(worker.workerId(), ACCEPTED_AT);
        item.startWork(worker.workerId(), STARTED_AT);
        item.submitWorkReport(worker.workerId(), "처리 완료", REPORTED_AT);

        assertThrows(IllegalStateException.class,
                () -> item.rejectAssignment(worker.workerId(), RejectType.PERSONAL_SCHEDULE,
                        "뒤늦은 반려", REPORTED_AT.plusMinutes(1)));

        WorkItem another = new WorkItem("T-2", 1, "벤치", "파손", Severity.MINOR, "교체");
        another.evaluateRisk(5, 0, RiskCriteria.defaults(), EVALUATED_AT);
        another.setDepartment(department);
        assertTrue(another.assign(otherWorker.workerId(), new Assigner("배정자"), ASSIGNED_AT));
        another.rejectAssignment(otherWorker.workerId(), RejectType.DEPARTMENT_MISMATCH,
                "전기 작업", ACCEPTED_AT);
        assertThrows(IllegalStateException.class,
                () -> another.rejectAssignment(otherWorker.workerId(), RejectType.DEPARTMENT_MISMATCH,
                        "다시 반려", STARTED_AT));
    }

    @Test
    @DisplayName("빈 반려 사유는 상태와 배정 기록을 변경하지 않는다")
    void emptyReasonDoesNotReject() {
        assertThrows(IllegalArgumentException.class,
                () -> item.rejectAssignment(worker.workerId(), RejectType.PERSONAL_SCHEDULE,
                        " ", ACCEPTED_AT));

        assertEquals(TaskState.ASSIGNED, item.state());
        assertTrue(assignment.getRejectedAt().isEmpty());
        assertEquals(department, item.getDepartment().orElseThrow());
    }
}
