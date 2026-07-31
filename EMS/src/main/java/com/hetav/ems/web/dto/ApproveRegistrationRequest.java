package com.hetav.ems.web.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * The professional details an administrator assigns while approving a pending
 * registration. All four are required: approving somebody into no department, on
 * no salary, with no start date leaves a half-built record that later screens
 * have to keep defending against.
 */
public record ApproveRegistrationRequest(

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
