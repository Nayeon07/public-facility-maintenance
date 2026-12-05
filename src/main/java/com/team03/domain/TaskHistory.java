package com.team03.domain;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

/** 유지보수 작업 또는 세부 작업에서 발생한 상태 변경 기록 */
public final class TaskHistory {
    private final LocalDateTime at;
    private final WorkItem item;
    private final TaskState before;
    private final TaskState after;
    private final String content;

    TaskHistory(WorkItem item, TaskState before, TaskState after,
                String content, LocalDateTime at) {
        this.item = item;
        this.before = Objects.requireNonNull(before, "before");
        this.after = Objects.requireNonNull(after, "after");
        this.content = Values.text(content, "content");
        this.at = Objects.requireNonNull(at, "at");
    }

    public LocalDateTime at() {
        return at;
    }

    //작업 전체의 변경 기록이면 비어 있고, 세부 작업 기록이면 해당 항목을 반환
    public Optional<WorkItem> item() {
        return Optional.ofNullable(item);
    }

    public TaskState before() {
        return before;
    }

    public TaskState after() {
        return after;
    }

    public String content() {
        return content;
    }
}
