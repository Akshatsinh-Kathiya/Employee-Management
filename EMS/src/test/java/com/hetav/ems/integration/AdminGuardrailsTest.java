package com.hetav.ems.integration;

import com.hetav.ems.domain.enums.EmployeeStatus;
import com.hetav.ems.domain.enums.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The guard rails that keep an administrator from locking everybody out.
 *
 * Both failure modes here are unrecoverable from inside the application: an admin
 * who deletes their own account, or the last active admin being removed, leaves a
 * system that can only be repaired with direct database access.
 */
@DisplayName("Administrative guard rails")
class AdminGuardrailsTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "ValidPass123";

    @Test
    @DisplayName("an admin cannot delete, deactivate or demote their own account")
    void adminCannotActOnSelf() throws Exception {
        MockHttpSession admin = adminSession();
        Long adminId = whoAmI(admin).get("id").asLong();

        mockMvc.perform(jsonPost("/api/admin/employees/%d/deactivate".formatted(adminId), Map.of())
                        .session(admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SELF_ACTION_FORBIDDEN"));

        mockMvc.perform(put("/api/admin/employees/{id}/role", adminId)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "EMPLOYEE")))
                        .with(csrf())
                        .session(admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SELF_ACTION_FORBIDDEN"));

        mockMvc.perform(delete("/api/admin/employees/{id}", adminId).with(csrf()).session(admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SELF_ACTION_FORBIDDEN"));

        // Still an active admin, and still able to work.
        assertThat(employeeRepository.findById(adminId).orElseThrow().getStatus())
                .isEqualTo(EmployeeStatus.ACTIVE);
        mockMvc.perform(get("/api/admin/stats").session(admin)).andExpect(status().isOk());
    }

    /**
     * Promotion and demotion round trip.
     *
     * <p>Note what this test deliberately does <em>not</em> attempt. The
     * "last active admin" guard in {@code AdminEmployeeService} cannot be reached
     * through the API: for it to fire, the subject must be the only active admin
     * while the caller is a <em>different</em> active admin - and those two
     * conditions are mutually exclusive, because two active admins means the
     * subject was never the last one. Every path that would strand the system
     * without an administrator is caught earlier by the self-action guard, which
     * {@link #adminCannotActOnSelf()} covers. The last-admin check remains as
     * defence in depth for any future caller that is not an admin acting through
     * these endpoints; contriving an HTTP scenario for it here would mean
     * deactivating the shared bootstrap administrator and leaving the test context
     * in a state other test classes depend on.
     */
    @Test
    @DisplayName("an admin can promote and demote another account")
    void rolesCanBePromotedAndDemoted() throws Exception {
        MockHttpSession admin = adminSession();
        String email = uniqueEmail("promotable.admin");
        Long employeeId = registerAndApprove(email, admin);

        mockMvc.perform(put("/api/admin/employees/{id}/role", employeeId)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "ADMIN")))
                        .with(csrf())
                        .session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));

        // The promotion is real: the newly promoted account can use the admin API.
        MockHttpSession promoted = signIn(email, PASSWORD);
        mockMvc.perform(get("/api/admin/stats").session(promoted)).andExpect(status().isOk());

        assertThat(employeeRepository.countByRoleAndStatus(Role.ADMIN, EmployeeStatus.ACTIVE))
                .isGreaterThanOrEqualTo(2);

        // Demoting is allowed while another active admin remains.
        mockMvc.perform(put("/api/admin/employees/{id}/role", employeeId)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "EMPLOYEE")))
                        .with(csrf())
                        .session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("EMPLOYEE"));

        // And the demotion takes effect on the next request, not just in the row.
        MockHttpSession demoted = signIn(email, PASSWORD);
        mockMvc.perform(get("/api/admin/stats").session(demoted)).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("deleting an employee who approved others succeeds and keeps the audit trail")
    void deletingAReviewerDoesNotBreakForeignKeys() throws Exception {
        MockHttpSession firstAdmin = adminSession();

        // Create a second admin, have it approve somebody, then delete it. The
        // approved employee's reviewed_by_id points at the admin being deleted,
        // which would otherwise trip the foreign key.
        String reviewerEmail = uniqueEmail("reviewer.admin");
        Long reviewerId = registerAndApprove(reviewerEmail, firstAdmin);

        mockMvc.perform(put("/api/admin/employees/{id}/role", reviewerId)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "ADMIN")))
                        .with(csrf())
                        .session(firstAdmin))
                .andExpect(status().isOk());

        MockHttpSession reviewer = signIn(reviewerEmail, PASSWORD);
        Long approvedId = registerAndApprove(uniqueEmail("approved.by.reviewer"), reviewer);

        assertThat(employeeRepository.findWithDetailsById(approvedId).orElseThrow().getReviewedBy())
                .isNotNull();

        mockMvc.perform(delete("/api/admin/employees/{id}", reviewerId).with(csrf()).session(firstAdmin))
                .andExpect(status().isNoContent());

        assertThat(employeeRepository.findById(reviewerId)).isEmpty();

        // The employee they approved survives, with the dangling reference cleared.
        var stillThere = employeeRepository.findWithDetailsById(approvedId).orElseThrow();
        assertThat(stillThere.getStatus()).isEqualTo(EmployeeStatus.ACTIVE);
        assertThat(stillThere.getReviewedBy()).isNull();

        // And the record of the deletion itself is kept.
        mockMvc.perform(get("/api/admin/employees/{id}/history", approvedId).session(firstAdmin))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("professional details cannot be assigned to a pending registration")
    void cannotEditProfessionalDetailsWhilePending() throws Exception {
        MockHttpSession admin = adminSession();
        Long pendingId = register(uniqueEmail("still.pending"));

        mockMvc.perform(put("/api/admin/employees/{id}/professional-details", pendingId)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "departmentId", engineeringDepartmentId,
                                "designation", "Engineer",
                                "salary", 100000,
                                "joiningDate", "2026-04-01")))
                        .with(csrf())
                        .session(admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));

        // Approval is the only route to a professional record, so the employee ID
        // is still unissued.
        assertThat(employeeRepository.findById(pendingId).orElseThrow().getEmployeeId()).isNull();
    }

    @Test
    @DisplayName("an admin can edit professional details but not personal ones")
    void adminEditsProfessionalDetailsOnly() throws Exception {
        MockHttpSession admin = adminSession();
        Long employeeId = registerAndApprove(uniqueEmail("promotable"), admin);

        mockMvc.perform(put("/api/admin/employees/{id}/professional-details", employeeId)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "departmentId", engineeringDepartmentId,
                                "designation", "Staff Engineer",
                                "salary", 2_400_000,
                                "joiningDate", "2026-04-01")))
                        .with(csrf())
                        .session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.professional.designation").value("Staff Engineer"))
                .andExpect(jsonPath("$.professional.salary").value(2400000))
                // The admin's view of somebody else marks the personal half
                // read-only and the professional half editable.
                .andExpect(jsonPath("$.canEditPersonal").value(false))
                .andExpect(jsonPath("$.canEditProfessional").value(true));
    }

    @Test
    @DisplayName("an unknown employee id gives a clean 404")
    void unknownEmployeeIs404() throws Exception {
        MockHttpSession admin = adminSession();

        mockMvc.perform(get("/api/admin/employees/{id}", 999_999_999L).session(admin))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("approval is rejected when required professional details are missing")
    void approvalRequiresCompleteDetails() throws Exception {
        MockHttpSession admin = adminSession();
        Long employeeId = register(uniqueEmail("incomplete.approval"));

        mockMvc.perform(jsonPost("/api/admin/employees/%d/approve".formatted(employeeId),
                        Map.of("designation", "Engineer"))
                        .session(admin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.departmentId").exists())
                .andExpect(jsonPath("$.fieldErrors.salary").exists())
                .andExpect(jsonPath("$.fieldErrors.joiningDate").exists());

        assertThat(employeeRepository.findById(employeeId).orElseThrow().getStatus())
                .isEqualTo(EmployeeStatus.PENDING);
    }

    @Test
    @DisplayName("declining without a reason is refused")
    void rejectionRequiresReason() throws Exception {
        MockHttpSession admin = adminSession();
        Long employeeId = register(uniqueEmail("no.reason"));

        mockMvc.perform(jsonPost("/api/admin/employees/%d/reject".formatted(employeeId),
                        Map.of("reason", ""))
                        .session(admin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").exists());
    }
}
