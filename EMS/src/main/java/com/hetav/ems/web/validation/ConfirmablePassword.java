package com.hetav.ems.web.validation;

/**
 * Implemented by any request that asks the user to type a password twice.
 *
 * <p>Gives {@link PasswordsMatchValidator} a typed contract to work against, so
 * the cross-field rule needs no reflection and no per-DTO copy of the same
 * three-line check.
 */
public interface ConfirmablePassword {

    String password();

    String confirmPassword();
}
