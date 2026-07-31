package com.hetav.ems.web.dto;

import com.hetav.ems.domain.AuditLog;
import com.hetav.ems.domain.enums.AuditAction;

import java.time.Instant;

/** One line of an employee's activity history, for the admin detail view. */
public record AuditEntryResponse(
        Long id,
        AuditAction action,
        String actorEmail,
        String detail,
        Instant occurredAt
) {

    public static AuditEntryResponse from(AuditLog log) {
        return new AuditEntryResponse(log.getId(), log.getAction(), log.getActorEmail(), log.getDetail(),
                log.getOccurredAt());
    }
}
