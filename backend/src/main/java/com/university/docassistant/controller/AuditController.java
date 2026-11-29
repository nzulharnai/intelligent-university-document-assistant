package com.university.docassistant.controller;

import com.university.docassistant.dto.AuditDtos.AuditActionResponse;
import com.university.docassistant.dto.AuditDtos.AuditEntryResponse;
import com.university.docassistant.dto.AuditDtos.AuditVerifyResponse;
import com.university.docassistant.dto.PageResponse;
import com.university.docassistant.service.AuditJournalService;
import com.university.docassistant.service.AuditJournalService.AuditFilter;
import com.university.docassistant.service.AuditJournalService.CsvExport;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

/**
 * US-19: the journal of actions, for ADMIN (the dean's office) only. {@code from} and {@code to} are days
 * (yyyy-MM-dd, both inclusive), {@code actor} a part of the e-mail, {@code action} a code from /actions.
 */
@RestController
@RequestMapping("/api/v1/admin/audit")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AuditController {

    private final AuditJournalService journal;

    /** Newest first. */
    @GetMapping
    public PageResponse<AuditEntryResponse> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) Long courseId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @AuthenticationPrincipal UserDetails principal) {
        return journal.list(principal.getUsername(), new AuditFilter(from, to, actor, action, courseId), page, size);
    }

    @GetMapping("/verify")
    public AuditVerifyResponse verify(@AuthenticationPrincipal UserDetails principal) {
        return journal.verify(principal.getUsername());
    }

    @GetMapping("/actions")
    public List<AuditActionResponse> actions(@AuthenticationPrincipal UserDetails principal) {
        return journal.actions(principal.getUsername());
    }

    /** CSV for Excel (UTF-8 with BOM, ';'); the download is itself written to the journal as AUDIT_EXPORTED. */
    @GetMapping("/export")
    public ResponseEntity<StreamingResponseBody> export(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) Long courseId,
            @AuthenticationPrincipal UserDetails principal) {
        CsvExport export = journal.exportCsv(principal.getUsername(),
                new AuditFilter(from, to, actor, action, courseId));
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename("audit-" + LocalDate.now() + ".csv", StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(export::writeTo);
    }
}
