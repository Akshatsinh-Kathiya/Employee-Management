package com.hetav.ems.service;

import com.hetav.ems.domain.Department;
import com.hetav.ems.domain.Employee;
import com.hetav.ems.domain.enums.AuditAction;
import com.hetav.ems.repository.DepartmentRepository;
import com.hetav.ems.repository.EmployeeRepository;
import com.hetav.ems.security.EmsUserDetails;
import com.hetav.ems.security.LoginAttemptService;
import com.hetav.ems.web.dto.CurrentUserResponse;
import com.hetav.ems.web.dto.LoginRequest;
import com.hetav.ems.web.dto.RegisterRequest;
import com.hetav.ems.web.dto.RegistrationResponse;
import com.hetav.ems.web.error.AuthenticationFailedException;
import com.hetav.ems.web.error.ConflictException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Optional;

/**
 * Registration and sign-in.
 *
 * <p>The order of checks inside {@link #signIn} is the security-critical part of
 * this class and is spelled out at that method.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final LoginAttemptService loginAttemptService;
    private final AuditService auditService;

    public AuthService(EmployeeRepository employeeRepository,
                       DepartmentRepository departmentRepository,
                       PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager,
                       SecurityContextRepository securityContextRepository,
                       LoginAttemptService loginAttemptService,
                       AuditService auditService) {
        this.employeeRepository = employeeRepository;
        this.departmentRepository = departmentRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.loginAttemptService = loginAttemptService;
        this.auditService = auditService;
    }

    // ---------------------------------------------------------- registration

    /**
     * Files a new registration in {@code PENDING} state.
     *
     * <p>A duplicate e-mail is reported as a conflict rather than being silently
     * swallowed. That does confirm to an anonymous caller that an address is
     * already registered, which is a real if minor disclosure; the alternative -
     * accepting the registration and saying nothing - needs an e-mail channel to
     * tell the genuine owner what happened, and this system has none. For an
     * internal staff directory the clear error is the better trade.
     */
    @Transactional
    public RegistrationResponse register(RegisterRequest request) {
        String email = request.normalisedEmail();
        if (employeeRepository.existsByEmailIgnoreCase(email)) {
            throw ConflictException.emailTaken(email);
        }

        Employee employee = Employee.register(
                email,
                passwordEncoder.encode(request.password()),
                request.firstName().strip(),
                request.lastName().strip());

        employee.updatePersonalDetails(
                request.firstName().strip(),
                request.lastName().strip(),
                blankToNull(request.phone()),
                request.dateOfBirth(),
                request.gender(),
                request.address() == null ? null : request.address().toDomain());

        resolveRequestedDepartment(request.requestedDepartmentId()).ifPresent(employee::setRequestedDepartment);

        Employee saved = employeeRepository.save(employee);
        auditService.recordSelf(AuditAction.REGISTERED, saved, "Registration submitted, awaiting review");
        log.info("Registration filed for employee {}", saved.getId());

        return RegistrationResponse.submitted(email);
    }

    /**
     * A department the applicant merely asked for. An unknown or deactivated id is
     * dropped rather than rejected: it is advisory information, and failing an
     * otherwise valid registration over it would be a poor trade.
     */
    private Optional<Department> resolveRequestedDepartment(Long departmentId) {
        if (departmentId == null) {
            return Optional.empty();
        }
        return departmentRepository.findById(departmentId).filter(Department::isActive);
    }

    // -------------------------------------------------------------- sign-in

    /**
     * Verifies credentials and, on success, establishes the session.
     *
     * <p>The sequence matters:
     * <ol>
     *   <li><strong>Throttle first.</strong> Cheap, and it caps how many password
     *       comparisons an attacker can force us to compute.</li>
     *   <li><strong>Verify the password second</strong>, before looking at account
     *       status. Checking status first - which is what Spring's
     *       {@code isEnabled()} hook would do - would let anyone learn which
     *       addresses are registered and whether they are pending, rejected or
     *       suspended, without knowing any password.</li>
     *   <li><strong>Apply the status rule third.</strong> Only now, having proved
     *       they own the account, does the caller get the informative message that
     *       their registration is pending or their account suspended.</li>
     *   <li><strong>Establish the session last</strong>, rotating the session id so
     *       a fixated id cannot be inherited.</li>
     * </ol>
     *
     * <p>Note that step 3 does not count towards the throttle: the password was
     * correct, so it is not a guess, and counting it would let a pending applicant
     * lock themselves out by retrying.
     */
    @Transactional
    public CurrentUserResponse signIn(LoginRequest request, String clientIp, HttpServletRequest httpRequest,
                                      HttpServletResponse httpResponse) {
        String email = request.normalisedEmail();

        Optional<Duration> blocked = loginAttemptService.blockedFor(email, clientIp);
        if (blocked.isPresent()) {
            auditService.recordLoginFailed(email, clientIp, "Refused: too many recent failures");
            throw AuthenticationFailedException.throttled(blocked.get().toSeconds());
        }

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, request.password()));
        } catch (AuthenticationException ex) {
            loginAttemptService.recordFailure(email, clientIp);
            auditService.recordLoginFailed(email, clientIp, "Incorrect credentials");
            throw AuthenticationFailedException.badCredentials();
        }

        EmsUserDetails principal = (EmsUserDetails) authentication.getPrincipal();

        // Re-read the row rather than trusting the principal snapshot: an admin may
        // have changed this account's status since the snapshot was built, and the
        // rejection reason is not carried on the principal.
        Employee employee = employeeRepository.findById(principal.getId())
                .orElseThrow(AuthenticationFailedException::badCredentials);

        if (!employee.getStatus().canSignIn()) {
            auditService.recordLoginFailed(email, clientIp,
                    "Correct password but account is " + employee.getStatus());
            throw AuthenticationFailedException.notActive(employee.getStatus(), employee.getRejectionReason());
        }

        loginAttemptService.recordSuccess(email, clientIp);
        establishSession(authentication, httpRequest, httpResponse);

        employee.recordSuccessfulLogin();
        auditService.recordLoginSucceeded(employee, clientIp);
        log.info("Employee {} signed in", employee.getId());

        return CurrentUserResponse.from(new EmsUserDetails(employee));
    }

    /**
     * Rotates the session id and stores the authenticated context.
     *
     * <p>Spring's {@code changeSessionId()} protection is wired into its own
     * authentication filters, which this JSON endpoint bypasses - so the rotation
     * is done explicitly here. Without it, an attacker who planted a session id in
     * the victim's browser would still hold a valid id after the victim signs in.
     */
    private void establishSession(Authentication authentication, HttpServletRequest httpRequest,
                                  HttpServletResponse httpResponse) {
        HttpSession existing = httpRequest.getSession(false);
        if (existing == null) {
            httpRequest.getSession(true);
        } else {
            httpRequest.changeSessionId();
        }

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, httpRequest, httpResponse);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
