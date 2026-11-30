package com.university.docassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.university.docassistant.config.AiProperties;
import com.university.docassistant.config.AsyncConfig;
import com.university.docassistant.config.JpaSettings;
import com.university.docassistant.config.SyllabusCheckMigration;
import com.university.docassistant.dto.SyllabusCheckDtos.SyllabusCheckResponse;
import com.university.docassistant.dto.SyllabusCheckDtos.SyllabusSummaryRow;
import com.university.docassistant.entity.AiStatus;
import com.university.docassistant.entity.Course;
import com.university.docassistant.entity.Document;
import com.university.docassistant.entity.DocumentCategory;
import com.university.docassistant.entity.DocumentType;
import com.university.docassistant.entity.DocumentVisibility;
import com.university.docassistant.entity.Role;
import com.university.docassistant.entity.SyllabusCheckStatus;
import com.university.docassistant.entity.SyllabusDetection;
import com.university.docassistant.entity.SyllabusSection;
import com.university.docassistant.entity.User;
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
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * US-17 on PostgreSQL: the check of a syllabus is stored with its sections as jsonb and read back; the dean's office
 * summary lists every syllabus (not other documents) with what is missing, filtered by course and «только неполные»;
 * the teacher gets a SYLLABUS_INCOMPLETE notification, which the rebuilt constraint accepts; the check goes away with
 * its document. The AI is mocked. Opt-in like every *PostgresTest (README «Тесты»), only against doc_assistant_test.
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfSystemProperty(named = "it.db.url", matches = ".+")
@Import({JpaSettings.class, SyllabusCheckService.class, NotificationService.class,
        com.university.docassistant.security.AccessControlService.class, AuditService.class,
        SyllabusCheckMigration.class, SyllabusCheckPostgresTest.Beans.class})
class SyllabusCheckPostgresTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getProperty("it.db.url"));
        registry.add("spring.datasource.username", () -> System.getProperty("it.db.user", "postgres"));
        registry.add("spring.datasource.password", () -> System.getProperty("it.db.password", ""));
    }

    @TestConfiguration
    static class Beans {
        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }

        @Bean
        AiProperties aiProperties() {
            return new AiProperties(true, "key", "m", "http://x", Duration.ofSeconds(1), Duration.ofSeconds(1),
                    10_000, 1, 1, 2, 1);
        }

        @Bean
        Clock clock() {
            return Clock.systemDefaultZone();
        }

        @Bean(name = AsyncConfig.MAIL_EXECUTOR)
        TaskExecutor mailTaskExecutor() {
            return new SyncTaskExecutor();
        }
    }

    @MockBean
    private AiClientService ai;
    @MockBean
    private EmailService email;

    @Autowired
    private SyllabusCheckService service;
    @Autowired
    private SyllabusCheckMigration migration;
    @Autowired
    private EntityManager em;
    @Autowired
    private JdbcTemplate jdbc;

    private User teacher;
    private Course web;
    private Course db;

    @BeforeEach
    void setUp() throws Exception {
        migration.run(null);
        teacher = persist(User.builder().email("t@uni.kz").fullName("Akzholtay Chamen").role(Role.ROLE_TEACHER)
                .createdAt(LocalDateTime.now()).build());
        persist(User.builder().email("dean@uni.kz").fullName("Dean").role(Role.ROLE_ADMIN)
                .createdAt(LocalDateTime.now()).build());
        web = persist(Course.builder().title("Веб-разработка").code("CSS305").teacher(teacher).build());
        db = persist(Course.builder().title("Базы данных").code("INF210").teacher(teacher).build());
        when(ai.isConfigured()).thenReturn(true);
        when(ai.chatJson(anyString(), anyString())).thenReturn(Optional.of("{\"sections\": []}"));
    }

    @Test
    void checksAreStoredReadBackAndSummarizedForTheDeansOffice() {
        Document incomplete = document(web, "Силлабус CSS305.docx", DocumentCategory.SYLLABUS,
                SyllabusKeywordsTest.CSS305);
        Document complete = document(db, "Силлабус INF210.docx", DocumentCategory.SYLLABUS,
                SyllabusKeywordsTest.INF210);
        document(db, "Лекция 1.docx", DocumentCategory.LECTURE, "Лекция");
        Document unchecked = document(db, "Силлабус INF210 (черновик).docx", DocumentCategory.SYLLABUS, "Черновик");
        em.flush();
        // As DocumentChunkService writes them; the check reads the chunks, not the whole text.
        jdbc.update("INSERT INTO document_chunks (document_id, chunk_index, start_offset, end_offset, content) "
                + "VALUES (?, 0, 0, ?, ?)", incomplete.getId(), SyllabusKeywordsTest.CSS305.length(),
                SyllabusKeywordsTest.CSS305);

        service.afterDocumentProcessed(incomplete.getId());
        service.afterDocumentProcessed(complete.getId());
        em.flush();
        em.clear();

        SyllabusCheckResponse stored = service.get(incomplete.getId(), "t@uni.kz");
        assertThat(stored.status()).isEqualTo(SyllabusCheckStatus.INCOMPLETE);
        assertThat(stored.sections()).extracting(section -> section.found())
                .containsExactly(false, false, true, false);
        assertThat(stored.sections().get(2).method()).isEqualTo(SyllabusDetection.KEYWORD);
        assertThat(stored.sections().get(2).quote()).startsWith("Темы по неделям");
        assertThat(stored.sections().get(2).chunkIndex()).isZero();

        List<SyllabusSummaryRow> all = service.summary("dean@uni.kz", false, null);
        assertThat(all).extracting(SyllabusSummaryRow::documentId)
                .containsExactlyInAnyOrder(incomplete.getId(), complete.getId(), unchecked.getId());
        SyllabusSummaryRow css = all.stream().filter(row -> row.documentId().equals(incomplete.getId()))
                .findFirst().orElseThrow();
        assertThat(css.courseCode()).isEqualTo("CSS305");
        assertThat(css.teacherName()).isEqualTo("Akzholtay Chamen");
        assertThat(css.missingSections()).containsExactly(SyllabusSection.CONTACTS, SyllabusSection.GRADING,
                SyllabusSection.LITERATURE);
        assertThat(css.checkedAt()).isNotNull();

        // «Только неполные»: the complete one goes, the never-checked one stays.
        assertThat(service.summary("dean@uni.kz", true, null)).extracting(SyllabusSummaryRow::documentId)
                .containsExactlyInAnyOrder(incomplete.getId(), unchecked.getId());
        assertThat(service.summary("dean@uni.kz", false, web.getId())).extracting(SyllabusSummaryRow::documentId)
                .containsExactly(incomplete.getId());
    }

    @Test
    void theTeacherIsNotifiedOnceAndTheCheckGoesWithItsDocument() {
        Document syllabus = document(web, "Силлабус CSS305.docx", DocumentCategory.SYLLABUS,
                SyllabusKeywordsTest.CSS305);
        em.flush();

        service.afterDocumentProcessed(syllabus.getId());
        service.recheck(syllabus.getId(), "t@uni.kz"); // unchanged: reused, no second notification
        em.flush();

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE user_id = ? AND type = ?",
                Integer.class, teacher.getId(), "SYLLABUS_INCOMPLETE")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT link FROM notifications WHERE user_id = ?", String.class,
                teacher.getId())).isEqualTo("/documents/" + syllabus.getId());

        em.clear();
        jdbc.update("DELETE FROM documents WHERE id = ?", syllabus.getId());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM syllabus_checks", Integer.class)).isZero();
    }

    private Document document(Course course, String name, DocumentCategory category, String maskedText) {
        return persist(Document.builder().originalFileName(name).storedFileName(UUID.randomUUID().toString())
                .contentType("application/pdf").fileSize(1L).category(category).type(DocumentType.OTHER)
                .aiStatus(AiStatus.DONE).visibility(DocumentVisibility.COURSE_STUDENTS).course(course).owner(teacher)
                .extractedText(maskedText).maskedText(maskedText).uploadedAt(LocalDateTime.now()).build());
    }

    private <T> T persist(T entity) {
        em.persist(entity);
        return entity;
    }
}
