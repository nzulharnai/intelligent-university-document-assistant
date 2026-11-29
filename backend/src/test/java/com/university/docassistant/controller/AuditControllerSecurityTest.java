package com.university.docassistant.controller;

import com.university.docassistant.dto.AuditDtos.AuditVerifyResponse;
import com.university.docassistant.entity.Role;
import com.university.docassistant.exception.ApiException;
import com.university.docassistant.repository.AuditLogRepository;
import com.university.docassistant.repository.CourseRepository;
import com.university.docassistant.repository.EnrollmentRepository;
import com.university.docassistant.repository.UserRepository;
import com.university.docassistant.repository.DocumentRepository;
import com.university.docassistant.security.AccessControlService;
import com.university.docassistant.service.AuditJournalService;
import com.university.docassistant.service.AuditJournalService.AuditFilter;
import com.university.docassistant.service.AuditService;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * US-19: only ADMIN reads, verifies and exports the journal of actions. Two lines of defence: the controller's
 * @PreAuthorize("hasRole('ADMIN')") (AccessDeniedException, 403 in GlobalExceptionHandler), and the service's check
 * through AccessControlService, which also writes the refusal to the journal (403 ACCESS_DENIED).
 */
class AuditControllerSecurityTest {

    @Nested
    @SpringJUnitConfig(Controller.Config.class)
    class Controller {

        @Configuration
        @EnableMethodSecurity
        static class Config {
            @Bean
            AuditJournalService journal() {
                return mock(AuditJournalService.class);
            }

            @Bean
            AuditController auditController(AuditJournalService journal) {
                return new AuditController(journal);
            }
        }

        @Autowired
        private AuditController controller;
        @Autowired
        private AuditJournalService journal;

        private final UserDetails principal = User.withUsername("someone@uni.kz").password("x").roles("STUDENT").build();

        @Test
        @WithMockUser(roles = "STUDENT")
        void aStudentGets403Everywhere() {
            clearInvocations(journal);
            assertThatThrownBy(() -> controller.list(null, null, null, null, null, 0, 50, principal))
                    .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> controller.verify(principal)).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> controller.actions(principal)).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> controller.export(null, null, null, null, null, principal))
                    .isInstanceOf(AccessDeniedException.class);
            verifyNoInteractions(journal);
        }

        @Test
        @WithMockUser(roles = "TEACHER")
        void aTeacherGets403Too() {
            clearInvocations(journal);
            assertThatThrownBy(() -> controller.list(null, null, null, null, null, 0, 50, principal))
                    .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> controller.verify(principal)).isInstanceOf(AccessDeniedException.class);
            verifyNoInteractions(journal);
        }

        @Test
        @WithMockUser(username = "dean@uni.kz", roles = "ADMIN")
        void theDeanVerifies() {
            clearInvocations(journal);
            UserDetails dean = User.withUsername("dean@uni.kz").password("x").roles("ADMIN").build();
            when(journal.verify("dean@uni.kz")).thenReturn(new AuditVerifyResponse(true, 3, null));

            assertThat(controller.verify(dean).checked()).isEqualTo(3);
        }
    }

    /** Behind the controller: the service refuses a non-admin on its own and journals the attempt. */
    @Nested
    class Service {

        private final UserRepository users = mock(UserRepository.class);
        private final AuditService audit = mock(AuditService.class);
        private final AccessControlService access = new AccessControlService(users, mock(CourseRepository.class),
                mock(DocumentRepository.class), mock(EnrollmentRepository.class), audit);
        private final AuditJournalService journal = new AuditJournalService(mock(AuditLogRepository.class),
                mock(CourseRepository.class), access, audit, mock(JdbcTemplate.class));

        @Test
        void aTeacherIsRefusedAndTheAttemptIsJournaled() {
            when(users.findByEmail("t@uni.kz")).thenReturn(Optional.of(
                    com.university.docassistant.entity.User.builder().id(2L).email("t@uni.kz")
                            .role(Role.ROLE_TEACHER).build()));

            assertThatThrownBy(() -> journal.verify("t@uni.kz"))
                    .isInstanceOfSatisfying(ApiException.class,
                            e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
            assertThatThrownBy(() -> journal.exportCsv("t@uni.kz", new AuditFilter(null, null, null, null, null)))
                    .isInstanceOf(ApiException.class);

            verify(audit).record(eq("t@uni.kz"), eq(AuditService.ACCESS_DENIED), startsWith("VERIFY"));
            verify(audit).record(eq("t@uni.kz"), eq(AuditService.ACCESS_DENIED), startsWith("EXPORT"));
            verify(audit, never()).record(anyString(), eq(AuditService.AUDIT_EXPORTED), anyString(),
                    org.mockito.ArgumentMatchers.any());
        }
    }
}
