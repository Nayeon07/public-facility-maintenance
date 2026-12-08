package com.team03.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 제외 조건 R1 · R2 · R4 (명세 5.2). 오늘 = 2026-12-04 금요일. */
class MaintenanceWorkerTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 4);
    private static final LocalDateTime NOW = TODAY.atTime(10, 0);
    private static final Assigner ASSIGNER = new Assigner("배정자");

    private final MaintenanceWorker worker = new MaintenanceWorker("W-1", "김담당", DayOfWeek.MONDAY);

    private Assignment give(MaintenanceWorker w) {
        Assignment a = new Assignment(w, ASSIGNER, NOW.minusDays(1));
        w.addAssignment(a);
        return a;
    }

    @Test
    void freshWorkerIsEligible() {
        assertTrue(worker.isEligible(TODAY));
        assertEquals(0, worker.getWorkload());
    }

    @Test
    @DisplayName("R1: 진행 중 배정 2건은 통과, 3건이면 제외")
    void r1ThreeActiveAssignments() {
        give(worker);
        give(worker);
        assertTrue(worker.isEligible(TODAY));
        give(worker);
        assertEquals(3, worker.getWorkload());
        assertFalse(worker.isEligible(TODAY));
    }

    @Test
    @DisplayName("R1: 반려된 배정은 업무량에 세지 않는다")
    void r1IgnoresRejected() {
        give(worker);
        give(worker);
        give(worker).reject(RejectType.DEPARTMENT_MISMATCH, "전기 아님", NOW.minusDays(1));
        assertEquals(2, worker.getWorkload());
        assertTrue(worker.isEligible(TODAY));
    }

    @Test
    @DisplayName("R1: 완료 보고가 끝난 배정은 업무량에 세지 않는다")
    void r1IgnoresCompletedReport() {
        Assignment completed = give(worker);
        completed.accept(NOW.minusHours(2));
        completed.createWorkReport(NOW.minusHours(1)).complete("처리 완료", NOW);

        assertEquals(0, worker.getWorkload());
        assertTrue(worker.isEligible(TODAY));
    }

    @Test
    @DisplayName("R2: 오늘 개인 일정으로 반려하면 제외")
    void r2PersonalRejectionToday() {
        give(worker).reject(RejectType.PERSONAL_SCHEDULE, "병원", NOW);
        assertFalse(worker.isEligible(TODAY));
    }

    @Test
    @DisplayName("R2: 어제 개인 일정 반려는 오늘에 영향 없음")
    void r2PersonalRejectionYesterday() {
        give(worker).reject(RejectType.PERSONAL_SCHEDULE, "병원", NOW.minusDays(1));
        assertTrue(worker.isEligible(TODAY));
    }

    @Test
    @DisplayName("R2: 오늘 부서 불일치로 반려한 사람은 제외되지 않는다")
    void r2DepartmentMismatchIsNotExcluded() {
        give(worker).reject(RejectType.DEPARTMENT_MISMATCH, "도장팀 일", NOW);
        assertTrue(worker.isEligible(TODAY));
    }

    @Test
    @DisplayName("R4: 오늘이 정기 휴무 요일이면 제외")
    void r4DayOff() {
        MaintenanceWorker fridayOff = new MaintenanceWorker("W-2", "이담당", DayOfWeek.FRIDAY);
        assertFalse(fridayOff.isEligible(TODAY));
        assertTrue(fridayOff.isEligible(TODAY.plusDays(1)));
    }

    @Test
    @DisplayName("양방향: 다른 담당자의 배정은 받을 수 없다")
    void rejectsForeignAssignment() {
        MaintenanceWorker other = new MaintenanceWorker("W-3", "박담당", DayOfWeek.SUNDAY);
        Assignment foreign = new Assignment(other, ASSIGNER, NOW);
        assertThrows(IllegalArgumentException.class, () -> worker.addAssignment(foreign));
    }

    @Test
    @DisplayName("같은 배정을 두 번 넣어도 한 번만 센다")
    void addAssignmentIsIdempotent() {
        Assignment a = give(worker);
        worker.addAssignment(a);
        assertEquals(List.of(a), worker.getAssignments());
    }

    @Test
    void rejectingTwiceFails() {
        Assignment a = give(worker);
        a.reject(RejectType.PERSONAL_SCHEDULE, "병원", NOW);
        assertThrows(IllegalStateException.class,
                () -> a.reject(RejectType.PERSONAL_SCHEDULE, "또", NOW));
    }
}
