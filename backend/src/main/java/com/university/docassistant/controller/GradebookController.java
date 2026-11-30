package com.university.docassistant.controller;

import com.university.docassistant.dto.GradebookDtos.GradebookResponse;
import com.university.docassistant.service.GradebookService;
import com.university.docassistant.service.GradebookService.GradebookFile;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/** US-18: the course gradebook; for the course's teacher or ADMIN (decided in GradebookService). */
@RestController
@RequestMapping("/api/v1/courses/{courseId}")
@RequiredArgsConstructor
public class GradebookController {

    static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final GradebookService gradebookService;

    @GetMapping("/gradebook")
    public GradebookResponse gradebook(@PathVariable Long courseId, @AuthenticationPrincipal UserDetails principal) {
        return gradebookService.gradebook(courseId, principal.getUsername());
    }

    /** The same data as .xlsx; the download is written to the journal (GRADEBOOK_EXPORTED). */
    @GetMapping("/gradebook.xlsx")
    public ResponseEntity<byte[]> export(@PathVariable Long courseId, @AuthenticationPrincipal UserDetails principal) {
        GradebookFile file = gradebookService.export(courseId, principal.getUsername());
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition(file.fileName()))
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentLength(file.content().length)
                .body(file.content());
    }

    /** {@code attachment; filename="…"; filename*=UTF-8''…}: the Cyrillic name survives in every browser. */
    public static String contentDisposition(String fileName) {
        return ContentDisposition.attachment().filename(fileName, StandardCharsets.UTF_8).build().toString();
    }
}
