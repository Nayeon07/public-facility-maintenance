package com.team03.domain;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 부서. 소속 담당자 목록을 가지고 배정 후보를 고른다 (Information Expert). */
public final class Department {
    private final String deptId;
    private final String name;
    private final Map<String, MaintenanceWorker> workers = new LinkedHashMap<>();

    public Department(String deptId, String name, Collection<MaintenanceWorker> members) {
        this.deptId = Values.text(deptId, "deptId");
        this.name = Values.text(name, "name");
        for (MaintenanceWorker worker : members) {
            if (workers.putIfAbsent(worker.workerId(), worker) != null) {
                throw new IllegalArgumentException("Duplicate worker: " + worker.workerId());
            }
        }
        if (workers.isEmpty()) {
            throw new IllegalArgumentException("A department needs at least one worker");
        }
    }

    public String deptId() { return deptId; }

    public String getName() { return name; }

    /**
     * 오늘 배정 가능한 소속 담당자를 업무량이 적은 순으로 돌려준다.
     * 업무량이 같으면 등록 순서를 유지한다 (명세: 동률은 배정자가 판단).
     */
    public List<MaintenanceWorker> findCandidates(LocalDate today) {
        Objects.requireNonNull(today, "today");
        return workers.values().stream()
                .filter(worker -> worker.isEligible(today))
                .sorted(Comparator.comparingInt(MaintenanceWorker::getWorkload))
                .toList();
    }

    public MaintenanceWorker getWorker(String workerId) {
        MaintenanceWorker worker = workers.get(workerId);
        if (worker == null) {
            throw new IllegalArgumentException("Worker " + workerId + " is not in department " + deptId);
        }
        return worker;
    }

    public boolean hasWorker(String workerId) {
        return workers.containsKey(workerId);
    }

    @Override
    public String toString() {
        return "Department[" + deptId + ", " + name + "]";
    }
}
