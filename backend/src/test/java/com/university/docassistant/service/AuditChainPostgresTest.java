package com.university.docassistant.service;

import com.university.docassistant.config.AuditLogMigration;
import com.university.docassistant.config.JpaSettings;
import com.university.docassistant.dto.AuditDtos.AuditEntryResponse;
import com.university.docassistant.dto.AuditDtos.AuditVerifyResponse;
import com.university.docassistant.dto.PageResponse;
import com.university.docassistant.entity.Role;
import com.university.docassistant.entity.User;
import com.university.docassistant.security.AccessControlService;
import com.university.docassistant.service.AuditJournalService.AuditFilter;
import com.university.docassistant.support.AuditLogTestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * US-19 on PostgreSQL: the hash chain written by AuditService, the append-only triggers and the backfill of
 * AuditLogMigration, and verify/list/export of AuditJournalService. Not transactional: AuditService writes in its
 * own transactions, which must commit for the next one to chain onto them. Opt-in like every *PostgresTest (README
 * "Тесты"), only ever against doc_assistant_test; the table is emptied after each test with the triggers off
 * (AuditLogTestSupport, tests only).
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfSystemProperty(named = "it.db.url", matches = ".+")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({JpaSettings.class, AuditService.class, AuditJournalService.class, AuditLogMigration.class})
class AuditChainPostgresTest {

    private static final String DEAN = "dean@uni.kz";

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getProperty("it.db.url"));
        registry.add("spring.datasource.username", () -> System.getProperty("it.db.user", "postgres"));
        registry.add("spring.datasource.password", () -> System.getProperty("it.db.password", ""));
    }

    @MockBean
    private AccessControlService access;

    @Autowired
    private AuditService audit;
    @Autowired
    private AuditJournalService journal;
    @Autowired
    private AuditLogMigration migration;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() throws Exception {
        migration.run(null);
        when(access.currentUser(DEAN)).thenReturn(User.builder().id(1L).email(DEAN).role(Role.ROLE_ADMIN).build());
    }

    @AfterEach
    void tearDown() {
        AuditLogTestSupport.withoutAppendOnlyTriggers(jdbc,
                () -> jdbc.execute("TRUNCATE audit_log RESTART IDENTITY"));
    }

    @Test
    void threeEventsMakeAnIntactChain() {
        recordThree();

        AuditVerifyResponse result = journal.verify(DEAN);

        assertThat(result.ok()).isTrue();
        assertThat(result.checked()).isEqualTo(3);
        assertThat(result.brokenAtId()).isNull();
        List<String[]> rows = jdbc.query("SELECT prev_hash, hash FROM audit_log ORDER BY id",
                (rs, i) -> new String[]{rs.getString(1), rs.getString(2)});
        assertThat(rows.get(0)[0]).isEqualTo(AuditHash.GENESIS);
        assertThat(rows.get(1)[0]).isEqualTo(rows.get(0)[1]);
        assertThat(rows.get(2)[0]).isEqualTo(rows.get(1)[1]);
        assertThat(jdbc.queryForObject("SELECT target_type || ':' || target_id || ':' || course_id FROM audit_log "
                + "WHERE action = 'GRADE_SET'", String.class)).isEqualTo("TASK:7:3");
    }

    @Test
    void aManualUpdateIsRefusedByTheTrigger() {
        recordThree();

        assertThatThrownBy(() -> jdbc.update("UPDATE audit_log SET details = 'forged' WHERE id = 2"))
                .hasMessageContaining("audit_log is append-only");
        assertThat(jdbc.queryForObject("SELECT details FROM audit_log WHERE id = 2", String.class))
                .isEqualTo("Task 7: — -> 8");
    }

    @Test
    void deleteAndTruncateAreRefusedByTheTriggers() {
        recordThree();

        assertThatThrownBy(() -> jdbc.update("DELETE FROM audit_log WHERE id = 1"))
                .hasMessageContaining("audit_log is append-only");
        assertThatThrownBy(() -> jdbc.execute("TRUNCATE audit_log"))
                .hasMessageContaining("audit_log is append-only");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log", Long.class)).isEqualTo(3);
    }

    @Test
    void anEntryChangedBehindTheTriggersBreaksTheChainThere() {
        recordThree();
        // What someone with the table owner's rights could do: switch the triggers off and edit a row.
        AuditLogTestSupport.withoutAppendOnlyTriggers(jdbc,
                () -> jdbc.update("UPDATE audit_log SET details = 'Task 7: — -> 10' WHERE id = 2"));

        AuditVerifyResponse result = journal.verify(DEAN);

        assertThat(result.ok()).isFalse();
        assertThat(result.brokenAtId()).isEqualTo(2L);
        assertThat(result.checked()).isEqualTo(1);
    }

    @Test
    void aDeletedEntryBreaksTheChainAtTheNextOne() {
        recordThree();
        AuditLogTestSupport.withoutAppendOnlyTriggers(jdbc, () -> jdbc.update("DELETE FROM audit_log WHERE id = 2"));

        assertThat(journal.verify(DEAN).brokenAtId()).isEqualTo(3L);
    }

    @Test
    void theMigrationChainsEntriesWrittenBeforeIt() throws Exception {
        // The table as an older version left it: no triggers, entries without hashes.
        jdbc.execute("DROP TRIGGER audit_log_no_update_delete ON audit_log");
        jdbc.execute("DROP TRIGGER audit_log_no_truncate ON audit_log");
        jdbc.execute("ALTER TABLE audit_log ALTER COLUMN prev_hash DROP NOT NULL, ALTER COLUMN hash DROP NOT NULL");
        LocalDateTime at = LocalDateTime.of(2026, 9, 1, 10, 0, 0, 123_456_789);
        for (int i = 1; i <= 3; i++) {
            jdbc.update("INSERT INTO audit_log (created_at, actor_email, action, details) VALUES (?, ?, ?, ?)",
                    at.plusMinutes(i), "t@uni.kz", AuditService.DOCUMENT_UPLOADED, "Document " + i);
        }

        migration.run(null);
        migration.run(null); // idempotent

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE hash IS NULL", Long.class)).isZero();
        audit.record(DEAN, AuditService.ROLE_CHANGED, "after the migration", AuditTarget.user(5L));
        AuditVerifyResponse result = journal.verify(DEAN);
        assertThat(result.ok()).isTrue();
        assertThat(result.checked()).isEqualTo(4);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM audit_log")).hasMessageContaining("append-only");
    }

    @Test
    void concurrentWritersNeverTakeTheSamePreviousHash() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(3); // the test pool has 3 connections
        List<Future<?>> writers = new ArrayList<>();
        for (int w = 0; w < 6; w++) {
            int writer = w;
            writers.add(pool.submit(() -> {
                for (int i = 0; i < 10; i++) {
                    audit.record("w" + writer + "@uni.kz", AuditService.DOCUMENT_VIEWED, "view " + i,
                            AuditTarget.document((long) i, 1L));
                }
            }));
        }
        for (Future<?> writer : writers) {
            writer.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log", Long.class)).isEqualTo(60);
        assertThat(jdbc.queryForObject("SELECT COUNT(DISTINCT prev_hash) FROM audit_log", Long.class)).isEqualTo(60);
        assertThat(journal.verify(DEAN)).isEqualTo(new AuditVerifyResponse(true, 60, null));
    }

    @Test
    void theJournalFiltersAndTheExportIsRecorded() {
        recordThree();

        PageResponse<AuditEntryResponse> grades = journal.list(DEAN,
                new AuditFilter(null, null, null, AuditService.GRADE_SET, null), 0, 50);
        assertThat(grades.content()).singleElement().satisfies(entry -> {
            assertThat(entry.actionLabel()).isEqualTo("Выставление оценки");
            assertThat(entry.target()).isEqualTo("Задача студента #7");
            assertThat(entry.courseId()).isEqualTo(3L);
        });
        assertThat(journal.list(DEAN, new AuditFilter(null, null, "TEACH", null, null), 0, 50).content())
                .extracting(AuditEntryResponse::actorEmail).containsOnly("teacher@uni.kz");
        // A page where no entry has a course (the login): once a 500 from Map.of().get(null).
        assertThat(journal.list(DEAN, new AuditFilter(null, null, "t@uni.kz", null, null), 0, 50).content())
                .singleElement().satisfies(entry -> {
                    assertThat(entry.action()).isEqualTo(AuditService.LOGIN_SUCCESS);
                    assertThat(entry.courseTitle()).isNull();
                    assertThat(entry.ip()).isEqualTo("10.0.0.1");
                });
        assertThat(journal.list(DEAN, new AuditFilter(null, null, null, null, 3L), 0, 50).totalElements())
                .isEqualTo(2);
        assertThat(journal.list(DEAN, new AuditFilter(null, null, null, null, null), 0, 50).content())
                .extracting(AuditEntryResponse::id).containsExactly(3L, 2L, 1L);

        ByteArrayOutputStream csv = new ByteArrayOutputStream();
        journal.exportCsv(DEAN, new AuditFilter(null, null, null, null, 3L)).writeTo(csv);

        String text = csv.toString(StandardCharsets.UTF_8);
        assertThat(text).startsWith("﻿ID;Время;Пользователь;Действие;");
        // The header, the export itself (journaled before the snapshot, about course 3 too), the two course-3 events.
        String[] lines = text.split("\r\n");
        assertThat(lines).hasSize(1 + 3);
        assertThat(lines[1]).contains(";dean@uni.kz;Выгрузка журнала;AUDIT_EXPORTED;Журнал;3;");
        assertThat(text).contains(";Выставление оценки;GRADE_SET;Задача студента #7;3;")
                .contains("\"Assignment 4 \"\"Лаба\"\"\"");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE action = 'AUDIT_EXPORTED' "
                + "AND actor_email = ? AND details LIKE '%course 3%'", Long.class, DEAN)).isEqualTo(1);
        assertThat(journal.verify(DEAN).ok()).isTrue();
    }

    private void recordThree() {
        audit.record("t@uni.kz", AuditService.LOGIN_SUCCESS, "password", AuditTarget.user(2L), "10.0.0.1");
        audit.record("teacher@uni.kz", AuditService.GRADE_SET, "Task 7: — -> 8", AuditTarget.task(7L, 3L));
        audit.record("teacher@uni.kz", AuditService.ASSIGNMENT_CREATED, "Assignment 4 \"Лаба\"",
                AuditTarget.assignment(4L, 3L));
    }
}
