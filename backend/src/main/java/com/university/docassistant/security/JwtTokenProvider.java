package com.university.docassistant.security;

import com.university.docassistant.entity.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;

@Slf4j
@Component
public class JwtTokenProvider {

    private static final String ROLE_CLAIM = "role";
    /**
     * A keyed fingerprint of the password hash the token was issued for. When the password changes (reset by
     * e-mail code), the fingerprint no longer matches and every token issued before is rejected by
     * JwtAuthenticationFilter. It is an HMAC under the signing key, so it reveals nothing about the hash.
     */
    private static final String PASSWORD_STAMP_CLAIM = "pwd";
    private static final int PASSWORD_STAMP_BYTES = 12;

    private final SecretKey signingKey;
    private final long expirationMs;

    public JwtTokenProvider(@Value("${app.jwt.secret}") String secret,
                            @Value("${app.jwt.expiration-ms}") long expirationMs) {
        // Throws WeakKeyException at startup if the secret is shorter than 256 bits.
        this.signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
        this.expirationMs = expirationMs;
    }

    /** A token without a password stamp (for callers that have no password hash). */
    public String generateToken(String email, Role role) {
        return generateToken(email, role, null);
    }

    /**
     * @param passwordHash the user's stored password hash, or null (Google accounts have none); the token carries
     *                     its {@link #passwordStamp} so that a later password change revokes it
     */
    public String generateToken(String email, Role role, String passwordHash) {
        Date now = new Date();
        return Jwts.builder()
                .setSubject(email)
                .claim(ROLE_CLAIM, role.name())
                // No password (Google account) - no stamp: there is no password whose change could revoke it.
                .claim(PASSWORD_STAMP_CLAIM, passwordHash == null || passwordHash.isEmpty() ? null : passwordStamp(passwordHash))
                .setIssuedAt(now)
                .setExpiration(new Date(now.getTime() + expirationMs))
                .signWith(signingKey, SignatureAlgorithm.HS256)
                .compact();
    }

    public String getEmailFromToken(String token) {
        return parseClaims(token).getSubject();
    }

    /** Null for tokens issued before roles were added to the claims. */
    public String getRoleFromToken(String token) {
        return parseClaims(token).get(ROLE_CLAIM, String.class);
    }

    /** Null for tokens issued before the password stamp was added; such tokens are not checked against it. */
    public String getPasswordStampFromToken(String token) {
        return parseClaims(token).get(PASSWORD_STAMP_CLAIM, String.class);
    }

    /** HMAC-SHA256 of the password hash under the signing key, shortened; the same input always gives the same stamp. */
    public String passwordStamp(String passwordHash) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(signingKey);
            byte[] digest = mac.doFinal((passwordHash == null ? "" : passwordHash).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(Arrays.copyOf(digest, PASSWORD_STAMP_BYTES));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HmacSHA256 is not available", ex);
        }
    }

    public boolean validateToken(String token) {
        try {
            parseClaims(token);
            return true;
        } catch (ExpiredJwtException ex) {
            log.debug("JWT expired: {}", ex.getMessage());
        } catch (JwtException | IllegalArgumentException ex) {
            log.debug("Invalid JWT: {}", ex.getMessage());
        }
        return false;
    }

    private Claims parseClaims(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(signingKey)
                .build()
                .parseClaimsJws(token)
                .getBody();
    }
}
