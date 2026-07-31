package com.hetav.ems.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hetav.ems.domain.enums.Role;
import com.hetav.ems.security.EmsUserDetailsService;
import com.hetav.ems.security.RestAccessDeniedHandler;
import com.hetav.ems.security.RestAuthenticationEntryPoint;
import com.hetav.ems.service.AuditService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.DelegatingAuthenticationEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.context.DelegatingSecurityContextRepository;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestHeaderRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import java.util.LinkedHashMap;

/**
 * The application's single security policy.
 *
 * <p>Authentication is session-based rather than token-based. The client is a
 * first-party browser app on the same origin, and an {@code HttpOnly} session
 * cookie cannot be read by injected script, whereas a JWT in
 * {@code localStorage} can. The cost of that choice is CSRF exposure, which is
 * paid for below with a double-submit cookie token.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    /**
     * Paths that must be reachable before sign-in: the sign-in and registration
     * screens themselves, plus the assets and lookups they need.
     */
    private static final String[] PUBLIC_PAGES = {
            "/", "/index.html", "/login.html", "/register.html",
            "/css/**", "/js/**", "/assets/**",
            "/favicon.ico", "/favicon.svg", "/robots.txt"
    };

    private final boolean cookieSecure;

    public SecurityConfig(@Value("${server.servlet.session.cookie.secure:false}") boolean cookieSecure) {
        this.cookieSecure = cookieSecure;
    }

    @Bean
    public PasswordEncoder passwordEncoder(SecurityProperties properties) {
        return new BCryptPasswordEncoder(properties.bcryptStrength());
    }

    /**
     * Built explicitly rather than relying on auto-configuration so that
     * {@code hideUserNotFoundExceptions} is provably on: without it the provider
     * propagates {@code UsernameNotFoundException}, and the difference between
     * that and {@code BadCredentialsException} is enough to enumerate which
     * e-mail addresses have accounts.
     */
    @Bean
    public AuthenticationManager authenticationManager(EmsUserDetailsService userDetailsService,
                                                       PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        provider.setHideUserNotFoundExceptions(true);
        return new ProviderManager(provider);
    }

    /**
     * Declared as a bean, mirroring Spring Security's own default, so that
     * {@code AuthService} can persist the security context after a manual sign-in
     * through the exact same repository the filter chain reads it back from.
     * Relying on the implicit default would leave the two free to drift apart.
     */
    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new DelegatingSecurityContextRepository(
                new HttpSessionSecurityContextRepository(),
                new RequestAttributeSecurityContextRepository());
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, ObjectMapper objectMapper,
                                           AuditService auditService,
                                           SecurityContextRepository securityContextRepository) throws Exception {
        http
                // No cross-origin browser client exists, so no origin is allowed one.
                .cors(cors -> cors.disable())

                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokenRepository())
                        // Handing the token to the client through a readable cookie is
                        // the standard double-submit pattern for a fetch-based SPA.
                        // Clearing the request-attribute name opts out of Spring
                        // Security 6's deferred loading, which would otherwise skip
                        // setting the cookie on requests that never read the token -
                        // leaving the very first POST with nothing to send.
                        .csrfTokenRequestHandler(csrfTokenRequestHandler()))

                .securityContext(context -> context
                        .securityContextRepository(securityContextRepository))

                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                        // Defeats session fixation: the id the caller arrived with is
                        // never the id they leave authenticated with.
                        .sessionFixation(fixation -> fixation.changeSessionId()))

                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives(contentSecurityPolicy()))
                        .frameOptions(frame -> frame.deny())
                        .referrerPolicy(referrer -> referrer
                                .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.SAME_ORIGIN))
                        .httpStrictTransportSecurity(hsts -> hsts
                                .includeSubDomains(true)
                                .maxAgeInSeconds(31_536_000L))
                        // Must come last in this chain: in Spring Security 6.3
                        // permissionsPolicy(Customizer) returns the nested config
                        // rather than the HeadersConfigurer, so nothing can be
                        // chained after it.
                        .permissionsPolicy(permissions -> permissions
                                .policy("camera=(), microphone=(), geolocation=(), payment=(), usb=()")))

                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_PAGES).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/register").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/public/**").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()

                        // Admin surface. Declared before the blanket /api/** rule so
                        // the narrower rule wins.
                        .requestMatchers("/api/admin/**").hasRole(Role.ADMIN.name())

                        .requestMatchers("/app.html").authenticated()
                        .anyRequest().authenticated())

                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(authenticationEntryPoint(objectMapper))
                        .accessDeniedHandler(new RestAccessDeniedHandler(objectMapper)))

                .logout(logout -> logout
                        .logoutUrl("/api/auth/logout")
                        .addLogoutHandler((request, response, authentication) ->
                                auditService.recordLogout(authentication))
                        .invalidateHttpSession(true)
                        .clearAuthentication(true)
                        .deleteCookies("EMSSESSION")
                        .logoutSuccessHandler((request, response, authentication) ->
                                response.setStatus(HttpServletResponse.SC_NO_CONTENT)))

                // Both are browser-oriented flows this API does not offer; leaving
                // them enabled would add endpoints nothing calls.
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable());

        return http.build();
    }

    private CookieCsrfTokenRepository csrfTokenRepository() {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookieCustomizer(cookie -> cookie
                .path("/")
                .sameSite("Lax")
                .secure(cookieSecure));
        return repository;
    }

    private CsrfTokenRequestAttributeHandler csrfTokenRequestHandler() {
        CsrfTokenRequestAttributeHandler handler = new CsrfTokenRequestAttributeHandler();
        handler.setCsrfRequestAttributeName(null);
        return handler;
    }

    /**
     * Locks every resource type to the app's own origin. There is no CDN, no
     * inline {@code <style>} or {@code <script>}, and no inline event handler
     * anywhere in the front end, so no {@code unsafe-inline} escape hatch is
     * needed - which is what makes the policy actually worth having as an XSS
     * backstop.
     */
    private String contentSecurityPolicy() {
        return String.join("; ",
                "default-src 'self'",
                "base-uri 'self'",
                "script-src 'self'",
                "style-src 'self'",
                "img-src 'self' data:",
                "font-src 'self'",
                "connect-src 'self'",
                "form-action 'self'",
                "frame-ancestors 'none'",
                "object-src 'none'",
                "manifest-src 'self'");
    }

    /**
     * A browser asking for a page should land on the sign-in screen; the SPA's
     * fetch calls need a 401 they can act on. One entry point cannot be right for
     * both, so the choice is made per request.
     */
    private AuthenticationEntryPoint authenticationEntryPoint(ObjectMapper objectMapper) {
        RequestMatcher apiRequest = new OrRequestMatcher(
                new AntPathRequestMatcher("/api/**"),
                new RequestHeaderRequestMatcher("X-Requested-With", "fetch"),
                new RequestHeaderRequestMatcher("Accept", MediaType.APPLICATION_JSON_VALUE));

        LinkedHashMap<RequestMatcher, AuthenticationEntryPoint> entryPoints = new LinkedHashMap<>();
        entryPoints.put(apiRequest, new RestAuthenticationEntryPoint(objectMapper));

        DelegatingAuthenticationEntryPoint delegating = new DelegatingAuthenticationEntryPoint(entryPoints);
        delegating.setDefaultEntryPoint(new LoginUrlAuthenticationEntryPoint("/login.html"));
        return delegating;
    }
}
