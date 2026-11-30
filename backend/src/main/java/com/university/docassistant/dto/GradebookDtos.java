package com.university.docassistant.dto;

import com.university.docassistant.entity.AssignmentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * US-18: the course gradebook, students by assignments (GET /courses/{id}/gradebook and its .xlsx).
 */
public final class GradebookDtos {

    private GradebookDtos() {
    }

    /** The state of one student's work on one assignment. */
    public enum CellStatus {
        /** Nothing handed in, and the deadline has not passed (or there is none, or it passed before enrollment). */
        NOT_SUBMITTED,
        /** Handed in, waiting for a grade; {@code late} says whether it came after the deadline. */
        SUBMITTED,
        GRADED,
        /** Nothing handed in and the deadline has passed: «Просрочено». */
        LATE
    }

    /** A column: an assignment of the course with the average of its grades (null while nothing is graded). */
    public record GradebookAssignment(
            Long id,
            String title,
            LocalDateTime deadline,
            Integer maxScore,
            AssignmentStatus status,
            BigDecimal average,
            long graded
    ) {
    }

    /**
     * One student's work on one assignment. {@code taskId} opens the grading of this hand-in; null when the student
     * never got the task. {@code late}: the hand-in came after the deadline (SUBMITTED or GRADED).
     */
    public record GradebookCell(
            Long assignmentId,
            Long taskId,
            CellStatus status,
            BigDecimal score,
            LocalDateTime submittedAt,
            boolean late
    ) {
    }

    /**
     * A row: an enrolled student with one cell per assignment, in the order of the columns. {@code total} is the sum
     * of all their grades, {@code percent} the grades of assignments with a max score out of the sum of those max
     * scores (null when no assignment has one).
     */
    public record GradebookStudent(
            Long id,
            String fullName,
            String email,
            List<GradebookCell> cells,
            BigDecimal total,
            BigDecimal percent
    ) {
    }

    /**
     * The whole gradebook. {@code maxTotal}: the sum of the max scores (assignments without one are not counted);
     * {@code averageTotal} and {@code averagePercent}: over the students listed (null without students).
     */
    public record GradebookResponse(
            Long courseId,
            String courseCode,
            String courseTitle,
            List<GradebookAssignment> assignments,
            List<GradebookStudent> students,
            BigDecimal maxTotal,
            BigDecimal averageTotal,
            BigDecimal averagePercent,
            LocalDateTime generatedAt
    ) {
    }
}
