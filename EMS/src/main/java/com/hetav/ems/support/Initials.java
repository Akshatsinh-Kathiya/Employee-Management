package com.hetav.ems.support;

/**
 * Derives avatar initials from a person's name.
 *
 * <p>Lives in its own neutral class because both the response DTOs and the entity
 * mapper need it: hanging it off either one would make the other depend on a
 * layer it should not know about.
 */
public final class Initials {

    private Initials() {
    }

    /**
     * First letter of the first name plus first letter of the last, uppercased.
     * A single-word name yields one letter, and a blank name yields {@code "?"} so
     * the avatar still renders something rather than collapsing.
     */
    public static String of(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "?";
        }
        String[] parts = fullName.strip().split("\\s+");
        String first = String.valueOf(Character.toUpperCase(parts[0].charAt(0)));
        if (parts.length == 1) {
            return first;
        }
        String last = parts[parts.length - 1];
        return first + Character.toUpperCase(last.charAt(0));
    }
}
