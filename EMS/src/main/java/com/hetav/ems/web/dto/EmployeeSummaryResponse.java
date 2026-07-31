package com.hetav.ems.web.dto;

import com.hetav.ems.domain.enums.EmployeeStatus;
import com.hetav.ems.domain.enums.Role;

import java.time.Instant;
import java.time.LocalDate;

/**
 * One row of the admin employee table.
 *
 * <p>Carries no salary. A list endpoint is the easiest thing in an application to
 * leave loosely guarded and the widest to leak from, so compensation is only
 * served from the single-record detail endpoint.
 */
public record EmployeeSummaryResponse(
        Long id,
        String employeeId,
        String fullName,
        String initials,
        String email,
        String departmentName,
        String designation,
        Role role,
        EmployeeStatus status,
        LocalDate joiningDate,
        Instant registeredAt
) {
}
