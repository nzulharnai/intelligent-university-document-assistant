package com.university.docassistant.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * app.jwt.secret: the committed template (application.example.yml) falls back to a development secret when
 * JWT_SECRET is not set. That secret is public (it is in the repository), so anyone could sign a token for any
 * account, the dean's office included. On a developer machine reachable only from localhost this is acceptable and
 * only logs a WARN; as soon as the backend is configured to be reached from outside (PUBLIC_URL or
 * CORS_ALLOWED_ORIGIN_PATTERNS, e.g. the Cloudflare tunnel demo in README) the startup stops with a clear message.
 * The secret itself is never logged.
 */
@Slf4j
@Component
public class JwtSecretGuard {

    /** The fallback in application.example.yml; kept in sync with it by JwtSecretGuardTest. */
    static final String DEVELOPMENT_SECRET = "bG9jYWwtZGV2LW9ubHktand0LXNlY3JldC1yZXBsYWNlLW1lLWluLXByb2QhIQ==";

    public JwtSecretGuard(@Value("${app.jwt.secret}") String secret,
                          @Value("${app.public-url:}") String publicUrl,
                          @Value("${app.cors.allowed-origin-patterns:${CORS_ALLOWED_ORIGIN_PATTERNS:}}") String originPatterns) {
        if (!usesDevelopmentSecret(secret)) {
            return;
        }
        String exposure = exposure(publicUrl, originPatterns);
        if (exposure != null) {
            throw new IllegalStateException("JWT_SECRET is not set, so tokens would be signed with the public "
                    + "development secret, but the backend is configured to be reachable from outside (" + exposure
                    + "). Set JWT_SECRET to a new random value (e.g. openssl rand -base64 32) and start again.");
        }
        log.warn("JWT_SECRET is not set: tokens are signed with the development secret from application.example.yml. "
                + "This is fine on localhost only; set JWT_SECRET before making the backend reachable from outside.");
    }

    static boolean usesDevelopmentSecret(String secret) {
        return secret != null && secret.strip().equals(DEVELOPMENT_SECRET);
    }

    /** Which setting makes the backend reachable from outside, or null when none does. */
    static String exposure(String publicUrl, String originPatterns) {
        if (publicUrl != null && !publicUrl.isBlank()) {
            return "PUBLIC_URL is set";
        }
        if (originPatterns != null && !originPatterns.isBlank()) {
            return "CORS_ALLOWED_ORIGIN_PATTERNS is set";
        }
        return null;
    }
}
