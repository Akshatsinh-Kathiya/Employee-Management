package com.hetav.ems.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Counter behind human-facing employee IDs such as {@code ENG-2026-0007}.
 *
 * <p>The obvious implementation - {@code SELECT MAX(...)} over the numeric tail
 * of {@code employees.employee_id} - needs vendor-specific string casting and
 * races between two concurrent approvals. An explicit counter row that is read
 * under a pessimistic write lock is portable across MySQL and H2, is safe when
 * two admins approve at the same instant, and keeps issuing fresh numbers even
 * after old employee rows are deleted.
 */
@Entity
@Table(
        name = "employee_id_sequences",
        uniqueConstraints = @UniqueConstraint(name = "uk_employee_id_sequences_scope", columnNames = "scope")
)
public class EmployeeIdSequence {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Namespace the counter belongs to, e.g. {@code ENG-2026}. */
    @Column(name = "scope", nullable = false, length = 32)
    private String scope;

    @Column(name = "`last_value`", nullable = false)
    private int lastValue;

    protected EmployeeIdSequence() {
        // for JPA
    }

    public EmployeeIdSequence(String scope) {
        this.scope = scope;
        this.lastValue = 0;
    }

    public int next() {
        return ++lastValue;
    }

    public Long getId() {
        return id;
    }

    public String getScope() {
        return scope;
    }

    public int getLastValue() {
        return lastValue;
    }
}
