package com.team03.maintenance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.team03.domain.Assigner;
import com.team03.domain.Assignment;
import com.team03.domain.Department;
import com.team03.domain.Facility;
import com.team03.domain.FacilityManager;
import com.team03.domain.InspectionResult;
import com.team03.domain.IssueInput;
import com.team03.domain.MaintenanceTask;
import com.team03.domain.MaintenanceWorker;
import com.team03.domain.RejectType;
import com.team03.domain.RiskCriteria;
import com.team03.domain.Severity;
import com.team03.domain.TaskLedger;
import com.team03.domain.TaskState;
import com.team03.domain.Verdict;
import com.team03.domain.WorkItem;
import com.team03.support.MutableClock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MaintenanceControllerTest {
    private static final Instant START = Instant.parse("2026-12-05T00:00:00Z");

    private MutableClock clock;
    private TaskLedger ledger;
    private MaintenanceController controller;
    private Facility facility;
    private MaintenanceTask task;
    private WorkItem item;
    private MaintenanceWorker worker;
    private Department department;
    private Assignment assignment;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(START, MaintenanceController.SERVICE_ZONE);
        ledger = new TaskLedger();
        controller = new MaintenanceController(ledger, clock);

        facility = new Facility("F-1", "중앙공원 놀이터", LocalDate.of(2016, 1, 1), 2);
        FacilityManager manager = new FacilityManager("M-1", "김관리");
        InspectionResult result = facility.recordResult(
                "R-1", manager, Verdict.ISSUE, START.minusSeconds(60));
        task = ledger.registerInitial(result, List.of(
                new IssueInput("조명", "배선 손상", Severity.SEVERE, "배선 교체")));
        task.evaluateRisk(LocalDateTime.of(2026, 12, 5, 8, 0), RiskCriteria.defaults());
        item = task.getItem(1);

        worker = new MaintenanceWorker("W-1", "박담당", DayOfWeek.MONDAY);
        department = new Department("D-1", "전기팀", List.of(worker));
        item.setDepartment(department);
        assertTrue(item.assign(worker.workerId(), new Assigner("배정자"),
                LocalDateTime.of(2026, 12, 5, 8, 30)));
        assignment = item.getAssignments().get(0);
    }

    @Test
    @DisplayName("컨트롤러가 수락부터 완료 보고까지 처리하고 작업 이력을 남긴다")
    void handlesMaintenanceFlow() {
        controller.acceptAssignment(assignment.getAssignmentId(), worker.workerId());
        assertEquals(TaskState.ASSIGNED, item.state());
        assertEquals(LocalDateTime.of(2026, 12, 5, 9, 0),
                assignment.getAcceptedAt().orElseThrow());

        clock.advance(Duration.ofMinutes(10));
        controller.startWork(item.workItemId(), worker.workerId());
        assertEquals(TaskState.IN_PROGRESS, item.state());

        clock.advance(Duration.ofMinutes(20));
        controller.submitWorkReport(item.workItemId(), worker.workerId(), "배선 교체 완료");

        assertEquals(TaskState.PENDING_REVIEW, item.state());
        assertEquals(TaskState.PENDING_REVIEW, task.state());
        assertEquals("배선 교체 완료", assignment.getWorkReport().orElseThrow().getContent().orElseThrow());
        assertEquals(3, facility.getMaintenanceCount());
        assertEquals(2, task.histories().size());
        assertEquals("작업 시작", task.histories().get(0).content());
        assertEquals("완료 보고", task.histories().get(1).content());
    }

    @Test
    @DisplayName("개인 일정 반려는 부서를 유지하고 배정 대기 전환을 기록한다")
    void rejectsForPersonalSchedule() {
        controller.rejectAssignment(assignment.getAssignmentId(), worker.workerId(),
                RejectType.PERSONAL_SCHEDULE, "병원 진료");

        assertEquals(TaskState.WAITING_ASSIGNMENT, item.state());
        assertEquals(department, item.getDepartment().orElseThrow());
        assertEquals(RejectType.PERSONAL_SCHEDULE, assignment.getRejectType().orElseThrow());
        assertEquals(1, task.histories().size());
        assertEquals(TaskState.ASSIGNED, task.histories().get(0).before());
        assertEquals(TaskState.WAITING_ASSIGNMENT, task.histories().get(0).after());
        assertEquals("배정 반려", task.histories().get(0).content());
    }

    @Test
    @DisplayName("처리 중 부서 불일치 반려는 부서와 미완료 보고서를 제거한다")
    void rejectsDepartmentMismatchInProgress() {
        controller.acceptAssignment(assignment.getAssignmentId(), worker.workerId());
        clock.advance(Duration.ofMinutes(10));
        controller.startWork(item.workItemId(), worker.workerId());
        int historiesBeforeReject = task.histories().size();

        clock.advance(Duration.ofMinutes(10));
        controller.rejectAssignment(assignment.getAssignmentId(), worker.workerId(),
                RejectType.DEPARTMENT_MISMATCH, "도장팀 작업으로 확인");

        assertEquals(TaskState.WAITING_ASSIGNMENT, item.state());
        assertTrue(item.getDepartment().isEmpty());
        assertTrue(assignment.getWorkReport().isEmpty());
        assertEquals(historiesBeforeReject + 1, task.histories().size());
        assertEquals("배정 반려", task.histories().get(historiesBeforeReject).content());
    }

    @Test
    @DisplayName("배정 ID로 세부 작업을 조회한다")
    void findsWorkItemByAssignment() {
        assertEquals(item, ledger.findWorkItemByAssignment(assignment.getAssignmentId()));
        assertEquals(task, ledger.findTaskForWorkItem(item.workItemId()));
    }

    @Test
    @DisplayName("존재하지 않는 배정 또는 세부 작업은 처리하지 않는다")
    void rejectsUnknownIdentifiers() {
        assertThrows(IllegalArgumentException.class,
                () -> controller.acceptAssignment("A-UNKNOWN", worker.workerId()));
        assertThrows(IllegalArgumentException.class,
                () -> controller.startWork("T-UNKNOWN-1", worker.workerId()));
        assertTrue(task.histories().isEmpty());
    }

    @Test
    @DisplayName("배정받지 않은 담당자는 컨트롤러를 통해 처리할 수 없다")
    void rejectsUnassignedWorker() {
        assertThrows(SecurityException.class,
                () -> controller.acceptAssignment(assignment.getAssignmentId(), "W-OTHER"));
        assertThrows(SecurityException.class,
                () -> controller.rejectAssignment(assignment.getAssignmentId(), "W-OTHER",
                        RejectType.PERSONAL_SCHEDULE, "개인 일정"));
        assertEquals(TaskState.ASSIGNED, item.state());
        assertTrue(task.histories().isEmpty());
    }
}
