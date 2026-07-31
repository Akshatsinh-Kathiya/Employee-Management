package com.hetav.ems.web.dto;

/**
 * Confirmation shown after a successful registration.
 *
 * <p>Contains no identifiers and no record state - the applicant has not been
 * authenticated, so the response says only that the request was filed.
 */
public record RegistrationResponse(String email, String message) {

    public static RegistrationResponse submitted(String email) {
        return new RegistrationResponse(email,
                "Your registration has been submitted. An administrator will review it shortly, "
                        + "and you will be able to sign in as soon as it is approved.");
    }
}
