package com.team03.domain;

public enum RejectType {
    /** 개인 일정. 반려한 당일 모든 배정 후보에서 빠진다 (R2). */
    PERSONAL_SCHEDULE,
    /** 부서 불일치. 담당자는 후보에서 빠지지 않고, 배정자가 다른 부서를 고른다. */
    DEPARTMENT_MISMATCH
}
