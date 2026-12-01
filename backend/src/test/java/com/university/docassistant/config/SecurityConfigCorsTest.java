package com.university.docassistant.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.cors.CorsConfiguration;

/** CORS: the exact origins always, an origin pattern (a public demo tunnel) only when one is configured. */
class SecurityConfigCorsTest {

    private static final String LOCAL = "http://localhost:5173";
    private static final String TUNNEL = "https://quiet-river-1234.trycloudflare.com";

    @Test
    void byDefaultOnlyTheConfiguredOriginsAreAllowed() {
        CorsConfiguration config = SecurityConfig.corsConfiguration(List.of(LOCAL), List.of());

        assertThat(config.checkOrigin(LOCAL)).isEqualTo(LOCAL);
        assertThat(config.checkOrigin(TUNNEL)).isNull();
    }

    @Test
    void blankPatternsFromAnEmptyVariableAllowNothingMore() {
        CorsConfiguration config = SecurityConfig.corsConfiguration(List.of(LOCAL), List.of(" ", ""));

        assertThat(config.checkOrigin(TUNNEL)).isNull();
        assertThat(SecurityConfig.corsConfiguration(List.of(LOCAL), null).checkOrigin(TUNNEL)).isNull();
    }

    @Test
    void aTrycloudflarePatternAllowsTunnelHostsOnly() {
        CorsConfiguration config = SecurityConfig.corsConfiguration(List.of(LOCAL), List.of("https://*.trycloudflare.com"));

        assertThat(config.checkOrigin(TUNNEL)).isEqualTo(TUNNEL);
        assertThat(config.checkOrigin(LOCAL)).isEqualTo(LOCAL);
        assertThat(config.checkOrigin("https://evil.example.com")).isNull();
        assertThat(config.checkOrigin("http://quiet-river-1234.trycloudflare.com")).isNull();
        assertThat(config.getAllowCredentials()).isTrue();
    }
}
