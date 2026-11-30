package com.university.docassistant.config;

import com.university.docassistant.service.SyllabusCheckService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * US-17: syllabi uploaded before the check existed have none. Once the application is up, they are checked one after
 * another in a single job on the AI executor (so they never crowd out new uploads in its queue). Documents still
 * being classified or recognized are left to their own job, which checks them when it finishes. A full queue only
 * postpones this to the next start; a teacher can also press «Проверить заново».
 */
@Slf4j
@Component
public class SyllabusCheckBackfill {

    private final JdbcTemplate jdbcTemplate;
    private final SyllabusCheckService syllabusCheckService;
    private final TaskExecutor aiExecutor;

    public SyllabusCheckBackfill(JdbcTemplate jdbcTemplate, SyllabusCheckService syllabusCheckService,
                                 @Qualifier(AsyncConfig.AI_EXECUTOR) TaskExecutor aiExecutor) {
        this.jdbcTemplate = jdbcTemplate;
        this.syllabusCheckService = syllabusCheckService;
        this.aiExecutor = aiExecutor;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void checkUnchecked() {
        List<Long> ids = jdbcTemplate.queryForList("""
                SELECT d.id FROM documents d
                WHERE d.category = 'SYLLABUS' AND d.masked_text IS NOT NULL
                  AND d.ai_status NOT IN ('PENDING', 'PROCESSING')
                  AND (d.ocr_status IS NULL OR d.ocr_status NOT IN ('PENDING', 'RUNNING'))
                  AND NOT EXISTS (SELECT 1 FROM syllabus_checks sc WHERE sc.document_id = d.id)
                ORDER BY d.id
                """, Long.class);
        if (ids.isEmpty()) {
            return;
        }
        try {
            aiExecutor.execute(() -> {
                ids.forEach(syllabusCheckService::afterDocumentProcessed);
                log.info("Syllabus check: {} syllabus(es) uploaded before it were checked", ids.size());
            });
        } catch (TaskRejectedException ex) {
            log.warn("Syllabus check of {} older syllabus(es) not queued, next start retries: {}", ids.size(),
                    ex.getMessage());
        }
    }
}
