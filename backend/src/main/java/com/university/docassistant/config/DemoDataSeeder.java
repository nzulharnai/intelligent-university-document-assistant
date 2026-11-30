package com.university.docassistant.config;

import com.university.docassistant.entity.Assignment;
import com.university.docassistant.entity.AuthProvider;
import com.university.docassistant.entity.Course;
import com.university.docassistant.entity.Role;
import com.university.docassistant.entity.Task;
import com.university.docassistant.entity.TaskStatus;
import com.university.docassistant.entity.TaskSubmission;
import com.university.docassistant.entity.User;
import com.university.docassistant.repository.EnrollmentRepository;
import com.university.docassistant.repository.TaskRepository;
import com.university.docassistant.repository.UserRepository;
import com.university.docassistant.service.storage.StorageService;
import com.university.docassistant.util.AssignmentTitles;
import jakarta.persistence.EntityManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Demo data for the Sprint 6 demonstration, only with {@code app.demo.seed=true} (default false): the demo accounts
 * (password Demo12345, e-mail confirmed; admin@demo.kz is the dean's office, ROLE_ADMIN), the courses INF210, CSS305 and MAT101, their assignments with fixed
 * deadlines in November-December 2026, enrollments, hand-ins and grades, so that the gradebook has every cell state:
 * graded, waiting for a grade, «—» (not handed in, still time) and «Просрочено». Documents are not created: they are
 * uploaded by hand from demo-data/.
 * <p>
 * Idempotent: users are found by e-mail, courses by code, assignments by course and title (as AssignmentTitles
 * compares them), enrollments are inserted ON CONFLICT DO NOTHING, and a hand-in or grade is written only to a task
 * nobody has touched yet (PENDING/IN_PROGRESS, nothing handed in). Existing rows are never changed: a course with
 * another teacher keeps them (a WARN says so). Runs once the application is ready, so after every startup migration
 * (ApplicationRunner), in one transaction; the hand-in files are removed again should it fail.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.demo.seed", havingValue = "true")
public class DemoDataSeeder {

    public static final String PASSWORD = "Demo12345";

    /** Enrollments are dated at the start of the semester, so the November deadlines are not "before enrollment". */
    static final LocalDateTime SEMESTER_START = LocalDateTime.of(2026, 9, 1, 9, 0);

    private static final LocalTime DEADLINE_TIME = LocalTime.of(23, 59);
    private static final String HAND_IN_TYPE = "text/plain";

    record DemoUser(String email, String fullName, Role role) {
    }

    /** What a student's task of an assignment gets: nothing, a hand-in (on time or late), or a graded hand-in. */
    record Outcome(boolean submitted, boolean late, BigDecimal score) {
        static Outcome handIn() {
            return new Outcome(true, false, null);
        }

        static Outcome lateHandIn() {
            return new Outcome(true, true, null);
        }

        static Outcome graded(int score) {
            return new Outcome(true, false, BigDecimal.valueOf(score));
        }

        static Outcome gradedLate(int score) {
            return new Outcome(true, true, BigDecimal.valueOf(score));
        }
    }

    record DemoAssignment(String title, String requirements, LocalDate deadline, int maxScore,
                          Map<String, Outcome> outcomes) {
    }

    record DemoCourse(String code, String title, String description, String teacherEmail,
                      List<DemoAssignment> assignments) {
    }

    static final String TEACHER = "teacher@demo.kz";
    static final String TEACHER2 = "teacher2@demo.kz";
    static final String STUDENT = "student@demo.kz";

    static final List<DemoUser> USERS = List.of(
            new DemoUser("admin@demo.kz", "Деканат (демо)", Role.ROLE_ADMIN),
            new DemoUser(TEACHER, "Демо Преподаватель", Role.ROLE_TEACHER),
            new DemoUser(TEACHER2, "Айдын Шокпарбай", Role.ROLE_TEACHER),
            new DemoUser(STUDENT, "Демо Студент", Role.ROLE_STUDENT),
            new DemoUser("student1@demo.kz", "Алия Нурланова", Role.ROLE_STUDENT),
            new DemoUser("student2@demo.kz", "Дмитрий Соколов", Role.ROLE_STUDENT),
            new DemoUser("student3@demo.kz", "Ержан Бекмуханов", Role.ROLE_STUDENT),
            new DemoUser("student4@demo.kz", "Екатерина Иванова", Role.ROLE_STUDENT),
            new DemoUser("student5@demo.kz", "Мадина Сатпаева", Role.ROLE_STUDENT));

    /** Every student is enrolled in every course. */
    static final List<String> STUDENTS = USERS.stream().filter(u -> u.role() == Role.ROLE_STUDENT)
            .map(DemoUser::email).toList();

    // As of 30.11.2026: the deadlines of 20-28.11 have passed, 30.11 23:59 and December are still ahead.
    static final List<DemoCourse> COURSES = List.of(
            new DemoCourse("INF210", "Базы данных",
                    "Реляционная модель, SQL, нормализация и проектирование баз данных.", TEACHER, List.of(
                    new DemoAssignment("Лабораторная работа 1 - ER-модель",
                            "Постройте ER-диаграмму предметной области «Библиотека» и опишите сущности и связи.",
                            LocalDate.of(2026, 11, 20), 10, outcomes(
                                    STUDENT, Outcome.graded(8),
                                    "student1@demo.kz", Outcome.graded(10),
                                    "student2@demo.kz", Outcome.graded(7),
                                    "student3@demo.kz", Outcome.handIn(),
                                    "student5@demo.kz", Outcome.gradedLate(6))),
                    new DemoAssignment("Лабораторная работа 2 - Нормализация",
                            "Приведите схему из лабораторной работы 1 к третьей нормальной форме, покажите шаги.",
                            LocalDate.of(2026, 11, 28), 10, outcomes(
                                    "student1@demo.kz", Outcome.handIn(),
                                    "student2@demo.kz", Outcome.graded(9),
                                    "student4@demo.kz", Outcome.lateHandIn(),
                                    "student5@demo.kz", Outcome.graded(10))),
                    new DemoAssignment("Рубежный контроль 1",
                            "Тест и письменные задачи по темам недель 1-12: реляционная модель, SQL, нормализация.",
                            LocalDate.of(2026, 12, 5), 30, outcomes(
                                    "student1@demo.kz", Outcome.handIn())),
                    new DemoAssignment("Лабораторная работа 3 - SQL-запросы",
                            "Напишите запросы с JOIN, GROUP BY и подзапросами к базе «Библиотека».",
                            LocalDate.of(2026, 12, 12), 10, outcomes()))),
            new DemoCourse("CSS305", "Веб-разработка",
                    "HTML, CSS, JavaScript и React: от вёрстки до одностраничных приложений.", TEACHER, List.of(
                    new DemoAssignment("Проект 1 - Адаптивная вёрстка",
                            "Сверстайте лендинг на Flexbox и Grid, корректный на ширине 375 px и 1440 px.",
                            LocalDate.of(2026, 11, 23), 20, outcomes(
                                    STUDENT, Outcome.graded(18),
                                    "student1@demo.kz", Outcome.graded(20),
                                    "student2@demo.kz", Outcome.handIn(),
                                    "student4@demo.kz", Outcome.graded(15),
                                    "student5@demo.kz", Outcome.lateHandIn())),
                    new DemoAssignment("Проект 2 - SPA на React",
                            "Одностраничное приложение на React: список задач с фильтрами и сохранением в localStorage.",
                            LocalDate.of(2026, 12, 10), 20, outcomes(
                                    STUDENT, Outcome.handIn(),
                                    "student2@demo.kz", Outcome.handIn())))),
            new DemoCourse("MAT101", "Математический анализ",
                    "Пределы, производные и интегралы функций одной переменной.", TEACHER2, List.of(
                    new DemoAssignment("Домашнее задание 1 - Пределы",
                            "Задачи 1-15 из раздела «Пределы последовательностей и функций».",
                            LocalDate.of(2026, 11, 21), 10, outcomes(
                                    STUDENT, Outcome.graded(9),
                                    "student1@demo.kz", Outcome.handIn(),
                                    "student3@demo.kz", Outcome.graded(7),
                                    "student4@demo.kz", Outcome.graded(10))),
                    new DemoAssignment("Домашнее задание 2 - Производная",
                            "Задачи 1-20 из раздела «Производная и её приложения».",
                            LocalDate.of(2026, 11, 30), 10, outcomes(
                                    STUDENT, Outcome.handIn(),
                                    "student1@demo.kz", Outcome.handIn(),
                                    "student3@demo.kz", Outcome.handIn())))));

    private static final List<String> FEEDBACK = List.of(
            "Хорошая работа, всё по заданию. Обратите внимание на оформление выводов.",
            "Отлично: решение полное и аккуратно оформлено.",
            "Решение верное, но не хватает пояснений к шагам. Остальное хорошо.",
            "Есть ошибки в двух пунктах, разберите их по комментариям на консультации.");

    private final EntityManager entityManager;
    private final UserRepository userRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final TaskRepository taskRepository;
    private final StorageService storageService;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public DemoDataSeeder(EntityManager entityManager, UserRepository userRepository,
                          EnrollmentRepository enrollmentRepository, TaskRepository taskRepository,
                          StorageService storageService, PasswordEncoder passwordEncoder,
                          PlatformTransactionManager transactionManager, Clock clock) {
        this.entityManager = entityManager;
        this.userRepository = userRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.taskRepository = taskRepository;
        this.storageService = storageService;
        this.passwordEncoder = passwordEncoder;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /** What one run created; all zeros on a repeated run. */
    public record Result(int users, int courses, int assignments, int enrollments, int tasks, int handIns,
                         int grades) {
        int total() {
            return users + courses + assignments + enrollments + tasks + handIns + grades;
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        Result result;
        try {
            result = seed();
        } catch (RuntimeException ex) {
            // Demo data is optional: the app keeps running without it.
            log.error("Demo seed failed, nothing was created", ex);
            return;
        }
        if (result.total() == 0) {
            log.info("Demo seed: everything is already there, nothing created");
        } else {
            log.info("Demo seed: {} user(s), {} course(s), {} assignment(s), {} enrollment(s), {} task(s), "
                            + "{} hand-in(s), {} grade(s) created (password of new accounts: {})", result.users(),
                    result.courses(), result.assignments(), result.enrollments(), result.tasks(), result.handIns(),
                    result.grades(), PASSWORD);
        }
    }

    public Result seed() {
        List<String> storedFiles = new ArrayList<>();
        try {
            return transactionTemplate.execute(status -> seedInTransaction(storedFiles));
        } catch (RuntimeException ex) {
            storedFiles.forEach(storageService::delete);
            throw ex;
        }
    }

    private Result seedInTransaction(List<String> storedFiles) {
        LocalDateTime now = LocalDateTime.now(clock);
        int[] counts = new int[7];
        Map<String, User> users = new LinkedHashMap<>();
        for (DemoUser demo : USERS) {
            users.put(demo.email(), userRepository.findByEmail(demo.email()).orElseGet(() -> {
                counts[0]++;
                return userRepository.save(User.builder()
                        .email(demo.email())
                        .fullName(demo.fullName())
                        .password(passwordEncoder.encode(PASSWORD))
                        .role(demo.role())
                        .provider(AuthProvider.LOCAL)
                        .emailVerified(true)
                        .build());
            }));
        }

        for (DemoCourse demo : COURSES) {
            User teacher = users.get(demo.teacherEmail());
            Course course = findCourse(demo.code());
            if (course == null) {
                course = Course.builder().code(demo.code()).title(demo.title()).description(demo.description())
                        .teacher(teacher).build();
                entityManager.persist(course);
                counts[1]++;
            } else if (course.getTeacher() == null) {
                course.setTeacher(teacher);
            } else if (!course.getTeacher().getId().equals(teacher.getId())) {
                log.warn("Demo seed: course {} (id {}) is taught by {}, not {}; left as it is", demo.code(),
                        course.getId(), course.getTeacher().getEmail(), demo.teacherEmail());
            }

            Map<DemoAssignment, Assignment> assignments = new LinkedHashMap<>();
            List<Assignment> existing = entityManager.createQuery(
                    "SELECT a FROM Assignment a WHERE a.course = :course", Assignment.class)
                    .setParameter("course", course).getResultList();
            for (DemoAssignment demoAssignment : demo.assignments()) {
                String key = AssignmentTitles.normalize(demoAssignment.title());
                Assignment assignment = existing.stream()
                        .filter(a -> AssignmentTitles.normalize(a.getTitle()).equals(key))
                        .findFirst().orElse(null);
                if (assignment == null) {
                    assignment = Assignment.builder()
                            .title(demoAssignment.title())
                            .requirements(demoAssignment.requirements())
                            .deadline(demoAssignment.deadline().atTime(DEADLINE_TIME))
                            .maxScore(demoAssignment.maxScore())
                            .weekNumber(weekOf(demoAssignment.deadline(), course.getWeeksCount()))
                            .course(course)
                            .createdAt(SEMESTER_START)
                            .build();
                    entityManager.persist(assignment);
                    counts[2]++;
                }
                assignments.put(demoAssignment, assignment);
            }

            for (String email : STUDENTS) {
                counts[3] += enrollmentRepository.enroll(course.getId(), users.get(email).getId(), SEMESTER_START);
            }
            entityManager.flush();
            counts[4] += taskRepository.fanOut(course.getId());
            entityManager.clear();
            course = entityManager.find(Course.class, course.getId());
            User grader = course.getTeacher() != null ? course.getTeacher() : teacher;

            int feedback = 0;
            for (Map.Entry<DemoAssignment, Assignment> entry : assignments.entrySet()) {
                Assignment assignment = entityManager.find(Assignment.class, entry.getValue().getId());
                for (Map.Entry<String, Outcome> planned : entry.getKey().outcomes().entrySet()) {
                    Outcome outcome = planned.getValue();
                    if (!outcome.submitted()) {
                        continue;
                    }
                    Task task = untouchedTask(assignment, users.get(planned.getKey()));
                    if (task == null) {
                        continue;
                    }
                    LocalDateTime submittedAt = handInTime(assignment.getDeadline(), outcome.late(), now);
                    boolean late = assignment.getDeadline() != null && submittedAt.isAfter(assignment.getDeadline());
                    byte[] content = handInText(course, assignment, task.getUser());
                    String stored = storageService.store(content);
                    storedFiles.add(stored);
                    entityManager.persist(TaskSubmission.builder()
                            .task(task)
                            .student(task.getUser())
                            .originalFileName(fileName(assignment, task.getUser()))
                            .storedFileName(stored)
                            .contentType(HAND_IN_TYPE)
                            .fileSize((long) content.length)
                            .submittedAt(submittedAt)
                            .version(1)
                            .build());
                    task.setStatus(TaskStatus.SUBMITTED);
                    task.setSubmittedAt(submittedAt);
                    task.setLate(late);
                    counts[5]++;
                    if (outcome.score() != null) {
                        task.setStatus(TaskStatus.GRADED);
                        task.setScore(outcome.score());
                        task.setFeedback(FEEDBACK.get(feedback++ % FEEDBACK.size()));
                        task.setGradedAt(gradedTime(submittedAt, assignment.getDeadline(), now));
                        task.setGradedBy(grader);
                        counts[6]++;
                    }
                }
            }
            entityManager.flush();
        }
        return new Result(counts[0], counts[1], counts[2], counts[3], counts[4], counts[5], counts[6]);
    }

    private Course findCourse(String code) {
        return entityManager.createQuery("SELECT c FROM Course c WHERE c.code = :code ORDER BY c.id", Course.class)
                .setParameter("code", code).setMaxResults(1).getResultStream().findFirst().orElse(null);
    }

    /** The student's task of the assignment if nobody has done anything with it yet, else null (left alone). */
    private Task untouchedTask(Assignment assignment, User student) {
        Task task = entityManager.createQuery("""
                        SELECT t FROM Task t WHERE t.assignment = :assignment AND t.user = :student ORDER BY t.id DESC
                        """, Task.class)
                .setParameter("assignment", assignment).setParameter("student", student)
                .setMaxResults(1).getResultStream().findFirst().orElse(null);
        if (task == null || task.getSubmittedAt() != null
                || (task.getStatus() != TaskStatus.PENDING && task.getStatus() != TaskStatus.IN_PROGRESS)) {
            return null;
        }
        Long handIns = entityManager.createQuery("SELECT COUNT(s) FROM TaskSubmission s WHERE s.task = :task",
                Long.class).setParameter("task", task).getSingleResult();
        return handIns == 0 ? task : null;
    }

    /**
     * On time: the evening before the deadline, but never in the future (then a few hours ago). Late: the morning
     * after the deadline, if that has already come; otherwise the hand-in is on time.
     */
    static LocalDateTime handInTime(LocalDateTime deadline, boolean late, LocalDateTime now) {
        if (deadline == null) {
            return now.minusHours(3).truncatedTo(ChronoUnit.MINUTES);
        }
        LocalDateTime afterDeadline = deadline.toLocalDate().plusDays(1).atTime(10, 15);
        if (late && afterDeadline.isBefore(now)) {
            return afterDeadline;
        }
        LocalDateTime eveningBefore = deadline.toLocalDate().minusDays(1).atTime(18, 30);
        LocalDateTime fewHoursAgo = now.minusHours(3).truncatedTo(ChronoUnit.MINUTES);
        return eveningBefore.isBefore(fewHoursAgo) ? eveningBefore : fewHoursAgo;
    }

    /** Graded at noon of the day after the hand-in or the deadline, whichever is later, but never in the future. */
    static LocalDateTime gradedTime(LocalDateTime submittedAt, LocalDateTime deadline, LocalDateTime now) {
        LocalDate day = submittedAt.toLocalDate();
        if (deadline != null && deadline.toLocalDate().isAfter(day)) {
            day = deadline.toLocalDate();
        }
        LocalDateTime graded = day.plusDays(1).atTime(12, 0);
        LocalDateTime justNow = now.minusMinutes(30).truncatedTo(ChronoUnit.MINUTES);
        return graded.isBefore(justNow) ? graded : (justNow.isAfter(submittedAt) ? justNow : submittedAt);
    }

    /** The course week of the deadline counting from SEMESTER_START (week 1), within 1..weeksCount. */
    static int weekOf(LocalDate deadline, int weeksCount) {
        long week = ChronoUnit.DAYS.between(SEMESTER_START.toLocalDate(), deadline) / 7 + 1;
        return (int) Math.max(1, Math.min(week, weeksCount));
    }

    private static byte[] handInText(Course course, Assignment assignment, User student) {
        return ("Демо-работа (создана app.demo.seed)\r\n"
                + "Курс: " + course.getCode() + " " + course.getTitle() + "\r\n"
                + "Задание: " + assignment.getTitle() + "\r\n"
                + "Студент: " + student.getFullName() + " <" + student.getEmail() + ">\r\n")
                .getBytes(StandardCharsets.UTF_8);
    }

    private static String fileName(Assignment assignment, User student) {
        String name = student.getEmail().substring(0, student.getEmail().indexOf('@'));
        return assignment.getTitle().replaceAll("[\\\\/:*?\"<>|]+", "_") + " - " + name + ".txt";
    }

    private static Map<String, Outcome> outcomes(Object... pairs) {
        Map<String, Outcome> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], (Outcome) pairs[i + 1]);
        }
        return map;
    }
}
