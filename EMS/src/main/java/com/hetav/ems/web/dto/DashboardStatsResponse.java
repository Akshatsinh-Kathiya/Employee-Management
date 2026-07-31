package com.hetav.ems.web.dto;

import com.hetav.ems.repository.projection.DepartmentHeadcount;

import java.math.BigDecimal;
import java.util.List;

/**
 * Everything the admin dashboard renders, in one response.
 *
 * <p>One call rather than six: the six counts are cheap indexed aggregates, and a
 * dashboard that fires a request per tile spends longer in round trips than in
 * the database, and flickers as the tiles land out of order.
 *
 * @param averageActiveSalary rounded to whole currency units - the dashboard is a
 *                            sense-check, and exact figures belong on the record
 *                            they describe
 */
public record DashboardStatsResponse(
        long totalEmployees,
        long pendingCount,
        long activeCount,
        long inactiveCount,
        long rejectedCount,
        long adminCount,
        long departmentCount,
        BigDecimal averageActiveSalary,
        List<DepartmentHeadcount> headcountByDepartment,
        List<EmployeeSummaryResponse> recentRegistrations
) {
}
