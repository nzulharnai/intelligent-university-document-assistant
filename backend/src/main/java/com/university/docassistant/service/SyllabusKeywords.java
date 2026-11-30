package com.university.docassistant.service;

import com.university.docassistant.entity.SyllabusSection;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * US-17, step 1 of the syllabus check: the one dictionary of headings and synonyms of the four required sections, in
 * Russian, Kazakh and English, and the search with it. No AI. Text is compared lower-cased, with ё read as е; words
 * are matched from their start, so a stem ("литератур") covers its forms.
 * <p>
 * Each section is found, line by line (a line is a paragraph of the extracted text), by:
 * <ul>
 *   <li>a <b>heading</b>: a phrase that names the section by itself («Политика оценивания», «Әдебиет», «Office hours»);</li>
 *   <li>or <b>clues</b>: words that only together say it, in one line; at least one <i>anchor</i> clue and one more
 *       clue. «Email: …, консультации: вторник» are contacts; «Лабораторные работы — 35%, экзамен — 40%» is a grading
 *       policy. A single word is not enough: «Максимальный балл: 20» under an assignment is not a grading policy, so
 *       a points value alone never counts;</li>
 *   <li>or <b>repeated markers</b>: a marker found in at least {@value #MIN_REPEATED_LINES} lines of the document.
 *       «Неделя 1. …», «Неделя 2. …» are a plan by weeks; one «Неделя 7 — рубежный контроль» is not.</li>
 * </ul>
 * Changing the dictionary must change {@link #VERSION}: a syllabus checked with the old one is then checked again.
 */
public final class SyllabusKeywords {

    /** Part of every check's fingerprint (SyllabusCheckService): a new dictionary makes old results stale. */
    public static final String VERSION = "kw-1";

    static final int MIN_REPEATED_LINES = 2;
    /** A line shorter than this is taken for a heading: the quote then goes on with the lines below it. */
    private static final int HEADING_LENGTH = 80;
    private static final int QUOTE_TARGET_LENGTH = 160;

    /** Starts a word: no letter or digit right before. */
    private static final String W = "(?<![\\p{L}\\p{N}])";

    /** A piece of text to search: its document_chunks index (null when the text is not from a chunk) and content. */
    public record Passage(Integer chunkIndex, String text) {
    }

    /** Where a section was found and the text around it (lines of the original passage, not yet shortened). */
    public record Hit(Integer chunkIndex, String quote) {
    }

    private record Rules(List<Pattern> headings, List<Pattern> anchors, List<Pattern> clues, List<Pattern> repeated) {
    }

    private static final Map<SyllabusSection, Rules> RULES = new EnumMap<>(SyllabusSection.class);

    static {
        RULES.put(SyllabusSection.CONTACTS, new Rules(
                patterns(
                        W + "контакт",                                   // контакты, контактная информация
                        W + "байланыс",                                  // kk: байланыс ақпараты
                        W + "contact",                                   // contacts, contact information
                        W + "office\\s+hours",
                        W + "офис[-\\s]?час",                            // офис-часы
                        W + "час\\w*\\s+(консультаци|при[её]ма)",         // часы консультаций / приёма
                        W + "кеңес\\s+беру"),                            // kk: кеңес беру уақыты (consultations)
                patterns(                                                // a way to reach the teacher
                        W + "e-?mail", W + "почт", W + "телефон", W + "тел\\.", W + "phone",
                        "[\\p{L}\\p{N}._%+-]+@[\\p{L}\\p{N}-]+\\.\\p{L}"),
                patterns(
                        W + "преподавател", W + "оқытушы", W + "instructor", W + "lecturer", W + "teacher",
                        W + "консультаци", W + "аудитори", W + "кабинет", W + "room\\b"),
                List.of()));
        RULES.put(SyllabusSection.GRADING, new Rules(
                patterns(
                        W + "оценивани",                                 // политика / критерии оценивания
                        W + "(критери|систем|политик|шкал)\\w*\\s+оцен",   // критерии оценки, система оценок
                        W + "итогов\\w*\\s+(оценк|балл)",                 // итоговая оценка, итоговый балл
                        W + "(распределени|сумм)\\w*\\s+баллов",           // распределение баллов
                        W + "баллы\\s+(распределя|начисля|выставля)",
                        W + "балльно-рейтинг",
                        W + "рейтинг\\w*\\s+(систем|оцен)",
                        W + "бағалау",                                   // kk: бағалау саясаты
                        W + "бағалан",
                        W + "grading", W + "grades?\\s+(policy|breakdown|distribution)",
                        W + "assessment\\s+(policy|criteria|breakdown|scheme)", W + "marking\\s+scheme"),
                patterns("\\d\\s*%"),                                    // a share of the final grade
                patterns(                                                // kinds of graded work
                        W + "лаборатор", W + "экзамен", W + "рубежн", W + "контрольн", W + "домашн", W + "проект",
                        W + "посещаем", W + "тест", W + "емтихан", W + "тапсырма", W + "қатысу", W + "exam",
                        W + "midterm", W + "final", W + "quiz", W + "homework", W + "attendance", W + "project",
                        W + "lab"),
                List.of()));
        RULES.put(SyllabusSection.SCHEDULE, new Rules(
                patterns(
                        W + "календарн\\w*(\\s*-\\s*тематическ\\w*)?\\s+план",
                        W + "тематическ\\w*\\s+план",
                        W + "по\\s+неделям",
                        W + "понедельн\\w*\\s+план",
                        W + "күнтізбелік",                               // kk: күнтізбелік-тақырыптық жоспар
                        W + "апталар\\s+бойынша",                        // kk: by weeks
                        W + "weekly\\s+(schedule|plan|outline)",
                        W + "course\\s+(schedule|calendar|outline)",
                        W + "week[-\\s]+by[-\\s]+week"),
                List.of(), List.of(),
                patterns(                                                // numbered weeks
                        W + "недел[яиюе]\\s*№?\\s*\\d",                  // Неделя 1, недели 3-4
                        W + "\\d+\\s*[-–]?\\s*(я\\s+)?недел",              // 1-я неделя, 2 неделя
                        W + "апта\\s*№?\\s*\\d",                         // kk: апта 1
                        W + "\\d+\\s*[-–]?\\s*(ші|шы|інші|ыншы)?\\s*апта",  // kk: 1-апта, 2-ші апта
                        W + "week\\s*#?\\s*\\d")));
        RULES.put(SyllabusSection.LITERATURE, new Rules(
                patterns(
                        W + "литератур",                                 // литература, список литературы
                        W + "список\\s+(источников|рекомендуем)",
                        W + "рекомендуем\\w*\\s+(источник|учебник|чтени)",
                        W + "основн\\w*\\s+учебник",
                        W + "әдебиет",                                   // kk: әдебиеттер тізімі
                        W + "оқулық",
                        W + "references\\b", W + "reading\\s+list", W + "bibliograph",
                        W + "textbooks?\\b", W + "(required|recommended|further)\\s+readings?",
                        W + "isbn"),
                List.of(), List.of(), List.of()));
    }

    private SyllabusKeywords() {
    }

    /** Where {@code section} first appears in the passages (in their order), or empty. */
    public static Optional<Hit> find(SyllabusSection section, List<Passage> passages) {
        Rules rules = RULES.get(section);
        Hit firstRepeated = null;
        Set<String> repeatedLines = new HashSet<>();
        for (Passage passage : passages) {
            if (passage.text() == null) {
                continue;
            }
            String[] lines = passage.text().split("\\R");
            for (int i = 0; i < lines.length; i++) {
                String line = normalize(lines[i]);
                if (line.isBlank()) {
                    continue;
                }
                if (matchesAny(rules.headings(), line) || matchesClues(rules, line)) {
                    return Optional.of(new Hit(passage.chunkIndex(), quoteFrom(lines, i)));
                }
                if (matchesAny(rules.repeated(), line)) {
                    // Chunks overlap: the same line seen twice counts once.
                    repeatedLines.add(line.strip());
                    if (firstRepeated == null) {
                        firstRepeated = new Hit(passage.chunkIndex(), quoteFrom(lines, i));
                    }
                }
            }
        }
        return repeatedLines.size() >= MIN_REPEATED_LINES ? Optional.of(firstRepeated) : Optional.empty();
    }

    /** Lower case, ё as е, runs of whitespace as one space: how the dictionary and the AI quotes are compared. */
    public static String normalize(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).replace('ё', 'е').replaceAll("\\s+", " ");
    }

    private static boolean matchesClues(Rules rules, String line) {
        if (rules.anchors().isEmpty()) {
            return false;
        }
        int anchors = count(rules.anchors(), line);
        return anchors >= 1 && anchors + count(rules.clues(), line) >= 2;
    }

    private static int count(List<Pattern> patterns, String line) {
        int matched = 0;
        for (Pattern pattern : patterns) {
            if (pattern.matcher(line).find()) {
                matched++;
            }
        }
        return matched;
    }

    private static boolean matchesAny(List<Pattern> patterns, String line) {
        for (Pattern pattern : patterns) {
            Matcher matcher = pattern.matcher(line);
            if (matcher.find()) {
                return true;
            }
        }
        return false;
    }

    /** The line, and when it is a short heading also the lines below it, up to about QUOTE_TARGET_LENGTH. */
    private static String quoteFrom(String[] lines, int index) {
        StringBuilder quote = new StringBuilder(lines[index].strip());
        if (quote.length() < HEADING_LENGTH) {
            for (int next = index + 1; next < lines.length && quote.length() < QUOTE_TARGET_LENGTH; next++) {
                String line = lines[next].strip();
                if (!line.isEmpty()) {
                    quote.append(quote.isEmpty() ? "" : " ").append(line);
                }
            }
        }
        return quote.toString();
    }

    private static List<Pattern> patterns(String... regexes) {
        List<Pattern> patterns = new ArrayList<>(regexes.length);
        for (String regex : regexes) {
            patterns.add(Pattern.compile(regex, Pattern.UNICODE_CHARACTER_CLASS | Pattern.CASE_INSENSITIVE));
        }
        return List.copyOf(patterns);
    }
}
