package com.university.docassistant.support;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * TESTS ONLY. In the application audit_log is append-only: triggers of AuditLogMigration refuse UPDATE, DELETE and
 * TRUNCATE, and the main code never disables them. A test database still has to be emptied between tests, so this
 * turns the table's user triggers off around {@code cleanup} and on again. It lives in src/test and is never on the
 * application's classpath. Works whether the triggers exist or not.
 */
public final class AuditLogTestSupport {

    private AuditLogTestSupport() {
    }

    public static void withoutAppendOnlyTriggers(JdbcTemplate jdbc, Runnable cleanup) {
        jdbc.execute("ALTER TABLE audit_log DISABLE TRIGGER USER");
        try {
            cleanup.run();
        } finally {
            jdbc.execute("ALTER TABLE audit_log ENABLE TRIGGER USER");
        }
    }
}
