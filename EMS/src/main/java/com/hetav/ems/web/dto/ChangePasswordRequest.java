package com.hetav.ems.web.dto;

import com.hetav.ems.web.validation.ConfirmablePassword;
import com.hetav.ems.web.validation.PasswordsMatch;
import com.hetav.ems.web.validation.StrongPassword;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Self-service password change. The current password is required even though the
 * caller is already authenticated: it is what stops a hijacked session from
 * locking the real owner out of their own account.
 */
@PasswordsMatch
public record ChangePasswordRequest(

        @NotBlank(message = "Enter your current password.")
        @Size(max = 200, message = "Keep this under 200 characters.")
        String currentPassword,

        @NotBlank(message = "Choose a new password.")
        @StrongPassword
        String newPassword,

        @NotBlank(message = "Re-enter your new password.")
        String confirmPassword

) implements ConfirmablePassword {

    /** Maps the "new password" field onto the shared match check. */
    @Override
    public String password() {
        return newPassword;
    }
}
