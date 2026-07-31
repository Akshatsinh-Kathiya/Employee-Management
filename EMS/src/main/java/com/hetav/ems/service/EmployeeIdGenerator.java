package com.hetav.ems.service;

import com.hetav.ems.domain.Department;
import com.hetav.ems.domain.EmployeeIdSequence;
import com.hetav.ems.repository.EmployeeIdSequenceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * Issues human-facing employee IDs of the form {@code ENG-2026-0007}:
 * department code, year of joining, then a zero-padded counter within that pair.
 *
 * <p>The format is chosen so that the ID is meaningful when read aloud and
 * sorts sensibly, while the counter stays short. It deliberately encodes no
 * personal information.
 */
@Service
public class EmployeeIdGenerator {

    /** Zero-pads the counter to a fixed four digits, e.g. {@code 0007}. */
    private static final String PADDED_COUNTER = "%04d";

    /**
     * Above this the padded number would overflow its width. 9,999 hires into one
     * department in one year is far beyond this system's scope, but silently
     * producing a wider, non-conforming ID is not an acceptable failure mode.
     */
    private static final int MAX_PER_SCOPE = 9_999;

    private final EmployeeIdSequenceRepository sequenceRepository;

    public EmployeeIdGenerator(EmployeeIdSequenceRepository sequenceRepository) {
        this.sequenceRepository = sequenceRepository;
    }

    /**
     * Runs inside the caller's transaction - {@code MANDATORY} rather than
     * {@code REQUIRED} - because the counter row is held under a pessimistic
     * write lock that must stay held until the approval it belongs to commits. In
     * its own short transaction the lock would be released early and two
     * concurrent approvals could still collide.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public String nextFor(Department department, LocalDate joiningDate) {
        String scope = scopeOf(department, joiningDate);
        EmployeeIdSequence sequence = sequenceRepository.findByScope(scope)
                .orElseGet(() -> sequenceRepository.saveAndFlush(new EmployeeIdSequence(scope)));

        int next = sequence.next();
        if (next > MAX_PER_SCOPE) {
            throw new IllegalStateException(
                    "Employee ID sequence for %s is exhausted at %d".formatted(scope, MAX_PER_SCOPE));
        }
        return scope + "-" + PADDED_COUNTER.formatted(next);
    }

    static String scopeOf(Department department, LocalDate joiningDate) {
        LocalDate effective = joiningDate == null ? LocalDate.now() : joiningDate;
        return "%s-%d".formatted(department.getCode().toUpperCase(), effective.getYear());
    }
}
