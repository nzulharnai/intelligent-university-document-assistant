package com.university.docassistant.service;

import com.university.docassistant.dto.CalendarDtos.CalendarEvent;
import com.university.docassistant.dto.CalendarDtos.CalendarResponse;
import com.university.docassistant.dto.CalendarDtos.CalendarStatus;
import com.university.docassistant.dto.CalendarDtos.CalendarView;
import com.university.docassistant.entity.AssignmentStatus;
import com.university.docassistant.entity.Role;
import com.university.docassistant.entity.TaskStatus;
import com.university.docassistant.entity.User;
import com.university.docassistant.exception.ApiException;
import com.university.docassistant.exception.ErrorCodes;
import com.university.docassistant.repository.AssignmentRepository;
import com.university.docassistant.repository.AssignmentRepository.CalendarAssignmentRow;
import com.university.docassistant.repository.EnrollmentRepository;
import com.university.docassistant.repository.TaskRepository;
import com.university.docassistant.repository.TaskRepository.CalendarTaskRow;
import com.university.docassistant.repository.UserRepository;
import com.university.docassistant.security.AccessControlService;
import com.university.docassistant.service.IcsWriter.IcsEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * US-21: deadlines of the courses the user takes part in. A student sees the assignments of the courses they are
 * enrolled in, with their own state; a teacher (and ADMIN) the assignments of the courses they teach, with «сдали N из
 * M». The same set goes out as iCalendar ({@link IcsWriter}): downloaded by the logged-in user, or fetched by a
 * calendar app through the user's secret subscription link ({@link CalendarTokenService}).
 */
@Slf4j
@Service
public class CalendarService {

    public static final String CALENDAR_NAME = "UniDocs — дедлайны";
    /** Longest range of GET /calendar. */
    static final int MAX_RANGE_DAYS = 366;
    /** The iCalendar event ends at the deadline and starts this much earlier. */
    static final Duration EVENT_LENGTH = Duration.ofMinutes(30);
    private static final DateTimeFormatter HUMAN = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final TaskRepository taskRepository;
    private final AssignmentRepository assignmentRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final UserRepository userRepository;
    private final AccessControlService access;
    private final Clock clock;
    private final String frontendUrl;

    public CalendarService(TaskRepository taskRepository, AssignmentRepository assignmentRepository,
                           EnrollmentRepository enrollmentRepository, UserRepository userRepository,
                           AccessControlService access, Clock clock,
                           @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl) {
        this.taskRepository = taskRepository;
        this.assignmentRepository = assignmentRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.userRepository = userRepository;
        this.access = access;
        this.clock = clock;
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
    }

    /** GET /calendar: {@code from}..{@code to}, both included; either missing means the current month. */
    @Transactional(readOnly = true)
    public CalendarResponse calendar(String email, LocalDate from, LocalDate to) {
        User user = access.currentUser(email);
        LocalDate today = LocalDate.now(clock);
        LocalDate first = from != null ? from : (to != null ? to.withDayOfMonth(1) : today.withDayOfMonth(1));
        LocalDate last = to != null ? to : first.withDayOfMonth(first.lengthOfMonth());
        if (last.isBefore(first)) {
            throw ApiException.badRequest(ErrorCodes.INVALID_PARAMETER, "'to' must not be before 'from'");
        }
        if (ChronoUnit.DAYS.between(first, last) >= MAX_RANGE_DAYS) {
            throw ApiException.badRequest(ErrorCodes.INVALID_PARAMETER,
                    "The range must not be longer than " + MAX_RANGE_DAYS + " days");
        }
        return new CalendarResponse(view(user), first, last,
                events(user, first.atStartOfDay(), last.plusDays(1).atStartOfDay()));
    }

    /** GET /calendar.ics for the logged-in user. */
    @Transactional(readOnly = true)
    public String ics(String email) {
        return ics(access.currentUser(email));
    }

    /** GET /public/calendar/{token}.ics: the token's owner's calendar; 404 for a token that is unknown or was reset. */
    @Transactional(readOnly = true)
    public String icsForUserId(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound(ErrorCodes.CALENDAR_LINK_INVALID, "Calendar link not found"));
        return ics(user);
    }

    /** The last month and the next six, from today in the app zone. */
    String ics(User user) {
        LocalDate today = LocalDate.now(clock);
        List<CalendarEvent> events = events(user, today.minusMonths(1).atStartOfDay(),
                today.plusMonths(6).plusDays(1).atStartOfDay());
        ZoneId zone = clock.getZone();
        List<IcsEvent> icsEvents = new ArrayList<>(events.size());
        for (CalendarEvent event : events) {
            Instant end = event.deadline().atZone(zone).toInstant();
            String link = frontendUrl + event.link();
            icsEvents.add(new IcsEvent(uid(event.assignmentId()), end.minus(EVENT_LENGTH), end,
                    summary(event.courseCode(), event.courseTitle(), event.title()), description(event, link), link));
        }
        return IcsWriter.write(CALENDAR_NAME, zone.getId(), clock.instant(), icsEvents);
    }

    /** Stable per assignment: a re-import or the next refresh of a subscription updates the event, never copies it. */
    static String uid(Long assignmentId) {
        return "assignment-" + assignmentId + "@unidocs";
    }

    /** «<КОД курса>: <название задания>»; the course title when the course has no code. */
    static String summary(String courseCode, String courseTitle, String title) {
        String course = courseCode != null && !courseCode.isBlank() ? courseCode.strip() : courseTitle;
        return course == null || course.isBlank() ? title : course + ": " + title;
    }

    private static String description(CalendarEvent event, String link) {
        StringBuilder text = new StringBuilder();
        text.append("Курс: ").append(event.courseTitle()).append('\n');
        text.append("Срок: ").append(HUMAN.format(event.deadline())).append('\n');
        if (event.status() != null) {
            text.append("Статус: ").append(statusLabel(event)).append('\n');
        } else if (event.studentCount() != null) {
            text.append("Сдали: ").append(event.submittedCount()).append(" из ").append(event.studentCount())
                    .append('\n');
        }
        if (event.assignmentStatus() == AssignmentStatus.CLOSED) {
            text.append("Задание закрыто\n");
        }
        text.append("Открыть задание: ").append(link);
        return text.toString();
    }

    private static String statusLabel(CalendarEvent event) {
        return switch (event.status()) {
            case GRADED -> "оценено";
            case SUBMITTED -> event.late() ? "сдано с опозданием" : "сдано";
            case OVERDUE -> "просрочено";
            case NOT_SUBMITTED -> "не сдано";
        };
    }

    private static CalendarView view(User user) {
        return user.getRole() == Role.ROLE_STUDENT ? CalendarView.STUDENT : CalendarView.TEACHER;
    }

    private List<CalendarEvent> events(User user, LocalDateTime from, LocalDateTime to) {
        return view(user) == CalendarView.STUDENT
                ? studentEvents(user, from, to, LocalDateTime.now(clock))
                : teacherEvents(user, from, to);
    }

    private List<CalendarEvent> studentEvents(User user, LocalDateTime from, LocalDateTime to, LocalDateTime now) {
        List<CalendarTaskRow> rows = taskRepository.findCalendarRows(user.getId(), from, to);
        List<CalendarEvent> events = new ArrayList<>(rows.size());
        Long previous = null;
        for (CalendarTaskRow row : rows) {
            // Should a student hold two tasks of one assignment, one event (UIDs must stay unique).
            if (row.assignmentId().equals(previous)) {
                continue;
            }
            previous = row.assignmentId();
            events.add(new CalendarEvent(row.assignmentId(), row.taskId(), row.title(), row.deadline(),
                    row.courseId(), row.courseCode(), row.courseTitle(), row.assignmentStatus(), status(row, now),
                    row.late(), null, null, "/courses/" + row.courseId() + "?tab=assignments"));
        }
        return events;
    }

    /** The student's state, as «Мои задачи» decides it (TaskRepository.OVERDUE). */
    static CalendarStatus status(CalendarTaskRow row, LocalDateTime now) {
        if (row.status() == TaskStatus.GRADED) {
            return CalendarStatus.GRADED;
        }
        if (row.submittedAt() != null || row.status() == TaskStatus.SUBMITTED) {
            return CalendarStatus.SUBMITTED;
        }
        if (row.deadline().isBefore(now) && row.assignmentStatus() == AssignmentStatus.ACTIVE
                && !row.deadlineBeforeEnrollment()) {
            return CalendarStatus.OVERDUE;
        }
        return CalendarStatus.NOT_SUBMITTED;
    }

    private List<CalendarEvent> teacherEvents(User user, LocalDateTime from, LocalDateTime to) {
        List<CalendarAssignmentRow> rows = assignmentRepository.findCalendarRowsOfTeacher(user.getId(), from, to);
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, Long> handedIn = handedIn(rows.stream().map(CalendarAssignmentRow::id).toList());
        Map<Long, Long> students = studentCounts(rows.stream().map(CalendarAssignmentRow::courseId).distinct().toList());
        List<CalendarEvent> events = new ArrayList<>(rows.size());
        for (CalendarAssignmentRow row : rows) {
            events.add(new CalendarEvent(row.id(), null, row.title(), row.deadline(), row.courseId(),
                    row.courseCode(), row.courseTitle(), row.status(), null, false,
                    handedIn.getOrDefault(row.id(), 0L), students.getOrDefault(row.courseId(), 0L),
                    "/courses/" + row.courseId() + "/assignments/" + row.id()));
        }
        return events;
    }

    /** «сдали N»: per assignment, the students still enrolled who handed in or were graded. */
    public Map<Long, Long> handedIn(Collection<Long> assignmentIds) {
        return assignmentIds.isEmpty() ? Map.of()
                : toMap(taskRepository.countHandedInByAssignment(assignmentIds));
    }

    /** «из M»: per course, its enrolled students. */
    public Map<Long, Long> studentCounts(Collection<Long> courseIds) {
        return courseIds.isEmpty() ? Map.of() : toMap(enrollmentRepository.countByCourseIds(courseIds));
    }

    private static Map<Long, Long> toMap(List<Object[]> rows) {
        Map<Long, Long> map = new HashMap<>();
        for (Object[] row : rows) {
            map.put((Long) row[0], ((Number) row[1]).longValue());
        }
        return map;
    }
}
