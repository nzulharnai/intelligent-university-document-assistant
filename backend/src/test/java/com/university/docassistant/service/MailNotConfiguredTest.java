package com.university.docassistant.service;

import com.university.docassistant.dto.AuthDtos.ForgotPasswordRequest;
import com.university.docassistant.dto.AuthDtos.RegisterRequest;
import com.university.docassistant.dto.AuthDtos.ResendVerificationRequest;
import com.university.docassistant.exception.ApiException;
import com.university.docassistant.exception.ErrorCodes;
import com.university.docassistant.repository.UserRepository;
import com.university.docassistant.security.JwtTokenProvider;
import com.university.docassistant.security.LoginAttemptLimiter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.http.HttpStatus;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Registration without a mail account used to wait for SMTP and end in the browser's "Сервер не ответил вовремя".
 * Now the server answers 503 MAIL_NOT_CONFIGURED at once, before anything is written or sent.
 */
class MailNotConfiguredTest {

    private final JavaMailSender mailSender = mock(JavaMailSender.class);
    private final UserRepository users = mock(UserRepository.class);

    private AuthService auth(String mailUsername) {
        EmailService email = new EmailService(mailSender, "from@uni.kz", "UniDocs", 10, mailUsername);
        return new AuthService(users, mock(PasswordEncoder.class), mock(AuthenticationManager.class),
                mock(JwtTokenProvider.class), email, 10, 60, 5, new LoginAttemptLimiter(Clock.systemUTC()),
                mock(AuditService.class));
    }

    private static void assertMailNotConfigured(Executable call) {
        // Well under the browser's timeout: no SMTP connection is even attempted.
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> assertThatThrownBy(call::execute)
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(error.getCode()).isEqualTo(ErrorCodes.MAIL_NOT_CONFIGURED);
                    assertThat(error.getMessage()).isEqualTo(EmailService.MAIL_NOT_CONFIGURED_MESSAGE);
                }));
    }

    @Test
    void registrationAnswersAtOnceAndWritesNothing() {
        AuthService auth = auth("your-account@example.com");

        assertMailNotConfigured(() -> auth.register(new RegisterRequest("s@uni.kz", "password123", "Студент", null)));

        verify(users, never()).save(any());
        verifyNoInteractions(mailSender);
    }

    @Test
    void aNewCodeAndAPasswordResetAnswerTheSame() {
        AuthService auth = auth("");

        assertMailNotConfigured(() -> auth.resendVerificationOtp(new ResendVerificationRequest("s@uni.kz")));
        assertMailNotConfigured(() -> auth.forgotPassword(new ForgotPasswordRequest("s@uni.kz")));
        verifyNoInteractions(users, mailSender);
    }

    @Test
    void onlyARealAccountCountsAsConfigured() {
        assertThat(EmailService.isRealAccount(null)).isFalse();
        assertThat(EmailService.isRealAccount("  ")).isFalse();
        assertThat(EmailService.isRealAccount("your-account@example.com")).isFalse();
        assertThat(EmailService.isRealAccount("someone@example.org")).isFalse();
        assertThat(EmailService.isRealAccount("${MAIL_USERNAME}")).isFalse();
        assertThat(EmailService.isRealAccount("unidocs.notify@gmail.com")).isTrue();
        assertThat(EmailService.isRealAccount("dean@sdu.edu.kz")).isTrue();
    }

    @Test
    void withARealAccountNothingIsRefused() {
        EmailService email = new EmailService(mailSender, "from@uni.kz", "UniDocs", 10, "unidocs.notify@gmail.com");

        email.requireConfigured();
    }
}
