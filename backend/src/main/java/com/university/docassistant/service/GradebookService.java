package com.university.docassistant.service;

import com.university.docassistant.dto.GradebookDtos.CellStatus;
import com.university.docassistant.dto.GradebookDtos.GradebookAssignment;
import com.university.docassistant.dto.GradebookDtos.GradebookCell;
import com.university.docassistant.dto.GradebookDtos.GradebookResponse;
import com.university.docassistant.dto.GradebookDtos.GradebookStudent;
import com.university.docassistant.entity.Course;
import com.university.docassistant.entity.TaskStatus;
import com.university.docassistant.entity.User;
import com.university.docassistant.repository.AssignmentRepository;
import com.university.docassistant.repository.AssignmentRepository.GradebookColumn;
import com.university.docassistant.repository.EnrollmentRepository;
import com.university.docassistant.repository.EnrollmentRepository.GradebookStudentRow;
import com.university.docassistant.repository.TaskRepository;
import com.university.docassistant.repository.TaskRepository.GradebookTaskRow;
import com.university.docassistant.security.AccessControlService;
import com.university.docassistant.security.Permission;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * US-18: the course gradebook for its teacher and ADMIN (Permission.GRADE_WORK on the course, so students and other
 * teachers get 403): every assignment of the course by every enrolled student, in three queries (columns, students,
 * cells) whatever the size of the course. The .xlsx of the same data is written by {@link GradebookXlsxWriter}; its
 * download is journaled as GRADEBOOK_EXPORTED.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GradebookService {

    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final AssignmentRepository assignmentRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final TaskRepository taskRepository;
    private final AccessControlService access;
    private final AuditService auditService;
    private final Clock clock;

    /** The .xlsx and the name to download it under: {@code <КОД>_оценки_<дд.мм.гггг>.xlsx}. */
    public record GradebookFile(String fileName, byte[] content) {
    }

    @Transactional(readOnly = true)
    public GradebookResponse gradebook(Long courseId, String email) {
        User user = access.currentUser(email);
        Course course = access.authorizeCourse(user, courseId, Permission.GRADE_WORK);
        return build(course, LocalDateTime.now(clock));
    }

    @Transactional(readOnly = true)
    public GradebookFile export(Long courseId, String email) {
        User user = access.currentUser(email);
        Course course = access.authorizeCourse(user, courseId, Permission.GRADE_WORK);
        GradebookResponse gradebook = build(course, LocalDateTime.now(clock));
        byte[] content = GradebookXlsxWriter.write(gradebook);
        auditService.record(user.getEmail(), AuditService.GRADEBOOK_EXPORTED, "XLSX, "
                        + gradebook.students().size() + " студентов, " + gradebook.assignments().size() + " заданий",
                AuditTarget.course(course.getId()));
        log.info("User {} exported the gradebook of course {}", user.getEmail(), course.getId());
        return new GradebookFile(fileName(course.getCode(), course.getId(), gradebook.generatedAt()), content);
    }

    GradebookResponse build(Course course, LocalDateTime now) {
        List<GradebookColumn> columns = assignmentRepository.findGradebookColumns(course.getId());
        List<GradebookStudentRow> students = enrollmentRepository.findGradebookStudents(course.getId());
        Map<Long, Map<Long, GradebookTaskRow>> byStudent = new HashMap<>();
        for (GradebookTaskRow row : taskRepository.findGradebookCells(course.getId())) {
            // Ordered by id: should a student have two tasks of one assignment, the newest one counts.
            byStudent.computeIfAbsent(row.studentId(), id -> new HashMap<>()).put(row.assignmentId(), row);
        }

        BigDecimal maxTotal = columns.stream().filter(column -> column.maxScore() != null)
                .map(column -> BigDecimal.valueOf(column.maxScore())).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<GradebookStudent> rows = new ArrayList<>(students.size());
        List<List<BigDecimal>> gradesByColumn = new ArrayList<>(columns.size());
        columns.forEach(column -> gradesByColumn.add(new ArrayList<>()));
        for (GradebookStudentRow student : students) {
            Map<Long, GradebookTaskRow> tasks = byStudent.getOrDefault(student.id(), Map.of());
            List<GradebookCell> cells = new ArrayList<>(columns.size());
            BigDecimal total = BigDecimal.ZERO;
            BigDecimal scored = BigDecimal.ZERO;           // Only assignments with a max score: what % is out of.
            for (int i = 0; i < columns.size(); i++) {
                GradebookColumn column = columns.get(i);
                GradebookCell cell = cell(column, tasks.get(column.id()), now);
                cells.add(cell);
                if (cell.status() == CellStatus.GRADED && cell.score() != null) {
                    total = total.add(cell.score());
                    gradesByColumn.get(i).add(cell.score());
                    if (column.maxScore() != null) {
                        scored = scored.add(cell.score());
                    }
                }
            }
            rows.add(new GradebookStudent(student.id(), student.fullName(), student.email(), cells,
                    plain(total), percent(scored, maxTotal)));
        }

        List<GradebookAssignment> assignments = new ArrayList<>(columns.size());
        for (int i = 0; i < columns.size(); i++) {
            GradebookColumn column = columns.get(i);
            List<BigDecimal> grades = gradesByColumn.get(i);
            assignments.add(new GradebookAssignment(column.id(), column.title(), column.deadline(), column.maxScore(),
                    column.status(), average(grades), grades.size()));
        }
        return new GradebookResponse(course.getId(), course.getCode(), course.getTitle(), assignments, rows,
                plain(maxTotal), average(rows.stream().map(GradebookStudent::total).toList()),
                average(rows.stream().map(GradebookStudent::percent).filter(p -> p != null).toList()), now);
    }

    /**
     * What one student's task of one assignment shows. Graded work shows its grade; handed-in work waits for one;
     * nothing handed in is «Просрочено» once the deadline has passed (not for a student who enrolled after it, as
     * in «Мои задачи»), else «—». A student who never got the task (the assignment was closed before they enrolled)
     * owes nothing: «—».
     */
    static GradebookCell cell(GradebookColumn column, GradebookTaskRow task, LocalDateTime now) {
        if (task == null) {
            return new GradebookCell(column.id(), null, CellStatus.NOT_SUBMITTED, null, null, false);
        }
        CellStatus status;
        if (task.status() == TaskStatus.GRADED) {
            status = CellStatus.GRADED;
        } else if (task.submittedAt() != null) {
            status = CellStatus.SUBMITTED;
        } else if (column.deadline() != null && now.isAfter(column.deadline()) && !task.deadlineBeforeEnrollment()) {
            status = CellStatus.LATE;
        } else {
            status = CellStatus.NOT_SUBMITTED;
        }
        return new GradebookCell(column.id(), task.taskId(), status,
                status == CellStatus.GRADED ? plain(task.score()) : null, task.submittedAt(), task.late());
    }

    /** {@code <КОД>_оценки_<дд.мм.гггг>.xlsx}; characters a file name cannot hold become "_". */
    static String fileName(String code, Long courseId, LocalDateTime when) {
        String base = code == null || code.isBlank() ? "курс_" + courseId : code.strip();
        base = base.replaceAll("[\\\\/:*?\"<>|\\s\\p{Cntrl}]+", "_");
        return base + "_оценки_" + FILE_DATE.format(when) + ".xlsx";
    }

    private static BigDecimal percent(BigDecimal scored, BigDecimal maxTotal) {
        if (maxTotal.signum() == 0) {
            return null;
        }
        return plain(scored.multiply(HUNDRED).divide(maxTotal, 1, RoundingMode.HALF_UP));
    }

    /** The mean to two decimals; null for no values. */
    private static BigDecimal average(List<BigDecimal> values) {
        if (values.isEmpty()) {
            return null;
        }
        BigDecimal sum = values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return plain(sum.divide(BigDecimal.valueOf(values.size()), 2, RoundingMode.HALF_UP));
    }

    /** Without trailing zeros and never in exponent form (10, not 1E+1). */
    private static BigDecimal plain(BigDecimal value) {
        if (value == null) {
            return null;
        }
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
    }
}
