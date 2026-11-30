package com.university.docassistant.dto;

import com.university.docassistant.entity.AssignmentStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** US-21: the deadline calendar. */
public final class CalendarDtos {

    private CalendarDtos() {
    }

    /** STUDENT: the user's own tasks with their state; TEACHER: the assignments of the courses they teach. */
    public enum CalendarView {
        STUDENT,
        TEACHER
    }

    /**
     * A student's state of one assignment: GRADED, SUBMITTED (waiting for a grade), OVERDUE (nothing handed in, the
     * deadline passed, the assignment still open, not a student who enrolled after the deadline) or NOT_SUBMITTED.
     */
    public enum CalendarStatus {
        GRADED,
        SUBMITTED,
        OVERDUE,
        NOT_SUBMITTED
    }

    /**
     * One deadline. For STUDENT {@code taskId}, {@code status} and {@code late} are set; for TEACHER
     * {@code submittedCount} («сдали N») and {@code studentCount} (M, the course's students). {@code link} is the
     * page to open in this app: the course's assignments for a student, the grading page for the teacher.
     */
    public record CalendarEvent(
            Long assignmentId,
            Long taskId,
            String title,
            LocalDateTime deadline,
            Long courseId,
            String courseCode,
            String courseTitle,
            AssignmentStatus assignmentStatus,
            CalendarStatus status,
            boolean late,
            Long submittedCount,
            Long studentCount,
            String link
    ) {
    }

    /** Deadlines from {@code from} to {@code to} (both days included), by deadline. */
    public record CalendarResponse(CalendarView view, LocalDate from, LocalDate to, List<CalendarEvent> events) {
    }

    /** The subscription link (https or http, as the server is reached) and the same as webcal:// for Apple/Outlook. */
    public record SubscribeLinkResponse(String url, String webcalUrl) {
    }
}
