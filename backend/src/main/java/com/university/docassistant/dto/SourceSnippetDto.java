package com.university.docassistant.dto;

import java.time.LocalDateTime;

/**
 * A fragment of a document the answer is based on. {@code fragment} is the number the answer cites as [n].
 * Fragments are cut from the masked copy of the text, so the offsets (end exclusive) point into the masked text:
 * GET /api/v1/documents/{id}/text?masked=true, which is also what a student gets without the parameter.
 * {@code courseId} and {@code courseTitle} are null for a legacy document without a course.
 * <p>
 * Checkable sources: {@code quote} is the word-for-word quote the model gave for this fragment (null when it gave
 * none); {@code quoteVerified} says the server found it in the fragment's text (ignoring case and extra whitespace),
 * and then {@code quoteStart} / {@code quoteEnd} are its place in the masked text, like the fragment's offsets.
 * {@code weekNumber} is the document's course week (null without one), {@code uploadedAt} its upload time.
 */
public record SourceSnippetDto(
        int fragment,
        Long documentId,
        String documentName,
        Long courseId,
        String courseTitle,
        int chunkIndex,
        int startOffset,
        int endOffset,
        String text,
        Integer weekNumber,
        LocalDateTime uploadedAt,
        String quote,
        boolean quoteVerified,
        Integer quoteStart,
        Integer quoteEnd
) {
    /** A source without document details or a quote (answers saved before quotes existed read like this). */
    public SourceSnippetDto(int fragment, Long documentId, String documentName, Long courseId, String courseTitle,
                            int chunkIndex, int startOffset, int endOffset, String text) {
        this(fragment, documentId, documentName, courseId, courseTitle, chunkIndex, startOffset, endOffset, text,
                null, null, null, false, null, null);
    }
}
