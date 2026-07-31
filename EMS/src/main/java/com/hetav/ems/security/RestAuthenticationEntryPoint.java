package com.hetav.ems.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hetav.ems.web.error.ApiError;
import com.hetav.ems.web.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

import java.io.IOException;

/**
 * Answers unauthenticated requests with JSON instead of a redirect.
 *
 * <p>The front end is a single page that talks to the API over fetch; a 302 to a
 * login page would be followed transparently and the client would try to parse
 * HTML as JSON. A 401 with a known error code lets it redirect deliberately and
 * keep the user's place.
 */
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;

    public RestAuthenticationEntryPoint(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        // Tells any browser-native dialog to stay out of the way; the SPA renders
        // its own sign-in screen.
        response.setHeader("WWW-Authenticate", "FormBased");
        objectMapper.writeValue(response.getOutputStream(), ApiError.of(
                HttpStatus.UNAUTHORIZED.value(),
                ErrorCode.UNAUTHENTICATED,
                "Please sign in to continue.",
                request.getRequestURI()));
    }
}
