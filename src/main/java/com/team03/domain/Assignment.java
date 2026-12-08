package com.team03.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * 배정 기록 한 건. WorkItem.assign()만 만든다 (Creator: WorkItem ◆ Assignment).
 *
 * <p>배정 수락과 작업 보고서의 생명주기를 함께 관리한다. 완료 보고가 끝난 배정과
 * 반려된 배정은 더 이상 진행 중 업무량으로 계산하지 않는다.
 */
public final class Assignment {
    private final String assignmentId;
    private final MaintenanceWorker worker;
    private final Assigner assigner;
    private final LocalDateTime assignedAt;
    private LocalDateTime acceptedAt;
    private LocalDateTime rejectedAt;
    private RejectType rejectType;
    private String rejectReason;
    private WorkReport workReport;

    Assignment(MaintenanceWorker worker, Assigner assigner, LocalDateTime assignedAt) {
        this("A-" + UUID.randomUUID(), worker, assigner, assignedAt);
    }

    Assignment(String assignmentId, MaintenanceWorker worker, Assigner assigner,
               LocalDateTime assignedAt) {
        this.assignmentId = Values.text(assignmentId, "assignmentId");
        this.worker = Objects.requireNonNull(worker, "worker");
        this.assigner = Objects.requireNonNull(assigner, "assigner");
        this.assignedAt = Objects.requireNonNull(assignedAt, "assignedAt");
    }

    public String getAssignmentId() { return assignmentId; }
    public MaintenanceWorker getWorker() { return worker; }
    public Assigner getAssigner() { return assigner; }
    public LocalDateTime getAssignedAt() { return assignedAt; }

    public synchronized Optional<LocalDateTime> getAcceptedAt() {
        return Optional.ofNullable(acceptedAt);
    }

    public synchronized Optional<LocalDateTime> getRejectedAt() {
        return Optional.ofNullable(rejectedAt);
    }

    public synchronized Optional<RejectType> getRejectType() {
        return Optional.ofNullable(rejectType);
    }

    public synchronized Optional<String> getRejectReason() {
        return Optional.ofNullable(rejectReason);
    }

    public synchronized Optional<WorkReport> getWorkReport() {
        return Optional.ofNullable(workReport);
    }

    //배정을 수락 - 수락 일시만 기록하며 세부 작업 상태는 WorkItem이 관리
    public synchronized void accept(LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        if (rejectedAt != null) {
            throw new IllegalStateException("A rejected assignment cannot be accepted");
        }
        if (acceptedAt != null) {
            throw new IllegalStateException("The assignment has already been accepted");
        }
        if (now.isBefore(assignedAt)) {
            throw new IllegalArgumentException("acceptedAt must not be before assignedAt");
        }
        acceptedAt = now;
    }

    //수락한 배정의 작업 시작 기록 생성, 한 배정에는 처리 결과가 최대 한 건
    public synchronized WorkReport createWorkReport(LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        if (rejectedAt != null) {
            throw new IllegalStateException("A rejected assignment cannot start work");
        }
        if (acceptedAt == null) {
            throw new IllegalStateException("Accept the assignment before starting work");
        }
        if (workReport != null) {
            throw new IllegalStateException("Work has already been started for this assignment");
        }
        if (now.isBefore(acceptedAt)) {
            throw new IllegalArgumentException("startedAt must not be before acceptedAt");
        }
        workReport = new WorkReport(now);
        return workReport;
    }

    //진행 중 배정 (반려 일시도 없고 완료 보고도 없는 배정. R1과 업무량의 기준)
    public synchronized boolean isActive() {
        return rejectedAt == null && !isReported();
    }

    //R2: 오늘 개인 일정으로 반려했을 경우 (부서 불일치 반려는 해당 x)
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
        LocalDateTime latestEvent = workReport != null ? workReport.getStartedAt()
                : acceptedAt != null ? acceptedAt : assignedAt;
        if (now.isBefore(latestEvent)) {
            throw new IllegalArgumentException("rejectedAt must not be before the latest assignment event");
        }
        this.rejectType = type;
        this.rejectReason = reason;
        this.rejectedAt = now;
    }

    //부서 불일치 반려 때 아직 완료되지 않은 작업 기록을 폐기
    synchronized void discardUnfinishedWorkReport() {
        if (workReport != null && workReport.isCompleted()) {
            throw new IllegalStateException("A completed work report cannot be discarded");
        }
        workReport = null;
    }

    private boolean isReported() {
        return workReport != null && workReport.isCompleted();
    }
}
