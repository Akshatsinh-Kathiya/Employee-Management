package com.hetav.ems.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;

import java.util.Optional;

/** Read-only helpers for getting at the current principal and caller address. */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static Optional<EmsUserDetails> currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return Optional.empty();
        }
        return authentication.getPrincipal() instanceof EmsUserDetails details
                ? Optional.of(details)
                : Optional.empty();
    }

    public static Optional<Long> currentUserId() {
        return currentUser().map(EmsUserDetails::getId);
    }

    /**
     * Best-effort client address for rate limiting and audit records.
     *
     * <p>{@code X-Forwarded-For} is only consulted when the app is explicitly
     * told it sits behind a proxy, because a client can otherwise forge the
     * header and trivially sidestep per-IP throttling. Configure
     * {@code server.forward-headers-strategy=native|framework} and let the
     * servlet container do the trusted rewrite instead.
     */
    public static String clientIp(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        return StringUtils.hasText(remote) ? remote : "unknown";
    }
}
