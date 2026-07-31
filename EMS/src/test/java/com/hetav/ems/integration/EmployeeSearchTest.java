package com.hetav.ems.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Search, filtering, sorting and pagination on the directory endpoint.
 */
@DisplayName("Employee search")
class EmployeeSearchTest extends AbstractIntegrationTest {

    @Test
    @DisplayName("free text matches name, email and designation")
    void freeTextMatchesAcrossFields() throws Exception {
        MockHttpSession admin = adminSession();
        String email = uniqueEmail("zaphodsearch");

        mockMvc.perform(jsonPost("/api/auth/register",
                        registrationPayload(email, "Zaphod", "Beeblebroxx", "ValidPass123")))
                .andExpect(status().isAccepted());

        Long id = employeeRepository.findByEmailIgnoreCase(email).orElseThrow().getId();
        approve(id, admin);

        // By last name
        assertThat(searchIds(admin, "Beeblebroxx")).contains(id);
        // By first name, different case
        assertThat(searchIds(admin, "zaphod")).contains(id);
        // By the full name typed as one phrase
        assertThat(searchIds(admin, "Zaphod Beeblebroxx")).contains(id);
        // By email fragment
        assertThat(searchIds(admin, "zaphodsearch")).contains(id);
        // By designation, assigned at approval
        assertThat(searchIds(admin, "Software Engineer")).contains(id);
        // And by the generated employee ID
        String employeeId = employeeRepository.findById(id).orElseThrow().getEmployeeId();
        assertThat(searchIds(admin, employeeId)).contains(id);
    }

    @Test
    @DisplayName("a search term containing SQL or LIKE metacharacters is treated as literal text")
    void searchTermsAreTreatedAsData() throws Exception {
        MockHttpSession admin = adminSession();
        Long known = registerAndApprove(uniqueEmail("ordinary"), admin);

        // A classic injection payload. It must return no matches rather than
        // erroring or returning everything - proof the term is a bound parameter.
        mockMvc.perform(get("/api/admin/employees")
                        .param("search", "' OR '1'='1")
                        .session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        // A LIKE wildcard typed by the user is a literal percent sign, so it does
        // not silently match every row.
        mockMvc.perform(get("/api/admin/employees")
                        .param("search", "%")
                        .session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(get("/api/admin/employees")
                        .param("search", "_")
                        .session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        // Sanity check that search works at all, so the zeroes above mean something.
        assertThat(searchIds(admin, "ordinary")).contains(known);
    }

    @Test
    @DisplayName("filters narrow by status, role and department")
    void filtersNarrowResults() throws Exception {
        MockHttpSession admin = adminSession();
        Long pendingId = register(uniqueEmail("filter.pending"));
        Long activeId = registerAndApprove(uniqueEmail("filter.active"), admin);

        JsonNode pendingOnly = parse(mockMvc.perform(get("/api/admin/employees")
                        .param("status", "PENDING").param("size", "100").session(admin))
                .andExpect(status().isOk()).andReturn());

        List<Long> pendingIds = idsOf(pendingOnly);
        assertThat(pendingIds).contains(pendingId).doesNotContain(activeId);

        JsonNode activeOnly = parse(mockMvc.perform(get("/api/admin/employees")
                        .param("status", "ACTIVE").param("size", "100").session(admin))
                .andExpect(status().isOk()).andReturn());
        assertThat(idsOf(activeOnly)).contains(activeId).doesNotContain(pendingId);

        // Department filter only matches approved employees, since a pending one
        // has no department assigned yet.
        JsonNode byDepartment = parse(mockMvc.perform(get("/api/admin/employees")
                        .param("departmentId", String.valueOf(engineeringDepartmentId))
                        .param("size", "100").session(admin))
                .andExpect(status().isOk()).andReturn());
        assertThat(idsOf(byDepartment)).contains(activeId).doesNotContain(pendingId);

        JsonNode admins = parse(mockMvc.perform(get("/api/admin/employees")
                        .param("role", "ADMIN").param("size", "100").session(admin))
                .andExpect(status().isOk()).andReturn());
        assertThat(idsOf(admins)).doesNotContain(activeId);
    }

    @Test
    @DisplayName("the pending endpoint returns only pending registrations, oldest first")
    void pendingEndpointIsScopedAndOrdered() throws Exception {
        MockHttpSession admin = adminSession();
        Long older = register(uniqueEmail("queue.older"));
        Long newer = register(uniqueEmail("queue.newer"));

        JsonNode queue = parse(mockMvc.perform(get("/api/admin/employees/pending")
                        .param("size", "100").session(admin))
                .andExpect(status().isOk()).andReturn());

        for (JsonNode row : queue.get("content")) {
            assertThat(row.get("status").asText()).isEqualTo("PENDING");
        }

        List<Long> ids = idsOf(queue);
        assertThat(ids).contains(older, newer);
        assertThat(ids.indexOf(older)).isLessThan(ids.indexOf(newer));
    }

    @Test
    @DisplayName("a list row never carries a salary")
    void listResponsesOmitSalary() throws Exception {
        MockHttpSession admin = adminSession();
        registerAndApprove(uniqueEmail("salaried"), admin);

        mockMvc.perform(get("/api/admin/employees").param("size", "100").session(admin))
                .andExpect(status().isOk())
                // Compensation is served only from the single-record detail endpoint.
                .andExpect(jsonPath("$.content[0].salary").doesNotExist());
    }

    @Test
    @DisplayName("sorting by a property that is not offered falls back to the default")
    void unlistedSortPropertyIsIgnored() throws Exception {
        MockHttpSession admin = adminSession();
        registerAndApprove(uniqueEmail("sort.subject"), admin);

        // Sorting by the password hash would order rows by their hashes and leak
        // information through the ordering alone. It must be silently dropped, not
        // honoured and not a 500.
        mockMvc.perform(get("/api/admin/employees")
                        .param("sort", "passwordHash,asc").session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());

        mockMvc.perform(get("/api/admin/employees")
                        .param("sort", "notAProperty,desc").session(admin))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("an over-large page size is capped rather than honoured")
    void pageSizeIsCapped() throws Exception {
        MockHttpSession admin = adminSession();

        JsonNode page = parse(mockMvc.perform(get("/api/admin/employees")
                        .param("size", "100000").session(admin))
                .andExpect(status().isOk()).andReturn());

        // spring.data.web.pageable.max-page-size
        assertThat(page.get("size").asInt()).isLessThanOrEqualTo(100);
    }

    @Test
    @DisplayName("an unparseable status filter is a 400, not a 500")
    void invalidEnumFilterIsBadRequest() throws Exception {
        MockHttpSession admin = adminSession();

        mockMvc.perform(get("/api/admin/employees").param("status", "NOT_A_STATUS").session(admin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    // ------------------------------------------------------------- helpers

    private List<Long> searchIds(MockHttpSession admin, String search) throws Exception {
        JsonNode page = parse(mockMvc.perform(get("/api/admin/employees")
                        .param("search", search).param("size", "100").session(admin))
                .andExpect(status().isOk()).andReturn());
        return idsOf(page);
    }

    private static List<Long> idsOf(JsonNode page) {
        List<Long> ids = new ArrayList<>();
        for (JsonNode row : page.get("content")) {
            ids.add(row.get("id").asLong());
        }
        return ids;
    }
}
