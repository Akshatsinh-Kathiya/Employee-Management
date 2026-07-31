package com.hetav.ems.web.error;

import com.hetav.ems.domain.enums.EmployeeStatus;
import org.springframework.http.HttpStatus;

/**
 * A sign-in attempt was refused.
 *
 * <p>The factory methods split into two groups by design. {@link #badCredentials()}
 * is the only response an anonymous caller can provoke without knowing a
 * password, and it says nothing about whether the e-mail exists. The
 * status-specific variants are reachable only after the password has already
 * been verified, so they can safely be informative.
 */
public class AuthenticationFailedException extends EmsException {

    private AuthenticationFailedException(HttpStatus status, String code, String message) {
        super(status, code, message);
    }

    public static AuthenticationFailedException badCredentials() {
        return new AuthenticationFailedException(HttpStatus.UNAUTHORIZED, ErrorCode.BAD_CREDENTIALS,
                "That email and password combination is not correct.");
    }

    public static AuthenticationFailedException throttled(long retryAfterSeconds) {
        return new AuthenticationFailedException(HttpStatus.TOO_MANY_REQUESTS, ErrorCode.TOO_MANY_ATTEMPTS,
                "Too many failed attempts. Try again in about %d minute(s).".formatted(
                        Math.max(1, retryAfterSeconds / 60)));
    }

    /** Password was correct, but the account is not permitted to sign in yet. */
    public static AuthenticationFailedException notActive(EmployeeStatus status, String rejectionReason) {
        return switch (status) {
            case PENDING -> new AuthenticationFailedException(HttpStatus.FORBIDDEN, ErrorCode.ACCOUNT_PENDING,
                    "Your registration is still awaiting administrator approval. "
                            + "You will be able to sign in once it is approved.");
            case REJECTED -> new AuthenticationFailedException(HttpStatus.FORBIDDEN, ErrorCode.ACCOUNT_REJECTED,
                    rejectionReason == null || rejectionReason.isBlank()
                            ? "Your registration was not approved."
                            : "Your registration was not approved. Reason: " + rejectionReason);
            case INACTIVE -> new AuthenticationFailedException(HttpStatus.FORBIDDEN, ErrorCode.ACCOUNT_INACTIVE,
                    "Your account has been deactivated. Contact an administrator to restore access.");
            case ACTIVE -> throw new IllegalArgumentException("ACTIVE accounts are allowed to sign in");
        };
    }
}
