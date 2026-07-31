package com.hetav.ems.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * @param code short uppercase key that becomes the prefix of every employee ID
 *             issued for the department, e.g. {@code ENG} yields
 *             {@code ENG-2026-0004}
 */
public record DepartmentRequest(

        @NotBlank(message = "Enter a department name.")
        @Size(max = 80, message = "Keep this under 80 characters.")
        String name,

        @NotBlank(message = "Enter a short code.")
        @Pattern(regexp = "^[A-Za-z]{2,8}$", message = "Use 2 to 8 letters, no spaces or digits.")
        String code,

        @Size(max = 255, message = "Keep this under 255 characters.")
        String description,

        boolean active
) {

    public String normalisedCode() {
        return code == null ? null : code.strip().toUpperCase();
    }

    public String normalisedName() {
        return name == null ? null : name.strip();
    }
}
