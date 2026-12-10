package com.team03.presentation.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.team03.domain.MaintenanceTask;
import com.team03.domain.TaskLedger;
import com.team03.domain.TaskState;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "app.demo-data.enabled=true")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class DemoScenarioConfigTest {

    @Autowired private TaskLedger ledger;

    @Test
    void seedsRepresentativeTaskStatesThroughTheRealUseCaseFlow() {
        List<MaintenanceTask> tasks = ledger.allTasks();

        assertEquals(5, tasks.size());
        assertEquals(1, count(tasks, TaskState.WAITING_ASSIGNMENT));
        assertEquals(1, count(tasks, TaskState.ASSIGNED));
        assertEquals(1, count(tasks, TaskState.IN_PROGRESS));
        assertEquals(1, count(tasks, TaskState.PENDING_REVIEW));
        assertEquals(1, count(tasks, TaskState.COMPLETED));
    }

    private static long count(List<MaintenanceTask> tasks, TaskState state) {
        return tasks.stream().filter(task -> task.state() == state).count();
    }
}
