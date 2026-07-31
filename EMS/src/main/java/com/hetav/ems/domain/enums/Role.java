package com.hetav.ems.domain.enums;

/**
 * Coarse-grained authorisation level. Persisted by {@code name()}, so the
 * constant names are part of the database contract - do not rename them
 * without a migration.
 */
public enum Role {

    /** Full administrative access to every employee record. */
    ADMIN,

    /** Access limited to the caller's own record. */
    EMPLOYEE;

    /**
     * Spring Security convention prefixes role authorities with {@code ROLE_}.
     * Keeping the translation in one place stops the prefix from being
     * hard-coded across the security layer.
     */
    public String authority() {
        return "ROLE_" + name();
    }
}
