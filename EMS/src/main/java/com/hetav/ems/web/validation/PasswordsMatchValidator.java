package com.hetav.ems.web.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.Objects;

public class PasswordsMatchValidator implements ConstraintValidator<PasswordsMatch, ConfirmablePassword> {

    @Override
    public boolean isValid(ConfirmablePassword request, ConstraintValidatorContext context) {
        if (request == null) {
            return true;
        }
        if (Objects.equals(request.password(), request.confirmPassword())) {
            return true;
        }
        // Attach the message to the confirmation input rather than the form, so
        // the UI can highlight the field the user needs to retype.
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                .addPropertyNode("confirmPassword")
                .addConstraintViolation();
        return false;
    }
}
