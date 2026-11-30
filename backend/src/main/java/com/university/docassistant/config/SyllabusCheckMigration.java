package com.university.docassistant.config;

import com.university.docassistant.entity.NotificationType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * US-17. The SYLLABUS category itself is old (documents_category_check comes from DocumentCategory, see
 * DocumentCategoryMigration); what is new is the notification SYLLABUS_INCOMPLETE, which the check constraint
 * Hibernate created on notifications.type would reject: ddl-auto=update never alters an existing constraint. So at
 * every start the constraint is rebuilt from {@link NotificationType}. Idempotent: the same values give the same
 * constraint; a database without the table yet (it is created by Hibernate before this runs) is left alone.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SyllabusCheckMigration implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Boolean exists = jdbcTemplate.queryForObject("SELECT to_regclass('notifications') IS NOT NULL", Boolean.class);
        if (!Boolean.TRUE.equals(exists)) {
            return;
        }
        String values = Arrays.stream(NotificationType.values())
                .map(type -> "'" + type.name() + "'")
                .collect(Collectors.joining(", "));
        jdbcTemplate.execute("ALTER TABLE notifications DROP CONSTRAINT IF EXISTS notifications_type_check");
        jdbcTemplate.execute("ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK (type IN ("
                + values + "))");
        log.debug("notifications.type accepts {}", values);
    }
}
