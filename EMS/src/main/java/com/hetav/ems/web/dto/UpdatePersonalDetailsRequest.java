package com.hetav.ems.web.dto;

import com.hetav.ems.domain.enums.Gender;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * The complete set of fields an employee may change about themselves.
 *
 * <p>This record <em>is</em> the permission boundary for self-service edits.
 * Email, employee ID, department, designation, salary, role, joining date and
 * status are absent, so a request carrying them is simply ignored by the JSON
 * binder - there is no field to bind them to and no code path that could apply
 * them.
 */
public record UpdatePersonalDetailsRequest(

        @NotBlank(message = "Enter your first name.")
        @Size(max = 60, message = "Keep this under 60 characters.")
        String firstName,

        @NotBlank(message = "Enter your last name.")
        @Size(max = 60, message = "Keep this under 60 characters.")
        String lastName,

        @Pattern(regexp = "^$|^[+0-9][0-9 ()\\-]{6,24}$",
                message = "Use digits, spaces, brackets or dashes, optionally starting with +.")
        @Size(max = 30, message = "Keep this under 30 characters.")
        String phone,

        @Past(message = "Your date of birth must be in the past.")
        LocalDate dateOfBirth,

        Gender gender,

        @Valid
        AddressPayload address
) {
}
