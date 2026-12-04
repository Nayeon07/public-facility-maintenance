package com.team03.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FacilityTest {
    private final Facility facility = new Facility("F-1", "중앙공원 놀이터", LocalDate.of(2014, 12, 5), 2);

    @Test
    void ageCountsOnlyCompletedYears() {
        assertEquals(11, facility.getAge(LocalDate.of(2026, 12, 4)));
        assertEquals(12, facility.getAge(LocalDate.of(2026, 12, 5)));
        assertEquals(0, facility.getAge(LocalDate.of(2014, 12, 5)));
    }

    @Test
    void ageBeforeInstallationIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> facility.getAge(LocalDate.of(2014, 12, 4)));
    }

    @Test
    void maintenanceCountIncreases() {
        facility.increaseMaintenanceCount();
        assertEquals(3, facility.getMaintenanceCount());
    }

    @Test
    void negativeCountIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new Facility("F-2", "육교", LocalDate.of(2020, 1, 1), -1));
    }
}
