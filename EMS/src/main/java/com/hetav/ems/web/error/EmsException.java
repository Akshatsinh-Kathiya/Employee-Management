package com.hetav.ems.web.error;

import org.springframework.http.HttpStatus;

/**
 * Base class for failures the application raises deliberately.
 *
 * <p>Carrying the HTTP status and the {@link ErrorCode} on the exception keeps
 * the mapping next to the reason it exists, so {@code GlobalExceptionHandler}
 * needs one branch for the whole family instead of one per failure mode.
 */
public class EmsException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    protected EmsException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
