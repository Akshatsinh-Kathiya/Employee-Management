package com.hetav.ems.domain.enums;

import java.util.Set;

/**
 * Lifecycle of an employee account.
 *
 * <pre>
 *   PENDING ──approve──▶ ACTIVE ◀──activate── INACTIVE
 *      │                   │                     ▲
 *      │                   └─────deactivate──────┘
 *      └──reject──▶ REJECTED
 * </pre>
 *
 * The legal transitions live here rather than in the service layer so that
 * every caller - controller, admin tool or test - shares one definition.
 */
public enum EmployeeStatus {

    /** Registered, awaiting an administrator's decision. Cannot sign in. */
    PENDING,

    /** Approved and enabled. Can sign in. */
    ACTIVE,

    /** Previously approved, temporarily suspended by an admin. Cannot sign in. */
    INACTIVE,

    /** Registration declined by an admin. Cannot sign in. */
    REJECTED;

    private static final Set<EmployeeStatus> FROM_PENDING = Set.of(ACTIVE, REJECTED);
    private static final Set<EmployeeStatus> FROM_ACTIVE = Set.of(INACTIVE);
    private static final Set<EmployeeStatus> FROM_INACTIVE = Set.of(ACTIVE);

    /** True when an account in this state is allowed to authenticate. */
    public boolean canSignIn() {
        return this == ACTIVE;
    }

    /** True when this status is awaiting an approve/reject decision. */
    public boolean isAwaitingReview() {
        return this == PENDING;
    }

    public boolean canTransitionTo(EmployeeStatus target) {
        return allowedTransitions().contains(target);
    }

    public Set<EmployeeStatus> allowedTransitions() {
        return switch (this) {
            case PENDING -> FROM_PENDING;
            case ACTIVE -> FROM_ACTIVE;
            case INACTIVE -> FROM_INACTIVE;
            case REJECTED -> Set.of();
        };
    }
}
