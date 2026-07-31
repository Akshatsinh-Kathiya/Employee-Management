package com.hetav.ems.domain.enums;

/** Every state-changing operation that is worth keeping a record of. */
public enum AuditAction {
    REGISTERED,
    LOGIN_SUCCEEDED,
    LOGIN_FAILED,
    LOGGED_OUT,
    PERSONAL_DETAILS_UPDATED,
    PASSWORD_CHANGED,
    APPROVED,
    REJECTED,
    ACTIVATED,
    DEACTIVATED,
    PROFESSIONAL_DETAILS_UPDATED,
    ROLE_CHANGED,
    DELETED
}
