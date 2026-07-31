package com.hetav.ems.web.dto;

import com.hetav.ems.domain.enums.Gender;
import com.hetav.ems.web.validation.ConfirmablePassword;
import com.hetav.ems.web.validation.PasswordsMatch;
import com.hetav.ems.web.validation.StrongPassword;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Self-registration form.
 *
 * <p>Notice what is <em>not</em> here: no role, no status, no salary, no
 * designation, no department assignment. An applicant supplies personal details
 * and may name a department they would like; everything that carries authority
 * or money is decided by an administrator at approval time. Because those fields
 * have no place in this record, no amount of extra JSON in the request body can
 * set them.
 *
 * @param requestedDepartmentId department the applicant would like to join.
 *                              Advisory only - recorded so the approving admin
 *                              has the context, never binding.
 */
@PasswordsMatch
public record RegisterRequest(

        @NotBlank(message = "Enter your first name.")
        @Size(max = 60, message = "Keep this under 60 characters.")
        String firstName,

        @NotBlank(message = "Enter your last name.")
        @Size(max = 60, message = "Keep this under 60 characters.")
        String lastName,

        @NotBlank(message = "Enter your email address.")
        @Email(message = "That does not look like a valid email address.")
        @Size(max = 160, message = "Keep this under 160 characters.")
        String email,

        @NotBlank(message = "Choose a password.")
        @StrongPassword
        String password,

        @NotBlank(message = "Re-enter your password.")
        String confirmPassword,

        @Pattern(regexp = "^$|^[+0-9][0-9 ()\\-]{6,24}$",
                message = "Use digits, spaces, brackets or dashes, optionally starting with +.")
        @Size(max = 30, message = "Keep this under 30 characters.")
        String phone,

        @Past(message = "Your date of birth must be in the past.")
        LocalDate dateOfBirth,

        Gender gender,

        @Valid
        AddressPayload address,

        Long requestedDepartmentId

) implements ConfirmablePassword {

    /** Normalised for storage and for the uniqueness check. */
    public String normalisedEmail() {
        return email == null ? null : email.strip().toLowerCase();
    }
}
