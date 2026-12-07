package com.team03.presentation.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.team03.assignment.AssignController;
import com.team03.domain.IssueInput;
import com.team03.domain.Severity;
import com.team03.domain.TaskLedger;
import com.team03.inspection.InspectionController;
import com.team03.maintenance.MaintenanceController;
import com.team03.presentation.config.DemoDataConfig.DemoData;
import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ApplicationConfigTest {

    @Autowired private TaskLedger ledger;
    @Autowired private Clock clock;
    @Autowired private DemoData data;
    @Autowired private InspectionController inspection;
    @Autowired private AssignController assignment;
    @Autowired private MaintenanceController maintenance;

    @Test
    void createsSharedApplicationBeans() {
        assertNotNull(ledger);
        assertNotNull(clock);
        assertNotNull(inspection);
        assertNotNull(assignment);
        assertNotNull(maintenance);
        assertEquals(2, data.facilities().size());
        assertEquals(2, data.departments().size());
    }

    @Test
    void inspectionUsesTheSharedLedgerAndAssignmentController() {
        String taskId = inspection.reportIssues("F-001", "R-CONFIG", List.of(
                new IssueInput("조명", "배선 손상", Severity.SEVERE, "배선 교체"))).taskId();

        assertEquals(taskId, ledger.findTask(taskId).taskId());
        assertEquals(List.of(taskId + "-1"), assignment.showPendingItems().stream()
                .map(item -> item.workItemId())
                .toList());
    }
}
