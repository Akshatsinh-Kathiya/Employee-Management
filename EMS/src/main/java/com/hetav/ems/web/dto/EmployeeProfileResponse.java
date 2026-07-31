package com.hetav.ems.web.dto;

import com.hetav.ems.domain.enums.EmployeeStatus;
import com.hetav.ems.domain.enums.Gender;
import com.hetav.ems.domain.enums.Role;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * A complete employee record, split into the two halves the product treats
 * differently.
 *
 * <p>The nesting is not cosmetic: {@code personal} is exactly the set of fields
 * the owner may edit and {@code professional} is exactly the set only an admin
 * may edit, so the shape itself documents the permission boundary and the UI can
 * make a whole section read-only without keeping its own list of field names.
 *
 * @param canEditPersonal   whether the caller may edit the personal section
 * @param canEditProfessional whether the caller may edit the professional section
 */
public record EmployeeProfileResponse(
        Long id,
        String employeeId,
        String email,
        Role role,
        EmployeeStatus status,
        Personal personal,
        Professional professional,
        Review review,
        Instant registeredAt,
        Instant lastLoginAt,
        Instant passwordChangedAt,
        boolean canEditPersonal,
        boolean canEditProfessional
) {

    /** Owner-editable fields. */
    public record Personal(
            String firstName,
            String lastName,
            String fullName,
            String initials,
            String phone,
            LocalDate dateOfBirth,
            Gender gender,
            AddressPayload address,
            String addressSingleLine
    ) {
    }

    /**
     * Admin-editable fields. Every one of these is read-only to the employee it
     * describes.
     *
     * @param salary null until the registration is approved, and omitted entirely
     *               from responses where the caller may not see compensation
     */
    public record Professional(
            Long departmentId,
            String departmentName,
            String departmentCode,
            String designation,
            BigDecimal salary,
            LocalDate joiningDate,
            String requestedDepartmentName
    ) {
    }

    /** Who approved or declined this registration, and when. */
    public record Review(
            String reviewedByName,
            Instant reviewedAt,
            String rejectionReason
    ) {
    }
}
