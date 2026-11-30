package com.university.docassistant.service;

import com.university.docassistant.service.IcsWriter.IcsEvent;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** US-21: the hand-written iCalendar of {@link IcsWriter}, checked against RFC 5545 line by line. */
class IcsWriterTest {

    private static final ZoneId ALMATY = ZoneId.of("Asia/Almaty");
    private static final Instant STAMP = Instant.parse("2026-11-30T09:05:00Z");

    @Test
    void escapesBackslashSemicolonCommaAndEveryLineBreak() {
        assertThat(IcsWriter.escape("a\\b;c,d\ne\r\nf\rg")).isEqualTo("a\\\\b\\;c\\,d\\ne\\nf\\ng");
        assertThat(IcsWriter.escape("Лаб. 1: «ООП»")).as("colons and quotes stay").isEqualTo("Лаб. 1: «ООП»");
        assertThat(IcsWriter.escape("bell\u0007")).as("control characters dropped").isEqualTo("bell");
        assertThat(IcsWriter.escape(null)).isEmpty();
    }

    @Test
    void foldsLongLinesAtSeventyFiveOctetsWithoutSplittingCharacters() {
        String ascii = "SUMMARY:" + "x".repeat(200);
        assertFolded(ascii);
        assertThat(unfold(IcsWriter.fold(ascii))).isEqualTo(ascii);

        // Cyrillic is 2 octets per letter, emoji 4 (a surrogate pair): neither may be cut in half.
        String cyrillic = "DESCRIPTION:" + "Практическая работа по базам данных 😀 ".repeat(8);
        String folded = IcsWriter.fold(cyrillic);
        assertFolded(cyrillic);
        assertThat(unfold(folded)).isEqualTo(cyrillic);
        for (String line : folded.split("\r\n")) {
            assertThat(new String(line.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8)).isEqualTo(line);
            assertThat(line).doesNotContain("�");
            assertThat(Character.isHighSurrogate(line.charAt(line.length() - 1))).isFalse();
        }

        String exact = "X".repeat(75);
        assertThat(IcsWriter.fold(exact)).as("75 octets fit on one line").isEqualTo(exact);
        assertThat(IcsWriter.fold(exact + "Y")).isEqualTo(exact + "\r\n Y");
    }

    @Test
    void writesACalendarWithUtcTimesStableUidsAlarmAndCrlf() {
        Instant deadline = LocalDateTime.of(2026, 12, 15, 23, 59).atZone(ALMATY).toInstant();
        IcsEvent event = new IcsEvent(CalendarService.uid(42L), deadline.minus(CalendarService.EVENT_LENGTH), deadline,
                CalendarService.summary("CSS 305", "Веб-разработка", "Лаб 3; часть 1, 2"),
                "Курс: Веб-разработка\nОткрыть задание: http://localhost:5173/courses/7?tab=assignments",
                "http://localhost:5173/courses/7?tab=assignments");

        String ics = IcsWriter.write(CalendarService.CALENDAR_NAME, "Asia/Almaty", STAMP, List.of(event));

        assertThat(ics).startsWith("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:").endsWith("END:VCALENDAR\r\n");
        assertThat(ics.replace("\r\n", "")).as("no bare LF or CR").doesNotContain("\n").doesNotContain("\r");
        List<String> lines = Arrays.asList(unfold(ics).split("\r\n"));
        assertThat(lines).contains(
                "X-WR-CALNAME:UniDocs — дедлайны",
                "X-WR-TIMEZONE:Asia/Almaty",
                "UID:assignment-42@unidocs",
                "DTSTAMP:20261130T090500Z",
                // 23:59 in Almaty (UTC+5) is 18:59 UTC; the event ends at the deadline.
                "DTSTART:20261215T182900Z",
                "DTEND:20261215T185900Z",
                "SUMMARY:CSS 305: Лаб 3\\; часть 1\\, 2",
                "DESCRIPTION:Курс: Веб-разработка\\nОткрыть задание: http://localhost:5173/courses/7?tab=assignments",
                "BEGIN:VALARM", "ACTION:DISPLAY", "TRIGGER;RELATED=END:-P1D", "END:VALARM");
        assertThat(lines).filteredOn(line -> line.startsWith("BEGIN:")).hasSize(3);
        assertThat(lines).filteredOn(line -> line.startsWith("END:")).hasSize(3);
        for (String line : ics.split("\r\n")) {
            assertThat(line.getBytes(StandardCharsets.UTF_8).length).as(line).isLessThanOrEqualTo(75);
        }

        String again = IcsWriter.write(CalendarService.CALENDAR_NAME, "Asia/Almaty", STAMP.plusSeconds(3600),
                List.of(event));
        assertThat(again).as("same UID on every export, so a re-import updates the event")
                .contains("UID:assignment-42@unidocs");
    }

    @Test
    void summaryFallsBackToTheCourseTitleWithoutACode() {
        assertThat(CalendarService.summary(null, "Алгебра", "Контрольная")).isEqualTo("Алгебра: Контрольная");
        assertThat(CalendarService.summary("  MATH 101 ", "Алгебра", "КР")).isEqualTo("MATH 101: КР");
    }

    @Test
    void anEmptyCalendarIsStillValid() {
        String ics = IcsWriter.write("UniDocs — дедлайны", "Asia/Almaty", STAMP, List.of());
        assertThat(ics).contains("BEGIN:VCALENDAR\r\n").contains("END:VCALENDAR\r\n").doesNotContain("VEVENT");
    }

    private static void assertFolded(String line) {
        String folded = IcsWriter.fold(line);
        String[] parts = folded.split("\r\n");
        assertThat(parts.length).isGreaterThan(1);
        for (int i = 0; i < parts.length; i++) {
            assertThat(parts[i].getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(75);
            if (i > 0) {
                assertThat(parts[i]).startsWith(" ");
            }
        }
    }

    /** RFC 5545 unfolding: CRLF followed by one space or tab is removed. */
    private static String unfold(String text) {
        return text.replaceAll("\r\n[ \t]", "");
    }
}
