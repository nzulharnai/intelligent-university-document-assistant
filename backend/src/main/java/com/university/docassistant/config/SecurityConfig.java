package com.university.docassistant.config;

import com.university.docassistant.security.CustomUserDetailsService;
import com.university.docassistant.security.JwtAuthenticationFilter;
import com.university.docassistant.security.JwtTokenProvider;
import com.university.docassistant.security.OAuth2FailureHandler;
import com.university.docassistant.security.OAuth2SuccessHandler;
import com.university.docassistant.security.RestSecurityErrorHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import jakarta.servlet.DispatcherType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtTokenProvider jwtTokenProvider;
    private final CustomUserDetailsService userDetailsService;
    private final OAuth2SuccessHandler oAuth2SuccessHandler;
    private final OAuth2FailureHandler oAuth2FailureHandler;
    private final RestSecurityErrorHandler restSecurityErrorHandler;
    private final GoogleLoginSettings googleLogin;

    @Value("${app.cors.allowed-origins}")
    private List<String> allowedOrigins;

    // Origin patterns on top of the exact origins, e.g. https://*.trycloudflare.com for a demo through a public tunnel
    // (README «Демо по публичной ссылке»). Empty by default: no pattern is allowed.
    @Value("${app.cors.allowed-origin-patterns:${CORS_ALLOWED_ORIGIN_PATTERNS:}}")
    private List<String> allowedOriginPatterns;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(Customizer.withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // The second, ASYNC dispatch of a streamed response (GET /admin/audit/export): the request
                        // itself was authorized on its REQUEST dispatch, and the JWT filter does not run again here.
                        .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
                        .requestMatchers("/api/v1/auth/**", "/oauth2/**", "/login/oauth2/**", "/error")
                        .permitAll()
                        // US-21: a calendar app fetches the subscription without a login; the secret token in the
                        // path is the access (CalendarTokenService). Only GET, only this one path.
                        .requestMatchers(HttpMethod.GET, "/api/v1/public/calendar/*").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(restSecurityErrorHandler)
                        .accessDeniedHandler(restSecurityErrorHandler))
                .addFilterBefore(new JwtAuthenticationFilter(jwtTokenProvider, userDetailsService),
                        UsernamePasswordAuthenticationFilter.class);
        // Without a configured Google client there is no ClientRegistrationRepository, so no oauth2Login either.
        if (googleLogin.isEnabled()) {
            http.oauth2Login(oauth2 -> oauth2
                    .successHandler(oAuth2SuccessHandler)
                    .failureHandler(oAuth2FailureHandler));
        }

        return http.build();
    }

    @Bean
    @Conditional(GoogleLoginSettings.Enabled.class)
    public ClientRegistrationRepository clientRegistrationRepository() {
        return new InMemoryClientRegistrationRepository(googleLogin.registration());
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", corsConfiguration(allowedOrigins, allowedOriginPatterns));
        return source;
    }

    static CorsConfiguration corsConfiguration(List<String> origins, List<String> originPatterns) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(origins);
        List<String> patterns = originPatterns == null ? List.of()
                : originPatterns.stream().map(String::strip).filter(pattern -> !pattern.isEmpty()).toList();
        if (!patterns.isEmpty()) {
            config.setAllowedOriginPatterns(patterns);
        }
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        // Content-Disposition: the browser app names downloads as the server does (the gradebook's .xlsx).
        config.setExposedHeaders(List.of("Authorization", "Content-Disposition"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);
        return config;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }
}
