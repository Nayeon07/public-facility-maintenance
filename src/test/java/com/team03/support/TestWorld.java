package com.team03.support;

import com.team03.assignment.AssignController;
import com.team03.domain.Assigner;
import com.team03.domain.Department;
import com.team03.domain.Facility;
import com.team03.domain.FacilityManager;
import com.team03.domain.IssueInput;
import com.team03.domain.MaintenanceWorker;
import com.team03.domain.RiskCriteria;
import com.team03.domain.Severity;
import com.team03.domain.TaskLedger;
import com.team03.inspection.InspectionController;
import com.team03.maintenance.MaintenanceController;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 통합 · 동시성 · 성능 테스트가 같이 쓰는 테스트 데이터 생성기.
 *
 * <p>같은 시드(seed)면 시설 · 부서 · 담당자 · 신고 내용이 항상 똑같이 만들어진다.
 * 작업 ID만 UUID라 매번 다르다 (진솔님 TaskLedger 규칙).
 *
 * <pre>
 * TestWorld world = TestWorld.builder(42).facilities(20).departments(4).workersPerDepartment(5).build();
 * List&lt;String&gt; taskIds = world.reportRandom(100, 3);
 * </pre>
 */
public final class TestWorld {
    /** 기본 시작 시각: 2026-12-04(금) 10:00 KST. */
    public static final Instant DEFAULT_START = Instant.parse("2026-12-04T01:00:00Z");

    private static final String[] PARTS = {"조명", "벤치", "미끄럼틀", "그네", "난간", "바닥", "배수구", "도색", "펜스", "표지판"};
    private static final String[] DEPT_NAMES = {"전기팀", "시설팀", "도장팀", "토목팀", "기계팀", "조경팀"};
    private static final DayOfWeek[] WEEKDAYS = DayOfWeek.values();

    public final MutableClock clock;
    public final TaskLedger ledger;
    public final AssignController assign;
    public final MaintenanceController maintenance;
    public final InspectionController inspection;
    public final FacilityManager manager;
    public final List<Facility> facilities;
    public final List<Department> departments;
    public final List<MaintenanceWorker> workers;

    private final Random random;
    private final Duration tickPerReport;
    private int resultSeq;

    private TestWorld(Builder b) {
        this.random = new Random(b.seed);
        this.tickPerReport = b.tickPerReport;
        this.clock = new MutableClock(b.start, AssignController.SERVICE_ZONE);
        this.ledger = new TaskLedger();
        this.manager = new FacilityManager("M-1", "시설관리자");

        LocalDate today = LocalDate.ofInstant(b.start, AssignController.SERVICE_ZONE);
        List<Facility> fs = new ArrayList<>();
        for (int i = 1; i <= b.facilities; i++) {
            LocalDate installed = today.minusDays(random.nextInt(30 * 365));   // 0 ~ 30년 전
            fs.add(new Facility(String.format("F-%03d", i), "시설" + i, installed, random.nextInt(6)));
        }
        this.facilities = List.copyOf(fs);

        List<Department> ds = new ArrayList<>();
        List<MaintenanceWorker> ws = new ArrayList<>();
        for (int d = 0; d < b.departments; d++) {
            List<MaintenanceWorker> members = new ArrayList<>();
            for (int w = 1; w <= b.workersPerDepartment; w++) {
                DayOfWeek dayOff = b.noDayOff ? null : WEEKDAYS[random.nextInt(WEEKDAYS.length)];
                MaintenanceWorker worker = new MaintenanceWorker(
                        String.format("W-%d-%02d", d + 1, w), "담당자" + (d + 1) + "-" + w,
                        dayOff == null ? DayOfWeek.SUNDAY : dayOff);
                members.add(worker);
            }
            ws.addAll(members);
            ds.add(new Department("D-" + (d + 1), DEPT_NAMES[d % DEPT_NAMES.length] + (d / DEPT_NAMES.length + 1), members));
        }
        this.departments = List.copyOf(ds);
        this.workers = List.copyOf(ws);

        this.assign = new AssignController(ledger, RiskCriteria.defaults(), departments, new Assigner("배정자"), clock);
        this.maintenance = new MaintenanceController(ledger, clock);
        this.inspection = new InspectionController(manager, facilities, ledger, assign, clock);
    }

    public static Builder builder(long seed) {
        return new Builder(seed);
    }

    /** 정한 시설에 정한 항목으로 신고한다. 신고마다 시계가 tickPerReport만큼 흐른다. */
    public String report(Facility facility, IssueInput... items) {
        String resultId = String.format("R-%05d", ++resultSeq);
        String taskId = inspection.reportIssues(facility.facilityId(), resultId, List.of(items)).taskId();
        clock.advance(tickPerReport);
        return taskId;
    }

    /** 무작위 시설에 1 ~ maxItems개 항목으로 신고를 reports건 만든다. */
    public List<String> reportRandom(int reports, int maxItems) {
        List<String> taskIds = new ArrayList<>(reports);
        for (int r = 0; r < reports; r++) {
            Facility facility = facilities.get(random.nextInt(facilities.size()));
            int n = 1 + random.nextInt(maxItems);
            IssueInput[] items = new IssueInput[n];
            for (int i = 0; i < n; i++) {
                items[i] = randomIssue();
            }
            taskIds.add(report(facility, items));
        }
        return taskIds;
    }

    public IssueInput randomIssue() {
        String part = PARTS[random.nextInt(PARTS.length)];
        Severity severity = Severity.values()[random.nextInt(Severity.values().length)];
        return issue(part, severity);
    }

    public static IssueInput issue(String part, Severity severity) {
        return new IssueInput(part, part + " 손상", severity, part + " 수리");
    }

    public Facility facility(String facilityId) {
        return facilities.stream().filter(f -> f.facilityId().equals(facilityId)).findFirst().orElseThrow();
    }

    public static final class Builder {
        private final long seed;
        private int facilities = 10;
        private int departments = 3;
        private int workersPerDepartment = 4;
        private Instant start = DEFAULT_START;
        private Duration tickPerReport = Duration.ofMinutes(1);
        private boolean noDayOff;

        private Builder(long seed) { this.seed = seed; }

        public Builder facilities(int n) { this.facilities = n; return this; }
        public Builder departments(int n) { this.departments = n; return this; }
        public Builder workersPerDepartment(int n) { this.workersPerDepartment = n; return this; }
        public Builder start(Instant at) { this.start = at; return this; }
        public Builder tickPerReport(Duration d) { this.tickPerReport = d; return this; }
        /** 휴무일(R4)을 빼고 싶을 때: 모든 담당자 휴무를 일요일로. 기본 시작일은 금요일. */
        public Builder noDayOff() { this.noDayOff = true; return this; }

        public TestWorld build() { return new TestWorld(this); }
    }
}
