package com.team03.presentation.config;

import com.team03.assignment.AssignController;
import com.team03.assignment.SevereFirstRiskCriteria;
import com.team03.domain.RiskCriteria;
import com.team03.domain.TaskLedger;
import com.team03.inspection.InspectionController;
import com.team03.maintenance.MaintenanceController;
import com.team03.presentation.config.DemoDataConfig.DemoData;
import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ApplicationConfig {
    private static final ZoneId SERVICE_ZONE = ZoneId.of("Asia/Seoul");

    @Bean
    Clock serviceClock() {
        return Clock.system(SERVICE_ZONE);
    }

    @Bean
    TaskLedger taskLedger() {
        return new TaskLedger();
    }

    @Bean
    RiskCriteria riskCriteria() {
        return new SevereFirstRiskCriteria(RiskCriteria.defaults());
    }

    @Bean
    AssignController assignController(TaskLedger ledger, RiskCriteria criteria,
                                      DemoData data, Clock clock) {
        return new AssignController(
                ledger, criteria, data.departments(), data.assigner(), clock);
    }

    @Bean
    InspectionController inspectionController(TaskLedger ledger, DemoData data,
                                              AssignController assignment, Clock clock) {
        return new InspectionController(
                data.manager(), data.facilities(), ledger, assignment, clock);
    }

    @Bean
    MaintenanceController maintenanceController(TaskLedger ledger, Clock clock) {
        return new MaintenanceController(ledger, clock);
    }
}
