package com.team03.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.Objects;

/**
 * 시설. 유지보수 누적 횟수가 바뀌므로 값(record)이 아니라 엔티티(class)다.
 * 같은 facilityId라도 객체가 하나만 있어야 횟수 변경이 모든 참조에 보인다.
 */
public final class Facility {
    private final String facilityId;
    private final String name;
    private final LocalDate installedAt;
    private int maintenanceCount;
    private final int dailyUsers;

    /** 이용자 수 정보가 없는 시설: 0명으로 둔다. */
    public Facility(String facilityId, String name, LocalDate installedAt, int maintenanceCount) {
        this(facilityId, name, installedAt, maintenanceCount, 0);
    }

    public Facility(String facilityId, String name, LocalDate installedAt, int maintenanceCount,
                    int dailyUsers) {
        this.facilityId = Values.text(facilityId, "facilityId");
        this.name = Values.text(name, "name");
        this.installedAt = Objects.requireNonNull(installedAt, "installedAt");
        if (maintenanceCount < 0) {
            throw new IllegalArgumentException("maintenanceCount must not be negative");
        }
        this.maintenanceCount = maintenanceCount;
        if (dailyUsers < 0) {
            throw new IllegalArgumentException("dailyUsers must not be negative");
        }
        this.dailyUsers = dailyUsers;
    }

    public String facilityId() { return facilityId; }
    public String name() { return name; }
    public LocalDate installedAt() { return installedAt; }
    public int dailyUsers() { return dailyUsers; }

    public InspectionResult recordResult(String resultId, FacilityManager manager,
                                         Verdict verdict, Instant at) {
        return new InspectionResult(resultId, this, manager, verdict, at);
    }

    /** 설치 후 꽉 찬 연수. 2014-12-05 설치 → 2026-12-04 기준 11년, 2026-12-05 기준 12년. */
    public int getAge(LocalDate today) {
        Objects.requireNonNull(today, "today");
        if (today.isBefore(installedAt)) {
            throw new IllegalArgumentException("today is before the installation date of " + facilityId);
        }
        return Period.between(installedAt, today).getYears();
    }

    public synchronized int getMaintenanceCount() {
        return maintenanceCount;
    }

    public synchronized void increaseMaintenanceCount() {
        maintenanceCount++;
    }

    @Override
    public String toString() {
        return "Facility[" + facilityId + ", " + name + "]";
    }
}
