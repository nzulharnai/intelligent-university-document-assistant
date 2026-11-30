package com.university.docassistant.controller;

import com.university.docassistant.dto.SyllabusCheckDtos.SyllabusCheckResponse;
import com.university.docassistant.dto.SyllabusCheckDtos.SyllabusSummaryRow;
import com.university.docassistant.service.SyllabusCheckService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * US-17: the completeness check of a syllabus. Two lines of defence, like the journal: the role here (a STUDENT gets
 * 403 before anything is read), and SyllabusCheckService, which allows only the course's own teacher or ADMIN.
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class SyllabusCheckController {

    private final SyllabusCheckService syllabusCheckService;

    /** The latest check; {@code status} null when the syllabus was never checked. 409 for a non-syllabus. */
    @GetMapping("/documents/{id}/syllabus-check")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public SyllabusCheckResponse get(@PathVariable Long id, @AuthenticationPrincipal UserDetails principal) {
        return syllabusCheckService.get(id, principal.getUsername());
    }

    /** Checks again now; an unchanged text gives the stored result ({@code reused}) without calling the AI. */
    @PostMapping("/documents/{id}/syllabus-check")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public SyllabusCheckResponse recheck(@PathVariable Long id, @AuthenticationPrincipal UserDetails principal) {
        return syllabusCheckService.recheck(id, principal.getUsername());
    }

    /** The dean's office summary of all syllabi; {@code onlyIncomplete} hides the complete ones. */
    @GetMapping("/admin/syllabi")
    @PreAuthorize("hasRole('ADMIN')")
    public List<SyllabusSummaryRow> summary(@RequestParam(defaultValue = "false") boolean onlyIncomplete,
                                            @RequestParam(required = false) Long courseId,
                                            @AuthenticationPrincipal UserDetails principal) {
        return syllabusCheckService.summary(principal.getUsername(), onlyIncomplete, courseId);
    }
}
