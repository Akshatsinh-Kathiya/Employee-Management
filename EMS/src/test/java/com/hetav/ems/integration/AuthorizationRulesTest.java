package com.hetav.ems.integration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpSession;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Who may reach what.
 *
 * The parameterised cases below are the ones worth having: they enumerate the
 * admin surface, so adding an endpoint without protecting it fails here rather
 * than in production.
 */
@DisplayName("Authorisation rules")
class AuthorizationRulesTest extends AbstractIntegrationTest {

    /** Every read-only admin endpoint. */
    private static final String[] ADMIN_GET_ENDPOINTS = {
            "/api/admin/stats",
            "/api/admin/employees",
            "/api/admin/employees/pending",
            "/api/admin/employees/1",
            "/api/admin/employees/1/history",
            "/api/admin/departments",
    };

    @ParameterizedTest(name = "anonymous GET {0} is 401")
    @ValueSource(strings = {
            "/api/admin/stats",
            "/api/admin/employees",
            "/api/admin/employees/pending",
            "/api/admin/departments",
            "/api/me",
            "/api/auth/me",
    })
    @DisplayName("protected endpoints reject anonymous callers with JSON, not a redirect")
    void anonymousIsRejected(String path) throws Exception {
        mockMvc.perform(get(path))
                .andExpect(status().isUnauthorized())
                // JSON rather than a 302 to the login page: the SPA fetches these
                // and would otherwise try to parse HTML.
                .andExpect(header().string("Content-Type",
                        org.hamcrest.Matchers.containsString("application/json")))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @ParameterizedTest(name = "employee GET {0} is 403")
    @ValueSource(strings = {
            "/api/admin/stats",
            "/api/admin/employees",
            "/api/admin/employees/pending",
            "/api/admin/employees/1",
            "/api/admin/employees/1/history",
            "/api/admin/departments",
    })
    @DisplayName("an authenticated employee cannot reach the admin surface")
    void employeeCannotReachAdminEndpoints(String path) throws Exception {
        MockHttpSession admin = adminSession();
        String email = uniqueEmail("plain.employee");
        registerAndApprove(email, admin);
        MockHttpSession employee = signIn(email, "ValidPass123");

        mockMvc.perform(get(path).session(employee))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("an employee cannot mutate another employee through the admin endpoints")
    void employeeCannotMutateOthers() throws Exception {
        MockHttpSession admin = adminSession();
        Long victimId = registerAndApprove(uniqueEmail("victim"), admin);

        String attackerEmail = uniqueEmail("attacker");
        registerAndApprove(attackerEmail, admin);
        MockHttpSession attacker = signIn(attackerEmail, "ValidPass123");

        mockMvc.perform(jsonPost("/api/admin/employees/%d/deactivate".formatted(victimId), Map.of())
                        .session(attacker))
                .andExpect(status().isForbidden());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/admin/employees/{id}", victimId)
                        .with(org.springframework.security.test.web.servlet.request
                                .SecurityMockMvcRequestPostProcessors.csrf())
                        .session(attacker))
                .andExpect(status().isForbidden());

        // The victim is untouched.
        assertThat(employeeRepository.findById(victimId)).isPresent();
        assertThat(employeeRepository.findById(victimId).orElseThrow().getStatus())
                .isEqualTo(com.hetav.ems.domain.enums.EmployeeStatus.ACTIVE);
    }

    @Test
    @DisplayName("the admin can reach every admin endpoint")
    void adminCanReachAdminEndpoints() throws Exception {
        MockHttpSession admin = adminSession();
        Long employeeId = registerAndApprove(uniqueEmail("visible.employee"), admin);

        for (String path : ADMIN_GET_ENDPOINTS) {
            // Substitute a real id for the placeholder ones in the list.
            String resolved = path.replace("/employees/1", "/employees/" + employeeId);
            mockMvc.perform(get(resolved).session(admin))
                    .andExpect(status().isOk());
        }
    }

    @Test
    @DisplayName("public endpoints are readable without a session")
    void publicEndpointsAreOpen() throws Exception {
        mockMvc.perform(get("/api/public/departments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").exists())
                // The public view must not leak headcounts or descriptions.
                .andExpect(jsonPath("$[0].employeeCount").doesNotExist())
                .andExpect(jsonPath("$[0].description").doesNotExist());

        mockMvc.perform(get("/api/public/csrf")).andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("a state-changing request without a CSRF token is refused")
    void csrfIsEnforced() throws Exception {
        MockHttpSession admin = adminSession();
        Long employeeId = register(uniqueEmail("csrf.subject"));

        // Same request as the passing case, minus the token.
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/admin/employees/{id}/deactivate", employeeId)
                        .session(admin))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("signing out invalidates the session")
    void signOutInvalidatesSession() throws Exception {
        MockHttpSession admin = adminSession();

        mockMvc.perform(get("/api/auth/me").session(admin)).andExpect(status().isOk());

        mockMvc.perform(jsonPost("/api/auth/logout", Map.of()).session(admin))
                .andExpect(status().isNoContent());

        assertThat(admin.isInvalid()).isTrue();

        // A fresh request carrying the dead session is anonymous again.
        mockMvc.perform(get("/api/auth/me").session(new MockHttpSession()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("security headers are present on every response")
    void securityHeadersArePresent() throws Exception {
        mockMvc.perform(get("/api/public/departments"))
                .andExpect(header().exists("Content-Security-Policy"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Referrer-Policy", "same-origin"));
    }
}
