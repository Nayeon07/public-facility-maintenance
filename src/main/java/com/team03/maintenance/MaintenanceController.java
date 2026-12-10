package com.team03.maintenance;

import com.team03.domain.MaintenanceTask;
import com.team03.domain.RejectType;
import com.team03.domain.TaskLedger;
import com.team03.domain.TaskState;
import com.team03.domain.WorkItem;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

/** UC05 유지보수 처리의 시스템 진입점. */
public final class MaintenanceController {
    public static final ZoneId SERVICE_ZONE = ZoneId.of("Asia/Seoul");

    private final TaskLedger ledger;
    private final Clock clock;

    public MaintenanceController(TaskLedger ledger, Clock clock) {
        this.ledger = Objects.requireNonNull(ledger, "ledger");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public MaintenanceController(TaskLedger ledger) {
        this(ledger, Clock.system(SERVICE_ZONE));
    }

    /** 담당자가 현재 수락·시작·반려할 수 있는 활성 배정 작업 조회. */
    public List<WorkItem> showAssignedItems(String workerId) {
        return ledger.activeItemsForWorker(workerId);
    }

    /** 담당자가 현재 또는 과거에 배정받은 전체 작업 기록 조회. */
    public List<MaintenanceTask> showTaskRecords(String workerId) {
        return ledger.tasksForWorker(workerId);
    }

    //배정 ID로 자신의 배정을 수락 (세부 작업 상태는 ASSIGNED 유지)
    public void acceptAssignment(String assignmentId, String workerId) {
        WorkItem item = ledger.findWorkItemByAssignment(assignmentId);
        item.acceptAssignment(workerId, now());
    }

    //수락한 세부 작업의 처리 시작
    public void startWork(String workItemId, String workerId) {
        LocalDateTime now = now();
        WorkItem item = ledger.findWorkItem(workItemId);
        MaintenanceTask task = ledger.findTaskForWorkItem(workItemId);
        TaskState before = item.state();
        item.startWork(workerId, now);
        task.recordItemChange(item, before, item.state(), "작업 시작", now);
    }

    //처리 내용 제출 및 세부 작업을 검토 대기로 전환
    public void submitWorkReport(String workItemId, String workerId, String content) {
        LocalDateTime now = now();
        WorkItem item = ledger.findWorkItem(workItemId);
        MaintenanceTask task = ledger.findTaskForWorkItem(workItemId);
        TaskState before = item.state();
        item.submitWorkReport(workerId, content, now);
        task.recordItemChange(item, before, item.state(), "완료 보고", now);
    }

    //현재 배정을 반려하고 세부 작업의 배정 대기 전환을 작업 이력에 기록
    public void rejectAssignment(String assignmentId, String workerId,
                                 RejectType type, String reason) {
        LocalDateTime now = now();
        WorkItem item = ledger.findWorkItemByAssignment(assignmentId);
        MaintenanceTask task = ledger.findTaskForWorkItem(item.workItemId());
        TaskState before = item.state();
        item.rejectAssignment(workerId, type, reason, now);
        task.recordItemChange(item, before, item.state(), "배정 반려", now);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
