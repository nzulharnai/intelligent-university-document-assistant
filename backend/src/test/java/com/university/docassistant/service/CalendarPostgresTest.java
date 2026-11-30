package com.university.docassistant.service;

import com.university.docassistant.config.JpaSettings;
import com.university.docassistant.dto.CalendarDtos.CalendarEvent;
import com.university.docassistant.dto.CalendarDtos.CalendarResponse;
import com.university.docassistant.dto.CalendarDtos.CalendarStatus;
import com.university.docassistant.dto.CalendarDtos.CalendarView;
import com.university.docassistant.entity.Assignment;
import com.university.docassistant.entity.AssignmentStatus;
import com.university.docassistant.entity.Course;
import com.university.docassistant.entity.Role;
import com.university.docassistant.entity.Task;
import com.university.docassistant.entity.TaskStatus;
import com.university.docassistant.entity.User;
import com.university.docassistant.exception.ApiException;
import com.university.docassistant.exception.ErrorCodes;
import com.university.docassistant.repository.EnrollmentRepository;
import com.university.docassistant.security.AccessControlService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.tuple;

/**
 * US-21 on PostgreSQL with the real repositories: a student's calendar holds only the courses they are enrolled in
 * (not another course's deadlines, not a course they left), with their own state; the teacher's holds «сдали N из M»;
 * the subscription token is stored as a hash, the same link comes back, and after a reset the old token is 404.
 * Opt-in like every *PostgresTest (README «Тесты»), only against doc_assistant_test.
 */
@DataJpaTest(properties = {"spring.jpa.hibernate.ddl-auto=create-drop",
        "app.jwt.secret=dGVzdC1vbmx5LWp3dC1zZWNyZXQtZm9yLWNhbGVuZGFyLXRlc3RzLTEyMzQ1Njc4OQ=="})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfSystemProperty(named = "it.db.url", matches = ".+")
@Import({JpaSettings.class, CalendarService.class, CalendarTokenService.class, AccessControlService.class,
        AuditService.class, CalendarPostgresTest.Beans.class})
class CalendarPostgresTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Almaty");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 30, 14, 5);
    private static final LocalDate FROM = LocalDate.of(2026, 11, 1);
    private static final LocalDate TO = LocalDate.of(2026, 12, 31);

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getProperty("it.db.url"));
        registry.add("spring.datasource.username", () -> System.getProperty("it.db.user", "postgres"));
        registry.add("spring.datasource.password", () -> System.getProperty("it.db.password", ""));
    }

    @TestConfiguration
    static class Beans {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
        }
    }

    @Autowired
    private CalendarService calendar;
    @Autowired
    private CalendarTokenService tokens;
    @Autowired
    private EnrollmentRepository enrollments;
    @Autowired
    private EntityManager em;
    @Autowired
    private JdbcTemplate jdbc;

    private User teacher;
    private User anna;
    private User boris;
    private Course web;
    private Course foreign;
    private Course left;
    private Assignment lab;
    private Assignment essay;

    @BeforeEach
    void setUp() {
        teacher = user("Teacher", Role.ROLE_TEACHER);
        User otherTeacher = user("Other", Role.ROLE_TEACHER);
        web = persist(Course.builder().title("Веб-разработка").code("CSS 305").teacher(teacher).build());
        foreign = persist(Course.builder().title("Чужой курс").code("OTH 101").teacher(otherTeacher).build());
        left = persist(Course.builder().title("Брошенный курс").code("LFT 1").teacher(otherTeacher).build());

        lab = assignment(web, "Лабораторная 1", NOW.minusDays(2));
        essay = assignment(web, "Эссе", NOW.plusDays(2));
        Assignment report = assignment(web, "Отчёт", NOW.plusDays(10));
        Assignment later = assignment(web, "За пределами месяца", NOW.plusMonths(3));
        Assignment tooFar = assignment(web, "Через год", NOW.plusYears(1));
        Assignment foreignLab = assignment(foreign, "Чужая лабораторная", NOW.plusDays(1));
        Assignment leftLab = assignment(left, "Задание брошенного курса", NOW.plusDays(1));

        anna = student("Анна");
        boris = student("Борис");
        enrollments.enroll(web.getId(), anna.getId(), NOW.minusDays(30));
        enrollments.enroll(web.getId(), boris.getId(), NOW.minusDays(30));
        User other = student("Чужой студент");
        enrollments.enroll(foreign.getId(), other.getId(), NOW.minusDays(30));
        enrollments.enroll(left.getId(), anna.getId(), NOW.minusDays(30));

        task(lab, anna, TaskStatus.GRADED, NOW.minusDays(3), new BigDecimal("9"));
        task(essay, anna, TaskStatus.SUBMITTED, NOW.minusHours(1), null);
        task(report, anna, TaskStatus.PENDING, null, null);
        task(later, anna, TaskStatus.PENDING, null, null);       // In the .ics (6 months), not in Nov-Dec.
        task(tooFar, anna, TaskStatus.PENDING, null, null);      // Beyond the .ics too.
        task(lab, boris, TaskStatus.PENDING, null, null);          // Deadline passed, nothing handed in.
        task(essay, boris, TaskStatus.IN_PROGRESS, null, null);
        task(report, boris, TaskStatus.PENDING, null, null);
        task(foreignLab, other, TaskStatus.SUBMITTED, NOW.minusHours(2), null);
        task(leftLab, anna, TaskStatus.PENDING, null, null);
        enrollments.unenroll(left.getId(), anna.getId());          // Left the course: its deadline is gone.
        em.flush();
        em.clear();
    }

    @Test
    void aStudentSeesOnlyTheCoursesTheyAreEnrolledInWithTheirOwnState() {
        CalendarResponse response = calendar.calendar(boris.getEmail(), FROM, TO);

        assertThat(response.view()).isEqualTo(CalendarView.STUDENT);
        assertThat(response.events()).extracting(CalendarEvent::title, CalendarEvent::status)
                .containsExactly(tuple("Лабораторная 1", CalendarStatus.OVERDUE),
                        tuple("Эссе", CalendarStatus.NOT_SUBMITTED),
                        tuple("Отчёт", CalendarStatus.NOT_SUBMITTED));
        assertThat(response.events()).extracting(CalendarEvent::courseId).containsOnly(web.getId());

        assertThat(calendar.calendar(anna.getEmail(), FROM, TO).events())
                .as("the course Anna left is not in her calendar")
                .extracting(CalendarEvent::title, CalendarEvent::status)
                .containsExactly(tuple("Лабораторная 1", CalendarStatus.GRADED),
                        tuple("Эссе", CalendarStatus.SUBMITTED),
                        tuple("Отчёт", CalendarStatus.NOT_SUBMITTED));

        String ics = calendar.ics(anna.getEmail());
        assertThat(ics).contains("UID:assignment-" + lab.getId() + "@unidocs", "SUMMARY:CSS 305: Эссе",
                "UID:assignment-" + essay.getId() + "@unidocs", "SUMMARY:CSS 305: За пределами месяца");
        assertThat(ics).doesNotContain("Чужая лабораторная").doesNotContain("брошенного курса")
                .doesNotContain("Через год");
    }

    @Test
    void theTeacherSeesHowManyHandedIn() {
        CalendarResponse response = calendar.calendar(teacher.getEmail(), FROM, TO);

        assertThat(response.view()).isEqualTo(CalendarView.TEACHER);
        assertThat(response.events())
                .extracting(CalendarEvent::title, CalendarEvent::submittedCount, CalendarEvent::studentCount)
                .containsExactly(tuple("Лабораторная 1", 1L, 2L), tuple("Эссе", 1L, 2L), tuple("Отчёт", 0L, 2L));
        assertThat(response.events().get(0).link())
                .isEqualTo("/courses/" + web.getId() + "/assignments/" + lab.getId());
    }

    @Test
    void theSubscriptionTokenIsHashedStableAndDeadAfterAReset() {
        String token = tokens.getOrCreate(anna.getId());

        assertThat(token).hasSize(43).matches("[A-Za-z0-9_-]+");
        assertThat(tokens.getOrCreate(anna.getId())).as("the same link again").isEqualTo(token);
        String stored = jdbc.queryForObject("SELECT token_hash FROM calendar_tokens WHERE user_id = ?", String.class,
                anna.getId());
        assertThat(stored).isEqualTo(CalendarTokenService.hash(token)).isNotEqualTo(token);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM calendar_tokens WHERE token_encrypted LIKE ?",
                Long.class, "%" + token + "%")).as("never stored in the clear").isZero();
        assertThat(calendar.icsForUserId(tokens.resolve(token))).contains("SUMMARY:CSS 305: Эссе");

        String fresh = tokens.reset(anna.getId());

        assertThat(fresh).isNotEqualTo(token);
        assertThat(tokens.resolve(fresh)).isEqualTo(anna.getId());
        ApiException gone = catchThrowableOfType(() -> tokens.resolve(token), ApiException.class);
        assertThat(gone.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(gone.getCode()).isEqualTo(ErrorCodes.CALENDAR_LINK_INVALID);
        assertThat(catchThrowableOfType(() -> tokens.resolve("not-a-token"), ApiException.class).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(tokens.getOrCreate(anna.getId())).isEqualTo(fresh);
        assertThat(tokens.getOrCreate(boris.getId())).as("one token per user").isNotEqualTo(fresh);
    }

    @Test
    void aBadRangeIsRefused() {
        ApiException backwards = catchThrowableOfType(
                () -> calendar.calendar(anna.getEmail(), TO, FROM), ApiException.class);
        assertThat(backwards.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        ApiException tooLong = catchThrowableOfType(
                () -> calendar.calendar(anna.getEmail(), FROM, FROM.plusYears(2)), ApiException.class);
        assertThat(tooLong.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(calendar.calendar(anna.getEmail(), null, null).from()).isEqualTo(LocalDate.of(2026, 11, 1));
    }

    private User user(String name, Role role) {
        return persist(User.builder().email(UUID.randomUUID() + "@uni.kz").fullName(name).role(role)
                .createdAt(NOW).build());
    }

    private User student(String name) {
        return user(name, Role.ROLE_STUDENT);
    }

    private Assignment assignment(Course course, String title, LocalDateTime deadline) {
        return persist(Assignment.builder().title(title).deadline(deadline).status(AssignmentStatus.ACTIVE)
                .course(course).build());
    }

    private void task(Assignment assignment, User student, TaskStatus status, LocalDateTime submittedAt,
                      BigDecimal score) {
        persist(Task.builder().title(assignment.getTitle()).deadline(assignment.getDeadline()).status(status)
                .course(assignment.getCourse()).assignment(assignment).user(student).submittedAt(submittedAt)
                .score(score).build());
    }

    private <T> T persist(T entity) {
        em.persist(entity);
        em.flush();
        return entity;
    }
}
