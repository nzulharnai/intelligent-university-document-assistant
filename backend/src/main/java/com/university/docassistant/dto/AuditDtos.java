package com.university.docassistant.dto;

import java.time.LocalDateTime;

/** US-19: the admin's journal of actions. */
public final class AuditDtos {

    private AuditDtos() {
    }

    /**
     * One entry; {@code actionLabel} is the Russian name (AuditActions), {@code target} the object as text
     * ("Документ #12"), {@code courseTitle} null for a deleted course or none.
     */
    public record AuditEntryResponse(
            Long id,
            LocalDateTime createdAt,
            String actorEmail,
            String action,
            String actionLabel,
            String targetType,
            Long targetId,
            String target,
            Long courseId,
            String courseTitle,
            String ip,
            String details
    ) {
    }

    /** {@code ok}: the whole chain checked; otherwise {@code brokenAtId} is the first entry that does not fit. */
    public record AuditVerifyResponse(boolean ok, long checked, Long brokenAtId) {
    }

    public record AuditActionResponse(String code, String label) {
    }
}
