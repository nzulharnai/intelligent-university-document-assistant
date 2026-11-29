package com.university.docassistant.config;

import com.university.docassistant.service.AuditHash;
import com.university.docassistant.service.AuditService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * US-19, idempotent at every start:
 * <ol>
 *   <li>the journal's new columns (target_type, target_id, course_id, ip, prev_hash, hash) and filter indexes;</li>
 *   <li>the hash chain over the entries written before it (AuditHash), in id order, then prev_hash and hash NOT NULL;</li>
 *   <li>the table made append-only: a BEFORE UPDATE OR DELETE row trigger and a BEFORE TRUNCATE statement trigger
 *   raise 'audit_log is append-only'.</li>
 * </ol>
 * The old entries are hashed only while the triggers do not exist yet (the first start of this version): after that
 * an UPDATE is refused, and this code never disables the triggers. Should rows without a hash appear later anyway,
 * they are left as they are, an ERROR is logged and GET /admin/audit/verify reports them.
 * <p>
 * Runs first among the runners, so later ones already write chained entries.
 */
@Slf4j
@Component
@Order(0)
public class AuditLogMigration implements ApplicationRunner {

    static final String FUNCTION = "audit_log_append_only";
    static final String ROW_TRIGGER = "audit_log_no_update_delete";
    static final String TRUNCATE_TRIGGER = "audit_log_no_truncate";
    private static final int BATCH = 500;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;

    public AuditLogMigration(JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbc.execute("""
                ALTER TABLE audit_log
                    ADD COLUMN IF NOT EXISTS target_type varchar(30),
                    ADD COLUMN IF NOT EXISTS target_id bigint,
                    ADD COLUMN IF NOT EXISTS course_id bigint,
                    ADD COLUMN IF NOT EXISTS ip varchar(45),
                    ADD COLUMN IF NOT EXISTS prev_hash varchar(64),
                    ADD COLUMN IF NOT EXISTS hash varchar(64)
                """);
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_audit_log_course_id ON audit_log (course_id)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_audit_log_action ON audit_log (action)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_audit_log_actor_email ON audit_log (actor_email)");

        transaction.executeWithoutResult(status -> chainOldEntries());

        jdbc.execute("CREATE OR REPLACE FUNCTION " + FUNCTION + "() RETURNS trigger LANGUAGE plpgsql AS $$\n"
                + "BEGIN\n  RAISE EXCEPTION 'audit_log is append-only';\nEND\n$$");
        if (!triggerExists(ROW_TRIGGER)) {
            jdbc.execute("CREATE TRIGGER " + ROW_TRIGGER + " BEFORE UPDATE OR DELETE ON audit_log "
                    + "FOR EACH ROW EXECUTE FUNCTION " + FUNCTION + "()");
        }
        if (!triggerExists(TRUNCATE_TRIGGER)) {
            jdbc.execute("CREATE TRIGGER " + TRUNCATE_TRIGGER + " BEFORE TRUNCATE ON audit_log "
                    + "FOR EACH STATEMENT EXECUTE FUNCTION " + FUNCTION + "()");
        }
        log.info("Audit journal is append-only and hash-chained");
    }

    /** Fills prev_hash and hash of the entries without them, under the writers' lock so no new entry slips in. */
    private void chainOldEntries() {
        jdbc.query("SELECT pg_advisory_xact_lock(?)", (ResultSetExtractor<Void>) rs -> null, AuditService.AUDIT_CHAIN_LOCK);
        Long missing = jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE hash IS NULL", Long.class);
        if (missing == null || missing == 0) {
            setNotNull();
            return;
        }
        if (triggerExists(ROW_TRIGGER)) {
            log.error("{} audit entries have no hash, but the journal is append-only: they stay unchained and "
                    + "GET /admin/audit/verify will report the first of them", missing);
            return;
        }
        String prev = AuditHash.GENESIS;
        long lastId = 0;
        int filled = 0;
        while (true) {
            List<Row> rows = jdbc.query("""
                    SELECT id, created_at, actor_email, action, details, target_type, target_id, hash
                    FROM audit_log WHERE id > ? ORDER BY id LIMIT ?
                    """, (rs, i) -> new Row(rs.getLong("id"), rs.getObject("created_at", LocalDateTime.class),
                    rs.getString("actor_email"), rs.getString("action"), rs.getString("details"),
                    rs.getString("target_type"), (Long) rs.getObject("target_id"), rs.getString("hash")), lastId, BATCH);
            if (rows.isEmpty()) {
                break;
            }
            List<Object[]> updates = new ArrayList<>();
            for (Row row : rows) {
                if (row.hash() == null) {
                    String hash = AuditHash.compute(prev, row.createdAt(), row.actorEmail(),
                            row.action(), row.details(), row.targetType(), row.targetId());
                    updates.add(new Object[]{prev, hash, row.id()});
                    prev = hash;
                    filled++;
                } else {
                    prev = row.hash();
                }
            }
            if (!updates.isEmpty()) {
                jdbc.batchUpdate("UPDATE audit_log SET prev_hash = ?, hash = ? WHERE id = ?", updates);
            }
            lastId = rows.get(rows.size() - 1).id();
        }
        setNotNull();
        log.info("Audit journal: {} earlier entries chained by hash", filled);
    }

    private void setNotNull() {
        jdbc.execute("ALTER TABLE audit_log ALTER COLUMN prev_hash SET NOT NULL, ALTER COLUMN hash SET NOT NULL");
    }

    private boolean triggerExists(String name) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM pg_trigger WHERE tgname = ? AND tgrelid = 'audit_log'::regclass)",
                Boolean.class, name);
        return Boolean.TRUE.equals(exists);
    }

    private record Row(long id, LocalDateTime createdAt, String actorEmail, String action, String details,
                       String targetType, Long targetId, String hash) {
    }
}
