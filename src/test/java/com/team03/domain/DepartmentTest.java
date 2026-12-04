package com.team03.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DepartmentTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 4); // 금요일
    private static final Assigner ASSIGNER = new Assigner("배정자");

    private static void load(MaintenanceWorker w, int n) {
        for (int i = 0; i < n; i++) {
            Assignment a = new Assignment(w, ASSIGNER, LocalDateTime.of(2026, 12, 3, 9, 0));
            w.addAssignment(a);
        }
    }

    @Test
    @DisplayName("후보는 조건에 걸린 사람을 빼고 업무량 적은 순, 동률이면 등록 순")
    void candidatesAreFilteredAndSorted() {
        MaintenanceWorker a = new MaintenanceWorker("W-A", "가", DayOfWeek.MONDAY);
        MaintenanceWorker b = new MaintenanceWorker("W-B", "나", DayOfWeek.MONDAY);
        MaintenanceWorker c = new MaintenanceWorker("W-C", "다", DayOfWeek.FRIDAY); // 오늘 휴무
        MaintenanceWorker d = new MaintenanceWorker("W-D", "라", DayOfWeek.MONDAY);
        MaintenanceWorker e = new MaintenanceWorker("W-E", "마", DayOfWeek.MONDAY);
        load(a, 2);
        load(b, 0);
        load(d, 3); // R1
        load(e, 2);
        Department dept = new Department("D-ELEC", "전기팀", List.of(a, b, c, d, e));

        assertEquals(List.of(b, a, e), dept.findCandidates(TODAY));
    }

    @Test
    void getWorkerOnlyFindsMembers() {
        MaintenanceWorker a = new MaintenanceWorker("W-A", "가", DayOfWeek.MONDAY);
        Department dept = new Department("D-ELEC", "전기팀", List.of(a));
        assertEquals(a, dept.getWorker("W-A"));
        assertThrows(IllegalArgumentException.class, () -> dept.getWorker("W-Z"));
    }

    @Test
    void departmentNeedsWorkers() {
        assertThrows(IllegalArgumentException.class, () -> new Department("D-X", "빈 부서", List.of()));
    }
}
