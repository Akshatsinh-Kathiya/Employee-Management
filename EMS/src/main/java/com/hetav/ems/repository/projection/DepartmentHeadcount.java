package com.hetav.ems.repository.projection;

/** One row of the "employees per department" dashboard breakdown. */
public record DepartmentHeadcount(String departmentName, long headcount) {
}
