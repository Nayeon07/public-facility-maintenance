package com.team03.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MaintenanceTaskHistoryTest {
    private static final LocalDateTime EVALUATED_AT = LocalDateTime.of(2026, 12, 5, 9, 0);
    private static final LocalDateTime ASSIGNED_AT = EVALUATED_AT.plusMinutes(10);

    private Facility facility;
    private MaintenanceTask task;
    private WorkItem first;
    private WorkItem second;
    private MaintenanceWorker worker;

    @BeforeEach
    void setUp() {
        facility = new Facility("F-1", "중앙공원 놀이터", LocalDate.of(2016, 1, 1), 4);
        FacilityManager manager = new FacilityManager("M-1", "김관리");
        InspectionResult result = facility.recordResult(
                "R-1", manager, Verdict.ISSUE, Instant.parse("2026-12-05T00:00:00Z"));

        TaskLedger ledger = new TaskLedger();
        task = ledger.registerInitial(result, List.of(
                new IssueInput("조명", "배선 손상", Severity.SEVERE, "배선 교체"),
                new IssueInput("기둥", "도장 벗겨짐", Severity.MINOR, "재도장")));
        task.evaluateRisk(EVALUATED_AT, RiskCriteria.defaults());
        first = task.getItem(1);
        second = task.getItem(2);

        worker = new MaintenanceWorker("W-1", "박담당", DayOfWeek.MONDAY);
        Department department = new Department("D-1", "시설팀", List.of(worker));
        assign(first, department, ASSIGNED_AT);
        assign(second, department, ASSIGNED_AT.plusMinutes(1));
    }

    @Test
    @DisplayName("세부 작업 변경을 작업 이력에 기록한다")
    void recordsItemChange() {
        LocalDateTime acceptedAt = ASSIGNED_AT.plusMinutes(2);
        first.acceptAssignment(worker.workerId(), acceptedAt);

        task.recordItemChange(first, TaskState.ASSIGNED, TaskState.ASSIGNED,
                "배정 수락", acceptedAt);

        TaskHistory history = task.histories().get(0);
        assertEquals(first, history.item().orElseThrow());
        assertEquals(TaskState.ASSIGNED, history.before());
        assertEquals(TaskState.ASSIGNED, history.after());
        assertEquals("배정 수락", history.content());
        assertEquals(acceptedAt, history.at());
    }

    @Test
    @DisplayName("모든 세부 작업이 검토 대기가 될 때 유지보수 횟수를 한 번 증가시킨다")
    void increasesMaintenanceCountWhenAllItemsAwaitReview() {
        report(first, ASSIGNED_AT.plusMinutes(2));

        assertEquals(4, facility.getMaintenanceCount());
        assertFalse(task.isMaintenanceCountReflected());
        assertEquals(TaskState.ASSIGNED, task.state());

        report(second, ASSIGNED_AT.plusMinutes(10));

        assertEquals(TaskState.PENDING_REVIEW, task.state());
        assertEquals(5, facility.getMaintenanceCount());
        assertTrue(task.isMaintenanceCountReflected());

        task.recordItemChange(second, TaskState.IN_PROGRESS, TaskState.PENDING_REVIEW,
                "중복 알림", ASSIGNED_AT.plusMinutes(20));
        assertEquals(5, facility.getMaintenanceCount());
    }

    @Test
    @DisplayName("다른 작업의 세부 작업은 이력으로 기록할 수 없다")
    void rejectsForeignItem() {
        FacilityManager manager = new FacilityManager("M-2", "이관리");
        InspectionResult result = facility.recordResult(
                "R-2", manager, Verdict.ISSUE, Instant.parse("2026-12-05T01:00:00Z"));
        MaintenanceTask other = new TaskLedger().registerInitial(result, List.of(
                new IssueInput("벤치", "파손", Severity.MODERATE, "교체")));

        assertThrows(IllegalArgumentException.class,
                () -> task.recordItemChange(other.getItem(1), TaskState.CREATED,
                        TaskState.CREATED, "잘못된 기록", EVALUATED_AT));
        assertTrue(task.histories().isEmpty());
    }

    @Test
    @DisplayName("전달한 이후 상태가 실제 세부 작업 상태와 다르면 기록하지 않는다")
    void rejectsMismatchedState() {
        assertThrows(IllegalStateException.class,
                () -> task.recordItemChange(first, TaskState.ASSIGNED,
                        TaskState.IN_PROGRESS, "잘못된 상태", ASSIGNED_AT));
        assertTrue(task.histories().isEmpty());
    }

    @Test
    @DisplayName("기존 완료 보고 경로도 모든 항목 보고 후 유지보수 횟수를 반영한다")
    void legacyCompletionPathAlsoReflectsMaintenanceCount() {
        task.recordCompletion(1, new CompletionReport(
                "조명 처리", Instant.parse("2026-12-05T02:00:00Z")));
        assertEquals(4, facility.getMaintenanceCount());

        task.recordCompletion(2, new CompletionReport(
                "기둥 처리", Instant.parse("2026-12-05T02:10:00Z")));

        assertEquals(5, facility.getMaintenanceCount());
        assertEquals(TaskState.PENDING_REVIEW, task.state());
        assertEquals(2, task.histories().size());
    }

    private void assign(WorkItem item, Department department, LocalDateTime at) {
        item.setDepartment(department);
        assertTrue(item.assign(worker.workerId(), new Assigner("배정자"), at));
    }

    private void report(WorkItem item, LocalDateTime acceptedAt) {
        item.acceptAssignment(worker.workerId(), acceptedAt);
        item.startWork(worker.workerId(), acceptedAt.plusMinutes(1));
        LocalDateTime reportedAt = acceptedAt.plusMinutes(2);
        item.submitWorkReport(worker.workerId(), "처리 완료", reportedAt);
        task.recordItemChange(item, TaskState.IN_PROGRESS, TaskState.PENDING_REVIEW,
                "완료 보고", reportedAt);
    }
}
