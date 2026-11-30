package com.university.docassistant.service;

import com.university.docassistant.config.JpaSettings;
import com.university.docassistant.controller.GradebookController;
import com.university.docassistant.dto.GradebookDtos.CellStatus;
import com.university.docassistant.dto.GradebookDtos.GradebookAssignment;
import com.university.docassistant.dto.GradebookDtos.GradebookCell;
import com.university.docassistant.dto.GradebookDtos.GradebookResponse;
import com.university.docassistant.dto.GradebookDtos.GradebookStudent;
import com.university.docassistant.entity.Assignment;
import com.university.docassistant.entity.AssignmentStatus;
import com.university.docassistant.entity.Course;
import com.university.docassistant.entity.Role;
import com.university.docassistant.entity.Task;
import com.university.docassistant.entity.TaskStatus;
import com.university.docassistant.entity.User;
import com.university.docassistant.exception.ApiException;
import com.university.docassistant.repository.EnrollmentRepository;
import com.university.docassistant.security.AccessControlService;
import com.university.docassistant.service.GradebookService.GradebookFile;
import jakarta.persistence.EntityManager;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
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

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;

/**
 * US-18 on PostgreSQL with the real repositories, access control and journal: 2 students × 2 assignments covering
 * every cell state (graded, waiting for a grade, «просрочено», not handed in yet), the totals and averages, the same
 * numbers in the .xlsx read back with POI (formulas evaluated), GRADEBOOK_EXPORTED in the journal, and 403 for another
 * teacher and for a student. Opt-in like every *PostgresTest (README «Тесты»), only against doc_assistant_test.
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfSystemProperty(named = "it.db.url", matches = ".+")
@Import({JpaSettings.class, GradebookService.class, AccessControlService.class, AuditService.class,
        GradebookPostgresTest.Beans.class})
class GradebookPostgresTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Almaty");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 30, 14, 5);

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
    private GradebookService service;
    @Autowired
    private EnrollmentRepository enrollments;
    @Autowired
    private EntityManager em;
    @Autowired
    private JdbcTemplate jdbc;

    private User teacher;
    private User otherTeacher;
    private User anna;
    private User boris;
    private Course course;
    private Assignment lab;     // Deadline passed, max 10.
    private Assignment essay;   // Deadline ahead, max 20.
    private Task annaLab;
    private Task annaEssay;

    @BeforeEach
    void setUp() {
        teacher = user("Teacher", Role.ROLE_TEACHER);
        otherTeacher = user("Other Teacher", Role.ROLE_TEACHER);
        course = persist(Course.builder().title("Веб-разработка").code("CSS 305").teacher(teacher).build());
        persist(Course.builder().title("Чужой курс").code("OTH").teacher(otherTeacher).build());
        // Created in the other order: the columns go by deadline, not by creation.
        essay = assignment("Эссе", NOW.plusDays(3), 20);
        lab = assignment("Лабораторная 1", NOW.minusDays(2), 10);

        anna = student("Анна Абаева");
        boris = student("Борис Бекетов");
        User left = student("Яна Ушедшая");
        annaLab = task(lab, anna, TaskStatus.GRADED, NOW.minusDays(3), false, new BigDecimal("8.5"));
        annaEssay = task(essay, anna, TaskStatus.SUBMITTED, NOW.minusHours(1), false, null);
        task(lab, boris, TaskStatus.PENDING, null, false, null);         // Deadline passed, nothing: «Просрочено».
        task(essay, boris, TaskStatus.IN_PROGRESS, null, false, null);   // Still time: «—».
        task(lab, left, TaskStatus.GRADED, NOW.minusDays(3), false, BigDecimal.TEN);
        enrollments.unenroll(course.getId(), left.getId());
        em.flush();
        em.clear();
    }

    @Test
    void cellsTotalsAndAveragesOfEveryState() {
        GradebookResponse gradebook = service.gradebook(course.getId(), teacher.getEmail());

        assertThat(gradebook.courseCode()).isEqualTo("CSS 305");
        assertThat(gradebook.assignments())
                .extracting(GradebookAssignment::title, GradebookAssignment::maxScore, GradebookAssignment::graded)
                .as("by deadline").containsExactly(tuple("Лабораторная 1", 10, 1L), tuple("Эссе", 20, 0L));
        assertThat(gradebook.assignments().get(0).average()).isEqualByComparingTo("8.5");
        assertThat(gradebook.assignments().get(1).average()).as("nothing graded").isNull();
        assertThat(gradebook.maxTotal()).isEqualByComparingTo("30");

        assertThat(gradebook.students()).extracting(GradebookStudent::fullName)
                .as("by name; a student who left is not listed").containsExactly("Анна Абаева", "Борис Бекетов");
        GradebookStudent a = gradebook.students().get(0);
        assertThat(a.cells()).extracting(GradebookCell::status, GradebookCell::taskId)
                .containsExactly(tuple(CellStatus.GRADED, annaLab.getId()), tuple(CellStatus.SUBMITTED, annaEssay.getId()));
        assertThat(a.cells().get(0).score()).isEqualByComparingTo("8.5");
        assertThat(a.cells().get(1).score()).as("no grade yet").isNull();
        assertThat(a.cells().get(1).submittedAt()).isEqualTo(NOW.minusHours(1));
        assertThat(a.total()).isEqualByComparingTo("8.5");
        assertThat(a.percent()).as("8.5 of 30").isEqualByComparingTo("28.3");

        GradebookStudent b = gradebook.students().get(1);
        assertThat(b.cells()).extracting(GradebookCell::status)
                .containsExactly(CellStatus.LATE, CellStatus.NOT_SUBMITTED);
        assertThat(b.total()).isEqualByComparingTo("0");
        assertThat(b.percent()).isEqualByComparingTo("0");

        assertThat(gradebook.averageTotal()).isEqualByComparingTo("4.25");
        assertThat(gradebook.averagePercent()).isEqualByComparingTo("14.15");
    }

    @Test
    void theXlsxHoldsTheSameNumbersAndIsJournaled() throws Exception {
        GradebookResponse gradebook = service.gradebook(course.getId(), teacher.getEmail());
        GradebookFile file = service.export(course.getId(), teacher.getEmail());

        assertThat(file.fileName()).isEqualTo("CSS_305_оценки_30.11.2026.xlsx");
        assertThat(GradebookController.contentDisposition(file.fileName()))
                .startsWith("attachment;")
                .contains("filename*=UTF-8''CSS_305_%D0%BE%D1%86%D0%B5%D0%BD%D0%BA%D0%B8_30.11.2026.xlsx");

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(file.content()))) {
            Sheet sheet = workbook.getSheet(GradebookXlsxWriter.SHEET);
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            assertThat(sheet.getRow(0).getCell(0).getStringCellValue())
                    .isEqualTo("CSS 305 · Веб-разработка — журнал оценок");
            assertThat(sheet.getRow(1).getCell(0).getStringCellValue()).isEqualTo("Выгружено: 30.11.2026 14:05");
            assertThat(sheet.getPaneInformation().isFreezePane()).isTrue();
            assertThat(sheet.getPaneInformation().getVerticalSplitPosition()).as("ФИО column").isEqualTo((short) 1);
            assertThat(sheet.getPaneInformation().getHorizontalSplitPosition())
                    .as("down to the header block").isEqualTo((short) GradebookXlsxWriter.FIRST_STUDENT_ROW);

            Row header = sheet.getRow(GradebookXlsxWriter.HEADER_ROW);
            assertThat(List.of(header.getCell(0).getStringCellValue(), header.getCell(2).getStringCellValue(),
                    header.getCell(3).getStringCellValue(), header.getCell(4).getStringCellValue(),
                    header.getCell(5).getStringCellValue()))
                    .containsExactly("ФИО", "Лабораторная 1", "Эссе", "Итого", "%");
            assertThat(sheet.getColumnWidth(0)).as("as wide as the longest name")
                    .isGreaterThanOrEqualTo("Борис Бекетов".length() * 256);
            Row max = sheet.getRow(GradebookXlsxWriter.MAX_ROW);
            assertThat(max.getCell(2).getNumericCellValue()).isEqualTo(10);
            assertThat(max.getCell(3).getNumericCellValue()).isEqualTo(20);

            Row annaRow = sheet.getRow(GradebookXlsxWriter.FIRST_STUDENT_ROW);
            assertThat(annaRow.getCell(0).getStringCellValue()).isEqualTo("Анна Абаева");
            assertThat(annaRow.getCell(2).getCellType()).as("a number, not text").isEqualTo(CellType.NUMERIC);
            assertThat(annaRow.getCell(2).getNumericCellValue()).isEqualTo(8.5);
            assertThat(fill(annaRow.getCell(3))).as("waiting for a grade").isEqualTo(GradebookXlsxWriter.LIGHT_YELLOW);
            assertThat(annaRow.getCell(4).getCellType()).isEqualTo(CellType.FORMULA);
            assertThat(annaRow.getCell(4).getCellFormula()).isEqualTo("SUM(C6:D6)");
            assertThat(evaluator.evaluate(annaRow.getCell(4)).getNumberValue())
                    .isEqualTo(gradebook.students().get(0).total().doubleValue());
            assertThat(annaRow.getCell(4).getNumericCellValue()).as("cached for viewers that do not recalculate")
                    .isEqualTo(8.5);
            assertThat(evaluator.evaluate(annaRow.getCell(5)).getNumberValue())
                    .isEqualTo(gradebook.students().get(0).percent().doubleValue());

            Row borisRow = sheet.getRow(GradebookXlsxWriter.FIRST_STUDENT_ROW + 1);
            assertThat(borisRow.getCell(2).getCellType()).as("«просрочено»: empty").isEqualTo(CellType.BLANK);
            assertThat(fill(borisRow.getCell(2))).isEqualTo(GradebookXlsxWriter.LIGHT_RED);
            assertThat(borisRow.getCell(3).getCellType()).as("not handed in: empty").isEqualTo(CellType.BLANK);
            assertThat(fill(borisRow.getCell(3))).isEqualTo(GradebookXlsxWriter.GREY);
            assertThat(evaluator.evaluate(borisRow.getCell(4)).getNumberValue()).isZero();

            Row averages = sheet.getRow(GradebookXlsxWriter.FIRST_STUDENT_ROW + 2);
            assertThat(averages.getCell(0).getStringCellValue()).isEqualTo("Средний балл");
            assertThat(evaluator.evaluate(averages.getCell(2)).getNumberValue()).isEqualTo(8.5);
            assertThat(evaluator.evaluate(averages.getCell(3)).getStringValue()).as("nothing graded").isEmpty();
            assertThat(evaluator.evaluate(averages.getCell(4)).getNumberValue())
                    .isEqualTo(gradebook.averageTotal().doubleValue());
            assertThat(evaluator.evaluate(averages.getCell(5)).getNumberValue())
                    .isCloseTo(gradebook.averagePercent().doubleValue(), within(0.006));
        }

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = ? AND course_id = ? "
                + "AND actor_email = ?", Long.class, AuditService.GRADEBOOK_EXPORTED, course.getId(), teacher.getEmail()))
                .isEqualTo(1);
    }

    @Test
    void anotherTeacherAndStudentsAreRefused() {
        for (User outsider : List.of(otherTeacher, anna)) {
            ApiException json = catchThrowableOfType(() -> service.gradebook(course.getId(), outsider.getEmail()),
                    ApiException.class);
            assertThat(json.getStatus()).as(outsider.getFullName()).isEqualTo(HttpStatus.FORBIDDEN);
            ApiException xlsx = catchThrowableOfType(() -> service.export(course.getId(), outsider.getEmail()),
                    ApiException.class);
            assertThat(xlsx.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = ? AND course_id = ?",
                Long.class, AuditService.GRADEBOOK_EXPORTED, course.getId())).as("nothing exported").isZero();
    }

    @Test
    void aCourseWithoutAssignmentsOrStudentsIsEmptyNotBroken() throws Exception {
        Course empty = persist(Course.builder().title("Новый курс").teacher(teacher).build());
        GradebookResponse gradebook = service.gradebook(empty.getId(), teacher.getEmail());
        assertThat(gradebook.assignments()).isEmpty();
        assertThat(gradebook.students()).isEmpty();
        assertThat(gradebook.maxTotal()).isEqualByComparingTo("0");
        assertThat(gradebook.averageTotal()).isNull();

        GradebookFile file = service.export(empty.getId(), teacher.getEmail());
        assertThat(file.fileName()).isEqualTo("курс_" + empty.getId() + "_оценки_30.11.2026.xlsx");
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(file.content()))) {
            assertThat(workbook.getSheet(GradebookXlsxWriter.SHEET)).isNotNull();
        }
    }

    private static byte[] fill(Cell cell) {
        return ((XSSFCellStyle) cell.getCellStyle()).getFillForegroundXSSFColor().getRGB();
    }

    private User user(String name, Role role) {
        return persist(User.builder().email(UUID.randomUUID() + "@uni.kz").fullName(name).role(role)
                .createdAt(NOW).build());
    }

    private User student(String name) {
        User student = user(name, Role.ROLE_STUDENT);
        enrollments.enroll(course.getId(), student.getId(), NOW.minusDays(30));
        return student;
    }

    private Assignment assignment(String title, LocalDateTime deadline, int maxScore) {
        return persist(Assignment.builder().title(title).deadline(deadline).maxScore(maxScore)
                .status(AssignmentStatus.ACTIVE).course(course).build());
    }

    private Task task(Assignment assignment, User student, TaskStatus status, LocalDateTime submittedAt, boolean late,
                      BigDecimal score) {
        return persist(Task.builder().title(assignment.getTitle()).deadline(assignment.getDeadline()).status(status)
                .course(course).assignment(assignment).user(student).submittedAt(submittedAt).late(late).score(score)
                .build());
    }

    private <T> T persist(T entity) {
        em.persist(entity);
        em.flush();
        return entity;
    }
}
