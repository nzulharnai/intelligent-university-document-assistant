package com.university.docassistant.entity;

/** US-17: how a syllabus section was found. */
public enum SyllabusDetection {
    /** By the dictionary of headings and synonyms (SyllabusKeywords), no AI. */
    KEYWORD,
    /** By the AI, with a quote that was checked to occur in the document's text. */
    AI
}
