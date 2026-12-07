package com.team03.concurrency;

import static com.team03.support.TestWorld.issue;
import static org.junit.jupiter.api.Assertions.assertEquals;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;

/** UC05의 중복 요청과 동시 완료에 대한 무결성 검증. */
class MaintenanceConcurrencyTest {
    private static final int THREADS = 10;

    @RepeatedTest(30)
    @DisplayName("C-04 같은 수락·시작·완료 요청이 동시에 와도 단계별 성공은 한 번뿐이다")
    void lifecycleOperationSucceedsOnce() throws Exception {
        TestWorld world = TestWorld.builder(41)
                .departments(1).workersPerDepartment(2).noDayOff().build();
        String taskId = world.report(world.facilities.get(0), issue("조명", Severity.SEVERE));
        String itemId = taskId + "-1";
        MaintenanceWorker worker = assign(world, itemId, "D-1");
        Assignment assignment = world.ledger.findWorkItem(itemId).getAssignments().get(0);

        assertSingleSuccess(race(() ->
                world.maintenance.acceptAssignment(assignment.getAssignmentId(), worker.workerId())));
        assertSingleSuccess(race(() -> world.maintenance.startWork(itemId, worker.workerId())));
        assertSingleSuccess(race(() ->
                world.maintenance.submitWorkReport(itemId, worker.workerId(), "처리 완료")));

        MaintenanceTask task = world.ledger.findTask(taskId);
        assertEquals(TaskState.PENDING_REVIEW, task.state());
        assertEquals(2, task.histories().size());
        assertEquals(1, task.workReports().size());
    }

    @RepeatedTest(30)
    @DisplayName("C-05 여러 세부 작업이 동시에 완료돼도 시설 유지보수 횟수는 한 번만 증가한다")
    void concurrentReportsIncreaseCountOnce() throws Exception {
        TestWorld world = TestWorld.builder(42)
                .departments(1).workersPerDepartment(3).noDayOff().build();
        Facility facility = world.facilities.get(0);
        int initialCount = facility.getMaintenanceCount();
        String taskId = world.report(facility,
                issue("조명", Severity.SEVERE), issue("벤치", Severity.MODERATE));

        List<Callable<Boolean>> reports = new ArrayList<>();
        for (int n = 1; n <= 2; n++) {
            String itemId = taskId + "-" + n;
            MaintenanceWorker worker = assign(world, itemId, "D-1");
            Assignment assignment = world.ledger.findWorkItem(itemId).getAssignments().get(0);
            world.maintenance.acceptAssignment(assignment.getAssignmentId(), worker.workerId());
            world.maintenance.startWork(itemId, worker.workerId());
            reports.add(() -> {
                world.maintenance.submitWorkReport(itemId, worker.workerId(), "처리 완료");
                return true;
            });
        }

        List<Object> results = raceAll(reports);
        assertEquals(2, results.stream().filter(Boolean.TRUE::equals).count(), "결과: " + results);

        MaintenanceTask task = world.ledger.findTask(taskId);
        assertEquals(TaskState.PENDING_REVIEW, task.state());
        assertEquals(initialCount + 1, facility.getMaintenanceCount());
        assertEquals(2, task.workReports().size());
        assertEquals(4, task.histories().size());
    }

    @RepeatedTest(30)
    @DisplayName("C-06 같은 배정을 동시에 반려해도 반려 성공은 한 번뿐이다")
    void rejectionSucceedsOnce() throws Exception {
        TestWorld world = TestWorld.builder(43)
                .departments(1).workersPerDepartment(2).noDayOff().build();
        String taskId = world.report(world.facilities.get(0), issue("배수구", Severity.MINOR));
        String itemId = taskId + "-1";
        MaintenanceWorker worker = assign(world, itemId, "D-1");
        WorkItem item = world.ledger.findWorkItem(itemId);
        Assignment assignment = item.getAssignments().get(0);

        List<Object> results = race(() -> world.maintenance.rejectAssignment(
                assignment.getAssignmentId(), worker.workerId(),
                RejectType.PERSONAL_SCHEDULE, "개인 일정"));

        assertSingleSuccess(results);
        assertEquals(TaskState.WAITING_ASSIGNMENT, item.state());
        assertEquals(RejectType.PERSONAL_SCHEDULE, assignment.getRejectType().orElseThrow());
        MaintenanceTask task = world.ledger.findTask(taskId);
        assertEquals(1, task.histories().size());
        assertEquals("배정 반려", task.histories().get(0).content());
    }

    private static MaintenanceWorker assign(TestWorld world, String itemId, String deptId) {
        MaintenanceWorker worker = world.assign.chooseDepartment(itemId, deptId).get(0);
        assertTrue(world.assign.assignItem(itemId, worker.workerId()));
        return worker;
    }

    private static List<Object> race(ThrowingAction action) throws InterruptedException {
        List<Callable<Boolean>> calls = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            calls.add(() -> {
                action.run();
                return true;
            });
        }
        return raceAll(calls);
    }

    private static void assertSingleSuccess(List<Object> results) {
        assertEquals(1, results.stream().filter(Boolean.TRUE::equals).count(), "결과: " + results);
        assertEquals(THREADS - 1,
                results.stream().filter(IllegalStateException.class::isInstance).count(),
                "나머지는 상태 검증에 실패해야 한다: " + results);
    }

    private static <T> List<Object> raceAll(List<Callable<T>> tasks) throws InterruptedException {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return task.call();
                }));
            }
            ready.await();
            go.countDown();
            List<Object> results = new ArrayList<>();
            for (Future<T> future : futures) {
                try {
                    results.add(future.get(10, TimeUnit.SECONDS));
                } catch (ExecutionException e) {
                    results.add(e.getCause());
                } catch (java.util.concurrent.TimeoutException e) {
                    throw new AssertionError("10초 안에 끝나지 않음 (교착 상태 의심)", e);
                }
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @FunctionalInterface
    private interface ThrowingAction {
        void run();
    }
}
