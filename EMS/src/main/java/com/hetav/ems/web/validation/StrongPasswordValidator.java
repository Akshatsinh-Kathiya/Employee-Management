package com.hetav.ems.web.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.Set;

public class StrongPasswordValidator implements ConstraintValidator<StrongPassword, String> {

    public static final int MIN_LENGTH = 10;

    /**
     * BCrypt silently truncates input beyond 72 bytes, so anything longer gives
     * a false sense of strength. Capping below that also stops a very long
     * password from being used to burn CPU in the hashing routine.
     */
    public static final int MAX_LENGTH = 72;

    /**
     * A deliberately tiny deny-list. A real deployment should check against a
     * breach corpus (for example Have I Been Pwned's k-anonymity range API);
     * these are the handful that show up in practice when someone types the
     * first thing that satisfies the character rules.
     */
    private static final Set<String> OBVIOUS = Set.of(
            "password1", "password12", "password123", "password1234",
            "qwerty1234", "qwertyuiop", "welcome123", "admin12345",
            "letmein123", "iloveyou123", "changeme123", "passw0rd123");

    @Override
    public boolean isValid(String password, ConstraintValidatorContext context) {
        // Absence is @NotBlank's job; reporting it twice would show the user two
        // errors for one empty field.
        if (password == null || password.isEmpty()) {
            return true;
        }

        if (password.length() < MIN_LENGTH || password.length() > MAX_LENGTH) {
            return fail(context, "Use between %d and %d characters.".formatted(MIN_LENGTH, MAX_LENGTH));
        }
        if (password.chars().anyMatch(Character::isWhitespace)) {
            return fail(context, "Passwords cannot contain spaces.");
        }

        boolean hasUpper = password.chars().anyMatch(Character::isUpperCase);
        boolean hasLower = password.chars().anyMatch(Character::isLowerCase);
        boolean hasDigit = password.chars().anyMatch(Character::isDigit);
        if (!(hasUpper && hasLower && hasDigit)) {
            return false; // default message already lists the three requirements
        }
        if (OBVIOUS.contains(password.toLowerCase())) {
            return fail(context, "That password is too easy to guess. Choose something less common.");
        }
        return true;
    }

    private static boolean fail(ConstraintValidatorContext context, String message) {
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(message).addConstraintViolation();
        return false;
    }
}
