package com.team03.integration;

import static com.team03.support.TestWorld.issue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.team03.domain.Assignment;
import com.team03.domain.Facility;
import com.team03.domain.MaintenanceTask;
import com.team03.domain.MaintenanceWorker;
import com.team03.domain.RejectType;
import com.team03.domain.Severity;
import com.team03.domain.TaskState;
import com.team03.domain.WorkItem;
import com.team03.support.TestWorld;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** UC03 신고부터 UC05 완료 보고까지 연결한 통합 시나리오. */
class Uc05IntegrationTest {

    @Test
    @DisplayName("IT-05 개인 일정 반려 → 같은 부서 재배정 → 완료 보고 → 검토 대기")
    void personalRejectionThenReassignment() {
        TestWorld world = TestWorld.builder(31)
                .departments(1).workersPerDepartment(3).noDayOff().build();
        Facility facility = world.facilities.get(0);
        int initialCount = facility.getMaintenanceCount();
        String taskId = world.report(facility, issue("조명", Severity.SEVERE));
        String itemId = taskId + "-1";
        WorkItem item = world.ledger.findWorkItem(itemId);

        List<MaintenanceWorker> firstCandidates = world.assign.chooseDepartment(itemId, "D-1");
        MaintenanceWorker first = firstCandidates.get(0);
        assertTrue(world.assign.assignItem(itemId, first.workerId()));
        Assignment firstAssignment = item.getAssignments().get(0);

        world.maintenance.rejectAssignment(firstAssignment.getAssignmentId(), first.workerId(),
                RejectType.PERSONAL_SCHEDULE, "병원 진료");

        assertEquals(TaskState.WAITING_ASSIGNMENT, item.state());
        assertEquals("D-1", item.getDepartment().orElseThrow().deptId());
        List<MaintenanceWorker> retryCandidates = world.assign.chooseDepartment(itemId, "D-1");
        assertFalse(retryCandidates.contains(first));

        MaintenanceWorker replacement = retryCandidates.get(0);
        assertTrue(world.assign.assignItem(itemId, replacement.workerId()));
        Assignment replacementAssignment = item.getAssignments().get(1);
        world.maintenance.acceptAssignment(replacementAssignment.getAssignmentId(), replacement.workerId());
        world.maintenance.startWork(itemId, replacement.workerId());
        world.maintenance.submitWorkReport(itemId, replacement.workerId(), "조명 배선 교체 완료");

        MaintenanceTask task = world.ledger.findTask(taskId);
        assertEquals(TaskState.PENDING_REVIEW, task.state());
        assertEquals(initialCount + 1, facility.getMaintenanceCount());
        assertEquals(3, task.histories().size());
        assertEquals("조명 배선 교체 완료",
                world.inspection.openReview(taskId).reports().get(1).getContent().orElseThrow());
    }

    @Test
    @DisplayName("IT-06 처리 중 부서 불일치 반려 → 새 부서 재배정 → 새 보고서로 완료")
    void departmentMismatchThenReassignment() {
        TestWorld world = TestWorld.builder(32)
                .departments(2).workersPerDepartment(2).noDayOff().build();
        String taskId = world.report(world.facilities.get(0), issue("기둥", Severity.MODERATE));
        String itemId = taskId + "-1";
        WorkItem item = world.ledger.findWorkItem(itemId);

        MaintenanceWorker first = world.assign.chooseDepartment(itemId, "D-1").get(0);
        assertTrue(world.assign.assignItem(itemId, first.workerId()));
        Assignment firstAssignment = item.getAssignments().get(0);
        world.maintenance.acceptAssignment(firstAssignment.getAssignmentId(), first.workerId());
        world.maintenance.startWork(itemId, first.workerId());

        world.maintenance.rejectAssignment(firstAssignment.getAssignmentId(), first.workerId(),
                RejectType.DEPARTMENT_MISMATCH, "도장팀 작업으로 확인");

        assertEquals(TaskState.WAITING_ASSIGNMENT, item.state());
        assertTrue(item.getDepartment().isEmpty());
        assertTrue(firstAssignment.getWorkReport().isEmpty());

        MaintenanceWorker replacement = world.assign.chooseDepartment(itemId, "D-2").get(0);
        assertTrue(world.assign.assignItem(itemId, replacement.workerId()));
        Assignment replacementAssignment = item.getAssignments().get(1);
        world.maintenance.acceptAssignment(replacementAssignment.getAssignmentId(), replacement.workerId());
        world.maintenance.startWork(itemId, replacement.workerId());
        world.maintenance.submitWorkReport(itemId, replacement.workerId(), "기둥 재도장 완료");

        MaintenanceTask task = world.ledger.findTask(taskId);
        assertEquals(TaskState.PENDING_REVIEW, task.state());
        assertEquals(4, task.histories().size(), "반려에 따른 배정 대기 전환을 작업 이력에 기록한다");
        assertEquals(1, task.workReports().size());
        assertEquals("기둥 재도장 완료", task.workReports().get(1).getContent().orElseThrow());
    }
}
