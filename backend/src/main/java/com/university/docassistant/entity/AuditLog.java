package com.university.docassistant.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.time.LocalDateTime;

/**
 * One event of the admin's journal (US-19). Written only by AuditService, as a link of a hash chain
 * (AuditHash), and never changed: the entity is @Immutable for Hibernate, and the database refuses UPDATE, DELETE and
 * TRUNCATE (triggers of AuditLogMigration). prev_hash and hash are NOT NULL in the database once the migration has
 * filled the old rows; they are nullable here so Hibernate's ddl update can add them to a table that has rows.
 */
@Entity
@Immutable
@Table(name = "audit_log", indexes = @Index(name = "idx_audit_log_created_at", columnList = "created_at"))
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /** Null for events without a signed-in user. */
    @Column(name = "actor_email")
    private String actorEmail;

    @Column(nullable = false, length = 50)
    private String action;

    @Column(length = 1_000)
    private String details;

    /** What the event is about (AuditTarget: DOCUMENT, COURSE, ASSIGNMENT, TASK, USER, ...); null when nothing. */
    @Column(name = "target_type", length = 30)
    private String targetType;

    @Column(name = "target_id")
    private Long targetId;

    /** The course the event belongs to, for the journal's course filter; null when none. */
    @Column(name = "course_id")
    private Long courseId;

    /** The client's address when the event came from an HTTP request (IPv6 fits in 45 characters). */
    @Column(length = 45)
    private String ip;

    @Column(name = "prev_hash", length = 64)
    private String prevHash;

    @Column(length = 64)
    private String hash;
}
