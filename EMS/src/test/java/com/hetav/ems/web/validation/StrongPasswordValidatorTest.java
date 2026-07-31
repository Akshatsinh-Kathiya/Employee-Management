package com.hetav.ems.web.validation;

import jakarta.validation.ConstraintValidatorContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Password strength rules.
 *
 * The validator builds custom violation messages, so the context is stubbed
 * loosely - what is asserted is the accept/reject decision, which is the part that
 * decides whether a weak password gets in.
 */
@DisplayName("StrongPasswordValidator")
class StrongPasswordValidatorTest {

    private StrongPasswordValidator validator;
    private ConstraintValidatorContext context;

    @BeforeEach
    void setUp() {
        validator = new StrongPasswordValidator();

        context = Mockito.mock(ConstraintValidatorContext.class, Mockito.RETURNS_DEEP_STUBS);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "ValidPass123",
            "Correct9Horse",
            "aB3defghij",              // exactly the 10-character minimum
            "Tr0ubador&Sticks",        // symbols are allowed, not required
            "MixedCase2026Passphrase", // long
    })
    @DisplayName("accepts passwords meeting length and character-class rules")
    void acceptsStrongPasswords(String password) {
        assertThat(validator.isValid(password, context)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Short1A",           // under 10 characters
            "alllowercase1",     // no uppercase
            "ALLUPPERCASE1",     // no lowercase
            "NoDigitsHereAtAll", // no digit
            "Has Space123",      // whitespace
            "password123",       // no uppercase, and on the deny-list
    })
    @DisplayName("rejects passwords that fail a rule")
    void rejectsWeakPasswords(String password) {
        assertThat(validator.isValid(password, context)).isFalse();
    }

    @Test
    @DisplayName("rejects the obvious choices even when they satisfy the character rules")
    void rejectsObviousPasswords() {
        // Satisfies length, upper, lower and digit - and is still the first thing
        // an attacker tries.
        assertThat(validator.isValid("Password123", context)).isFalse();
        assertThat(validator.isValid("Welcome123", context)).isFalse();
        assertThat(validator.isValid("Qwerty1234", context)).isFalse();
    }

    @Test
    @DisplayName("rejects anything longer than BCrypt's effective input length")
    void rejectsOverlongPasswords() {
        // BCrypt silently truncates past 72 bytes, so accepting more would give a
        // false sense of strength.
        String tooLong = "Aa1" + "x".repeat(StrongPasswordValidator.MAX_LENGTH);
        assertThat(validator.isValid(tooLong, context)).isFalse();

        String atLimit = "Aa1" + "x".repeat(StrongPasswordValidator.MAX_LENGTH - 3);
        assertThat(atLimit).hasSize(StrongPasswordValidator.MAX_LENGTH);
        assertThat(validator.isValid(atLimit, context)).isTrue();
    }

    @Test
    @DisplayName("defers absence to @NotBlank instead of reporting it twice")
    void nullAndEmptyAreDeferred() {
        // Reporting "required" here as well would show the user two errors for one
        // empty field.
        assertThat(validator.isValid(null, context)).isTrue();
        assertThat(validator.isValid("", context)).isTrue();
    }
}
