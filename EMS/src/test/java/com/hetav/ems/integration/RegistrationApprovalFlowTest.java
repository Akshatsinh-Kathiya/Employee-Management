package com.hetav.ems.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.hetav.ems.domain.Employee;
import com.hetav.ems.domain.enums.EmployeeStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The central workflow: register, stay pending, get reviewed, then sign in.
 *
 * This is the test that would catch the most damaging possible regression - a
 * pending or declined account becoming able to sign in.
 */
@DisplayName("Registration and approval flow")
class RegistrationApprovalFlowTest extends AbstractIntegrationTest {

    @Test
    @DisplayName("registration is accepted but leaves the account pending and unable to sign in")
    void registrationLeavesAccountPending() throws Exception {
        String email = uniqueEmail("pending.applicant");

        mockMvc.perform(jsonPost("/api/auth/register", registrationPayload(email)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.message").exists());

        Employee saved = employeeRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(EmployeeStatus.PENDING);
        assertThat(saved.getRole()).isEqualTo(com.hetav.ems.domain.enums.Role.EMPLOYEE);

        // No professional details until an admin assigns them.
        assertThat(saved.getEmployeeId()).isNull();
        assertThat(saved.getDepartment()).isNull();
        assertThat(saved.getSalary()).isNull();
        assertThat(saved.getJoiningDate()).isNull();

        // The password is correct, so the refusal must be about status - and it
        // must say so with the specific code, not a generic 401.
        mockMvc.perform(jsonPost("/api/auth/login", Map.of("email", email, "password", "ValidPass123")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_PENDING"));
    }

    @Test
    @DisplayName("approval assigns an employee ID and enables sign-in")
    void approvalEnablesSignIn() throws Exception {
        String email = uniqueEmail("approved.applicant");
        Long employeeId = register(email);
        MockHttpSession admin = adminSession();

        JsonNode approved = parse(mockMvc.perform(
                        jsonPost("/api/admin/employees/%d/approve".formatted(employeeId), Map.of(
                                "departmentId", engineeringDepartmentId,
                                "designation", "Platform Engineer",
                                "salary", 1250000,
                                "joiningDate", "2026-05-04"))
                                .session(admin))
                .andExpect(status().isOk())
                .andReturn());

        assertThat(approved.get("status").asText()).isEqualTo("ACTIVE");
        assertThat(approved.get("professional").get("designation").asText()).isEqualTo("Platform Engineer");
        assertThat(approved.get("review").get("reviewedByName").asText()).isNotBlank();

        // The generated business key encodes department code and joining year.
        String issuedId = approved.get("employeeId").asText();
        assertThat(issuedId).matches("ENG-2026-\\d{4}");

        // The whole point of approval: the applicant can now get in.
        MockHttpSession session = signIn(email, "ValidPass123");
        assertThat(whoAmI(session).get("role").asText()).isEqualTo("EMPLOYEE");

        // And their own profile reflects what the admin assigned.
        mockMvc.perform(get("/api/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeeId").value(issuedId))
                .andExpect(jsonPath("$.professional.departmentName").value("Engineering"))
                .andExpect(jsonPath("$.professional.salary").value(1250000))
                // The employee may edit their personal half but never the
                // professional half - the flags the UI keys off.
                .andExpect(jsonPath("$.canEditPersonal").value(true))
                .andExpect(jsonPath("$.canEditProfessional").value(false));
    }

    @Test
    @DisplayName("a declined registration can never sign in and is told why")
    void declinedRegistrationCannotSignIn() throws Exception {
        String email = uniqueEmail("declined.applicant");
        Long employeeId = register(email);
        MockHttpSession admin = adminSession();

        mockMvc.perform(jsonPost("/api/admin/employees/%d/reject".formatted(employeeId),
                        Map.of("reason", "Duplicate application submitted last week."))
                        .session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        mockMvc.perform(jsonPost("/api/auth/login", Map.of("email", email, "password", "ValidPass123")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_REJECTED"))
                // The reason reaches the applicant, which is the only way they know
                // what to do next.
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("Duplicate application")));
    }

    @Test
    @DisplayName("REJECTED is terminal: it cannot be approved or activated afterwards")
    void rejectionIsTerminal() throws Exception {
        String email = uniqueEmail("terminal.applicant");
        Long employeeId = register(email);
        MockHttpSession admin = adminSession();

        mockMvc.perform(jsonPost("/api/admin/employees/%d/reject".formatted(employeeId),
                        Map.of("reason", "Not proceeding at this time."))
                        .session(admin))
                .andExpect(status().isOk());

        mockMvc.perform(jsonPost("/api/admin/employees/%d/approve".formatted(employeeId), Map.of(
                        "departmentId", engineeringDepartmentId,
                        "designation", "Engineer",
                        "salary", 500000,
                        "joiningDate", "2026-06-01"))
                        .session(admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));

        mockMvc.perform(jsonPost("/api/admin/employees/%d/activate".formatted(employeeId), Map.of())
                        .session(admin))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("approving twice is refused rather than issuing a second employee ID")
    void doubleApprovalIsRefused() throws Exception {
        String email = uniqueEmail("double.approval");
        Long employeeId = register(email);
        MockHttpSession admin = adminSession();

        approve(employeeId, admin);
        String firstId = employeeRepository.findById(employeeId).orElseThrow().getEmployeeId();

        mockMvc.perform(jsonPost("/api/admin/employees/%d/approve".formatted(employeeId), Map.of(
                        "departmentId", engineeringDepartmentId,
                        "designation", "Senior Engineer",
                        "salary", 1500000,
                        "joiningDate", "2026-07-01"))
                        .session(admin))
                .andExpect(status().isConflict());

        assertThat(employeeRepository.findById(employeeId).orElseThrow().getEmployeeId()).isEqualTo(firstId);
    }

    @Test
    @DisplayName("deactivation blocks sign-in; reactivation restores it")
    void deactivationBlocksSignIn() throws Exception {
        MockHttpSession admin = adminSession();
        String email = uniqueEmail("suspended");
        Long employeeId = registerAndApprove(email, admin);

        // Confirm the account works before it is suspended, so a failure below
        // cannot be blamed on the account never having worked.
        signIn(email, "ValidPass123");

        mockMvc.perform(jsonPost("/api/admin/employees/%d/deactivate".formatted(employeeId), Map.of())
                        .session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        mockMvc.perform(jsonPost("/api/auth/login", Map.of("email", email, "password", "ValidPass123")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_INACTIVE"));

        mockMvc.perform(jsonPost("/api/admin/employees/%d/activate".formatted(employeeId), Map.of())
                        .session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        signIn(email, "ValidPass123");
    }

    @Test
    @DisplayName("a duplicate email is refused")
    void duplicateEmailRefused() throws Exception {
        String email = uniqueEmail("duplicate");
        register(email);

        mockMvc.perform(jsonPost("/api/auth/register", registrationPayload(email)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
    }

    @Test
    @DisplayName("email is matched case-insensitively, so one address cannot be registered twice")
    void emailUniquenessIgnoresCase() throws Exception {
        String email = uniqueEmail("MixedCase");
        register(email.toLowerCase());

        mockMvc.perform(jsonPost("/api/auth/register", registrationPayload(email.toUpperCase())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
    }

    @Test
    @DisplayName("registration cannot smuggle in a role, status or salary")
    void registrationCannotEscalatePrivileges() throws Exception {
        String email = uniqueEmail("escalation.attempt");

        // Extra properties beyond the DTO. Jackson is configured to reject or
        // ignore them; either way none of these may reach the entity.
        var payload = new java.util.LinkedHashMap<String, Object>(registrationPayload(email));
        payload.put("role", "ADMIN");
        payload.put("status", "ACTIVE");
        payload.put("salary", 9_999_999);
        payload.put("employeeId", "ENG-2026-0001");

        int status = mockMvc.perform(jsonPost("/api/auth/register", payload)).andReturn()
                .getResponse().getStatus();

        // Whether the binder ignores the extra fields (202) or rejects the body
        // outright (400), the outcome that matters is identical: no privileged
        // account was created.
        assertThat(status).isIn(202, 400);

        if (status == 202) {
            Employee saved = employeeRepository.findByEmailIgnoreCase(email).orElseThrow();
            assertThat(saved.getRole()).isEqualTo(com.hetav.ems.domain.enums.Role.EMPLOYEE);
            assertThat(saved.getStatus()).isEqualTo(EmployeeStatus.PENDING);
            assertThat(saved.getSalary()).isNull();
            assertThat(saved.getEmployeeId()).isNull();
        }
    }
}
