package com.hetav.ems.web;

import com.hetav.ems.security.EmsUserDetails;
import com.hetav.ems.security.SecurityUtils;
import com.hetav.ems.service.AuthService;
import com.hetav.ems.web.dto.CurrentUserResponse;
import com.hetav.ems.web.dto.LoginRequest;
import com.hetav.ems.web.dto.RegisterRequest;
import com.hetav.ems.web.dto.RegistrationResponse;
import com.hetav.ems.web.error.AuthenticationFailedException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Registration, sign-in and "who am I".
 *
 * <p>Sign-<em>out</em> is deliberately absent: {@code POST /api/auth/logout} is
 * handled by Spring Security's own logout filter, configured in
 * {@code SecurityConfig}. Reimplementing it here would mean reproducing session
 * invalidation, context clearing and cookie removal by hand, and getting any one
 * of them subtly wrong.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /** Files a registration. Returns 202: accepted for review, not yet active. */
    @PostMapping("/register")
    public ResponseEntity<RegistrationResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.accepted().body(authService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<CurrentUserResponse> login(@Valid @RequestBody LoginRequest request,
                                                     HttpServletRequest httpRequest,
                                                     HttpServletResponse httpResponse) {
        CurrentUserResponse user = authService.signIn(
                request, SecurityUtils.clientIp(httpRequest), httpRequest, httpResponse);
        return ResponseEntity.ok(user);
    }

    /**
     * The signed-in user, or 401. The front end calls this on every page load to
     * decide whether to render the app or bounce to the sign-in screen.
     */
    @GetMapping("/me")
    public ResponseEntity<CurrentUserResponse> me(@AuthenticationPrincipal EmsUserDetails principal) {
        if (principal == null) {
            // Reachable only if the security rules are ever loosened for this path;
            // failing closed here keeps that from becoming an anonymous 200.
            throw AuthenticationFailedException.badCredentials();
        }
        return ResponseEntity.status(HttpStatus.OK).body(CurrentUserResponse.from(principal));
    }
}
