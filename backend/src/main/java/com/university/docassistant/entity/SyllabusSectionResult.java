package com.university.docassistant.entity;

/**
 * US-17: one section of a syllabus check, stored in syllabus_checks.sections (JSON). {@code quote} (at most
 * {@value #MAX_QUOTE_LENGTH} characters) is text of the masked copy of the document, so it never holds personal data;
 * {@code chunkIndex} is the document_chunks row it was found in, {@code page} the page when the format has pages
 * (null for now: chunks carry no page numbers). All but {@code section} and {@code found} are null when not found.
 */
public record SyllabusSectionResult(SyllabusSection section, boolean found, String quote, Integer chunkIndex,
                                    Integer page, SyllabusDetection method) {

    public static final int MAX_QUOTE_LENGTH = 300;

    public static SyllabusSectionResult missing(SyllabusSection section) {
        return new SyllabusSectionResult(section, false, null, null, null, null);
    }

    public static SyllabusSectionResult found(SyllabusSection section, String quote, Integer chunkIndex,
                                              SyllabusDetection method) {
        return new SyllabusSectionResult(section, true, shorten(quote), chunkIndex, null, method);
    }

    /** One line, at most MAX_QUOTE_LENGTH characters, cut at a word with "…" when longer. */
    static String shorten(String quote) {
        if (quote == null) {
            return null;
        }
        String line = quote.replaceAll("\s+", " ").strip();
        if (line.length() <= MAX_QUOTE_LENGTH) {
            return line;
        }
        String cut = line.substring(0, MAX_QUOTE_LENGTH - 1);
        int space = cut.lastIndexOf(' ');
        return (space > MAX_QUOTE_LENGTH / 2 ? cut.substring(0, space) : cut).stripTrailing() + "…";
    }
}
