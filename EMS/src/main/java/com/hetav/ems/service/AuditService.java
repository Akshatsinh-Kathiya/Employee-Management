package com.hetav.ems.service;

import com.hetav.ems.domain.AuditLog;
import com.hetav.ems.domain.Employee;
import com.hetav.ems.domain.enums.AuditAction;
import com.hetav.ems.repository.AuditLogRepository;
import com.hetav.ems.security.EmsUserDetails;
import com.hetav.ems.web.dto.AuditEntryResponse;
import com.hetav.ems.web.dto.PageResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes the audit trail.
 *
 * <p>Business-change entries join the caller's transaction, so a change and its
 * audit row commit or roll back together - an audit log that can disagree with
 * the data it describes is worse than none.
 *
 * <p>Authentication events are the exception: a failed sign-in has no
 * surrounding transaction, and a logout runs in a filter after the request's
 * transaction is long gone. Those use {@code REQUIRES_NEW} so they always land.
 * Recording an audit entry must never be the reason a request fails, so every
 * such write is wrapped defensively.
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    /** Records an action an admin performed on somebody else's record. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuditAction action, Employee actor, Employee subject, String detail) {
        auditLogRepository.save(new AuditLog(
                action,
                actor == null ? null : actor.getId(),
                actor == null ? null : actor.getEmail(),
                subject == null ? null : subject.getId(),
                subject == null ? null : subject.getEmail(),
                detail));
    }

    /** Records an action somebody performed on their own record. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordSelf(AuditAction action, Employee subject, String detail) {
        record(action, subject, subject, detail);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordLoginSucceeded(Employee employee, String clientIp) {
        safely(() -> auditLogRepository.save(new AuditLog(AuditAction.LOGIN_SUCCEEDED, employee.getId(),
                employee.getEmail(), employee.getId(), employee.getEmail(), "Signed in from " + clientIp)));
    }

    /**
     * The e-mail is stored as typed, because the whole point of the record is to
     * show what was being guessed. The password never is.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordLoginFailed(String attemptedEmail, String clientIp, String reason) {
        safely(() -> auditLogRepository.save(new AuditLog(AuditAction.LOGIN_FAILED, null, attemptedEmail,
                null, attemptedEmail, "%s from %s".formatted(reason, clientIp))));
    }

    /** Invoked from the logout filter, outside any request transaction. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordLogout(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof EmsUserDetails user)) {
            return;
        }
        safely(() -> auditLogRepository.save(new AuditLog(AuditAction.LOGGED_OUT, user.getId(), user.getEmail(),
                user.getId(), user.getEmail(), "Signed out")));
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditEntryResponse> historyFor(Long employeeId, Pageable pageable) {
        return PageResponse.of(
                auditLogRepository.findBySubjectIdOrderByOccurredAtDesc(employeeId, pageable),
                AuditEntryResponse::from);
    }

    private void safely(Runnable write) {
        try {
            write.run();
        } catch (RuntimeException ex) {
            // A sign-in must not fail because the audit table is unavailable.
            log.error("Failed to write audit entry", ex);
        }
    }
}
