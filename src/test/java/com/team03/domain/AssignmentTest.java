package com.team03.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AssignmentTest {
    private static final LocalDateTime ASSIGNED_AT = LocalDateTime.of(2026, 12, 5, 9, 0);
    private static final LocalDateTime ACCEPTED_AT = ASSIGNED_AT.plusMinutes(5);
    private static final LocalDateTime STARTED_AT = ACCEPTED_AT.plusMinutes(10);
    private static final LocalDateTime REPORTED_AT = STARTED_AT.plusHours(1);

    private final MaintenanceWorker worker =
            new MaintenanceWorker("W-1", "김담당", DayOfWeek.MONDAY);
    private final Assigner assigner = new Assigner("배정자");

    private Assignment assignment() {
        return new Assignment(worker, assigner, ASSIGNED_AT);
    }

    @Test
    @DisplayName("배정마다 조회 가능한 고유 ID를 가진다")
    void hasUniqueId() {
        Assignment first = assignment();
        Assignment second = assignment();

        assertTrue(first.getAssignmentId().startsWith("A-"));
        assertNotEquals(first.getAssignmentId(), second.getAssignmentId());
    }

    @Test
    @DisplayName("배정 수락은 수락 일시를 기록하지만 진행 중 업무량에서는 계속 센다")
    void acceptRecordsTimeAndKeepsAssignmentActive() {
        Assignment assignment = assignment();

        assignment.accept(ACCEPTED_AT);

        assertEquals(ACCEPTED_AT, assignment.getAcceptedAt().orElseThrow());
        assertTrue(assignment.isActive());
        assertThrows(IllegalStateException.class, () -> assignment.accept(ACCEPTED_AT));
    }

    @Test
    @DisplayName("반려된 배정은 수락할 수 없다")
    void rejectedAssignmentCannotBeAccepted() {
        Assignment assignment = assignment();
        assignment.reject(RejectType.PERSONAL_SCHEDULE, "병원", ACCEPTED_AT);

        assertThrows(IllegalStateException.class, () -> assignment.accept(STARTED_AT));
    }

    @Test
    @DisplayName("수락한 배정만 작업 보고서를 생성할 수 있다")
    void workReportRequiresAcceptance() {
        Assignment assignment = assignment();

        assertThrows(IllegalStateException.class, () -> assignment.createWorkReport(STARTED_AT));

        assignment.accept(ACCEPTED_AT);
        WorkReport report = assignment.createWorkReport(STARTED_AT);

        assertEquals(STARTED_AT, report.getStartedAt());
        assertEquals(report, assignment.getWorkReport().orElseThrow());
        assertTrue(assignment.isActive());
        assertThrows(IllegalStateException.class, () -> assignment.createWorkReport(STARTED_AT));
    }

    @Test
    @DisplayName("완료 보고가 끝나면 배정은 진행 중 업무량에서 빠진다")
    void completedReportMakesAssignmentInactive() {
        Assignment assignment = assignment();
        assignment.accept(ACCEPTED_AT);
        WorkReport report = assignment.createWorkReport(STARTED_AT);

        report.complete("조명 배선 교체", REPORTED_AT);

        assertFalse(assignment.isActive());
        assertEquals("조명 배선 교체", report.getContent().orElseThrow());
        assertEquals(REPORTED_AT, report.getReportedAt().orElseThrow());
        assertThrows(IllegalStateException.class,
                () -> assignment.reject(RejectType.PERSONAL_SCHEDULE, "병원", REPORTED_AT.plusMinutes(1)));
    }

    @Test
    @DisplayName("완료 보고는 한 번만 가능하고 시작 이전 시각으로 보고할 수 없다")
    void workReportValidatesCompletion() {
        Assignment assignment = assignment();
        assignment.accept(ACCEPTED_AT);
        WorkReport report = assignment.createWorkReport(STARTED_AT);

        assertThrows(IllegalArgumentException.class,
                () -> report.complete("처리", STARTED_AT.minusSeconds(1)));
        assertThrows(IllegalArgumentException.class,
                () -> report.complete(" ", REPORTED_AT));

        report.complete("처리 완료", REPORTED_AT);
        assertThrows(IllegalStateException.class,
                () -> report.complete("다시 보고", REPORTED_AT.plusMinutes(1)));
    }

    @Test
    @DisplayName("배정·수락·시작 시각은 시간 순서를 지켜야 한다")
    void lifecycleTimestampsMustBeOrdered() {
        Assignment assignment = assignment();

        assertThrows(IllegalArgumentException.class,
                () -> assignment.accept(ASSIGNED_AT.minusSeconds(1)));

        assignment.accept(ACCEPTED_AT);
        assertThrows(IllegalArgumentException.class,
                () -> assignment.createWorkReport(ACCEPTED_AT.minusSeconds(1)));
    }

    @Test
    @DisplayName("반려 시각은 배정 생명주기의 마지막 사건보다 이를 수 없다")
    void rejectionTimeMustFollowLatestEvent() {
        Assignment assignment = assignment();
        assignment.accept(ACCEPTED_AT);
        assignment.createWorkReport(STARTED_AT);

        assertThrows(IllegalArgumentException.class,
                () -> assignment.reject(RejectType.PERSONAL_SCHEDULE, "병원",
                        STARTED_AT.minusSeconds(1)));
        assertTrue(assignment.isActive());
    }
}
