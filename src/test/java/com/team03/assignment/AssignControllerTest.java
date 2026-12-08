package com.team03.assignment;

import com.team03.domain.Assigner;
import com.team03.domain.Assignment;
import com.team03.domain.Department;
import com.team03.domain.Facility;
import com.team03.domain.FacilityManager;
import com.team03.domain.IssueInput;
import com.team03.domain.ItemView;
import com.team03.domain.MaintenanceWorker;
import com.team03.domain.RejectType;
import com.team03.domain.RiskCriteria;
import com.team03.domain.Severity;
import com.team03.domain.TaskLedger;
import com.team03.domain.TaskState;
import com.team03.domain.WorkItem;
import com.team03.inspection.InspectionController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * UC03 신고 → UC04 산정 · 목록 · 부서 · 배정까지 실제 객체로 잇는 테스트.
 * 시계는 2026-12-04(금) 10:00 KST에서 시작한다.
 */
class AssignControllerTest {

    /** 테스트에서 시간을 앞으로 돌릴 수 있는 시계. */
    static final class MovableClock extends Clock {
        private Instant now;
        private final ZoneId zone;

        MovableClock(Instant start, ZoneId zone) { this.now = start; this.zone = zone; }
        void advance(Duration d) { now = now.plus(d); }
        @Override public ZoneId getZone() { return zone; }
        @Override public Clock withZone(ZoneId z) { return new MovableClock(now, z); }
        @Override public Instant instant() { return now; }
    }

    private MovableClock clock;
    private TaskLedger ledger;
    private AssignController assign;
    private InspectionController inspection;

    // 시설: F-OLD = 12년 · 누적 2회 (60 · 60점), F-NEW = 3년 · 0회 (20 · 0점)
    private final Facility oldPark = new Facility("F-OLD", "중앙공원 놀이터", LocalDate.of(2014, 6, 1), 2);
    private final Facility newBridge = new Facility("F-NEW", "새 육교", LocalDate.of(2023, 1, 1), 0);

    private MaintenanceWorker kim, lee, park, choi;
    private Department elec, paint;

    @BeforeEach
    void setUp() {
        clock = new MovableClock(Instant.parse("2026-12-04T01:00:00Z"), AssignController.SERVICE_ZONE);
        ledger = new TaskLedger();
        kim = new MaintenanceWorker("W-KIM", "김전기", DayOfWeek.MONDAY);
        lee = new MaintenanceWorker("W-LEE", "이전기", DayOfWeek.FRIDAY);   // 오늘 휴무
        park = new MaintenanceWorker("W-PARK", "박전기", DayOfWeek.MONDAY);
        choi = new MaintenanceWorker("W-CHOI", "최도장", DayOfWeek.MONDAY);
        elec = new Department("D-ELEC", "전기팀", List.of(kim, lee, park));
        paint = new Department("D-PAINT", "도장팀", List.of(choi));
        assign = new AssignController(ledger, RiskCriteria.defaults(), List.of(elec, paint),
                new Assigner("배정자"), clock);
        inspection = new InspectionController(new FacilityManager("M-1", "시설관리자"),
                List.of(oldPark, newBridge), ledger, assign, clock);
    }

    private String report(String facilityId, String resultId, IssueInput... issues) {
        return inspection.reportIssues(facilityId, resultId, List.of(issues)).taskId();
    }

    private static IssueInput issue(String part, Severity severity) {
        return new IssueInput(part, part + " 손상", severity, part + " 수리");
    }

    @Test
    @DisplayName("UC03이 신고하면 RiskEvaluation을 통해 세부 작업마다 위험도가 산정되고 배정 대기가 된다")
    void reportTriggersEvaluation() {
        String taskId = report("F-OLD", "R-1", issue("조명", Severity.MINOR), issue("미끄럼틀", Severity.SEVERE));

        WorkItem light = ledger.findWorkItem(taskId + "-1");
        WorkItem slide = ledger.findWorkItem(taskId + "-2");
        assertEquals(45, light.getRisk().getScore());   // 15 + 18 + 12
        assertEquals(3, light.getRisk().getGrade());
        assertEquals(80, slide.getRisk().getScore());   // 50 + 18 + 12
        assertEquals(1, slide.getRisk().getGrade());
        assertEquals(LocalDateTime.of(2026, 12, 4, 10, 0), slide.getRisk().getAssessedAt());
        assertEquals(clock.instant(), ledger.findTask(taskId).origin().recordedAt());
        assertEquals(TaskState.WAITING_ASSIGNMENT, light.state());
        assertEquals(TaskState.WAITING_ASSIGNMENT, ledger.findTask(taskId).state());
    }

    @Test
    @DisplayName("다시 평가 요청이 와도 이미 산정한 값은 그대로다")
    void evaluationIsIdempotent() {
        String taskId = report("F-OLD", "R-1", issue("조명", Severity.MINOR));
        clock.advance(Duration.ofHours(1));
        assign.evaluateRisk(taskId);
        assertEquals(LocalDateTime.of(2026, 12, 4, 10, 0),
                ledger.findWorkItem(taskId + "-1").getRisk().getAssessedAt());
    }

    @Test
    @DisplayName("목록: 등급 → 점수 높은 순 → 산정 일시 이른 순")
    void pendingListOrder() {
        String t1 = report("F-NEW", "R-1", issue("난간", Severity.MINOR));           // 21점 4등급
        String t2 = report("F-OLD", "R-2", issue("조명", Severity.MODERATE));        // 60점 2등급
        clock.advance(Duration.ofMinutes(5));
        String t3 = report("F-OLD", "R-3", issue("벤치", Severity.MODERATE));        // 60점 2등급, 5분 늦게
        String t4 = report("F-OLD", "R-4", issue("미끄럼틀", Severity.SEVERE),       // 80점 1등급
                issue("바닥", Severity.MINOR));                                        // 45점 3등급

        List<String> order = assign.showPendingItems().stream().map(WorkItem::workItemId).toList();
        assertEquals(List.of(t4 + "-1", t2 + "-1", t3 + "-1", t4 + "-2", t1 + "-1"), order);
    }

    @Test
    @DisplayName("부서 지정 → 휴무 · 3건 이상을 뺀 후보를 업무량 적은 순으로")
    void chooseDepartmentRecommends() {
        String busy = report("F-OLD", "R-0", issue("a", Severity.MINOR), issue("b", Severity.MINOR),
                issue("c", Severity.MINOR), issue("d", Severity.MINOR));
        for (int i = 1; i <= 3; i++) {
            assign.chooseDepartment(busy + "-" + i, "D-ELEC");
            assertTrue(assign.assignItem(busy + "-" + i, "W-PARK"));     // 박전기 3건 → R1
        }
        assign.chooseDepartment(busy + "-4", "D-ELEC");
        assertTrue(assign.assignItem(busy + "-4", "W-KIM"));            // 김전기 1건

        String taskId = report("F-OLD", "R-1", issue("조명", Severity.MINOR));
        List<MaintenanceWorker> candidates = assign.chooseDepartment(taskId + "-1", "D-ELEC");

        assertEquals(List.of(kim), candidates);                          // 이전기 휴무, 박전기 R1
        assertEquals(Optional.of("전기팀"), assign.selectItem(taskId + "-1").departmentName());
    }

    @Test
    @DisplayName("배정 확정: 배정 완료로 바뀌고 담당자 쪽에서도 같은 배정이 보인다 (양방향)")
    void assignSucceeds() {
        String taskId = report("F-OLD", "R-1", issue("조명", Severity.MINOR), issue("벤치", Severity.MINOR));
        String itemId = taskId + "-1";
        assign.chooseDepartment(itemId, "D-ELEC");

        assertTrue(assign.assignItem(itemId, "W-KIM"));

        WorkItem item = ledger.findWorkItem(itemId);
        assertEquals(TaskState.ASSIGNED, item.state());
        assertEquals(1, kim.getWorkload());
        Assignment a = item.getAssignments().get(0);
        assertEquals(List.of(a), kim.getAssignments());
        assertEquals(kim, a.getWorker());
        // 다른 세부 작업이 아직 배정 대기라 작업 전체 상태는 배정 대기 (가장 뒤처진 상태)
        assertEquals(TaskState.WAITING_ASSIGNMENT, ledger.findTask(taskId).state());
        assertEquals(List.of(taskId + "-2"),
                assign.showPendingItems().stream().map(WorkItem::workItemId).toList());
    }

    @Test
    @DisplayName("재검사: 추천 뒤 확정 전에 담당자가 개인 일정으로 반려하면 false, 배정 대기 유지")
    void recheckAtConfirmation() {
        String first = report("F-OLD", "R-1", issue("조명", Severity.MINOR));
        assign.chooseDepartment(first + "-1", "D-ELEC");
        assign.assignItem(first + "-1", "W-KIM");

        String second = report("F-OLD", "R-2", issue("가로등", Severity.SEVERE));
        assertTrue(assign.chooseDepartment(second + "-1", "D-ELEC").contains(kim));

        // 그사이 김전기가 UC05에서 첫 배정을 개인 일정으로 반려
        clock.advance(Duration.ofMinutes(10));
        ledger.findWorkItem(first + "-1").getAssignments().get(0)
                .reject(RejectType.PERSONAL_SCHEDULE, "병원", LocalDateTime.now(clock));

        assertFalse(assign.assignItem(second + "-1", "W-KIM"));
        WorkItem item = ledger.findWorkItem(second + "-1");
        assertEquals(TaskState.WAITING_ASSIGNMENT, item.state());
        assertTrue(item.getAssignments().isEmpty());
        assertFalse(assign.chooseDepartment(second + "-1", "D-ELEC").contains(kim));
    }

    @Test
    @DisplayName("한국 시간 새벽 1시(UTC로는 전날)에도 오늘 = 한국 날짜로 판단한다")
    void todayUsesServiceZone() {
        // 2026-12-04 16:00Z = 2026-12-05(토) 01:00 KST. 토요일 휴무자가 제외되어야 한다
        clock = new MovableClock(Instant.parse("2026-12-04T16:00:00Z"), AssignController.SERVICE_ZONE);
        MaintenanceWorker satOff = new MaintenanceWorker("W-SAT", "토휴무", DayOfWeek.SATURDAY);
        MaintenanceWorker friOff = new MaintenanceWorker("W-FRI", "금휴무", DayOfWeek.FRIDAY);
        Department dept = new Department("D-X", "야간팀", List.of(satOff, friOff));
        AssignController night = new AssignController(ledger, RiskCriteria.defaults(), List.of(dept),
                new Assigner("배정자"), clock);
        InspectionController reporter = new InspectionController(new FacilityManager("M-1", "시설관리자"),
                List.of(oldPark), ledger, night, clock);
        String taskId = reporter.reportIssues("F-OLD", "R-N", List.of(issue("조명", Severity.MINOR))).taskId();

        assertEquals(List.of(friOff), night.chooseDepartment(taskId + "-1", "D-X"));
    }

    @Test
    @DisplayName("잘못된 요청은 예외: 부서 전 배정, 부서 밖 담당자, 없는 부서, 이미 배정된 항목, 부서 바꾸기")
    void badRequestsThrow() {
        String taskId = report("F-OLD", "R-1", issue("조명", Severity.MINOR));
        String itemId = taskId + "-1";

        assertThrows(IllegalStateException.class, () -> assign.assignItem(itemId, "W-KIM"));
        assertThrows(IllegalArgumentException.class, () -> assign.chooseDepartment(itemId, "D-NONE"));

        assign.chooseDepartment(itemId, "D-ELEC");
        assertThrows(IllegalStateException.class, () -> assign.chooseDepartment(itemId, "D-PAINT"));
        assertThrows(IllegalArgumentException.class, () -> assign.assignItem(itemId, "W-CHOI"));

        assertTrue(assign.assignItem(itemId, "W-KIM"));
        assertThrows(IllegalStateException.class, () -> assign.selectItem(itemId));
        assertThrows(IllegalStateException.class, () -> assign.assignItem(itemId, "W-PARK"));
    }

    @Test
    void selectItemShowsDetail() {
        String taskId = report("F-OLD", "R-1", issue("조명", Severity.MODERATE));
        ItemView view = assign.selectItem(taskId + "-1");
        assertEquals("조명", view.part());
        assertEquals(60, view.score());
        assertEquals(2, view.grade());
        assertEquals(Optional.empty(), view.departmentName());
    }

    @Test
    void malformedWorkItemIds() {
        assertThrows(IllegalArgumentException.class, () -> assign.selectItem("nohyphen"));
        assertThrows(IllegalArgumentException.class, () -> assign.selectItem("T-abc-x"));
        assertThrows(IllegalArgumentException.class, () -> assign.selectItem("T-unknown-1"));
    }
}
