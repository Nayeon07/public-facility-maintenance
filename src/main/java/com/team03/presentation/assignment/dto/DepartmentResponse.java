package com.team03.presentation.assignment.dto;

import com.team03.domain.Department;

public record DepartmentResponse(String departmentId, String name) {
    public static DepartmentResponse from(Department department) {
        return new DepartmentResponse(department.deptId(), department.getName());
    }
}
