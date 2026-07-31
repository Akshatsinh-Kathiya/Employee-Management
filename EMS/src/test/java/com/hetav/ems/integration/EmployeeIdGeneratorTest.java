package com.hetav.ems.integration;

import com.hetav.ems.domain.Department;
import com.hetav.ems.repository.DepartmentRepository;
import com.hetav.ems.service.EmployeeIdGenerator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Employee ID generation.
 *
 * Exercised through a real transaction because the generator is {@code MANDATORY}
 * by design - it holds a pessimistic lock on the counter row that has to stay held
 * until the surrounding approval commits.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Employee ID generation")
class EmployeeIdGeneratorTest {

    private static final AtomicInteger CODE_SEQUENCE = new AtomicInteger();

    @Autowired
    private EmployeeIdGenerator generator;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    @DisplayName("IDs follow CODE-YEAR-NNNN and increment within a department and year")
    void idsIncrementWithinScope() {
        Department department = newDepartment();
        LocalDate joining = LocalDate.of(2026, 4, 1);

        String first = transactionTemplate.execute(status -> generator.nextFor(department, joining));
        String second = transactionTemplate.execute(status -> generator.nextFor(department, joining));
        String third = transactionTemplate.execute(status -> generator.nextFor(department, joining));

        assertThat(first).isEqualTo("%s-2026-0001".formatted(department.getCode()));
        assertThat(second).isEqualTo("%s-2026-0002".formatted(department.getCode()));
        assertThat(third).isEqualTo("%s-2026-0003".formatted(department.getCode()));
    }

    @Test
    @DisplayName("the counter is scoped per department and per year")
    void countersAreIndependentPerScope() {
        Department first = newDepartment();
        Department second = newDepartment();

        String firstIn2026 = transactionTemplate.execute(
                status -> generator.nextFor(first, LocalDate.of(2026, 6, 1)));
        String secondDepartment = transactionTemplate.execute(
                status -> generator.nextFor(second, LocalDate.of(2026, 6, 1)));
        String firstIn2027 = transactionTemplate.execute(
                status -> generator.nextFor(first, LocalDate.of(2027, 1, 15)));

        // A new department starts at 1 rather than continuing a global sequence.
        assertThat(firstIn2026).endsWith("-2026-0001");
        assertThat(secondDepartment).endsWith("-2026-0001");
        assertThat(secondDepartment).isNotEqualTo(firstIn2026);

        // And a new year restarts the count within the same department.
        assertThat(firstIn2027).endsWith("-2027-0001");
    }

    @Test
    @DisplayName("the counter is zero-padded to four digits")
    void countersArePadded() {
        Department department = newDepartment();
        String id = transactionTemplate.execute(
                status -> generator.nextFor(department, LocalDate.of(2026, 1, 1)));

        assertThat(id).matches("[A-Z]{2,8}-2026-\\d{4}");
    }

    @Test
    @DisplayName("issued IDs are unique across many draws")
    void issuedIdsAreUnique() {
        Department department = newDepartment();
        LocalDate joining = LocalDate.of(2026, 9, 1);

        Set<String> issued = new LinkedHashSet<>();
        for (int i = 0; i < 25; i++) {
            issued.add(transactionTemplate.execute(status -> generator.nextFor(department, joining)));
        }

        // A set the same size as the draw count means no value repeated.
        assertThat(issued).hasSize(25);
        assertThat(issued).contains("%s-2026-0025".formatted(department.getCode()));
    }

    @Test
    @DisplayName("a null joining date falls back to the current year")
    void nullJoiningDateUsesCurrentYear() {
        Department department = newDepartment();
        String id = transactionTemplate.execute(status -> generator.nextFor(department, null));

        assertThat(id).startsWith("%s-%d-".formatted(department.getCode(), LocalDate.now().getYear()));
    }

    /**
     * A fresh department per test, so counters never collide across tests.
     *
     * <p>Letters only - {@code Department.code} is constrained to {@code [A-Z]{2,8}}
     * because it becomes the prefix of every employee ID. The {@code QG} prefix
     * avoids both the seeded codes and those created by
     * {@code DepartmentAdminTest}, which shares this in-memory database.
     */
    private Department newDepartment() {
        String code = "QG" + toLetters(CODE_SEQUENCE.incrementAndGet());
        return departmentRepository.saveAndFlush(
                new Department("Test Department " + code, code, "Created by EmployeeIdGeneratorTest"));
    }

    private static String toLetters(int value) {
        StringBuilder letters = new StringBuilder();
        int remaining = value;
        do {
            letters.insert(0, (char) ('A' + remaining % 26));
            remaining /= 26;
        } while (remaining > 0);
        return letters.toString();
    }
}
