package com.university.docassistant.service;

import com.university.docassistant.exception.ApiException;
import com.university.docassistant.exception.ErrorCodes;
import com.university.docassistant.repository.CalendarTokenRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * US-21: the secret of a user's calendar subscription link. 32 bytes from SecureRandom, base64url without padding
 * (43 characters). The database holds its SHA-256 (what a request is looked up by) and an AES-256-GCM copy under a key
 * derived from the server's JWT secret, so the owner gets the same link back and a leaked database alone gives no
 * working link. Should the copy no longer decrypt (the JWT secret was changed), the user simply gets a new token.
 * Tokens are never logged.
 */
@Slf4j
@Service
public class CalendarTokenService {

    static final int TOKEN_BYTES = 32;
    private static final Pattern TOKEN_FORMAT = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;

    private final CalendarTokenRepository repository;
    private final Clock clock;
    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public CalendarTokenService(CalendarTokenRepository repository, Clock clock,
                                @Value("${app.jwt.secret}") String jwtSecret) {
        this.repository = repository;
        this.clock = clock;
        this.key = new SecretKeySpec(deriveKey(jwtSecret), "AES");
    }

    /** The user's token: the existing one, else a new one. */
    @Transactional
    public String getOrCreate(Long userId) {
        Optional<String> existing = repository.findEncryptedByUserId(userId).flatMap(this::decrypt);
        if (existing.isPresent()) {
            return existing.get();
        }
        String token = newToken();
        // A second request at the same moment may have stored its own token first: the stored one wins.
        if (repository.insertIfAbsent(userId, hash(token), encrypt(token), LocalDateTime.now(clock)) == 1) {
            return token;
        }
        Optional<String> stored = repository.findEncryptedByUserId(userId).flatMap(this::decrypt);
        if (stored.isPresent()) {
            return stored.get();
        }
        // The stored copy does not decrypt (the server key changed): replace it.
        return reset(userId);
    }

    /** A new token for the user; the old one stops working at once. */
    @Transactional
    public String reset(Long userId) {
        String token = newToken();
        repository.replace(userId, hash(token), encrypt(token), LocalDateTime.now(clock));
        return token;
    }

    /** The owner of {@code token}; 404 CALENDAR_LINK_INVALID for anything else (malformed, unknown, reset). */
    @Transactional(readOnly = true)
    public Long resolve(String token) {
        if (token == null || !TOKEN_FORMAT.matcher(token).matches()) {
            throw invalid();
        }
        return repository.findUserIdByTokenHash(hash(token)).orElseThrow(CalendarTokenService::invalid);
    }

    private static ApiException invalid() {
        return ApiException.notFound(ErrorCodes.CALENDAR_LINK_INVALID, "Calendar link not found");
    }

    String newToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    String encrypt(String token) {
        try {
            byte[] iv = new byte[IV_LENGTH];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(token.getBytes(StandardCharsets.US_ASCII));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + ciphertext.length)
                    .put(iv).put(ciphertext).array());
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Could not encrypt the calendar token", ex);
        }
    }

    Optional<String> decrypt(String stored) {
        try {
            byte[] data = Base64.getDecoder().decode(stored);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, data, 0, IV_LENGTH));
            String token = new String(cipher.doFinal(data, IV_LENGTH, data.length - IV_LENGTH),
                    StandardCharsets.US_ASCII);
            return TOKEN_FORMAT.matcher(token).matches() ? Optional.of(token) : Optional.empty();
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            log.warn("A stored calendar token does not decrypt (was app.jwt.secret changed?); a new one is issued");
            return Optional.empty();
        }
    }

    /** HMAC-SHA256 of a fixed label under the JWT secret: a key of its own, never the signing key itself. */
    private static byte[] deriveKey(String jwtSecret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(jwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal("unidocs-calendar-token-v1".getBytes(StandardCharsets.US_ASCII));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
