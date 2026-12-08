package com.team03.demo;

import com.team03.domain.Assignment;
import com.team03.domain.Department;
import com.team03.domain.Facility;
import com.team03.domain.IssueInput;
import com.team03.domain.ItemView;
import com.team03.domain.MaintenanceWorker;
import com.team03.domain.RejectType;
import com.team03.domain.RiskAssessment;
import com.team03.domain.Severity;
import com.team03.domain.WorkItem;
import com.team03.support.TestWorld;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;

/**
 * UC04를 직접 조작해 보는 콘솔 데모 (개발 확인용, 배포 대상 아님).
 *
 * <p>실행 (저장소 폴더에서):
 * <pre>
 * .\gradlew.bat testClasses
 * java -cp "build\classes\java\main;build\classes\java\test" com.team03.demo.Uc04ConsoleDemo
 * </pre>
 * 시드를 바꾸려면 마지막에 숫자를 붙인다 (예: ... Uc04ConsoleDemo 7).
 */
public final class Uc04ConsoleDemo {
    private static final String[] PARTS = {"조명", "벤치", "미끄럼틀", "그네", "난간", "바닥", "배수구", "도색", "펜스", "표지판"};
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("MM-dd HH:mm");

    private final TestWorld world;
    private final Scanner in = new Scanner(System.in);
    private final List<String> taskIds = new ArrayList<>();
    private String heldItemId;
    private List<MaintenanceWorker> heldCandidates = List.of();

    private Uc04ConsoleDemo(long seed) {
        this.world = TestWorld.builder(seed).facilities(5).departments(3).workersPerDepartment(4).build();
    }

    public static void main(String[] args) {
        long seed = args.length > 0 ? Long.parseLong(args[0]) : 42;
        new Uc04ConsoleDemo(seed).run();
    }

    // ================================================================

    private void run() {
        println("=== UC04 위험도 평가 및 배정 · 콘솔 데모 ===");
        println("시설 5곳, 부서 3개, 담당자 12명이 준비됐어요. 처음이면 9번(해 볼 것)을 먼저 보세요.");
        while (true) {
            println("");
            println("[지금 " + nowText() + "]  대기 " + world.assign.showPendingItems().size() + "건"
                    + (heldItemId == null ? "" : "  · 보류한 추천: " + shortId(heldItemId)));
            println(" 1) 문제 신고 (UC03)          2) 무작위 신고 여러 건");
            println(" 3) 배정 대기 목록            4) 세부 작업 골라 배정 (부서 → 후보 → 확정)");
            println(" 5) 보류한 추천으로 확정      6) 담당자 현황 (업무량 · 휴무 · 제외 이유)");
            println(" 7) 배정 반려 (UC05 대역)     8) 시간 넘기기");
            println(" 9) 해 볼 것 (시나리오)       0) 종료");
            int menu = readInt("메뉴", 0, 9);
            if (menu < 0 || menu == 0) {
                println("종료합니다.");
                return;
            }
            try {
                switch (menu) {
                    case 1 -> reportIssue();
                    case 2 -> reportRandom();
                    case 3 -> showPending();
                    case 4 -> assignFlow();
                    case 5 -> confirmHeld();
                    case 6 -> showWorkers();
                    case 7 -> reject();
                    case 8 -> passTime();
                    case 9 -> guide();
                    default -> { }
                }
            } catch (IllegalStateException | IllegalArgumentException e) {
                // P6: 잘못된 요청은 예외로 거절된다
                println("  [요청 거절 · 예외] " + e.getMessage());
            }
        }
    }

    // ---------------- 1 · 2 신고 ----------------

    private void reportIssue() {
        println("시설을 고르세요.");
        LocalDate today = today();
        for (int i = 0; i < world.facilities.size(); i++) {
            Facility f = world.facilities.get(i);
            println(String.format("  %d) %s %s · 설치 %s (%d년) · 누적 유지보수 %d회",
                    i + 1, f.facilityId(), f.name(), f.installedAt(), f.getAge(today), f.getMaintenanceCount()));
        }
        int fi = readInt("시설 번호", 1, world.facilities.size());
        if (fi < 0) return;
        Facility facility = world.facilities.get(fi - 1);

        List<IssueInput> items = new ArrayList<>();
        do {
            println("발견 부분: " + numbered(PARTS));
            int p = readInt("부분 번호", 1, PARTS.length);
            if (p < 0) return;
            int s = readInt("손상 정도 (1 경미 · 2 보통 · 3 심각)", 1, 3);
            if (s < 0) return;
            items.add(TestWorld.issue(PARTS[p - 1], Severity.values()[s - 1]));
        } while (readInt("항목을 더 추가할까요? (1 예 · 0 아니오)", 0, 1) == 1);

        String taskId = world.report(facility, items.toArray(new IssueInput[0]));
        taskIds.add(taskId);
        println("신고 완료 → 작업 " + shortId(taskId) + " 생성, UC04가 바로 위험도를 산정했어요.");
        for (WorkItem item : world.ledger.findTask(taskId).items()) {
            println("  " + shortId(item.workItemId()) + " " + item.part() + " (" + severityKo(item.severity()) + ")  " + formula(item));
        }
    }

    private void reportRandom() {
        int n = readInt("몇 건 신고할까요? (1~50)", 1, 50);
        if (n < 0) return;
        taskIds.addAll(world.reportRandom(n, 3));
        println(n + "건 신고했어요. 3번에서 목록을 보세요.");
    }

    // ---------------- 3 목록 ----------------

    private List<WorkItem> showPending() {
        List<WorkItem> list = world.assign.showPendingItems();
        if (list.isEmpty()) {
            println("배정 대기 중인 세부 작업이 없어요. 1번이나 2번으로 신고해 보세요.");
            return list;
        }
        println("순위  세부 작업      부분      손상   점수 등급  산정 일시    부서");
        for (int i = 0; i < list.size(); i++) {
            WorkItem item = list.get(i);
            RiskAssessment r = item.getRisk();
            println(String.format("%3d) %-12s %-8s %-4s %4d  %d    %s  %s",
                    i + 1, shortId(item.workItemId()), item.part(), severityKo(item.severity()),
                    r.getScore(), r.getGrade(), r.getAssessedAt().format(TIME),
                    item.getDepartment().map(Department::getName).orElse("-")));
        }
        println("  (정렬: 등급 숫자 작은 순 → 점수 높은 순 → 산정 일시 이른 순)");
        return list;
    }

    // ---------------- 4 · 5 배정 ----------------

    private void assignFlow() {
        List<WorkItem> list = showPending();
        if (list.isEmpty()) return;
        int pick = readInt("배정할 순위 번호", 1, list.size());
        if (pick < 0) return;
        String itemId = list.get(pick - 1).workItemId();

        ItemView view = world.assign.selectItem(itemId);
        println("선택: " + shortId(itemId) + " " + view.part() + " · " + view.observation()
                + " · 보수: " + view.repairNeeded() + " · " + view.score() + "점 " + view.grade() + "등급");
        println("현재 부서: " + view.departmentName().orElse("없음 (처음 배정)"));

        println("부서를 고르세요.");
        List<Department> depts = world.assign.listDepartments();
        for (int i = 0; i < depts.size(); i++) {
            println("  " + (i + 1) + ") " + depts.get(i).getName());
        }
        int d = readInt("부서 번호", 1, depts.size());
        if (d < 0) return;
        Department dept = depts.get(d - 1);
        List<MaintenanceWorker> candidates = world.assign.chooseDepartment(itemId, dept.deptId());

        printCandidates(dept, candidates);
        if (candidates.isEmpty()) {
            println("후보가 없어 배정 대기로 남아요 (명세 5.5). 8번으로 시간을 넘기거나 다른 상황을 만든 뒤 다시 해 보세요.");
            return;
        }
        int c = readInt("확정할 후보 번호 (0 = 나중에 확정하려고 보류)", 0, candidates.size());
        if (c < 0) return;
        if (c == 0) {
            heldItemId = itemId;
            heldCandidates = candidates;
            println("보류했어요. 그사이 7번 등으로 상황을 바꾼 뒤 5번으로 확정해 보세요.");
            return;
        }
        confirm(itemId, candidates.get(c - 1));
    }

    private void confirmHeld() {
        if (heldItemId == null) {
            println("보류한 추천이 없어요. 4번에서 후보를 보고 0번(보류)을 고르세요.");
            return;
        }
        println("보류할 때 받았던 추천 목록 (" + shortId(heldItemId) + "):");
        for (int i = 0; i < heldCandidates.size(); i++) {
            MaintenanceWorker w = heldCandidates.get(i);
            println("  " + (i + 1) + ") " + w.name() + " (" + w.workerId() + ")");
        }
        int c = readInt("확정할 번호", 1, heldCandidates.size());
        if (c < 0) return;
        String itemId = heldItemId;
        heldItemId = null;
        confirm(itemId, heldCandidates.get(c - 1));
    }

    private void confirm(String itemId, MaintenanceWorker worker) {
        boolean ok = world.assign.assignItem(itemId, worker.workerId());
        if (ok) {
            println("배정 완료: " + shortId(itemId) + " → " + worker.name()
                    + " (이제 진행 중 " + worker.getWorkload() + "건)");
        } else {
            println("확정 거절 (false): 추천받은 뒤 " + worker.name() + "님이 조건에 걸리게 됐어요 → "
                    + String.join(", ", reasons(worker)));
            println("  세부 작업은 배정 대기로 남아요. 확정 순간에 조건을 다시 검사했기 때문이에요.");
        }
    }

    private void printCandidates(Department dept, List<MaintenanceWorker> candidates) {
        println(dept.getName() + " 추천 후보 (업무량 적은 순):");
        for (int i = 0; i < candidates.size(); i++) {
            MaintenanceWorker w = candidates.get(i);
            println(String.format("  %d) %s (%s) · 진행 중 %d건 · 휴무 %s",
                    i + 1, w.name(), w.workerId(), w.getWorkload(), dayKo(w)));
        }
        for (MaintenanceWorker w : members(dept)) {
            if (!candidates.contains(w)) {
                println("  - 제외: " + w.name() + " → " + String.join(", ", reasons(w)));
            }
        }
    }

    // ---------------- 6 담당자 ----------------

    private void showWorkers() {
        for (Department dept : world.departments) {
            println("[" + dept.getName() + "]");
            for (MaintenanceWorker w : members(dept)) {
                List<String> why = reasons(w);
                println(String.format("  %s (%s) · 진행 중 %d건 · 휴무 %s · 오늘 %s",
                        w.name(), w.workerId(), w.getWorkload(), dayKo(w),
                        why.isEmpty() ? "배정 가능" : "제외 (" + String.join(", ", why) + ")"));
            }
        }
    }

    // ---------------- 7 반려 ----------------

    private void reject() {
        List<Assignment> active = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (String taskId : taskIds) {
            for (WorkItem item : world.ledger.findTask(taskId).items()) {
                for (Assignment a : item.getAssignments()) {
                    if (a.isActive()) {
                        active.add(a);
                        labels.add(a.getWorker().name() + " ← " + shortId(item.workItemId()) + " " + item.part());
                    }
                }
            }
        }
        if (active.isEmpty()) {
            println("진행 중인 배정이 없어요. 4번으로 먼저 배정해 보세요.");
            return;
        }
        println("반려할 배정을 고르세요.");
        for (int i = 0; i < labels.size(); i++) {
            println("  " + (i + 1) + ") " + labels.get(i));
        }
        int k = readInt("번호", 1, active.size());
        if (k < 0) return;
        int t = readInt("반려 유형 (1 개인 일정 · 2 부서 불일치)", 1, 2);
        if (t < 0) return;
        RejectType type = t == 1 ? RejectType.PERSONAL_SCHEDULE : RejectType.DEPARTMENT_MISMATCH;
        Assignment a = active.get(k - 1);
        a.reject(type, t == 1 ? "급한 개인 일정" : "우리 부서 일이 아님", now());
        println("반려 기록 완료: " + a.getWorker().name() + " · " + (t == 1 ? "개인 일정" : "부서 불일치"));
        println(t == 1 ? "  → 오늘 하루 어떤 일에도 후보로 나오지 않아요 (R2)."
                : "  → 부서 불일치는 R2가 아니라 후보에서 빠지지 않아요.");
        println("  [주의] UC05(나연님) 코드가 아직 없어 세부 작업 상태는 '배정 완료' 그대로예요. 담당자 쪽 기록만 바뀌어요.");
    }

    // ---------------- 8 · 9 ----------------

    private void passTime() {
        int t = readInt("1) 1시간  2) 하루  3) 다음 날 09:00", 1, 3);
        if (t < 0) return;
        switch (t) {
            case 1 -> world.clock.advance(Duration.ofHours(1));
            case 2 -> world.clock.advance(Duration.ofDays(1));
            default -> {
                LocalDateTime next = today().plusDays(1).atTime(9, 0);
                world.clock.advance(Duration.between(now(), next));
            }
        }
        println("지금은 " + nowText() + " 이에요.");
    }

    private void guide() {
        println("해 볼 것:");
        println(" A. 위험도: 1번으로 같은 시설에 '경미'와 '심각'을 한 번에 신고 → 점수 계산식과 3번 목록 순위 비교");
        println(" B. 제외 R1: 한 담당자에게 3건을 확정 → 4번째 일의 추천에서 그 사람이 '진행 중 3건'으로 빠짐");
        println(" C. 재검사: 4번에서 후보만 보고 0(보류) → 7번에서 그 사람의 다른 배정을 '개인 일정'으로 반려");
        println("           → 5번으로 확정 → false로 거절됨. '부서 불일치'로 반려하면 확정이 그대로 됨");
        println(" D. 휴무 R4: 6번에서 오늘 휴무인 사람 확인 → 8번으로 하루 넘기기 → 다시 6번");
        println(" E. 반려 다음 날: C 뒤 8번 '다음 날 09:00' → 그 담당자가 다시 후보로 돌아옴");
        println(" F. 잘못된 요청: 부서를 정한 일을 4번으로 다시 골라 다른 부서 선택 → 예외로 거절");
    }

    // ---------------- 도우미 ----------------

    /** 데모 표시용: R1 · R2 · R4 중 걸리는 이유. (판정 자체는 MaintenanceWorker.isEligible이 한다) */
    private List<String> reasons(MaintenanceWorker w) {
        List<String> why = new ArrayList<>();
        LocalDate today = today();
        if (w.getWorkload() >= MaintenanceWorker.MAX_ACTIVE_ASSIGNMENTS) why.add("R1 진행 중 3건");
        if (w.getAssignments().stream().anyMatch(a -> a.isPersonalRejectedOn(today))) why.add("R2 오늘 개인 일정 반려");
        if (today.getDayOfWeek() == w.dayOff()) why.add("R4 오늘 정기 휴무");
        return why;
    }

    private List<MaintenanceWorker> members(Department dept) {
        List<MaintenanceWorker> out = new ArrayList<>();
        for (MaintenanceWorker w : world.workers) {
            try {
                dept.getWorker(w.workerId());
                out.add(w);
            } catch (IllegalArgumentException notMember) {
                // 다른 부서 소속
            }
        }
        return out;
    }

    private String formula(WorkItem item) {
        RiskAssessment r = item.getRisk();
        int inspection = switch (item.severity()) {
            case MINOR -> 30;
            case MODERATE -> 60;
            case SEVERE -> 100;
        };
        return String.format("점검 %d×0.5 + 노후도 %d×0.3 + 횟수 %d×0.2 = %d점 → %d등급",
                inspection, r.getAgePoints(), r.getCountPoints(), r.getScore(), r.getGrade());
    }

    private LocalDate today() { return LocalDate.now(world.clock); }
    private LocalDateTime now() { return LocalDateTime.now(world.clock); }

    private String nowText() {
        LocalDateTime n = now();
        return n.toLocalDate() + "(" + n.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.KOREAN) + ") "
                + String.format("%02d:%02d", n.getHour(), n.getMinute());
    }

    private static String dayKo(MaintenanceWorker w) {
        return w.dayOff().getDisplayName(TextStyle.SHORT, Locale.KOREAN);
    }

    private static String severityKo(Severity s) {
        return switch (s) {
            case MINOR -> "경미";
            case MODERATE -> "보통";
            case SEVERE -> "심각";
        };
    }

    /** "T-3f9a…-1"처럼 UUID를 줄여 보여 준다. */
    private static String shortId(String id) {
        if (!id.startsWith("T-") || id.length() < 12) return id;
        int cut = id.lastIndexOf('-');
        boolean isItem = cut > 2 && id.substring(cut + 1).chars().allMatch(Character::isDigit) && id.length() - cut < 4;
        String uuidPart = isItem ? id.substring(2, cut) : id.substring(2);
        return "T-" + uuidPart.substring(0, 4) + (isItem ? id.substring(cut) : "");
    }

    private static String numbered(String[] values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.length; i++) {
            sb.append(i + 1).append(' ').append(values[i]).append(i + 1 < values.length ? " · " : "");
        }
        return sb.toString();
    }

    /** 범위 안의 숫자를 받는다. 입력이 끝나면(EOF) -1. */
    private int readInt(String prompt, int min, int max) {
        while (true) {
            System.out.print("  " + prompt + " > ");
            if (!in.hasNextLine()) return -1;
            String line = in.nextLine().replace("﻿", "").strip();
            try {
                int v = Integer.parseInt(line);
                if (v >= min && v <= max) return v;
            } catch (NumberFormatException ignored) {
                // 아래 안내
            }
            println("  " + min + " ~ " + max + " 사이 숫자를 넣어 주세요.");
        }
    }

    private static void println(String s) {
        System.out.println(s);
    }
}
