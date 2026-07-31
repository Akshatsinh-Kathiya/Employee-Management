package com.hetav.ems.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * @param reason shown verbatim to the applicant when they next try to sign in,
 *               so it is mandatory - "rejected, no reason given" is the kind of
 *               dead end that generates a support ticket
 */
public record RejectRegistrationRequest(

        @NotBlank(message = "Explain why this registration is being declined.")
        @Size(min = 5, max = 500, message = "Use between 5 and 500 characters.")
        String reason
) {
}
