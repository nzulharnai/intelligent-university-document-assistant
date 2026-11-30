package com.university.docassistant.controller;

import com.university.docassistant.service.SyllabusCheckService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * US-17: a STUDENT gets 403 from every syllabus-check endpoint before the service is reached; a TEACHER reaches the
 * per-document ones (the service then checks it is the course's teacher) but not the dean's office summary.
 */
@SpringJUnitConfig(SyllabusCheckControllerSecurityTest.Config.class)
class SyllabusCheckControllerSecurityTest {

    @Configuration
    @EnableMethodSecurity
    static class Config {
        @Bean
        SyllabusCheckService syllabusCheckService() {
            return mock(SyllabusCheckService.class);
        }

        @Bean
        SyllabusCheckController syllabusCheckController(SyllabusCheckService service) {
            return new SyllabusCheckController(service);
        }
    }

    @Autowired
    private SyllabusCheckController controller;
    @Autowired
    private SyllabusCheckService service;

    @Test
    @WithMockUser(username = "s@uni.kz", roles = "STUDENT")
    void aStudentGets403Everywhere() {
        clearInvocations(service);
        UserDetails student = User.withUsername("s@uni.kz").password("x").roles("STUDENT").build();

        assertThatThrownBy(() -> controller.get(1L, student)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> controller.recheck(1L, student)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> controller.summary(true, null, student)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(username = "t@uni.kz", roles = "TEACHER")
    void aTeacherReachesTheDocumentButNotTheSummary() {
        clearInvocations(service);
        UserDetails teacher = User.withUsername("t@uni.kz").password("x").roles("TEACHER").build();

        controller.get(1L, teacher);
        verify(service).get(1L, "t@uni.kz");
        assertThatThrownBy(() -> controller.summary(false, null, teacher)).isInstanceOf(AccessDeniedException.class);
    }
}
