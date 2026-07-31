package com.hetav.ems.config;

import com.hetav.ems.domain.Department;
import com.hetav.ems.domain.Employee;
import com.hetav.ems.domain.enums.Role;
import com.hetav.ems.repository.DepartmentRepository;
import com.hetav.ems.repository.EmployeeRepository;
import com.hetav.ems.service.EmployeeIdGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Brings an empty database up to a usable state on first start.
 *
 * <p>Both steps are strictly conditional on emptiness, so restarting the
 * application never overwrites anything an operator has since changed. In
 * particular the administrator is created only when <em>no</em> {@code ADMIN}
 * row exists, so rotating {@code EMS_ADMIN_PASSWORD} in the environment does not
 * silently reset a live account's password.
 */
@Component
public class DataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    /** Code of the department the bootstrap administrator is placed in. */
    private static final String ADMIN_DEPARTMENT_CODE = "ADM";

    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final EmployeeIdGenerator employeeIdGenerator;
    private final PasswordEncoder passwordEncoder;
    private final BootstrapAdminProperties adminProperties;

    public DataInitializer(EmployeeRepository employeeRepository, DepartmentRepository departmentRepository,
                           EmployeeIdGenerator employeeIdGenerator, PasswordEncoder passwordEncoder,
                           BootstrapAdminProperties adminProperties) {
        this.employeeRepository = employeeRepository;
        this.departmentRepository = departmentRepository;
        this.employeeIdGenerator = employeeIdGenerator;
        this.passwordEncoder = passwordEncoder;
        this.adminProperties = adminProperties;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        seedDepartments();
        seedAdministrator();
    }

    private void seedDepartments() {
        if (departmentRepository.count() > 0) {
            return;
        }
        List<Department> departments = List.of(
                new Department("Administration", ADMIN_DEPARTMENT_CODE, "Company administration and system owners"),
                new Department("Engineering", "ENG", "Software design, development and platform operations"),
                new Department("Human Resources", "HR", "Hiring, onboarding and employee relations"),
                new Department("Finance", "FIN", "Accounting, payroll and financial planning"),
                new Department("Sales", "SLS", "Revenue, accounts and partnerships"),
                new Department("Marketing", "MKT", "Brand, communications and demand generation"),
                new Department("Customer Support", "SUP", "Customer assistance and issue resolution"),
                new Department("Operations", "OPS", "Facilities, logistics and internal processes"));

        departmentRepository.saveAll(departments);
        log.info("Seeded {} departments", departments.size());
    }

    private void seedAdministrator() {
        if (employeeRepository.existsByRole(Role.ADMIN)) {
            return;
        }

        String email = adminProperties.email().strip().toLowerCase();
        if (employeeRepository.existsByEmailIgnoreCase(email)) {
            // Somebody registered with this address before an admin existed.
            // Overwriting their record, or silently promoting it, would both be
            // surprising - so refuse and let the operator choose another address.
            log.error("Cannot create the bootstrap administrator: {} is already registered as a "
                    + "non-admin account. Set EMS_ADMIN_EMAIL to a free address.", email);
            return;
        }

        Department adminDepartment = departmentRepository.findByCodeIgnoreCase(ADMIN_DEPARTMENT_CODE)
                .orElseGet(() -> departmentRepository.save(
                        new Department("Administration", ADMIN_DEPARTMENT_CODE, "Company administration")));

        Employee admin = Employee.createAdmin(
                email,
                passwordEncoder.encode(adminProperties.password()),
                adminProperties.firstName().strip(),
                adminProperties.lastName().strip());

        admin.updateProfessionalDetails(adminDepartment, "System Administrator", null, LocalDate.now());
        admin.assignEmployeeId(employeeIdGenerator.nextFor(adminDepartment, LocalDate.now()));

        Employee saved = employeeRepository.save(admin);

        log.warn("""

                ============================================================
                 Bootstrap administrator created
                   email       : {}
                   employee ID : {}
                 Sign in and change this password immediately.
                ============================================================""",
                saved.getEmail(), saved.getEmployeeId());
    }
}
