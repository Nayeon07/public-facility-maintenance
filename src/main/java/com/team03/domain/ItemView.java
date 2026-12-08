package com.team03.domain;

import java.time.LocalDateTime;
import java.util.Optional;

/** 배정자가 세부 작업을 골랐을 때 보는 화면용 값. */
public record ItemView(String workItemId, String part, String observation, Severity severity,
                      String repairNeeded, TaskState state, int score, int grade,
                      LocalDateTime assessedAt, Optional<String> departmentName) {}
