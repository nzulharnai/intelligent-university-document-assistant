package com.university.docassistant.service;

import com.university.docassistant.entity.SyllabusSection;
import com.university.docassistant.service.SyllabusKeywords.Passage;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * US-17 acceptance on the real demo files: each syllabus of demo-data goes through the same text extraction (Tika) and
 * chunking as an upload, then the keyword step. INF210 and MAT101 are complete; CSS305 lacks contacts, grading
 * policy and literature, so the AI step decides only those three.
 */
class SyllabusDemoDataTest {

    private static final Path DEMO = Path.of("..", "demo-data");
    private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    private final DocumentParserService parser = new DocumentParserService();
    private final DocumentChunker chunker = new DocumentChunker();

    private List<SyllabusSection> missingIn(String folder, String file) throws IOException {
        String text;
        try (InputStream in = Files.newInputStream(DEMO.resolve(folder).resolve(file))) {
            text = parser.extractText(in, file, DOCX).text();
        }
        List<Passage> chunks = chunker.split(text).stream()
                .map(chunk -> new Passage(chunk.index(), chunk.content())).toList();
        return Arrays.stream(SyllabusSection.values())
                .filter(section -> SyllabusKeywords.find(section, chunks).isEmpty()).toList();
    }

    @Test
    void inf210IsComplete() throws IOException {
        assertThat(missingIn("INF210 Базы данных", "Силлабус INF210 Базы данных.docx")).isEmpty();
    }

    @Test
    void mat101IsComplete() throws IOException {
        assertThat(missingIn("MAT101 Математический анализ", "Силлабус MAT101 Математический анализ.docx")).isEmpty();
    }

    @Test
    void css305LacksContactsGradingAndLiterature() throws IOException {
        assertThat(missingIn("CSS305 Веб-разработка", "Силлабус CSS305 Веб-разработка.docx"))
                .containsExactly(SyllabusSection.CONTACTS, SyllabusSection.GRADING, SyllabusSection.LITERATURE);
    }
}
