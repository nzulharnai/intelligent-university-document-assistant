package com.university.docassistant.service;

import com.university.docassistant.security.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * The admin's journal of actions (US-19). Each event is written in its own transaction, so it is kept even when the
 * caller's transaction is read-only or rolls back (a denied request), and a failed write never fails the request.
 * <p>
 * Every entry is a link of a hash chain (AuditHash): it stores the previous entry's hash and its own. Two writers
 * must never take the same previous hash, or the chain would fork. They are serialized with a transaction-scoped
 * advisory lock, {@code pg_advisory_xact_lock(AUDIT_CHAIN_LOCK)}, taken before reading the last hash and released by
 * the commit, after the new row is in. Why not {@code SELECT ... FOR UPDATE} of the last row: with an empty table
 * there is no row to lock, and a second writer waiting on row N gets row N again once the first commits (PostgreSQL
 * re-checks the row it waited for, it does not look for a newer last row), so both would chain onto N. The advisory
 * lock locks the chain itself, works on an empty table and touches no row; the ids are taken under it too, so the
 * chain order is the id order that /verify walks.
 */
@Slf4j
@Service
public class AuditService {

    public static final String ACCESS_DENIED = "ACCESS_DENIED";
    public static final String LOGIN_LOCKED = "LOGIN_LOCKED";
    public static final String DOCUMENT_UPLOADED = "DOCUMENT_UPLOADED";
    public static final String DOCUMENT_DELETED = "DOCUMENT_DELETED";
    public static final String DOCUMENT_CLASSIFIED = "DOCUMENT_CLASSIFIED";
    public static final String BATCH_IMPORTED = "BATCH_IMPORTED";
    public static final String COURSE_CREATED = "COURSE_CREATED";
    public static final String COURSE_TEACHER_CHANGED = "COURSE_TEACHER_CHANGED";
    public static final String STUDENT_ENROLLED = "STUDENT_ENROLLED";
    public static final String STUDENT_UNENROLLED = "STUDENT_UNENROLLED";
    public static final String COURSE_JOIN_FAILED = "COURSE_JOIN_FAILED";
    public static final String COURSE_INVITE_REGENERATED = "COURSE_INVITE_REGENERATED";
    public static final String ASSIGNMENT_CREATED = "ASSIGNMENT_CREATED";
    public static final String ASSIGNMENT_DELETED = "ASSIGNMENT_DELETED";
    public static final String ASSIGNMENT_CLOSED = "ASSIGNMENT_CLOSED";
    public static final String ASSIGNMENT_PUBLISHED = "ASSIGNMENT_PUBLISHED";
    public static final String ASSIGNMENT_REOPENED = "ASSIGNMENT_REOPENED";
    public static final String ASSIGNMENT_DEADLINE_CHANGED = "ASSIGNMENT_DEADLINE_CHANGED";
    public static final String PII_ORIGINAL_VIEWED = "PII_ORIGINAL_VIEWED";
    public static final String PII_ORIGINAL_ALLOWED = "PII_ORIGINAL_ALLOWED";
    public static final String PII_ORIGINAL_DENIED = "PII_ORIGINAL_DENIED";
    public static final String DOCUMENT_CATEGORY_SET = "DOCUMENT_CATEGORY_SET";
    public static final String OCR_RETRY_REQUESTED = "OCR_RETRY_REQUESTED";
    /** US-16: a document's week set, cleared or taken from the AI's suggestion; details say which. */
    public static final String DOCUMENT_WEEK_SET = "DOCUMENT_WEEK_SET";
    /** US-16: a course's weeks count, a week's topic, or whether a week is hidden from students changed. */
    public static final String COURSE_WEEKS_CHANGED = "COURSE_WEEKS_CHANGED";
    /** US-16: an assignment moved into a week or out of it. */
    public static final String ASSIGNMENT_WEEK_SET = "ASSIGNMENT_WEEK_SET";
    /** Before US-19; new hand-ins are SUBMISSION_UPLOADED. Kept for the entries already written. */
    public static final String TASK_SUBMITTED = "TASK_SUBMITTED";
    /** Before US-19; new grades are GRADE_SET. Kept for the entries already written. */
    public static final String TASK_GRADED = "TASK_GRADED";
    /** Before US-19; new ones are GRADE_REMOVED. Kept for the entries already written. */
    public static final String TASK_UNGRADED = "TASK_UNGRADED";
    /** ADMIN ran the deadline reminders by hand (POST /admin/notifications/run-reminders). */
    public static final String REMINDERS_RUN = "REMINDERS_RUN";
    public static final String ROLE_CHANGED = "ROLE_CHANGED";
    public static final String TEACHER_REQUEST_APPROVED = "TEACHER_REQUEST_APPROVED";
    public static final String TEACHER_REQUEST_REJECTED = "TEACHER_REQUEST_REJECTED";
    public static final String USER_DELETED = "USER_DELETED";
    public static final String PROFILE_UPDATED = "PROFILE_UPDATED";

    // US-19
    /** The original file opened in the preview, or the document's text tab. */
    public static final String DOCUMENT_VIEWED = "DOCUMENT_VIEWED";
    public static final String DOCUMENT_DOWNLOADED = "DOCUMENT_DOWNLOADED";
    /** A grade given or changed; details carry the old and the new score. */
    public static final String GRADE_SET = "GRADE_SET";
    public static final String GRADE_REMOVED = "GRADE_REMOVED";
    /** A student handed in files for a task (a new version). */
    public static final String SUBMISSION_UPLOADED = "SUBMISSION_UPLOADED";
    /** A hand-in file opened or downloaded (by its student, the course's teacher or ADMIN); target SUBMISSION. */
    public static final String SUBMISSION_DOWNLOADED = "SUBMISSION_DOWNLOADED";
    public static final String LOGIN_SUCCESS = "LOGIN_SUCCESS";
    /** The password was changed with an e-mail reset code; every session issued before is revoked. */
    public static final String PASSWORD_RESET = "PASSWORD_RESET";
    /** A wrong password, an unknown e-mail or a Google account tried with a password; LOGIN_LOCKED when it locks. */
    public static final String LOGIN_FAILED = "LOGIN_FAILED";
    /** A question to the AI assistant; details say where (document, course, all courses), never the question. */
    public static final String AI_QUESTION_ASKED = "AI_QUESTION_ASKED";
    /** The journal downloaded as CSV; details carry the filters. */
    public static final String AUDIT_EXPORTED = "AUDIT_EXPORTED";
    /** US-18: a course's gradebook downloaded as .xlsx; course_id is the course. */
    public static final String GRADEBOOK_EXPORTED = "GRADEBOOK_EXPORTED";
    /** US-21: the user reset their calendar subscription link; the old one stops working. */
    public static final String CALENDAR_LINK_RESET = "CALENDAR_LINK_RESET";

    /** Key of the advisory lock that serializes writers of the chain; any constant unused elsewhere. */
    public static final long AUDIT_CHAIN_LOCK = 0x4155444954L; // "AUDIT"

    private static final int MAX_DETAILS_LENGTH = 1_000;
    private static final int MAX_IP_LENGTH = 45;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate ownTransaction;
    private final ObjectProvider<Clock> clock;
    private final ObjectProvider<ClientIpResolver> ipResolver;

    public AuditService(JdbcTemplate jdbc, PlatformTransactionManager transactionManager, ObjectProvider<Clock> clock,
                        ObjectProvider<ClientIpResolver> ipResolver) {
        this.jdbc = jdbc;
        this.ownTransaction = new TransactionTemplate(transactionManager);
        this.ownTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
        this.ipResolver = ipResolver;
    }

    public void record(String actorEmail, String action, String details) {
        record(actorEmail, action, details, AuditTarget.NONE);
    }

    public void record(String actorEmail, String action, String details, AuditTarget target) {
        record(actorEmail, action, details, target, currentRequestIp());
    }

    /** {@code ip}: the client's address when the caller knows it better than the current request (login). */
    public void record(String actorEmail, String action, String details, AuditTarget target, String ip) {
        AuditTarget about = target == null ? AuditTarget.NONE : target;
        String shortDetails = details == null || details.length() <= MAX_DETAILS_LENGTH
                ? details : details.substring(0, MAX_DETAILS_LENGTH);
        String shortIp = ip == null || ip.length() <= MAX_IP_LENGTH ? ip : ip.substring(0, MAX_IP_LENGTH);
        try {
            // The whole transaction is inside the try: a failed commit is caught too, never the caller's problem.
            ownTransaction.executeWithoutResult(status -> append(actorEmail, action, shortDetails, about, shortIp));
        } catch (RuntimeException ex) {
            log.warn("Could not write audit event {} of {}: {}", action, actorEmail, ex.toString());
        }
    }

    private void append(String actorEmail, String action, String details, AuditTarget target, String ip) {
        jdbc.query("SELECT pg_advisory_xact_lock(?)", (ResultSetExtractor<Void>) rs -> null, AUDIT_CHAIN_LOCK);
        String prevHash = jdbc.query("SELECT hash FROM audit_log ORDER BY id DESC LIMIT 1",
                (ResultSetExtractor<String>) rs -> rs.next() && rs.getString(1) != null ? rs.getString(1)
                        : AuditHash.GENESIS);
        // Microseconds: what PostgreSQL stores, so the hash /verify recomputes from the row is the same.
        LocalDateTime createdAt = LocalDateTime.now(clock.getIfAvailable(Clock::systemDefaultZone))
                .truncatedTo(ChronoUnit.MICROS);
        String hash = AuditHash.compute(prevHash, createdAt, actorEmail, action, details, target.type(), target.id());
        jdbc.update("""
                        INSERT INTO audit_log (created_at, actor_email, action, details, target_type, target_id,
                                               course_id, ip, prev_hash, hash)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """, createdAt, actorEmail, action, details, target.type(), target.id(), target.courseId(), ip,
                prevHash, hash);
    }

    /** The client of the HTTP request this thread is serving; null in background jobs. */
    private String currentRequestIp() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return null;
        }
        HttpServletRequest request = attributes.getRequest();
        ClientIpResolver resolver = ipResolver.getIfAvailable();
        return resolver != null ? resolver.resolve(request) : request.getRemoteAddr();
    }
}
