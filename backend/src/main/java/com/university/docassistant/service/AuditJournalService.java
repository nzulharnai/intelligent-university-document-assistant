package com.university.docassistant.service;

import com.university.docassistant.dto.AuditDtos.AuditActionResponse;
import com.university.docassistant.dto.AuditDtos.AuditEntryResponse;
import com.university.docassistant.dto.AuditDtos.AuditVerifyResponse;
import com.university.docassistant.dto.PageResponse;
import com.university.docassistant.entity.AuditLog;
import com.university.docassistant.entity.Course;
import com.university.docassistant.entity.User;
import com.university.docassistant.exception.ApiException;
import com.university.docassistant.exception.ErrorCodes;
import com.university.docassistant.repository.AuditLogRepository;
import com.university.docassistant.repository.CourseRepository;
import com.university.docassistant.security.AccessControlService;
import com.university.docassistant.util.LikePatterns;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * US-19: the journal of actions for the dean's office. Every method first checks the user is ADMIN through
 * AccessControlService (the controller's @PreAuthorize is the first line; this one also writes the refusal to the
 * journal). Reading never changes the journal; only the CSV export adds one entry, AUDIT_EXPORTED.
 */
@Service
@RequiredArgsConstructor
public class AuditJournalService {

    /** The filters of the journal page; any may be null. {@code from} and {@code to} are days, both inclusive. */
    public record AuditFilter(LocalDate from, LocalDate to, String actor, String action, Long courseId) {

        String describe() {
            List<String> parts = new ArrayList<>();
            if (from != null || to != null) {
                parts.add("period " + (from == null ? "…" : from) + " – " + (to == null ? "…" : to));
            }
            if (actor != null && !actor.isBlank()) {
                parts.add("user \"" + actor.strip() + "\"");
            }
            if (action != null && !action.isBlank()) {
                parts.add("action " + action);
            }
            if (courseId != null) {
                parts.add("course " + courseId);
            }
            return parts.isEmpty() ? "no filters" : String.join(", ", parts);
        }
    }

    public static final int MAX_PAGE_SIZE = 100;
    /** Rows of one CSV; the dean narrows the period for more. */
    public static final int MAX_EXPORT_ROWS = 100_000;
    private static final int BATCH = 1_000;
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");
    private static final DateTimeFormatter CSV_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss");
    /** Excel takes a UTF-8 file for one only with this mark at the start; without it Cyrillic comes out garbled. */
    private static final String BOM = "﻿";

    private final AuditLogRepository auditLogs;
    private final CourseRepository courses;
    private final AccessControlService access;
    private final AuditService auditService;
    private final JdbcTemplate jdbc;

    public PageResponse<AuditEntryResponse> list(String email, AuditFilter filter, int page, int size) {
        requireAdmin(email, "VIEW audit journal");
        Page<AuditLog> found = auditLogs.findAll(specification(filter),
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, MAX_PAGE_SIZE)), NEWEST_FIRST));
        Map<Long, String> titles = courseTitles(found.getContent());
        return PageResponse.of(found.map(entry -> toResponse(entry, titles)));
    }

    /** Every action code there is (known ones and any found in the journal), by Russian name. */
    public List<AuditActionResponse> actions(String email) {
        requireAdmin(email, "VIEW audit actions");
        Set<String> codes = new TreeSet<>(AuditActions.LABELS.keySet());
        codes.addAll(auditLogs.findDistinctActions());
        return codes.stream().map(code -> new AuditActionResponse(code, AuditActions.label(code)))
                .sorted((a, b) -> a.label().compareToIgnoreCase(b.label()))
                .toList();
    }

    /**
     * Walks the whole chain in id order: each entry's prev_hash must be the hash of the entry before it (64 zeros for
     * the first) and its hash must be what AuditHash computes from its fields. {@code checked}: the entries found
     * intact before the first that is not.
     */
    public AuditVerifyResponse verify(String email) {
        requireAdmin(email, "VERIFY audit journal");
        String expectedPrev = AuditHash.GENESIS;
        long lastId = 0;
        long checked = 0;
        while (true) {
            List<ChainRow> rows = jdbc.query("""
                            SELECT id, created_at, actor_email, action, details, target_type, target_id, prev_hash, hash
                            FROM audit_log WHERE id > ? ORDER BY id LIMIT ?
                            """,
                    (rs, i) -> new ChainRow(rs.getLong("id"), rs.getObject("created_at", LocalDateTime.class),
                            rs.getString("actor_email"), rs.getString("action"), rs.getString("details"),
                            rs.getString("target_type"), (Long) rs.getObject("target_id"),
                            rs.getString("prev_hash"), rs.getString("hash")),
                    lastId, BATCH);
            if (rows.isEmpty()) {
                return new AuditVerifyResponse(true, checked, null);
            }
            for (ChainRow row : rows) {
                String expectedHash = AuditHash.compute(expectedPrev, row.createdAt(), row.actorEmail(), row.action(),
                        row.details(), row.targetType(), row.targetId());
                if (!expectedPrev.equals(row.prevHash()) || !expectedHash.equals(row.hash())) {
                    return new AuditVerifyResponse(false, checked, row.id());
                }
                expectedPrev = row.hash();
                checked++;
            }
            lastId = rows.get(rows.size() - 1).id();
        }
    }

    /**
     * The filtered journal as CSV for Excel: UTF-8 with a BOM, ';' between fields, newest first, at most
     * {@value #MAX_EXPORT_ROWS} rows. Checked and written to the journal (AUDIT_EXPORTED) here, before any byte is
     * sent, so a refusal is a plain 403; the returned export then streams the rows.
     */
    public CsvExport exportCsv(String email, AuditFilter filter) {
        requireAdmin(email, "EXPORT audit journal");
        Specification<AuditLog> filtered = specification(filter);
        auditService.record(email, AuditService.AUDIT_EXPORTED, "CSV, " + filter.describe(),
                new AuditTarget(AuditTarget.AUDIT_LOG, null, filter.courseId()));
        // A fixed snapshot: entries written while the file is streamed would shift the pages (newest first).
        Long maxId = jdbc.queryForObject("SELECT COALESCE(MAX(id), 0) FROM audit_log", Long.class);
        Specification<AuditLog> specification = filtered
                .and((root, query, cb) -> cb.lessThanOrEqualTo(root.get("id"), maxId));
        return out -> writeCsv(specification, out);
    }

    /** Writes the prepared export to the response. */
    @FunctionalInterface
    public interface CsvExport {
        void writeTo(OutputStream out);
    }

    private void writeCsv(Specification<AuditLog> specification, OutputStream out) {
        try {
            Writer writer = new OutputStreamWriter(out, StandardCharsets.UTF_8);
            writer.write(BOM);
            writeLine(writer, List.of("ID", "Время", "Пользователь", "Действие", "Код действия", "Объект", "ID курса",
                    "Курс", "IP", "Подробности", "Хеш"));
            int written = 0;
            for (int page = 0; written < MAX_EXPORT_ROWS; page++) {
                Page<AuditLog> batch = auditLogs.findAll(specification, PageRequest.of(page, BATCH, NEWEST_FIRST));
                Map<Long, String> titles = courseTitles(batch.getContent());
                for (AuditLog entry : batch.getContent()) {
                    if (written++ == MAX_EXPORT_ROWS) {
                        break;
                    }
                    writeLine(writer, java.util.Arrays.asList(String.valueOf(entry.getId()),
                            CSV_TIME.format(entry.getCreatedAt()), entry.getActorEmail(),
                            AuditActions.label(entry.getAction()), entry.getAction(),
                            AuditActions.target(entry.getTargetType(), entry.getTargetId()),
                            entry.getCourseId() == null ? null : String.valueOf(entry.getCourseId()),
                            courseTitle(titles, entry), entry.getIp(), entry.getDetails(), entry.getHash()));
                }
                if (batch.isLast()) {
                    break;
                }
            }
            writer.flush();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** One CSV line ending in CRLF, as Excel writes them. */
    static void writeLine(Writer writer, List<String> fields) throws IOException {
        writer.write(fields.stream().map(AuditJournalService::csvField).collect(Collectors.joining(";")));
        writer.write("\r\n");
    }

    /**
     * Quoted when it holds ';', '"' or a line break (quotes doubled). A text starting with = + - @ or a tab is
     * prefixed with ' so Excel shows it instead of running it as a formula: file names and details come from users.
     */
    static String csvField(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        String text = "=+-@\t\r".indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
        if (text.contains(";") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    private Specification<AuditLog> specification(AuditFilter filter) {
        if (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
            throw ApiException.badRequest(ErrorCodes.INVALID_PARAMETER, "Начало периода позже его конца");
        }
        String action = filter.action() == null || filter.action().isBlank() ? null : filter.action().strip();
        return AuditLogRepository.filter(
                filter.from() == null ? null : filter.from().atStartOfDay(),
                filter.to() == null ? null : filter.to().plusDays(1).atStartOfDay(),
                LikePatterns.contains(filter.actor()), action, filter.courseId());
    }

    private Map<Long, String> courseTitles(Collection<AuditLog> entries) {
        Set<Long> ids = entries.stream().map(AuditLog::getCourseId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        return courses.findAllById(ids).stream().collect(Collectors.toMap(Course::getId, Course::getTitle,
                (a, b) -> a));
    }

    /** Null for an entry without a course or with a deleted one; {@code titles} may be immutable (no get(null)). */
    private static String courseTitle(Map<Long, String> titles, AuditLog entry) {
        return entry.getCourseId() == null ? null : titles.get(entry.getCourseId());
    }

    private static AuditEntryResponse toResponse(AuditLog entry, Map<Long, String> titles) {
        return new AuditEntryResponse(entry.getId(), entry.getCreatedAt(), entry.getActorEmail(), entry.getAction(),
                AuditActions.label(entry.getAction()), entry.getTargetType(), entry.getTargetId(),
                AuditActions.target(entry.getTargetType(), entry.getTargetId()), entry.getCourseId(),
                courseTitle(titles, entry), entry.getIp(), entry.getDetails());
    }

    private void requireAdmin(String email, String attempt) {
        User user = access.currentUser(email);
        access.requireSystemAdmin(user, attempt);
    }

    private record ChainRow(long id, LocalDateTime createdAt, String actorEmail, String action, String details,
                            String targetType, Long targetId, String prevHash, String hash) {
    }
}
