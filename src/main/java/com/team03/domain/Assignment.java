package com.team03.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

/**
 * 배정 기록 한 건. WorkItem.assign()만 만든다 (Creator: WorkItem ◆ Assignment).
 *
 * <p>UC04 부분: 생성, isActive, isPersonalRejectedOn.
 * reject는 UC05(나연님) 몫이지만 UC04의 제외 조건 R2 테스트에 필요해 DCD 시그니처대로 최소 구현했다.
 * accept, createWorkReport는 UC05에서 채운다.
 */
public final class Assignment {
    private final MaintenanceWorker worker;
    private final Assigner assigner;
    private final LocalDateTime assignedAt;
    private LocalDateTime rejectedAt;
    private RejectType rejectType;
    private String rejectReason;

    Assignment(MaintenanceWorker worker, Assigner assigner, LocalDateTime assignedAt) {
        this.worker = Objects.requireNonNull(worker, "worker");
        this.assigner = Objects.requireNonNull(assigner, "assigner");
        this.assignedAt = Objects.requireNonNull(assignedAt, "assignedAt");
    }

    public MaintenanceWorker getWorker() { return worker; }
    public Assigner getAssigner() { return assigner; }
    public LocalDateTime getAssignedAt() { return assignedAt; }

    public synchronized Optional<RejectType> getRejectType() {
        return Optional.ofNullable(rejectType);
    }

    public synchronized Optional<String> getRejectReason() {
        return Optional.ofNullable(rejectReason);
    }

    /** 진행 중 배정 = 반려 일시도 없고 완료 보고도 없는 배정. R1과 업무량의 기준. */
    public synchronized boolean isActive() {
        return rejectedAt == null && !isReported();
    }

    /** R2: 오늘 개인 일정으로 반려했는가. 부서 불일치 반려는 해당하지 않는다. */
    public synchronized boolean isPersonalRejectedOn(LocalDate today) {
        Objects.requireNonNull(today, "today");
        return rejectType == RejectType.PERSONAL_SCHEDULE
                && rejectedAt.toLocalDate().equals(today);
    }

    public synchronized void reject(RejectType type, String reason, LocalDateTime now) {
        Objects.requireNonNull(type, "type");
        Values.text(reason, "reason");
        Objects.requireNonNull(now, "now");
        if (!isActive()) {
            throw new IllegalStateException("Only an active assignment can be rejected");
        }
        this.rejectType = type;
        this.rejectReason = reason;
        this.rejectedAt = now;
    }

    // TODO(UC05): 완료 보고(WorkReport)가 생기면 그 보고 일시가 있는지로 바꾼다.
    private boolean isReported() {
        return false;
    }
}
