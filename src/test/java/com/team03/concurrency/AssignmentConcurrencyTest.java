package com.team03.concurrency;

import com.team03.domain.Facility;
import com.team03.domain.MaintenanceTask;
import com.team03.domain.MaintenanceWorker;
import com.team03.domain.Severity;
import com.team03.domain.TaskState;
import com.team03.domain.WorkItem;
import com.team03.support.TestWorld;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static com.team03.support.TestWorld.issue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 동시성(무결성) 검증. 계획서 3장 C-01 ~ C-03.
 * 여러 스레드를 latch로 동시에 출발시키고, 끝난 뒤 불변 조건을 확인한다.
 * 한 번 통과는 증거가 약하므로 시나리오마다 반복한다.
 */
class AssignmentConcurrencyTest {
    private static final int THREADS = 10;

    /** tasks를 동시에 출발시키고 결과(값 또는 예외)를 모은다. */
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
            for (Future<T> f : futures) {
                try {
                    results.add(f.get(10, TimeUnit.SECONDS));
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

    @RepeatedTest(100)
    @DisplayName("C-01 같은 세부 작업을 10개 스레드가 동시에 배정 → 성공은 정확히 1번, 배정 기록 1건")
    void c01_sameItemOnlyOnce() throws Exception {
        TestWorld world = TestWorld.builder(21).departments(1).workersPerDepartment(THREADS).noDayOff().build();
        String itemId = world.report(world.facilities.get(0), issue("조명", Severity.SEVERE)) + "-1";
        world.assign.chooseDepartment(itemId, "D-1");

        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (MaintenanceWorker w : world.workers) {
            tasks.add(() -> world.assign.assignItem(itemId, w.workerId()));
        }
        List<Object> results = raceAll(tasks);

        long success = results.stream().filter(Boolean.TRUE::equals).count();
        long rejected = results.stream().filter(r -> r instanceof IllegalStateException).count();
        assertEquals(1, success, "결과: " + results);
        assertEquals(THREADS - 1, rejected, "나머지는 '배정 대기 아님' 예외여야 함: " + results);

        WorkItem item = world.ledger.findWorkItem(itemId);
        assertEquals(1, item.getAssignments().size());
        assertEquals(TaskState.ASSIGNED, item.state());
        assertEquals(1, world.workers.stream().mapToInt(MaintenanceWorker::getWorkload).sum());
    }

    @RepeatedTest(100)
    @DisplayName("C-02 한 담당자에게 서로 다른 세부 작업 10건을 동시에 배정 → 성공은 정확히 3건 (R1)")
    void c02_workerNeverExceedsThree() throws Exception {
        TestWorld world = TestWorld.builder(22).departments(1).workersPerDepartment(2).noDayOff().build();
        MaintenanceWorker target = world.workers.get(0);
        Facility facility = world.facilities.get(0);
        List<String> itemIds = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            String id = world.report(facility, issue("항목" + i, Severity.MINOR)) + "-1";
            world.assign.chooseDepartment(id, "D-1");
            itemIds.add(id);
        }

        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (String id : itemIds) {
            tasks.add(() -> world.assign.assignItem(id, target.workerId()));
        }
        List<Object> results = raceAll(tasks);

        long success = results.stream().filter(Boolean.TRUE::equals).count();
        assertEquals(MaintenanceWorker.MAX_ACTIVE_ASSIGNMENTS, success, "결과: " + results);
        assertEquals(THREADS - success, results.stream().filter(Boolean.FALSE::equals).count(),
                "실패는 예외가 아니라 false(조건 미충족)여야 함: " + results);
        assertEquals(MaintenanceWorker.MAX_ACTIVE_ASSIGNMENTS, target.getWorkload());
        long assignedItems = itemIds.stream()
                .filter(id -> world.ledger.findWorkItem(id).state() == TaskState.ASSIGNED).count();
        assertEquals(success, assignedItems, "배정 완료 상태 수 = 담당자 쪽 배정 수 (양방향 일치)");
    }

    @RepeatedTest(20)
    @DisplayName("C-03 신고 50건을 동시에 등록 → 50건 모두 산정 · 목록에 누락 · 중복 없음")
    void c03_concurrentReports() throws Exception {
        TestWorld world = TestWorld.builder(23).facilities(5).build();
        int reports = 50;
        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < reports; i++) {
            Facility facility = world.facilities.get(i % world.facilities.size());
            String resultId = "R-C" + i;
            tasks.add(() -> world.inspection.reportIssues(facility.facilityId(), resultId,
                    List.of(issue("조명", Severity.MODERATE), issue("벤치", Severity.MINOR))).taskId());
        }
        List<Object> results = raceAll(tasks);

        Set<String> taskIds = new HashSet<>();
        for (Object r : results) {
            assertTrue(r instanceof String, "신고 실패: " + r);
            taskIds.add((String) r);
        }
        assertEquals(reports, taskIds.size());
        for (String taskId : taskIds) {
            MaintenanceTask task = world.ledger.findTask(taskId);
            assertEquals(TaskState.WAITING_ASSIGNMENT, task.state(), "산정 안 된 작업: " + taskId);
        }
        List<WorkItem> pending = world.assign.showPendingItems();
        assertEquals(reports * 2, pending.size());
        assertEquals(reports * 2, pending.stream().map(WorkItem::workItemId).distinct().count());
    }
}
