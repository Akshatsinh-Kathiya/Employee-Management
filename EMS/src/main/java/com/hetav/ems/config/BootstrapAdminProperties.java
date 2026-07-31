package com.hetav.ems.config;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The first administrator, created only when the {@code employees} table
 * contains no {@code ADMIN} row. Without it there would be nobody able to
 * approve the first registration - a chicken-and-egg deadlock.
 *
 * <p>The password is read from configuration rather than hard-coded so that a
 * real deployment supplies it through the environment; see {@code .env.example}.
 */
@Validated
@ConfigurationProperties(prefix = "ems.bootstrap-admin")
public record BootstrapAdminProperties(
        @NotBlank @Email String email,
        @NotBlank @Size(min = 10, max = 128) String password,
        @NotBlank @Size(max = 60) String firstName,
        @NotBlank @Size(max = 60) String lastName
) {
}
