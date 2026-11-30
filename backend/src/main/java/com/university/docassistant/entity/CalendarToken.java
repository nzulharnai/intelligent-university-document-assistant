package com.university.docassistant.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDateTime;

/**
 * US-21: a user's calendar subscription token (one per user), the secret part of
 * {@code /api/v1/public/calendar/{token}.ics}. Looked up by its SHA-256 ({@code token_hash}), so the database never
 * holds the token in the clear; {@code token_encrypted} (AES-GCM under a key derived from the server's JWT secret)
 * lets the owner see the same link again. Written through CalendarTokenRepository's native upserts.
 */
@Entity
@Table(name = "calendar_tokens")
@Getter
@Setter
@NoArgsConstructor
public class CalendarToken {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    /** Hex SHA-256 of the token. */
    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    /** Base64 of IV + AES-GCM ciphertext of the token. */
    @Column(name = "token_encrypted", nullable = false, columnDefinition = "TEXT")
    private String tokenEncrypted;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
