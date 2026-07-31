package com.hetav.ems.service;

import com.hetav.ems.domain.enums.EmployeeStatus;
import com.hetav.ems.domain.enums.Role;
import com.hetav.ems.repository.DepartmentRepository;
import com.hetav.ems.repository.EmployeeRepository;
import com.hetav.ems.service.mapper.EmployeeMapper;
import com.hetav.ems.web.dto.DashboardStatsResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Aggregates for the admin dashboard.
 *
 * <p>All counts are indexed aggregates - {@code status}, {@code role} and
 * {@code department_id} each carry an index - so this stays a handful of cheap
 * queries rather than loading the directory into memory to count it.
 */
@Service
public class DashboardService {

    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final EmployeeMapper employeeMapper;

    public DashboardService(EmployeeRepository employeeRepository, DepartmentRepository departmentRepository,
                            EmployeeMapper employeeMapper) {
        this.employeeRepository = employeeRepository;
        this.departmentRepository = departmentRepository;
        this.employeeMapper = employeeMapper;
    }

    @Transactional(readOnly = true)
    public DashboardStatsResponse stats() {
        Double average = employeeRepository.averageSalaryByStatus(EmployeeStatus.ACTIVE);

        return new DashboardStatsResponse(
                employeeRepository.count(),
                employeeRepository.countByStatus(EmployeeStatus.PENDING),
                employeeRepository.countByStatus(EmployeeStatus.ACTIVE),
                employeeRepository.countByStatus(EmployeeStatus.INACTIVE),
                employeeRepository.countByStatus(EmployeeStatus.REJECTED),
                employeeRepository.countByRole(Role.ADMIN),
                departmentRepository.count(),
                roundedAverage(average),
                employeeRepository.countPerDepartment(EmployeeStatus.ACTIVE),
                employeeRepository.findTop5ByOrderByCreatedAtDesc().stream()
                        .map(employeeMapper::toSummary)
                        .toList());
    }

    /**
     * Null - nobody has a salary recorded yet - is reported as zero rather than
     * omitted, so the dashboard tile renders a figure instead of a gap.
     */
    private static BigDecimal roundedAverage(Double average) {
        if (average == null) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(average).setScale(0, RoundingMode.HALF_UP);
    }
}
