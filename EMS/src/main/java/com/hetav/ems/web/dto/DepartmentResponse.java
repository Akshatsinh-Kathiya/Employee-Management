package com.hetav.ems.web.dto;

import com.hetav.ems.domain.Department;

/**
 * @param employeeCount null on the public registration lookup, where headcount is
 *                      nobody's business, and populated for admin screens
 */
public record DepartmentResponse(
        Long id,
        String name,
        String code,
        String description,
        boolean active,
        Long employeeCount
) {

    /** Minimal form used by the public department picker on the sign-up form. */
    public static DepartmentResponse publicView(Department department) {
        return new DepartmentResponse(department.getId(), department.getName(), department.getCode(),
                null, department.isActive(), null);
    }

    public static DepartmentResponse adminView(Department department, long employeeCount) {
        return new DepartmentResponse(department.getId(), department.getName(), department.getCode(),
                department.getDescription(), department.isActive(), employeeCount);
    }
}
