package com.university.docassistant.entity;

/** US-17: the outcome of a syllabus check. */
public enum SyllabusCheckStatus {
    /** All four sections were found. */
    COMPLETE,
    /** At least one section is not in the text (by keywords and, when the AI is on, by the AI). */
    INCOMPLETE,
    /**
     * Some sections could not be checked: the AI failed (rate limit, timeout, unusable answer) or the document has no
     * text. What the keywords found is kept; a later check can finish the job.
     */
    FAILED
}
