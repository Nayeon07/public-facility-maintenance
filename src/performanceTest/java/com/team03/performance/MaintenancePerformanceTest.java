package com.team03.performance;

import static com.team03.support.TestWorld.issue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.team03.domain.Assignment;
import com.team03.domain.Facility;
import com.team03.domain.MaintenanceTask;
import com.team03.domain.MaintenanceWorker;
import com.team03.domain.Severity;
import com.team03.domain.TaskState;
import com.team03.domain.WorkItem;
import com.team03.support.TestWorld;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * 현재 순수 Java 도메인 계층의 기준 성능을 확인한다.
 * 네트워크·DB가 없는 상태의 회귀 기준이며 서버 응답 시간 SLA가 아니다.
 */
@Tag("performance")
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class MaintenancePerformanceTest {
    private static final long REFERENCE_LIMIT_MS = 5_000;

    @Test
    @DisplayName("P-01 신고 1,000건의 위험도 산정과 배정 대기 목록 정렬")
    void evaluatesAndSortsOneThousandReports() {
        TestWorld world = TestWorld.builder(51)
                .facilities(100).departments(4).workersPerDepartment(10).build();

        long started = System.nanoTime();
        List<String> taskIds = world.reportRandom(1_000, 3);
        List<WorkItem> pending = world.assign.showPendingItems();
        long elapsedMs = elapsedMillis(started);

        assertEquals(1_000, taskIds.size());
        assertTrue(pending.size() >= 1_000 && pending.size() <= 3_000);
        assertTrue(pending.stream().allMatch(item -> item.state() == TaskState.WAITING_ASSIGNMENT));
        assertWithinReference("P-01", elapsedMs, pending.size());
    }

    @Test
    @DisplayName("P-02 유지보수 작업 500건의 배정부터 완료 보고까지 처리")
    void processesFiveHundredMaintenanceTasks() {
        TestWorld world = TestWorld.builder(52)
                .facilities(50).departments(1).workersPerDepartment(10).noDayOff().build();

        long started = System.nanoTime();
        for (int n = 0; n < 500; n++) {
            Facility facility = world.facilities.get(n % world.facilities.size());
            String taskId = world.report(facility, issue("시설물-" + n, Severity.MODERATE));
            String itemId = taskId + "-1";
            MaintenanceWorker worker = world.assign.chooseDepartment(itemId, "D-1").get(0);
            assertTrue(world.assign.assignItem(itemId, worker.workerId()));

            Assignment assignment = world.ledger.findWorkItem(itemId).getAssignments().get(0);
            world.maintenance.acceptAssignment(assignment.getAssignmentId(), worker.workerId());
            world.maintenance.startWork(itemId, worker.workerId());
            world.maintenance.submitWorkReport(itemId, worker.workerId(), "처리 완료");
        }
        long elapsedMs = elapsedMillis(started);

        List<MaintenanceTask> pendingReviews = world.ledger.pendingReviews(world.manager.managerId());
        assertEquals(500, pendingReviews.size());
        assertTrue(pendingReviews.stream().allMatch(task ->
                task.state() == TaskState.PENDING_REVIEW && task.workReports().size() == 1));
        assertWithinReference("P-02", elapsedMs, pendingReviews.size());
    }

    private static long elapsedMillis(long startedNanos) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos);
    }

    private static void assertWithinReference(String scenario, long elapsedMs, int processed) {
        double throughput = elapsedMs == 0 ? processed : processed * 1_000.0 / elapsedMs;
        System.out.printf("%s processed=%d elapsed=%dms throughput=%.1f/s%n",
                scenario, processed, elapsedMs, throughput);
        assertTrue(elapsedMs < REFERENCE_LIMIT_MS,
                scenario + " 기준 시간 초과: " + elapsedMs + "ms");
    }
}
