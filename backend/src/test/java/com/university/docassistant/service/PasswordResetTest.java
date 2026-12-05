package com.university.docassistant.service;

import com.university.docassistant.dto.AuthDtos.LoginRequest;
import com.university.docassistant.dto.AuthDtos.ResetPasswordRequest;
import com.university.docassistant.entity.Role;
import com.university.docassistant.entity.User;
import com.university.docassistant.exception.ApiException;
import com.university.docassistant.exception.ErrorCodes;
import com.university.docassistant.repository.UserRepository;
import com.university.docassistant.security.JwtTokenProvider;
import com.university.docassistant.security.LoginAttemptLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Password reset by e-mail code: what is accepted, what is refused, and that old sessions stop working. */
class PasswordResetTest {

    private static final String EMAIL = "student@uni.kz";
    private static final String OLD_PASSWORD = "old-password-1";
    private static final String NEW_PASSWORD = "new-password-2";
    private static final String CODE = "123456";
    private static final String SECRET = "dGVzdC1vbmx5LWp3dC1zZWNyZXQtZm9yLXJlc2V0LXRlc3RzLTEyMzQ1Njc4OQ==";

    private final UserRepository users = mock(UserRepository.class);
    private final AuditService audit = mock(AuditService.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final JwtTokenProvider jwt = new JwtTokenProvider(SECRET, 3_600_000);
    private final AuthService auth = new AuthService(users, encoder, mock(AuthenticationManager.class), jwt,
            mock(EmailService.class), 10, 60, 5, new LoginAttemptLimiter(Clock.systemUTC()), audit);

    private User user;

    @BeforeEach
    void setUp() {
        user = User.builder().id(3L).email(EMAIL).password(encoder.encode(OLD_PASSWORD)).fullName("Студент")
                .role(Role.ROLE_STUDENT).emailVerified(true).build();
        user.getResetOtp().issue(CODE, Duration.ofMinutes(10));
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(users.findByEmail("nobody@uni.kz")).thenReturn(Optional.empty());
    }

    @Test
    void aCorrectCodeChangesThePasswordClearsTheCodeAndIsJournaled() {
        auth.resetPassword(new ResetPasswordRequest(" Student@Uni.kz ", CODE, NEW_PASSWORD));

        assertThat(encoder.matches(NEW_PASSWORD, user.getPassword())).isTrue();
        assertThat(user.getResetOtp().isPresent()).isFalse();
        verify(audit).record(eq(EMAIL), eq(AuditService.PASSWORD_RESET), anyString(), any());
    }

    @Test
    void aTokenOfTheOldPasswordNoLongerMatchesAfterTheReset() {
        String stampBefore = jwt.passwordStamp(user.getPassword());

        auth.resetPassword(new ResetPasswordRequest(EMAIL, CODE, NEW_PASSWORD));

        assertThat(jwt.passwordStamp(user.getPassword())).isNotEqualTo(stampBefore);
    }

    @Test
    void aWrongCodeIsRefusedAndThePasswordStays() {
        String before = user.getPassword();

        assertThatThrownBy(() -> auth.resetPassword(new ResetPasswordRequest(EMAIL, "000000", NEW_PASSWORD)))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo(ErrorCodes.OTP_INVALID));

        assertThat(user.getPassword()).isEqualTo(before);
        verify(audit, never()).record(anyString(), eq(AuditService.PASSWORD_RESET), anyString(), any());
    }

    @Test
    void fiveWrongCodesBurnTheCode() {
        for (int attempt = 1; attempt < 5; attempt++) {
            assertThatThrownBy(() -> auth.resetPassword(new ResetPasswordRequest(EMAIL, "000000", NEW_PASSWORD)))
                    .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo(ErrorCodes.OTP_INVALID));
        }
        assertThatThrownBy(() -> auth.resetPassword(new ResetPasswordRequest(EMAIL, "000000", NEW_PASSWORD)))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ErrorCodes.OTP_ATTEMPTS_EXCEEDED));

        // Even the right code does not work any more: a new one must be requested.
        assertThatThrownBy(() -> auth.resetPassword(new ResetPasswordRequest(EMAIL, CODE, NEW_PASSWORD)))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo(ErrorCodes.OTP_INVALID));
    }

    @Test
    void anExpiredCodeIsRefused() {
        user.getResetOtp().issue(CODE, Duration.ofSeconds(-1));

        assertThatThrownBy(() -> auth.resetPassword(new ResetPasswordRequest(EMAIL, CODE, NEW_PASSWORD)))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo(ErrorCodes.OTP_EXPIRED));
    }

    @Test
    void theSamePasswordAgainIsRefused() {
        assertThatThrownBy(() -> auth.resetPassword(new ResetPasswordRequest(EMAIL, CODE, OLD_PASSWORD)))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ErrorCodes.PASSWORD_UNCHANGED));
    }

    @Test
    void anUnknownEmailGetsTheSameAnswerAsAWrongCode() {
        assertThatThrownBy(() -> auth.resetPassword(new ResetPasswordRequest("nobody@uni.kz", CODE, NEW_PASSWORD)))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo(ErrorCodes.OTP_INVALID));
    }

    @Test
    void aResetAlsoConfirmsAnUnverifiedEmail() {
        user.setEmailVerified(false);

        auth.resetPassword(new ResetPasswordRequest(EMAIL, CODE, NEW_PASSWORD));

        assertThat(user.isEmailVerified()).isTrue();
    }

    @Test
    void theLoginTokenCarriesTheStampOfTheCurrentPassword() {
        AuthenticationManager manager = mock(AuthenticationManager.class);
        AuthService withLogin = new AuthService(users, encoder, manager, jwt, mock(EmailService.class), 10, 60, 5,
                new LoginAttemptLimiter(Clock.systemUTC()), audit);

        String token = withLogin.login(new LoginRequest(EMAIL, OLD_PASSWORD), "127.0.0.1").token();

        assertThat(jwt.getPasswordStampFromToken(token)).isEqualTo(jwt.passwordStamp(user.getPassword()));
    }
}
