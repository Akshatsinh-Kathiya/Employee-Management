package com.hetav.ems.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hetav.ems.config.BootstrapAdminProperties;
import com.hetav.ems.domain.Department;
import com.hetav.ems.repository.DepartmentRepository;
import com.hetav.ems.repository.EmployeeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Base class for the HTTP-level tests.
 *
 * <p>These drive the application through {@code MockMvc} with the real security
 * filter chain in place, which is the point: authorisation rules, CSRF, the JSON
 * error shape and the session cookie are all things that only exist at the HTTP
 * boundary, and a test that calls services directly proves nothing about them.
 *
 * <p>The context is shared across test classes for speed, so tests must not
 * assume an empty database. Every helper that creates an employee generates a
 * unique e-mail, and assertions are written against relative rather than absolute
 * counts.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class AbstractIntegrationTest {

    /** Guarantees unique e-mail addresses within a single JVM run. */
    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected EmployeeRepository employeeRepository;

    @Autowired
    protected DepartmentRepository departmentRepository;

    @Autowired
    protected BootstrapAdminProperties bootstrapAdmin;

    protected Long engineeringDepartmentId;

    @BeforeEach
    void resolveSeedDepartment() {
        engineeringDepartmentId = departmentRepository.findByCodeIgnoreCase("ENG")
                .map(Department::getId)
                .orElseThrow(() -> new IllegalStateException("DataInitializer should have seeded ENG"));
    }

    // ------------------------------------------------------------- utilities

    protected String uniqueEmail(String prefix) {
        return "%s.%d@ems.test".formatted(prefix, SEQUENCE.incrementAndGet());
    }

    protected String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("Could not serialise test payload", ex);
        }
    }

    protected JsonNode parse(MvcResult result) {
        try {
            return objectMapper.readTree(result.getResponse().getContentAsString());
        } catch (Exception ex) {
            throw new IllegalStateException("Could not parse response body", ex);
        }
    }

    /** Attaches JSON content type, body and a valid CSRF token in one step. */
    protected MockHttpServletRequestBuilder jsonPost(String path, Object body) {
        return post(path).contentType(MediaType.APPLICATION_JSON).content(json(body)).with(csrf());
    }

    // ------------------------------------------------------------ scenarios

    /** The minimum valid registration payload. */
    protected Map<String, Object> registrationPayload(String email) {
        return registrationPayload(email, "Casey", "Reyes", "ValidPass123");
    }

    protected Map<String, Object> registrationPayload(String email, String firstName, String lastName,
                                                      String password) {
        Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("firstName", firstName);
        payload.put("lastName", lastName);
        payload.put("email", email);
        payload.put("password", password);
        payload.put("confirmPassword", password);
        return payload;
    }

    /**
     * Registers an employee and returns their database id.
     *
     * <p>The id is read from the repository rather than the response: the
     * registration endpoint deliberately returns no identifiers, because the
     * caller has not been authenticated.
     */
    protected Long register(String email) throws Exception {
        mockMvc.perform(jsonPost("/api/auth/register", registrationPayload(email)))
                .andExpect(status().isAccepted());

        return employeeRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new AssertionError("Registration did not persist " + email))
                .getId();
    }

    /**
     * Signs in and returns the authenticated session.
     *
     * <p>Session-based auth means every later request in the same scenario has to
     * carry this session, exactly as a browser would with its cookie.
     */
    protected MockHttpSession signIn(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(jsonPost("/api/auth/login",
                        Map.of("email", email, "password", password)))
                .andExpect(status().isOk())
                .andReturn();

        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        if (session == null) {
            throw new AssertionError("Sign-in did not create a session for " + email);
        }
        return session;
    }

    /** A session for the bootstrap administrator created by {@code DataInitializer}. */
    protected MockHttpSession adminSession() throws Exception {
        return signIn(bootstrapAdmin.email(), bootstrapAdmin.password());
    }

    /**
     * Registers an employee and has the administrator approve them, returning the
     * employee's id. The shortest path to "an active employee exists".
     */
    protected Long registerAndApprove(String email, MockHttpSession admin) throws Exception {
        Long employeeId = register(email);
        approve(employeeId, admin);
        return employeeId;
    }

    protected void approve(Long employeeId, MockHttpSession admin) throws Exception {
        mockMvc.perform(jsonPost("/api/admin/employees/%d/approve".formatted(employeeId), Map.of(
                        "departmentId", engineeringDepartmentId,
                        "designation", "Software Engineer",
                        "salary", 900000,
                        "joiningDate", "2026-04-01"))
                        .session(admin))
                .andExpect(status().isOk());
    }

    /** Reads the current principal, asserting the session is authenticated. */
    protected JsonNode whoAmI(MockHttpSession session) throws Exception {
        return parse(mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andReturn());
    }
}
