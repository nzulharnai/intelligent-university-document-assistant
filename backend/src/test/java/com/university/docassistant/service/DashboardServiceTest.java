package com.university.docassistant.service;

import com.university.docassistant.dto.DashboardDtos.TeacherSummary;
import com.university.docassistant.entity.Role;
import com.university.docassistant.entity.User;
import com.university.docassistant.exception.ApiException;
import com.university.docassistant.repository.DocumentRepository;
import com.university.docassistant.repository.TaskRepository;
import com.university.docassistant.security.AccessControlService;
import com.university.docassistant.security.AccessControlService.Scope;
import com.university.docassistant.security.Permission;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DashboardServiceTest {

    private final AccessControlService access = mock(AccessControlService.class);
    private final TaskRepository tasks = mock(TaskRepository.class);
    private final DocumentRepository documents = mock(DocumentRepository.class);
    private final DashboardService service = new DashboardService(access, tasks, documents);

    private User user(Role role) {
        User user = User.builder().id(5L).email("u@uni.kz").role(role).build();
        when(access.currentUser("u@uni.kz")).thenReturn(user);
        doCallRealMethod().when(access).requirePermission(user, Permission.GRADE_WORK);
        return user;
    }

    @Test
    void aTeacherGetsTheCountsOfTheCoursesTheyTeachOnly() {
        User teacher = user(Role.ROLE_TEACHER);
        when(access.scope(teacher)).thenReturn(new Scope(false, List.of(3L, 4L), true));
        when(tasks.countToReview(List.of(3L, 4L))).thenReturn(7L);
        when(documents.countPendingSuggestionsInCourses(List.of(3L, 4L))).thenReturn(2L);

        assertThat(service.teacherSummary("u@uni.kz")).isEqualTo(new TeacherSummary(7, 2, 2));
    }

    @Test
    void aTeacherWithoutCoursesGetsZerosWithoutAQuery() {
        User teacher = user(Role.ROLE_TEACHER);
        when(access.scope(teacher)).thenReturn(new Scope(false, List.of(), true));

        assertThat(service.teacherSummary("u@uni.kz")).isEqualTo(new TeacherSummary(0, 0, 0));
        verify(tasks, never()).countToReview(anyList());
    }

    @Test
    void aStudentIsRefused() {
        user(Role.ROLE_STUDENT);

        ApiException error = catchThrowableOfType(() -> service.teacherSummary("u@uni.kz"), ApiException.class);

        assertThat(error.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
        verify(tasks, never()).countToReview(anyList());
        verify(documents, never()).countPendingSuggestionsInCourses(anyList());
    }
}
