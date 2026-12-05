package com.team03.maintenance;

import com.team03.domain.MaintenanceTask;
import com.team03.domain.RejectType;
import com.team03.domain.TaskLedger;
import com.team03.domain.TaskState;
import com.team03.domain.WorkItem;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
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

    //배정 ID로 자신의 배정을 수락 (세부 작업 상태는 ASSIGNED 유지)
    public void acceptAssignment(String assignmentId, String workerId) {
        LocalDateTime now = now();
        WorkItem item = ledger.findWorkItemByAssignment(assignmentId);
        MaintenanceTask task = ledger.findTaskForWorkItem(item.workItemId());
        TaskState before = item.state();
        item.acceptAssignment(workerId, now);
        task.recordItemChange(item, before, item.state(), "배정 수락", now);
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

    //현재 배정을 반려 (반려 정보는 Assignment가 관리하며 별도 TaskHistory는 만들지 않음)
    public void rejectAssignment(String assignmentId, String workerId,
                                 RejectType type, String reason) {
        WorkItem item = ledger.findWorkItemByAssignment(assignmentId);
        item.rejectAssignment(workerId, type, reason, now());
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
