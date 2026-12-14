package com.team03.domain;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class WorkItem {
    private final String workItemId;
    private final int itemNo;
    private final String part;
    private final String observation;
    private final Severity severity;
    private final String repairNeeded;
    private volatile TaskState state = TaskState.CREATED;

    // ---- UC04 ----
    private RiskAssessment risk;
    private Department department;
    private final List<Assignment> assignments = new ArrayList<>();

    WorkItem(String taskId, int itemNo, String part, String observation, Severity severity, String repairNeeded) {
        if (itemNo < 1) {
            throw new IllegalArgumentException("itemNo must be positive");
        }
        this.workItemId = Values.text(taskId, "taskId") + "-" + itemNo;
        this.itemNo = itemNo;
        this.part = Values.text(part, "part");
        this.observation = Values.text(observation, "observation");
        this.severity = Objects.requireNonNull(severity, "severity");
        this.repairNeeded = Values.text(repairNeeded, "repairNeeded");
    }

    /** 작업 ID + "-" + 항목 번호. 예: "T-301-1". */
    public String workItemId() { return workItemId; }
    public int itemNo() { return itemNo; }
    public String part() { return part; }
    public String observation() { return observation; }
    public Severity severity() { return severity; }
    public String repairNeeded() { return repairNeeded; }
    public TaskState state() { return state; }

    void complete() {
        state = TaskState.COMPLETED;
    }

    // ================= UC04 =================

    /**
     * 손상 정도(내 것) + 시설의 노후도·누적 횟수(작업이 넘겨줌)로 위험도를 산정한다.
     * 작업 생성 상태에서 한 번만 하며, 끝나면 배정 대기가 된다.
     */
    synchronized void evaluateRisk(int age, int count, int dailyUsers, RiskCriteria criteria,
                                   LocalDateTime now) {
        Objects.requireNonNull(criteria, "criteria");
        Objects.requireNonNull(now, "now");
        if (state != TaskState.CREATED) {
            throw new IllegalStateException("Risk is evaluated only for a new item: " + workItemId);
        }
        RiskCriteria.Result result = criteria.evaluate(severity, age, count, dailyUsers);
        risk = new RiskAssessment(result.score(), result.grade(), now,
                result.points().age(), result.points().count());
        changeState(TaskState.WAITING_ASSIGNMENT);
    }

    public boolean isPending() {
        return state == TaskState.WAITING_ASSIGNMENT;
    }

    public synchronized RiskAssessment getRisk() {
        if (risk == null) {
            throw new IllegalStateException("Risk has not been evaluated yet: " + workItemId);
        }
        return risk;
    }

    public synchronized ItemView getDetail() {
        RiskAssessment r = getRisk();
        return new ItemView(workItemId, part, observation, severity, repairNeeded, state,
                r.getScore(), r.getGrade(), r.getAssessedAt(),
                Optional.ofNullable(department).map(Department::getName));
    }

    public synchronized Optional<Department> getDepartment() {
        return Optional.ofNullable(department);
    }

    /**
     * 담당 부서 지정
     * 부서가 없을 때(첫 배정)나, 직전 배정이 부서 불일치로 반려됐을 때만 바꿀 수 있다.
     * 같은 부서를 다시 고르면 그대로 둔다. 개인 일정 반려 후에는 기존 부서를 유지하며, Non-Pass 후속 작업은 새 세부 작업이므로 부서가 없는 상태에서 시작한다.
     */
    public synchronized void setDepartment(Department dept) {
        Objects.requireNonNull(dept, "dept");
        requirePending();
        if (dept == department) {
            return;
        }
        if (department != null && !lastRejectedFor(RejectType.DEPARTMENT_MISMATCH)) {
            throw new IllegalStateException("Department is already set for " + workItemId);
        }
        department = dept;
    }

    /**
     * 담당자 배정 확정. 확정 시점에 제외 조건을 다시 검사한다.
     *
     * @return 배정했으면 true. 그사이 담당자가 조건에 걸리게 됐으면 false (상태는 그대로 배정 대기).
     * @throws IllegalStateException    배정 대기가 아니거나 부서가 없을 때 (잘못된 요청)
     * @throws IllegalArgumentException 부서에 없는 담당자일 때 (잘못된 요청)
     */
    public synchronized boolean assign(String workerId, Assigner assigner, LocalDateTime now) {
        Objects.requireNonNull(assigner, "assigner");
        Objects.requireNonNull(now, "now");
        requirePending();
        if (department == null) {
            throw new IllegalStateException("Choose a department before assigning " + workItemId);
        }
        MaintenanceWorker worker = department.getWorker(workerId);
        synchronized (worker) {
            if (!worker.isEligible(now.toLocalDate())) {
                return false;
            }
            Assignment assignment = new Assignment(worker, assigner, now);
            assignments.add(assignment);
            worker.addAssignment(assignment);
        }
        changeState(TaskState.ASSIGNED);
        return true;
    }

    public synchronized List<Assignment> getAssignments() {
        return List.copyOf(assignments);
    }

    // ================= UC05 =================

    //배정된 담당자가 배정을 수락
    public synchronized void acceptAssignment(String workerId, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        requireState(TaskState.ASSIGNED, "accept an assignment");
        activeAssignmentFor(workerId).accept(now);
    }

    //수락한 담당자가 작업 시작 및 처리 결과 기록 생성
    public synchronized void startWork(String workerId, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        requireState(TaskState.ASSIGNED, "start work");
        activeAssignmentFor(workerId).createWorkReport(now);
        changeState(TaskState.IN_PROGRESS);
    }

    //작업 중인 담당자가 처리 내용 제출 및 검토 대기 상태로 전환
    public synchronized void submitWorkReport(String workerId, String content, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        requireState(TaskState.IN_PROGRESS, "submit a work report");
        Assignment assignment = activeAssignmentFor(workerId);
        WorkReport report = assignment.getWorkReport()
                .orElseThrow(() -> new IllegalStateException("Start work before submitting a report"));
        report.complete(content, now);
        changeState(TaskState.PENDING_REVIEW);
    }

    //배정된 담당자가 개인 일정 또는 부서 불일치를 사유로 현재 배정을 반려
    public synchronized void rejectAssignment(String workerId, RejectType type,
                                              String reason, LocalDateTime now) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(now, "now");
        requireRejectableState();
        Assignment assignment = activeAssignmentFor(workerId);
        assignment.reject(type, reason, now);
        if (type == RejectType.DEPARTMENT_MISMATCH) {
            department = null;
            assignment.discardUnfinishedWorkReport();
        }
        changeState(TaskState.WAITING_ASSIGNMENT);
    }

    private void requirePending() {
        if (!isPending()) {
            throw new IllegalStateException("Item is not waiting for assignment: " + workItemId + " (" + state + ")");
        }
    }

    private boolean lastRejectedFor(RejectType type) {
        return !assignments.isEmpty()
                && assignments.get(assignments.size() - 1).getRejectType().filter(t -> t == type).isPresent();
    }

    private Assignment activeAssignmentFor(String workerId) {
        String validatedWorkerId = Values.text(workerId, "workerId");
        Assignment active = assignments.stream()
                .filter(Assignment::isActive)
                .reduce((first, second) -> second)
                .orElseThrow(() -> new IllegalStateException("No active assignment for " + workItemId));
        if (!active.getWorker().workerId().equals(validatedWorkerId)) {
            throw new SecurityException("Only the assigned worker may process " + workItemId);
        }
        return active;
    }

    private void requireState(TaskState expected, String action) {
        if (state != expected) {
            throw new IllegalStateException(
                    "Cannot " + action + " while " + workItemId + " is " + state);
        }
    }

    private void requireRejectableState() {
        if (state != TaskState.ASSIGNED && state != TaskState.IN_PROGRESS) {
            throw new IllegalStateException(
                    "Cannot reject an assignment while " + workItemId + " is " + state);
        }
    }

    private void changeState(TaskState next) {
        state = next;
    }
}
