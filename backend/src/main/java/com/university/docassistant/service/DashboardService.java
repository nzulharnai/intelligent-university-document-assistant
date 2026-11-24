package com.university.docassistant.service;

import com.university.docassistant.dto.DashboardDtos.TeacherSummary;
import com.university.docassistant.entity.User;
import com.university.docassistant.repository.DocumentRepository;
import com.university.docassistant.repository.TaskRepository;
import com.university.docassistant.security.AccessControlService;
import com.university.docassistant.security.AccessControlService.Scope;
import com.university.docassistant.security.Permission;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Counts for the dashboard cards that no other endpoint gives across all of a user's courses. */
@Service
@RequiredArgsConstructor
public class DashboardService {

    private final AccessControlService access;
    private final TaskRepository taskRepository;
    private final DocumentRepository documentRepository;

    /**
     * "Работ на проверку", "Подсказок ИИ по неделям" and "Мои курсы" for a TEACHER (the courses they teach) or ADMIN
     * (every course); 403 for a STUDENT. Only the courses of the user's scope are counted.
     */
    @Transactional(readOnly = true)
    public TeacherSummary teacherSummary(String email) {
        User user = access.currentUser(email);
        access.requirePermission(user, Permission.GRADE_WORK);
        Scope scope = access.scope(user);
        if (scope.courseIds().isEmpty()) {
            return new TeacherSummary(0, 0, 0);
        }
        return new TeacherSummary(
                taskRepository.countToReview(scope.courseIds()),
                documentRepository.countPendingSuggestionsInCourses(scope.courseIds()),
                scope.courseIds().size());
    }
}
