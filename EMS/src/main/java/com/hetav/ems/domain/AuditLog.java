package com.hetav.ems.domain;

import com.hetav.ems.domain.enums.AuditAction;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Append-only record of who did what to whom.
 *
 * <p>Actor and subject are stored as plain values rather than foreign keys on
 * purpose: an audit trail has to survive the deletion of the employee it
 * describes, and a {@code ON DELETE CASCADE} would erase exactly the evidence
 * that a deletion happened. The entity has no setters - a row is written once
 * and never updated.
 */
@Entity
@Table(
        name = "audit_logs",
        indexes = {
                @Index(name = "idx_audit_logs_occurred_at", columnList = "occurred_at"),
                @Index(name = "idx_audit_logs_subject", columnList = "subject_id"),
                @Index(name = "idx_audit_logs_action", columnList = "action")
        }
)
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 40)
    private AuditAction action;

    /** Null for anonymous events such as a failed login on an unknown email. */
    @Column(name = "actor_id")
    private Long actorId;

    @Column(name = "actor_email", length = 160)
    private String actorEmail;

    /** The employee the action was performed on; equals actorId for self-service. */
    @Column(name = "subject_id")
    private Long subjectId;

    @Column(name = "subject_email", length = 160)
    private String subjectEmail;

    /** Short human-readable summary. Must never contain secrets or salaries. */
    @Column(name = "detail", length = 500)
    private String detail;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    protected AuditLog() {
        // for JPA
    }

    public AuditLog(AuditAction action, Long actorId, String actorEmail, Long subjectId, String subjectEmail,
                    String detail) {
        this.action = action;
        this.actorId = actorId;
        this.actorEmail = actorEmail;
        this.subjectId = subjectId;
        this.subjectEmail = subjectEmail;
        this.detail = detail;
        this.occurredAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public AuditAction getAction() {
        return action;
    }

    public Long getActorId() {
        return actorId;
    }

    public String getActorEmail() {
        return actorEmail;
    }

    public Long getSubjectId() {
        return subjectId;
    }

    public String getSubjectEmail() {
        return subjectEmail;
    }

    public String getDetail() {
        return detail;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}
