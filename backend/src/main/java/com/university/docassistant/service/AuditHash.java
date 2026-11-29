package com.university.docassistant.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;

/**
 * The hash chain of the audit journal (US-19): every entry stores the hash of the entry before it ({@code prev_hash},
 * 64 zeros for the first) and its own
 * <pre>hash = SHA-256(prev_hash + created_at + actor_email + action + details + target_type + target_id)</pre>
 * as 64 lowercase hex digits. Changing, removing or reordering any entry breaks the chain from there on.
 * <p>
 * The parts are joined unambiguously: each is written as its length in characters, ':', then the text
 * (a missing value as an empty text). Plain concatenation would let "ab" + "c" pass for "a" + "bc", so text could be
 * moved from one field to the next without changing the hash. {@code created_at} is
 * {@code yyyy-MM-dd'T'HH:mm:ss.SSSSSS} (PostgreSQL keeps microseconds; AuditService truncates to them before writing),
 * {@code target_id} is decimal.
 */
public final class AuditHash {

    public static final String GENESIS = "0".repeat(64);

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSSSS");

    private AuditHash() {
    }

    public static String compute(String prevHash, LocalDateTime createdAt, String actorEmail, String action,
                                 String details, String targetType, Long targetId) {
        StringBuilder text = new StringBuilder(256);
        for (String part : new String[]{prevHash, createdAt == null ? null : TIME.format(createdAt), actorEmail,
                action, details, targetType, targetId == null ? null : targetId.toString()}) {
            String value = part == null ? "" : part;
            text.append(value.length()).append(':').append(value);
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
