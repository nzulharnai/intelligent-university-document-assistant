package com.university.docassistant.config;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtSecretGuardTest {

    private static final String REAL_SECRET = "cmVhbC1yYW5kb20tc2VjcmV0LWZvci10aGUtZGVwbG95bWVudC0xMjM0NTY3ODk=";
    private static final String DEV = JwtSecretGuard.DEVELOPMENT_SECRET;

    @Test
    void theDevelopmentSecretOnLocalhostOnlyWarns() {
        assertThatCode(() -> new JwtSecretGuard(DEV, "", "")).doesNotThrowAnyException();
    }

    @Test
    void theDevelopmentSecretWithAPublicUrlStopsTheStartup() {
        assertThatThrownBy(() -> new JwtSecretGuard(DEV, "https://demo.trycloudflare.com", ""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET")
                .hasMessageContaining("PUBLIC_URL")
                .hasMessageNotContaining(DEV);
    }

    @Test
    void theDevelopmentSecretWithTunnelOriginsStopsTheStartup() {
        assertThatThrownBy(() -> new JwtSecretGuard(" " + DEV + " ", "", "https://*.trycloudflare.com"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("CORS_ALLOWED_ORIGIN_PATTERNS");
    }

    @Test
    void aRealSecretIsAcceptedEverywhere() {
        assertThatCode(() -> new JwtSecretGuard(REAL_SECRET, "https://demo.example.org", "https://*.example.org"))
                .doesNotThrowAnyException();
    }

    @Test
    void theGuardedSecretIsTheOneInTheCommittedTemplate() throws Exception {
        Path template = Path.of("src/main/resources/application.example.yml");
        String yaml = Files.readString(template, StandardCharsets.UTF_8);

        assertThat(yaml).contains("${JWT_SECRET:" + DEV + "}");
    }
}
