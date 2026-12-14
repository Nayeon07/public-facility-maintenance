package com.team03.assignment;

import com.team03.domain.Assigner;
import com.team03.domain.Department;
import com.team03.domain.ItemView;
import com.team03.domain.MaintenanceWorker;
import com.team03.domain.MaintenanceTask;
import com.team03.domain.RiskCriteria;
import com.team03.domain.TaskLedger;
import com.team03.domain.WorkItem;
import com.team03.inspection.RiskEvaluation;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * UC04 위험도 평가 및 배정의 창구. 일은 도메인 객체에 넘기기만 한다.
 *
 * <p>UC03은 이 클래스를 모르고 RiskEvaluation 인터페이스만 안다 (DIP).
 */
public final class AssignController implements RiskEvaluation {
    /** 시스템이 쓰는 시간대. "오늘"(휴무 요일, 당일 반려, 경과 연수)은 이 시간대 기준이다. */
    public static final ZoneId SERVICE_ZONE = ZoneId.of("Asia/Seoul");

    private final TaskLedger ledger;
    private final RiskCriteria criteria;
    private final Map<String, Department> departments = new LinkedHashMap<>();
    private final Assigner assigner;
    private final Clock clock;

    public AssignController(TaskLedger ledger, RiskCriteria criteria, Collection<Department> departments,
                            Assigner assigner, Clock clock) {
        this.ledger = Objects.requireNonNull(ledger, "ledger");
        this.criteria = Objects.requireNonNull(criteria, "criteria");
        this.assigner = Objects.requireNonNull(assigner, "assigner");
        this.clock = Objects.requireNonNull(clock, "clock");
        for (Department dept : departments) {
            if (this.departments.putIfAbsent(dept.deptId(), dept) != null) {
                throw new IllegalArgumentException("Duplicate department: " + dept.deptId());
            }
        }
    }

    /** 실제 실행용: 한국 시간 시계를 쓴다. */
    public AssignController(TaskLedger ledger, RiskCriteria criteria, Collection<Department> departments,
                            Assigner assigner) {
        this(ledger, criteria, departments, assigner, Clock.system(SERVICE_ZONE));
    }

    /** UC03이 작업을 등록한 직후 부른다. */
    @Override
    public void evaluateRisk(String taskId) {
        ledger.findTask(taskId).evaluateRisk(now(), criteria);
    }

    public List<WorkItem> showPendingItems() {
        return ledger.getPendingItems();
    }

    /** 배정자가 조회하는 전체 유지보수 작업 기록. */
    public List<MaintenanceTask> showTaskRecords() {
        return ledger.allTasks();
    }

    public ItemView selectItem(String workItemId) {
        return selectPendingItem(workItemId).getDetail();
    }

    /** 배정 상세 응답에서 배정 이력까지 확인할 때 사용하는 배정 대기 세부 작업. */
    public WorkItem selectPendingItem(String workItemId) {
        WorkItem item = ledger.findWorkItem(workItemId);
        if (!item.isPending()) {
            throw new IllegalStateException("Item is not waiting for assignment: " + workItemId);
        }
        return item;
    }

    public List<Department> listDepartments() {
        return List.copyOf(departments.values());
    }

    /** 부서를 지정하고 그 부서의 오늘 배정 후보를 업무량 적은 순으로 돌려준다. 빈 목록이면 후보 없음. */
    public List<MaintenanceWorker> chooseDepartment(String workItemId, String deptId) {
        WorkItem item = ledger.findWorkItem(workItemId);
        Department dept = department(deptId);
        item.setDepartment(dept);
        return dept.findCandidates(now().toLocalDate());
    }

    /** 배정 확정. 확정 순간 조건을 다시 검사해서 걸리면 false. */
    public boolean assignItem(String workItemId, String workerId) {
        return ledger.findWorkItem(workItemId).assign(workerId, assigner, now());
    }

    private Department department(String deptId) {
        Department dept = departments.get(deptId);
        if (dept == null) {
            throw new IllegalArgumentException("Unknown department: " + deptId);
        }
        return dept;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
