package com.team03.integration;

import com.team03.domain.Department;
import com.team03.domain.Facility;
import com.team03.domain.ItemView;
import com.team03.domain.JudgmentInput;
import com.team03.domain.MaintenanceWorker;
import com.team03.domain.RejectType;
import com.team03.domain.RepairInput;
import com.team03.domain.ReviewDecision;
import com.team03.domain.RiskAssessment;
import com.team03.domain.Severity;
import com.team03.domain.TaskState;
import com.team03.domain.WorkItem;
import com.team03.inspection.ReviewOutcome;
import com.team03.support.TestWorld;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.team03.support.TestWorld.issue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 통합 테스트 1단계: UC03(진솔) + UC04(곽경민).
 * 시나리오 ID는 개발/통합테스트_성능검증_계획.md 2장과 같다.
 * 모든 흐름은 UC03 입구(InspectionController)에서 시작한다.
 */
class Uc03Uc04IntegrationTest {

    @Test
    @DisplayName("IT-01 신고 → 위험도 자동 산정 → 배정 대기 목록 노출")
    void it01_reportToPendingList() {
        TestWorld world = TestWorld.builder(1).build();
        Facility facility = world.facilities.get(0);
        LocalDate today = LocalDate.of(2026, 12, 4);
        int age = facility.getAge(today);
        int count = facility.getMaintenanceCount();

        String taskId = world.report(facility, issue("조명", Severity.SEVERE), issue("벤치", Severity.MINOR));

        // 기대 점수는 명세 3장 표로 테스트 안에서 직접 계산해서 비교한다
        int expectedSevere = expectedScore(100, age, count);
        int expectedMinor = expectedScore(30, age, count);
        WorkItem light = world.ledger.findWorkItem(taskId + "-1");
        WorkItem bench = world.ledger.findWorkItem(taskId + "-2");
        assertEquals(expectedSevere, light.getRisk().getScore());
        assertEquals(expectedMinor, bench.getRisk().getScore());
        assertEquals(TaskState.WAITING_ASSIGNMENT, light.state());
        assertEquals(TaskState.WAITING_ASSIGNMENT, world.ledger.findTask(taskId).state());

        List<String> listed = world.assign.showPendingItems().stream().map(WorkItem::workItemId).toList();
        assertEquals(List.of(taskId + "-1", taskId + "-2"), listed);
        // 추적 가능성: 세부 작업 → 작업 → 점검 결과 → 시설 · 신고자까지 따라갈 수 있다
        assertEquals(facility, world.ledger.findTask(taskId).origin().facility());
        assertEquals("M-1", world.ledger.findTask(taskId).origin().manager().managerId());
    }

    @Test
    @DisplayName("IT-02 신고 300건: 목록이 등급 → 점수 → 산정 일시 순이고, 같은 입력이면 같은 순서")
    void it02_pendingListOrderAndDeterminism() {
        TestWorld a = TestWorld.builder(7).facilities(30).build();
        TestWorld b = TestWorld.builder(7).facilities(30).build();
        a.reportRandom(300, 3);
        b.reportRandom(300, 3);

        List<WorkItem> list = a.assign.showPendingItems();
        assertTrue(list.size() >= 300);
        for (int i = 1; i < list.size(); i++) {
            RiskAssessment prev = list.get(i - 1).getRisk();
            RiskAssessment cur = list.get(i).getRisk();
            assertTrue(inOrder(prev, cur), "순서 어긋남: " + (i - 1) + "번 " + prev + " → " + i + "번 " + cur);
        }
        // 작업 ID(UUID)는 다르지만 시설 · 부분 · 손상 정도 · 점수의 순서는 완전히 같아야 한다 (명세 6장 일관성)
        assertEquals(signature(list), signature(b.assign.showPendingItems()));
    }

    @Test
    @DisplayName("IT-03 부서 지정 → 휴무 · 3건 이상 제외 · 업무량 순 추천 → 확정 → 업무량 +1")
    void it03_departmentCandidatesAssign() {
        TestWorld world = TestWorld.builder(3).departments(1).workersPerDepartment(5).noDayOff().build();
        Department dept = world.departments.get(0);
        MaintenanceWorker busy = world.workers.get(0);
        MaintenanceWorker one = world.workers.get(1);
        Facility facility = world.facilities.get(0);

        // busy 3건, one 1건 배정해 둔다
        for (int i = 0; i < 4; i++) {
            String id = world.report(facility, issue("사전" + i, Severity.MINOR)) + "-1";
            world.assign.chooseDepartment(id, dept.deptId());
            assertTrue(world.assign.assignItem(id, i < 3 ? busy.workerId() : one.workerId()));
        }

        String itemId = world.report(facility, issue("조명", Severity.SEVERE)) + "-1";
        ItemView view = world.assign.selectItem(itemId);
        assertEquals(Optional.empty(), view.departmentName());

        List<MaintenanceWorker> candidates = world.assign.chooseDepartment(itemId, dept.deptId());
        assertFalse(candidates.contains(busy), "R1: 진행 중 3건은 제외");
        assertEquals(4, candidates.size());
        assertEquals(one, candidates.get(candidates.size() - 1), "업무량 1건인 사람이 0건인 사람들 뒤");
        for (int i = 1; i < candidates.size(); i++) {
            assertTrue(candidates.get(i - 1).getWorkload() <= candidates.get(i).getWorkload());
        }

        MaintenanceWorker chosen = candidates.get(0);
        assertTrue(world.assign.assignItem(itemId, chosen.workerId()));
        assertEquals(1, chosen.getWorkload());
        assertEquals(TaskState.ASSIGNED, world.ledger.findWorkItem(itemId).state());
        assertFalse(world.assign.showPendingItems().stream().anyMatch(i -> i.workItemId().equals(itemId)));
        // 추적 가능성: 배정 기록에 담당자 · 배정자 · 일시가 남는다
        var record = world.ledger.findWorkItem(itemId).getAssignments().get(0);
        assertEquals(chosen, record.getWorker());
        assertEquals("배정자", record.getAssigner().name());
        assertEquals(LocalDateTime.ofInstant(world.clock.instant(), world.clock.getZone()), record.getAssignedAt());
    }

    @Test
    @DisplayName("IT-03b 정기 휴무일인 담당자는 그날 후보에서 빠지고 다음 날 다시 나온다 (R4)")
    void it03b_dayOff() {
        TestWorld friday = TestWorld.builder(4).departments(1).workersPerDepartment(6).build();
        String itemId = friday.report(friday.facilities.get(0), issue("조명", Severity.MINOR)) + "-1";
        List<MaintenanceWorker> candidates = friday.assign.chooseDepartment(itemId, "D-1");
        for (MaintenanceWorker w : friday.workers) {
            assertEquals(w.dayOff() != DayOfWeek.FRIDAY, candidates.contains(w), w + " 휴무 " + w.dayOff());
        }
    }

    @Test
    @DisplayName("IT-04 추천 뒤 확정 전에 개인 일정 반려 → 확정 거절(false) · 배정 대기 유지 · 다음 추천에서 제외")
    void it04_rejectBetweenRecommendAndConfirm() {
        TestWorld world = TestWorld.builder(5).departments(1).workersPerDepartment(3).noDayOff().build();
        Facility facility = world.facilities.get(0);
        MaintenanceWorker kim = world.workers.get(0);

        String first = world.report(facility, issue("벤치", Severity.MINOR)) + "-1";
        world.assign.chooseDepartment(first, "D-1");
        assertTrue(world.assign.assignItem(first, kim.workerId()));

        String second = world.report(facility, issue("조명", Severity.SEVERE)) + "-1";
        assertTrue(world.assign.chooseDepartment(second, "D-1").contains(kim));

        var firstAssignment = world.ledger.findWorkItem(first).getAssignments().get(0);
        world.maintenance.rejectAssignment(firstAssignment.getAssignmentId(), kim.workerId(),
                RejectType.PERSONAL_SCHEDULE, "병원");

        assertFalse(world.assign.assignItem(second, kim.workerId()));
        assertEquals(TaskState.WAITING_ASSIGNMENT, world.ledger.findWorkItem(second).state());
        assertTrue(world.ledger.findWorkItem(second).getAssignments().isEmpty());
        assertFalse(world.assign.chooseDepartment(second, "D-1").contains(kim));
        // 다른 사람으로는 바로 배정된다
        assertTrue(world.assign.assignItem(second, world.workers.get(1).workerId()));
    }

    @Test
    @DisplayName("IT-07a Non-Pass → 후속 작업이 UC04로 넘어와 새로 산정 · 부서 비어 있음 (누적 횟수 +1은 T14 결정 후)")
    void it07a_nonPassFollowUpIsReevaluated() {
        TestWorld world = TestWorld.builder(6).departments(1).noDayOff().build();
        Facility facility = world.facilities.get(0);
        String taskId = world.report(facility, issue("조명", Severity.MINOR), issue("벤치", Severity.MINOR));
        assignAndReport(world, taskId, 2);

        ReviewOutcome outcome = world.inspection.confirmReview(taskId, List.of(
                new JudgmentInput(1, ReviewDecision.NON_PASS, new RepairInput("다시 깜빡임", Severity.SEVERE, "배선 교체")),
                new JudgmentInput(2, ReviewDecision.PASS, null)));

        String followUp = outcome.followUpTaskId().orElseThrow();
        assertEquals(TaskState.COMPLETED, world.ledger.findTask(taskId).state());
        WorkItem redo = world.ledger.findWorkItem(followUp + "-1");
        assertEquals("조명", redo.part());
        assertEquals(TaskState.WAITING_ASSIGNMENT, redo.state());
        assertEquals(Optional.empty(), redo.getDepartment());
        int age = facility.getAge(LocalDate.ofInstant(world.clock.instant(), world.clock.getZone()));
        assertEquals(expectedScore(100, age, facility.getMaintenanceCount()), redo.getRisk().getScore());
        assertEquals(List.of(followUp + "-1"),
                world.assign.showPendingItems().stream().map(WorkItem::workItemId).toList());
    }

    @Test
    @DisplayName("IT-08 모든 항목 PASS → 작업 완료, 후속 작업 없음, 목록에 다시 나타나지 않음")
    void it08_passCompletesTask() {
        TestWorld world = TestWorld.builder(8).departments(1).noDayOff().build();
        String taskId = world.report(world.facilities.get(0), issue("조명", Severity.MODERATE));
        assignAndReport(world, taskId, 1);

        ReviewOutcome outcome = world.inspection.confirmReview(taskId,
                List.of(new JudgmentInput(1, ReviewDecision.PASS, null)));

        assertEquals(Optional.empty(), outcome.followUpTaskId());
        assertEquals(TaskState.COMPLETED, world.ledger.findTask(taskId).state());
        assertTrue(world.assign.showPendingItems().isEmpty());
    }

    // ---------------------------------------------------------------

    /** 배정 확정 후 UC05의 수락 → 작업 시작 → 완료 보고를 수행한다. */
    private static void assignAndReport(TestWorld world, String taskId, int items) {
        for (int n = 1; n <= items; n++) {
            String id = taskId + "-" + n;
            world.assign.chooseDepartment(id, "D-1");
            MaintenanceWorker w = world.workers.get((n - 1) % world.workers.size());
            assertTrue(world.assign.assignItem(id, w.workerId()));
            var assignment = world.ledger.findWorkItem(id).getAssignments().get(0);
            world.maintenance.acceptAssignment(assignment.getAssignmentId(), w.workerId());
            world.maintenance.startWork(id, w.workerId());
            world.maintenance.submitWorkReport(id, w.workerId(), "처리 완료");
        }
        assertEquals(TaskState.PENDING_REVIEW, world.ledger.findTask(taskId).state());
        assertEquals(items, world.inspection.openReview(taskId).reports().size());
        assertTrue(world.inspection.openReview(taskId).reports().values().stream()
                .allMatch(report -> report.isCompleted()
                        && report.getContent().orElseThrow().equals("처리 완료")));
    }

    private static int expectedScore(int inspectionPoints, int age, int count) {
        int agePts = age < 5 ? 20 : age < 10 ? 40 : age < 15 ? 60 : age < 20 ? 80 : 100;
        int countPts = count == 0 ? 0 : count == 1 ? 30 : count == 2 ? 60 : 100;
        return (50 * inspectionPoints + 30 * agePts + 20 * countPts) / 100;
    }

    private static boolean inOrder(RiskAssessment a, RiskAssessment b) {
        if (a.getGrade() != b.getGrade()) return a.getGrade() < b.getGrade();
        if (a.getScore() != b.getScore()) return a.getScore() > b.getScore();
        return !a.getAssessedAt().isAfter(b.getAssessedAt());
    }

    private static List<String> signature(List<WorkItem> items) {
        List<String> out = new ArrayList<>();
        for (WorkItem i : items) {
            out.add(i.part() + "/" + i.severity() + "/" + i.getRisk().getScore() + "/" + i.getRisk().getAssessedAt());
        }
        return out;
    }

    @Test
    @DisplayName("IT-02b 데이터 생성기: 같은 시드 → 같은 시설 데이터, 다른 시드 → 다른 데이터")
    void generatorIsDeterministic() {
        TestWorld a = TestWorld.builder(11).build();
        TestWorld b = TestWorld.builder(11).build();
        TestWorld c = TestWorld.builder(12).build();
        assertEquals(a.facilities.get(3).installedAt(), b.facilities.get(3).installedAt());
        assertNotEquals(
                a.facilities.stream().map(Facility::installedAt).toList(),
                c.facilities.stream().map(Facility::installedAt).toList());
    }
}
