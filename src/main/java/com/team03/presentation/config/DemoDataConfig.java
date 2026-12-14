package com.team03.presentation.config;

import com.team03.domain.Assigner;
import com.team03.domain.Department;
import com.team03.domain.Facility;
import com.team03.domain.FacilityManager;
import com.team03.domain.MaintenanceWorker;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class DemoDataConfig {

    @Bean
    DemoData demoData() {
        FacilityManager manager = new FacilityManager("M-001", "시설 관리자");
        List<Facility> facilities = List.of(
                new Facility("F-001", "중앙공원 놀이터", LocalDate.of(2016, 1, 1), 2, 800),
                new Facility("F-002", "시청 앞 가로등", LocalDate.of(2021, 3, 15), 0, 150));

        MaintenanceWorker electrician1 =
                new MaintenanceWorker("W-001", "전기 담당자 1", DayOfWeek.SUNDAY);
        MaintenanceWorker electrician2 =
                new MaintenanceWorker("W-002", "전기 담당자 2", DayOfWeek.SATURDAY);
        MaintenanceWorker equipmentWorker1 =
                new MaintenanceWorker("W-003", "기구 담당자 1", DayOfWeek.MONDAY);
        MaintenanceWorker equipmentWorker2 =
                new MaintenanceWorker("W-004", "기구 담당자 2", DayOfWeek.TUESDAY);

        List<Department> departments = List.of(
                new Department("D-001", "전기팀", List.of(electrician1, electrician2)),
                new Department("D-002", "기구팀", List.of(equipmentWorker1, equipmentWorker2)));

        return new DemoData(manager, facilities, departments, new Assigner("배정자"));
    }

    public record DemoData(FacilityManager manager, List<Facility> facilities,
                           List<Department> departments, Assigner assigner) {
        public DemoData {
            facilities = List.copyOf(facilities);
            departments = List.copyOf(departments);
        }
    }
}
