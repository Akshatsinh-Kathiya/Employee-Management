package com.hetav.ems.web.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Admin-only edit of an approved employee's professional record. */
public record UpdateProfessionalDetailsRequest(

        @NotNull(message = "Choose a department.")
        Long departmentId,

        @NotBlank(message = "Enter a designation.")
        @Size(max = 80, message = "Keep this under 80 characters.")
        String designation,

        @NotNull(message = "Enter an annual salary.")
        @PositiveOrZero(message = "Salary cannot be negative.")
        @DecimalMax(value = "9999999999.99", message = "That salary is out of range.")
        BigDecimal salary,

        @NotNull(message = "Choose a joining date.")
        LocalDate joiningDate
) {
}
