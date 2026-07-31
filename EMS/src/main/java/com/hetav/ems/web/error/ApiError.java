package com.hetav.ems.web.error;

import java.time.Instant;
import java.util.Map;

/**
 * The single error shape every failing endpoint returns, so the front end has
 * exactly one branch to write for failures.
 *
 * @param timestamp   when the failure was rendered
 * @param status      HTTP status code, repeated in the body for convenience
 * @param code        stable machine-readable key the UI can switch on, e.g.
 *                    {@code ACCOUNT_PENDING}; never localised, never renamed
 * @param message     human-readable sentence safe to show to the caller
 * @param path        request path that failed
 * @param fieldErrors field name to message, present only for validation failures
 */
public record ApiError(
        Instant timestamp,
        int status,
        String code,
        String message,
        String path,
        Map<String, String> fieldErrors
) {

    public static ApiError of(int status, String code, String message, String path) {
        return new ApiError(Instant.now(), status, code, message, path, null);
    }

    public static ApiError validation(int status, String message, String path, Map<String, String> fieldErrors) {
        return new ApiError(Instant.now(), status, ErrorCode.VALIDATION_FAILED, message, path, fieldErrors);
    }
}
