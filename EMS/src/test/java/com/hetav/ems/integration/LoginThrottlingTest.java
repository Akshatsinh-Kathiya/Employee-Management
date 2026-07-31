package com.hetav.ems.integration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Brute-force throttling on sign-in.
 *
 * The test profile sets {@code login-max-attempts: 3} so the limit is reached in
 * a handful of requests instead of the production five.
 */
@DisplayName("Login throttling")
class LoginThrottlingTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "ValidPass123";

    @Autowired
    private com.hetav.ems.security.LoginAttemptService loginAttemptService;

    @Test
    @DisplayName("repeated wrong passwords are refused with 429 once the limit is reached")
    void repeatedFailuresAreThrottled() throws Exception {
        MockHttpSession admin = adminSession();
        String email = uniqueEmail("throttled");
        registerAndApprove(email, admin);

        // Each of the first three attempts is a plain credential failure.
        for (int attempt = 1; attempt <= 3; attempt++) {
            mockMvc.perform(jsonPost("/api/auth/login", Map.of("email", email, "password", "WrongPass" + attempt)))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"));
        }

        // The fourth is refused before the password is even compared.
        mockMvc.perform(jsonPost("/api/auth/login", Map.of("email", email, "password", "WrongPass4")))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("TOO_MANY_ATTEMPTS"));

        // And the *correct* password is refused too - otherwise the throttle would
        // be trivially bypassed by whoever eventually guesses right.
        mockMvc.perform(jsonPost("/api/auth/login", Map.of("email", email, "password", PASSWORD)))
                .andExpect(status().isTooManyRequests());

        assertThat(loginAttemptService.blockedFor(email, "127.0.0.1")).isPresent();
    }

    @Test
    @DisplayName("a successful sign-in clears the failure counter")
    void successResetsTheCounter() throws Exception {
        MockHttpSession admin = adminSession();
        String email = uniqueEmail("recovering");
        registerAndApprove(email, admin);

        // Two failures - one short of the limit.
        for (int attempt = 1; attempt <= 2; attempt++) {
            mockMvc.perform(jsonPost("/api/auth/login", Map.of("email", email, "password", "Nope" + attempt)))
                    .andExpect(status().isUnauthorized());
        }

        signIn(email, PASSWORD);
        assertThat(loginAttemptService.blockedFor(email, "127.0.0.1")).isEmpty();

        // The allowance is full again, so three more failures do not immediately
        // trip the limit.
        for (int attempt = 1; attempt <= 2; attempt++) {
            mockMvc.perform(jsonPost("/api/auth/login", Map.of("email", email, "password", "Again" + attempt)))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    @DisplayName("an unknown email gets the same answer as a wrong password")
    void unknownEmailIsIndistinguishable() throws Exception {
        // The response to an address that does not exist must be identical to the
        // response for a real address with the wrong password, or the sign-in form
        // becomes an account-enumeration oracle.
        mockMvc.perform(jsonPost("/api/auth/login",
                        Map.of("email", "definitely.not.registered@ems.test", "password", "AnyPass123")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"))
                .andExpect(jsonPath("$.message").value("That email and password combination is not correct."));

        MockHttpSession admin = adminSession();
        String realEmail = uniqueEmail("real.account");
        registerAndApprove(realEmail, admin);

        mockMvc.perform(jsonPost("/api/auth/login", Map.of("email", realEmail, "password", "WrongPass123")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"))
                .andExpect(jsonPath("$.message").value("That email and password combination is not correct."));
    }

    @Test
    @DisplayName("a pending account's status is only revealed once the password is correct")
    void statusIsNotLeakedBeforeAuthentication() throws Exception {
        String email = uniqueEmail("secretive.pending");
        register(email);

        // Wrong password on a pending account: the caller learns nothing about the
        // account's existence or state.
        mockMvc.perform(jsonPost("/api/auth/login", Map.of("email", email, "password", "WrongPass123")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"));

        // Correct password: now the informative message is appropriate, because
        // whoever sent it has proved they own the account.
        mockMvc.perform(jsonPost("/api/auth/login", Map.of("email", email, "password", PASSWORD)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_PENDING"));
    }
}
