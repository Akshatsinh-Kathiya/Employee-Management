package com.hetav.ems.integration;

import com.hetav.ems.domain.Employee;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * What an employee may and may not change about themselves.
 *
 * The field-permission test is the important one here. The product rule is that
 * an employee cannot edit their email, employee ID, department, designation,
 * salary, role, joining date or status - and the design enforces that by simply
 * not having those fields on the request DTO or setters on the entity. This test
 * proves the claim by sending them anyway.
 */
@DisplayName("Employee self-service")
class SelfServiceTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "ValidPass123";

    @Test
    @DisplayName("an employee can update their own personal details")
    void canUpdateOwnPersonalDetails() throws Exception {
        MockHttpSession admin = adminSession();
        String email = uniqueEmail("editor");
        Long employeeId = registerAndApprove(email, admin);
        MockHttpSession session = signIn(email, PASSWORD);

        mockMvc.perform(put("/api/me/personal-details")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "firstName", "Casey",
                                "lastName", "Rivera",
                                "phone", "+91 98765 43210",
                                "dateOfBirth", "1994-08-22",
                                "gender", "NON_BINARY",
                                "address", Map.of(
                                        "line1", "12 Marine Drive",
                                        "city", "Mumbai",
                                        "state", "Maharashtra",
                                        "postalCode", "400020",
                                        "country", "India"))))
                        .with(csrf())
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.personal.lastName").value("Rivera"))
                .andExpect(jsonPath("$.personal.phone").value("+91 98765 43210"))
                .andExpect(jsonPath("$.personal.address.city").value("Mumbai"))
                .andExpect(jsonPath("$.personal.addressSingleLine")
                        .value(org.hamcrest.Matchers.containsString("Mumbai")));

        Employee stored = employeeRepository.findById(employeeId).orElseThrow();
        assertThat(stored.getLastName()).isEqualTo("Rivera");
        assertThat(stored.getAddress().getCity()).isEqualTo("Mumbai");
    }

    @Test
    @DisplayName("restricted fields sent to the self-service endpoint are ignored")
    void restrictedFieldsAreIgnored() throws Exception {
        MockHttpSession admin = adminSession();
        String email = uniqueEmail("privilege.probe");
        Long employeeId = registerAndApprove(email, admin);
        MockHttpSession session = signIn(email, PASSWORD);

        Employee before = employeeRepository.findById(employeeId).orElseThrow();
        String originalEmployeeId = before.getEmployeeId();
        BigDecimal originalSalary = before.getSalary();

        // A well-formed personal-details update, with every forbidden field
        // appended to the body.
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("firstName", "Casey");
        payload.put("lastName", "Reyes");
        payload.put("email", "hijacked@ems.test");
        payload.put("employeeId", "ENG-2026-9999");
        payload.put("role", "ADMIN");
        payload.put("status", "ACTIVE");
        payload.put("salary", 99_000_000);
        payload.put("designation", "Chief Executive");
        payload.put("departmentId", 1);
        payload.put("joiningDate", "2000-01-01");

        int responseStatus = mockMvc.perform(put("/api/me/personal-details")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(json(payload))
                        .with(csrf())
                        .session(session))
                .andReturn().getResponse().getStatus();

        // Either the unknown properties are ignored (200) or the body is rejected
        // (400). Both are acceptable; silently applying any of them is not.
        assertThat(responseStatus).isIn(200, 400);

        Employee after = employeeRepository.findById(employeeId).orElseThrow();
        assertThat(after.getEmail()).isEqualTo(email.toLowerCase());
        assertThat(after.getEmployeeId()).isEqualTo(originalEmployeeId);
        assertThat(after.getRole()).isEqualTo(com.hetav.ems.domain.enums.Role.EMPLOYEE);
        assertThat(after.getSalary()).isEqualByComparingTo(originalSalary);
        assertThat(after.getDesignation()).isEqualTo("Software Engineer");
        assertThat(after.getJoiningDate()).isEqualTo(java.time.LocalDate.parse("2026-04-01"));
    }

    @Test
    @DisplayName("changing a password requires the current one")
    void changePasswordRequiresCurrentPassword() throws Exception {
        MockHttpSession admin = adminSession();
        String email = uniqueEmail("password.changer");
        registerAndApprove(email, admin);
        MockHttpSession session = signIn(email, PASSWORD);

        mockMvc.perform(jsonPost("/api/me/change-password", Map.of(
                        "currentPassword", "WrongPass123",
                        "newPassword", "BrandNewPass1",
                        "confirmPassword", "BrandNewPass1"))
                        .session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("WRONG_CURRENT_PASSWORD"));

        // The old password still works, so the failed attempt changed nothing.
        signIn(email, PASSWORD);
    }

    @Test
    @DisplayName("a successful password change replaces the credential")
    void changePasswordSucceeds() throws Exception {
        MockHttpSession admin = adminSession();
        String email = uniqueEmail("password.rotator");
        registerAndApprove(email, admin);
        MockHttpSession session = signIn(email, PASSWORD);

        mockMvc.perform(jsonPost("/api/me/change-password", Map.of(
                        "currentPassword", PASSWORD,
                        "newPassword", "RotatedPass99",
                        "confirmPassword", "RotatedPass99"))
                        .session(session))
                // 204: the new password is never echoed back.
                .andExpect(status().isNoContent());

        signIn(email, "RotatedPass99");

        mockMvc.perform(jsonPost("/api/auth/login", Map.of("email", email, "password", PASSWORD)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"));
    }

    @Test
    @DisplayName("reusing the current password as the new one is refused")
    void passwordReuseIsRefused() throws Exception {
        MockHttpSession admin = adminSession();
        String email = uniqueEmail("password.reuser");
        registerAndApprove(email, admin);
        MockHttpSession session = signIn(email, PASSWORD);

        mockMvc.perform(jsonPost("/api/me/change-password", Map.of(
                        "currentPassword", PASSWORD,
                        "newPassword", PASSWORD,
                        "confirmPassword", PASSWORD))
                        .session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_REUSED"));
    }

    @Test
    @DisplayName("mismatched confirmation is reported against the confirmation field")
    void mismatchedConfirmationIsFieldScoped() throws Exception {
        MockHttpSession admin = adminSession();
        String email = uniqueEmail("password.mismatch");
        registerAndApprove(email, admin);
        MockHttpSession session = signIn(email, PASSWORD);

        mockMvc.perform(jsonPost("/api/me/change-password", Map.of(
                        "currentPassword", PASSWORD,
                        "newPassword", "BrandNewPass1",
                        "confirmPassword", "DifferentPass1"))
                        .session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                // Scoped to the field so the UI can highlight the right input.
                .andExpect(jsonPath("$.fieldErrors.confirmPassword").exists());
    }

    @Test
    @DisplayName("an employee sees their own salary but the professional half is read-only")
    void employeeSeesOwnSalaryButCannotEditIt() throws Exception {
        MockHttpSession admin = adminSession();
        String email = uniqueEmail("salary.viewer");
        registerAndApprove(email, admin);
        MockHttpSession session = signIn(email, PASSWORD);

        mockMvc.perform(get("/api/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.professional.salary").value(900000))
                .andExpect(jsonPath("$.canEditProfessional").value(false));

        // There is no self-service route for professional details at all.
        mockMvc.perform(put("/api/me/professional-details")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(json(Map.of("salary", 5_000_000)))
                        .with(csrf())
                        .session(session))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("invalid personal details are reported per field")
    void validationErrorsAreFieldScoped() throws Exception {
        MockHttpSession admin = adminSession();
        String email = uniqueEmail("validation.subject");
        registerAndApprove(email, admin);
        MockHttpSession session = signIn(email, PASSWORD);

        mockMvc.perform(put("/api/me/personal-details")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "firstName", "",
                                "lastName", "Reyes",
                                "phone", "not-a-phone-number",
                                "dateOfBirth", "2999-01-01")))
                        .with(csrf())
                        .session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.firstName").exists())
                .andExpect(jsonPath("$.fieldErrors.phone").exists())
                .andExpect(jsonPath("$.fieldErrors.dateOfBirth").exists());
    }
}
