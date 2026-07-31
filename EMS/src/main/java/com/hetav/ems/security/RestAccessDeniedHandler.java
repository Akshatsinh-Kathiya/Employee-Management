package com.hetav.ems.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hetav.ems.web.error.ApiError;
import com.hetav.ems.web.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;

import java.io.IOException;

/**
 * Answers authenticated-but-not-permitted requests with JSON, and logs them.
 *
 * <p>A 403 here means a signed-in employee reached for an admin endpoint or a
 * CSRF token was missing, both of which are worth a warning line - the first is
 * the signature of someone probing the authorisation rules.
 */
public class RestAccessDeniedHandler implements AccessDeniedHandler {

    private static final Logger log = LoggerFactory.getLogger(RestAccessDeniedHandler.class);

    private final ObjectMapper objectMapper;

    public RestAccessDeniedHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        log.warn("Denied {} {} for principal {}: {}", request.getMethod(), request.getRequestURI(),
                SecurityUtils.currentUser().map(EmsUserDetails::getId).orElse(null),
                accessDeniedException.getMessage());

        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getOutputStream(), ApiError.of(
                HttpStatus.FORBIDDEN.value(),
                ErrorCode.FORBIDDEN,
                "You do not have permission to perform this action.",
                request.getRequestURI()));
    }
}
