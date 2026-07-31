package com.hetav.ems.web.error;

/**
 * Machine-readable error keys shared with the front end.
 *
 * <p>Constants rather than an enum because they cross the wire as plain strings
 * and the JavaScript client compares them literally; keeping them here means the
 * set is discoverable and cannot drift into typos across controllers.
 */
public final class ErrorCode {

    // --- authentication ---
    public static final String BAD_CREDENTIALS = "BAD_CREDENTIALS";
    public static final String ACCOUNT_PENDING = "ACCOUNT_PENDING";
    public static final String ACCOUNT_REJECTED = "ACCOUNT_REJECTED";
    public static final String ACCOUNT_INACTIVE = "ACCOUNT_INACTIVE";
    public static final String TOO_MANY_ATTEMPTS = "TOO_MANY_ATTEMPTS";
    public static final String UNAUTHENTICATED = "UNAUTHENTICATED";
    public static final String FORBIDDEN = "FORBIDDEN";

    // --- request problems ---
    public static final String VALIDATION_FAILED = "VALIDATION_FAILED";
    public static final String MALFORMED_REQUEST = "MALFORMED_REQUEST";
    public static final String NOT_FOUND = "NOT_FOUND";
    public static final String METHOD_NOT_ALLOWED = "METHOD_NOT_ALLOWED";

    // --- domain conflicts ---
    public static final String EMAIL_ALREADY_REGISTERED = "EMAIL_ALREADY_REGISTERED";
    public static final String INVALID_STATUS_TRANSITION = "INVALID_STATUS_TRANSITION";
    public static final String CONCURRENT_MODIFICATION = "CONCURRENT_MODIFICATION";
    public static final String LAST_ADMIN = "LAST_ADMIN";
    public static final String SELF_ACTION_FORBIDDEN = "SELF_ACTION_FORBIDDEN";
    public static final String WRONG_CURRENT_PASSWORD = "WRONG_CURRENT_PASSWORD";
    public static final String PASSWORD_REUSED = "PASSWORD_REUSED";
    public static final String DEPARTMENT_IN_USE = "DEPARTMENT_IN_USE";
    public static final String DEPARTMENT_ALREADY_EXISTS = "DEPARTMENT_ALREADY_EXISTS";
    public static final String CONFLICT = "CONFLICT";

    // --- server ---
    public static final String INTERNAL_ERROR = "INTERNAL_ERROR";

    private ErrorCode() {
    }
}
