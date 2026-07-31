package com.hetav.ems.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Department administration")
class DepartmentAdminTest extends AbstractIntegrationTest {

    private static final AtomicInteger CODES = new AtomicInteger();

    /**
     * A unique, unused department code.
     *
     * <p>Letters only, because that is what the {@code @Pattern} on the request
     * allows - codes become the prefix of employee IDs, and digits there would
     * make {@code ENG-2026-0001} ambiguous to parse. The {@code QD} prefix keeps
     * these clear of the seeded codes (ADM, ENG, HR, FIN, SLS, MKT, SUP, OPS) and
     * of the codes {@code EmployeeIdGeneratorTest} creates in the same shared
     * in-memory database.
     */
    private String freshCode() {
        return "QD" + toLetters(CODES.incrementAndGet());
    }

    private static String toLetters(int value) {
        StringBuilder letters = new StringBuilder();
        int remaining = value;
        do {
            letters.insert(0, (char) ('A' + remaining % 26));
            remaining /= 26;
        } while (remaining > 0);
        return letters.toString();
    }

    @Test
    @DisplayName("a department can be created, edited and deleted while unused")
    void departmentLifecycle() throws Exception {
        MockHttpSession admin = adminSession();
        String code = freshCode();

        JsonNode created = parse(mockMvc.perform(jsonPost("/api/admin/departments", Map.of(
                        "name", "Research " + code,
                        "code", code,
                        "description", "Applied research",
                        "active", true))
                        .session(admin))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.employeeCount").value(0))
                .andReturn());

        long id = created.get("id").asLong();

        mockMvc.perform(put("/api/admin/departments/{id}", id)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "name", "Research and Development " + code,
                                "code", code,
                                "description", "Applied and fundamental research",
                                "active", false)))
                        .with(csrf())
                        .session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Research and Development " + code))
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(delete("/api/admin/departments/{id}", id).with(csrf()).session(admin))
                .andExpect(status().isNoContent());

        assertThat(departmentRepository.findById(id)).isEmpty();
    }

    @Test
    @DisplayName("a lowercase code is stored uppercased")
    void codeIsNormalised() throws Exception {
        MockHttpSession admin = adminSession();
        String code = freshCode();

        mockMvc.perform(jsonPost("/api/admin/departments", Map.of(
                        "name", "Legal " + code,
                        "code", code.toLowerCase(),
                        "active", true))
                        .session(admin))
                .andExpect(status().isCreated())
                // Employee IDs embed this code, so a mixed-case entry would produce
                // inconsistent business keys.
                .andExpect(jsonPath("$.code").value(code.toUpperCase()));
    }

    @Test
    @DisplayName("duplicate names and codes are refused")
    void duplicatesAreRefused() throws Exception {
        MockHttpSession admin = adminSession();
        String code = freshCode();
        String name = "Compliance " + code;

        mockMvc.perform(jsonPost("/api/admin/departments", Map.of("name", name, "code", code, "active", true))
                        .session(admin))
                .andExpect(status().isCreated());

        // Same name, different code
        mockMvc.perform(jsonPost("/api/admin/departments",
                        Map.of("name", name, "code", freshCode(), "active", true))
                        .session(admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DEPARTMENT_ALREADY_EXISTS"));

        // Same code, different name
        mockMvc.perform(jsonPost("/api/admin/departments",
                        Map.of("name", name + " Two", "code", code, "active", true))
                        .session(admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DEPARTMENT_ALREADY_EXISTS"));
    }

    @Test
    @DisplayName("a department with employees assigned cannot be deleted")
    void inUseDepartmentCannotBeDeleted() throws Exception {
        MockHttpSession admin = adminSession();

        // The seeded Engineering department has the employee approved below.
        registerAndApprove(uniqueEmail("engineer"), admin);

        mockMvc.perform(delete("/api/admin/departments/{id}", engineeringDepartmentId)
                        .with(csrf()).session(admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DEPARTMENT_IN_USE"))
                // The message must point at the alternative, or the admin is stuck.
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("deactivate")));

        assertThat(departmentRepository.findById(engineeringDepartmentId)).isPresent();
    }

    @Test
    @DisplayName("an invalid code is rejected with a field-scoped message")
    void invalidCodeIsRejected() throws Exception {
        MockHttpSession admin = adminSession();

        mockMvc.perform(jsonPost("/api/admin/departments",
                        Map.of("name", "Bad Code Dept", "code", "12", "active", true))
                        .session(admin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.code").exists());

        mockMvc.perform(jsonPost("/api/admin/departments",
                        Map.of("name", "", "code", "OKAY", "active", true))
                        .session(admin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.name").exists());
    }

    @Test
    @DisplayName("a deactivated department is hidden from the public picker but kept for admins")
    void inactiveDepartmentIsHiddenPublicly() throws Exception {
        MockHttpSession admin = adminSession();
        String code = freshCode();
        String name = "Archive " + code;

        JsonNode created = parse(mockMvc.perform(jsonPost("/api/admin/departments",
                        Map.of("name", name, "code", code, "active", false))
                        .session(admin))
                .andExpect(status().isCreated()).andReturn());

        long id = created.get("id").asLong();

        // Absent from the registration picker...
        String publicList = mockMvc.perform(get("/api/public/departments"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(publicList).doesNotContain(name);

        // ...but still listed for administrators, so historical assignments remain
        // visible and it can be reactivated.
        String adminList = mockMvc.perform(get("/api/admin/departments").session(admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(adminList).contains(name);

        mockMvc.perform(delete("/api/admin/departments/{id}", id).with(csrf()).session(admin))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("the dashboard stats endpoint reports coherent totals")
    void statsAreCoherent() throws Exception {
        MockHttpSession admin = adminSession();
        register(uniqueEmail("stats.pending"));
        registerAndApprove(uniqueEmail("stats.active"), admin);

        JsonNode stats = parse(mockMvc.perform(get("/api/admin/stats").session(admin))
                .andExpect(status().isOk()).andReturn());

        long total = stats.get("totalEmployees").asLong();
        long sumOfStatuses = stats.get("pendingCount").asLong()
                + stats.get("activeCount").asLong()
                + stats.get("inactiveCount").asLong()
                + stats.get("rejectedCount").asLong();

        // Every employee is in exactly one status, so these must agree.
        assertThat(sumOfStatuses).isEqualTo(total);

        assertThat(stats.get("pendingCount").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(stats.get("activeCount").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(stats.get("adminCount").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(stats.get("departmentCount").asLong()).isGreaterThanOrEqualTo(8);
        assertThat(stats.get("recentRegistrations").isArray()).isTrue();
        assertThat(stats.get("headcountByDepartment").isArray()).isTrue();
    }
}
