package com.hetav.ems.web.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Minimum password strength, enforced server-side.
 *
 * <p>The same rules are mirrored in the browser for live feedback, but this is
 * the copy that decides - client-side validation is a convenience for the user,
 * never a control.
 */
@Documented
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = StrongPasswordValidator.class)
public @interface StrongPassword {

    String message() default "Use at least 10 characters with an uppercase letter, a lowercase letter and a number.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
