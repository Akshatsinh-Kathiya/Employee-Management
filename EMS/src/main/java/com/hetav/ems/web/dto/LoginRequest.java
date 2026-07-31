package com.hetav.ems.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Sign-in credentials.
 *
 * <p>No {@code @Email} or {@code @StrongPassword} here on purpose. Sign-in must
 * behave identically for every rejected input; telling a caller that their
 * <em>guess</em> was not a well-formed e-mail, or was too short to be one of our
 * passwords, hands them a free filter for narrowing a credential list. Only a
 * generous length cap is applied, to bound the work done before the attempt is
 * refused.
 */
public record LoginRequest(

        @NotBlank(message = "Enter your email address.")
        @Size(max = 160, message = "Keep this under 160 characters.")
        String email,

        @NotBlank(message = "Enter your password.")
        @Size(max = 200, message = "Keep this under 200 characters.")
        String password
) {

    public String normalisedEmail() {
        return email == null ? null : email.strip().toLowerCase();
    }
}
