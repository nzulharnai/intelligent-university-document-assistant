package com.university.docassistant.dto;

import com.university.docassistant.entity.SyllabusCheckStatus;
import com.university.docassistant.entity.SyllabusDetection;
import com.university.docassistant.entity.SyllabusSection;

import java.time.LocalDateTime;
import java.util.List;

/** US-17: the completeness check of a syllabus. */
public final class SyllabusCheckDtos {

    private SyllabusCheckDtos() {
    }

    /**
     * One required section: {@code title} its name, {@code hint} what to add when it is missing; {@code quote}
     * (from the text with personal data hidden), {@code chunkIndex}, {@code page} and {@code method} only when found.
     */
    public record SectionResponse(SyllabusSection section, String title, boolean found, String quote,
                                  Integer chunkIndex, Integer page, SyllabusDetection method, String hint) {
    }

    /**
     * The latest check of the document; {@code status} and {@code checkedAt} are null when it was never checked
     * (all sections then come as not found). {@code message} says why a check is FAILED or keyword-only;
     * {@code reused}: a re-check found the text unchanged and returned the stored result without a new check.
     */
    public record SyllabusCheckResponse(Long documentId, Long courseId, SyllabusCheckStatus status,
                                        LocalDateTime checkedAt, String message, boolean reused,
                                        List<SectionResponse> sections) {
    }

    /**
     * One syllabus of the dean's office summary; {@code status} null when not checked yet, {@code missing} the
     * titles of the sections that were not found.
     */
    public record SyllabusSummaryRow(Long documentId, String documentName, LocalDateTime uploadedAt, Long courseId,
                                     String courseCode, String courseTitle, String teacherName, String teacherEmail,
                                     SyllabusCheckStatus status, List<SyllabusSection> missingSections,
                                     List<String> missing, String message, LocalDateTime checkedAt) {
    }
}
