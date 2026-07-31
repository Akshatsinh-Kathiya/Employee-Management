package com.hetav.ems.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Tunable security parameters, bound from {@code ems.security.*}.
 *
 * @param bcryptStrength   BCrypt cost factor. Each increment doubles hashing
 *                         time; 12 is a reasonable 2026 default.
 * @param loginMaxAttempts consecutive failures from one email+IP pair before
 *                         further attempts are refused
 * @param loginLockout     how long the refusal lasts, and the window over which
 *                         failures are counted
 */
@Validated
@ConfigurationProperties(prefix = "ems.security")
public record SecurityProperties(
        @Min(4) @Max(31) int bcryptStrength,
        @Min(1) @Max(100) int loginMaxAttempts,
        @NotNull Duration loginLockout
) {
}
