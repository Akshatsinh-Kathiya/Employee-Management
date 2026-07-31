package com.hetav.ems.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Objects;

/**
 * An organisational unit an employee belongs to.
 *
 * <p>Modelled as its own table rather than a free-text column on
 * {@code employees} so that department names can be renamed in one place,
 * filtering can use a foreign key index, and the set of valid departments is
 * enforced by the database rather than by convention.
 */
@Entity
@Table(
        name = "departments",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_departments_name", columnNames = "name"),
                @UniqueConstraint(name = "uk_departments_code", columnNames = "code")
        }
)
public class Department extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Size(max = 80)
    @Column(name = "name", nullable = false, length = 80)
    private String name;

    /** Short uppercase key used in generated employee IDs, e.g. {@code ENG}. */
    @NotBlank
    @Pattern(regexp = "^[A-Z]{2,8}$")
    @Column(name = "code", nullable = false, length = 8)
    private String code;

    @Size(max = 255)
    @Column(name = "description", length = 255)
    private String description;

    /**
     * Soft-disable flag. A department that is no longer hiring is hidden from
     * pickers but stays referenced by historical employee rows, so the foreign
     * key never dangles.
     */
    @Column(name = "active", nullable = false)
    private boolean active = true;

    protected Department() {
        // for JPA
    }

    public Department(String name, String code, String description) {
        this.name = name;
        this.code = code;
        this.description = description;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Department that)) {
            return false;
        }
        // Unsaved entities are only equal to themselves, which the check above
        // already covers.
        return id != null && id.equals(that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String toString() {
        return "Department{id=%s, code=%s}".formatted(id, code);
    }
}
