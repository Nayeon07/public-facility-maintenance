package com.team03.domain;

/** 배정자. 시스템에 한 명. */
public record Assigner(String name) {
    public Assigner {
        Values.text(name, "name");
    }
}
