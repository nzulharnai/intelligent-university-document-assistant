package com.university.docassistant.config;

import com.university.docassistant.config.DemoDataSeeder.Result;
import com.university.docassistant.dto.GradebookDtos.CellStatus;
import com.university.docassistant.dto.GradebookDtos.GradebookCell;
import com.university.docassistant.dto.GradebookDtos.GradebookResponse;
import com.university.docassistant.dto.GradebookDtos.GradebookStudent;
import com.university.docassistant.entity.Course;
import com.university.docassistant.entity.Role;
import com.university.docassistant.entity.User;
import com.university.docassistant.repository.EnrollmentRepository;
import com.university.docassistant.repository.TaskRepository;
import com.university.docassistant.repository.UserRepository;
import com.university.docassistant.security.AccessControlService;
import com.university.docassistant.service.AuditService;
import com.university.docassistant.service.GradebookService;
import com.university.docassistant.service.storage.StorageService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * The demo seed (app.demo.seed=true) on PostgreSQL: the accounts, courses, assignments and enrollments it promises,
 * every gradebook cell state in each course as of 30.11.2026, and a second run that creates nothing. An existing
 * course with another teacher and an existing account are kept as they are. Opt-in like every *PostgresTest.
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfSystemProperty(named = "it.db.url", matches = ".+")
@Import({JpaSettings.class, GradebookService.class, AccessControlService.class,
        AuditService.class, DemoDataSeederPostgresTest.Beans.class})
class DemoDataSeederPostgresTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Almaty");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 30, 14, 0);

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

        @Bean
        PasswordEncoder passwordEncoder() {
            return new BCryptPasswordEncoder(4);
        }
    }

    @MockBean
    private StorageService storage;
    @Autowired
    private GradebookService gradebooks;
    @Autowired
    private EnrollmentRepository enrollments;
    @Autowired
    private TaskRepository tasks;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private Clock clock;
    @Autowired
    private UserRepository users;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private EntityManager em;
    @Autowired
    private JdbcTemplate jdbc;

    private DemoDataSeeder seeder;

    // Built here rather than imported: as a bean (app.demo.seed=true) it would already run at the context's start.
    @BeforeEach
    void setUp() {
        when(storage.store(any(byte[].class))).thenAnswer(invocation -> UUID.randomUUID().toString());
        seeder = new DemoDataSeeder(em, users, enrollments, tasks, storage, passwordEncoder, transactionManager, clock);
    }

    @Test
    void seedsAccountsCoursesAndEveryGradebookStateOnce() {
        Result first = seeder.seed();

        assertThat(first).isEqualTo(new Result(8, 3, 8, 18, 48, 24, 12));
        for (DemoDataSeeder.DemoUser demo : DemoDataSeeder.USERS) {
            User user = users.findByEmail(demo.email()).orElseThrow();
            assertThat(user.isEmailVerified()).as(demo.email()).isTrue();
            assertThat(user.getRole()).as(demo.email()).isEqualTo(demo.role());
            assertThat(user.getPassword()).startsWith("$2");
            assertThat(passwordEncoder.matches("Demo12345", user.getPassword())).as(demo.email()).isTrue();
        }
        assertThat(teacherOf("INF210")).isEqualTo("teacher@demo.kz");
        assertThat(teacherOf("CSS305")).isEqualTo("teacher@demo.kz");
        assertThat(teacherOf("MAT101")).isEqualTo("teacher2@demo.kz");
        assertThat(jdbc.queryForList("""
                SELECT c.code || ' ' || to_char(a.deadline, 'DD.MM.YYYY HH24:MI') FROM assignments a
                JOIN courses c ON c.id = a.course_id ORDER BY c.code, a.deadline
                """, String.class)).containsExactly(
                "CSS305 23.11.2026 23:59", "CSS305 10.12.2026 23:59",
                "INF210 20.11.2026 23:59", "INF210 28.11.2026 23:59", "INF210 05.12.2026 23:59",
                "INF210 12.12.2026 23:59",
                "MAT101 21.11.2026 23:59", "MAT101 30.11.2026 23:59");

        for (String code : new String[]{"INF210", "CSS305", "MAT101"}) {
            GradebookResponse gradebook = gradebookOf(code);
            assertThat(gradebook.students()).as(code).hasSize(6);
            Set<CellStatus> states = gradebook.students().stream().flatMap(s -> s.cells().stream())
                    .map(GradebookCell::status).collect(Collectors.toCollection(() -> EnumSet.noneOf(CellStatus.class)));
            assertThat(states).as(code + ": graded, waiting for a grade, «—» and «Просрочено»")
                    .containsExactlyInAnyOrder(CellStatus.values());
        }
        GradebookStudent student = gradebookOf("INF210").students().stream()
                .filter(s -> s.email().equals("student@demo.kz")).findFirst().orElseThrow();
        assertThat(student.cells()).extracting(GradebookCell::status).as("student@demo.kz in INF210, by deadline")
                .containsExactly(CellStatus.GRADED, CellStatus.LATE, CellStatus.NOT_SUBMITTED, CellStatus.NOT_SUBMITTED);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tasks WHERE late AND status = 'SUBMITTED'", Long.class))
                .as("late hand-ins waiting for a grade").isEqualTo(2);

        em.clear();
        assertThat(seeder.seed()).as("second run").isEqualTo(new Result(0, 0, 0, 0, 0, 0, 0));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM task_submissions", Long.class)).isEqualTo(24);
    }

    @Test
    void keepsExistingAccountsAndCourses() {
        User teacher = users.save(User.builder().email("teacher@demo.kz").fullName("Akzholtay Chamen")
                .password("{noop}other").role(Role.ROLE_TEACHER).emailVerified(true).build());
        em.persist(Course.builder().code("MAT101").title("Матанализ").teacher(teacher).build());
        em.flush();

        Result result = seeder.seed();

        assertThat(result.users()).isEqualTo(7);
        assertThat(result.courses()).isEqualTo(2);
        assertThat(users.findByEmail("teacher@demo.kz").orElseThrow().getFullName()).isEqualTo("Akzholtay Chamen");
        assertThat(teacherOf("MAT101")).as("not taken over").isEqualTo("teacher@demo.kz");
        assertThat(jdbc.queryForObject("SELECT title FROM courses WHERE code = 'MAT101'", String.class))
                .isEqualTo("Матанализ");
    }

    private String teacherOf(String code) {
        return jdbc.queryForObject("SELECT u.email FROM courses c JOIN users u ON u.id = c.teacher_id WHERE c.code = ?",
                String.class, code);
    }

    private GradebookResponse gradebookOf(String code) {
        Long id = jdbc.queryForObject("SELECT id FROM courses WHERE code = ?", Long.class, code);
        return gradebooks.gradebook(id, "teacher2@demo.kz".equals(teacherOf(code)) ? "teacher2@demo.kz"
                : "teacher@demo.kz");
    }
}
