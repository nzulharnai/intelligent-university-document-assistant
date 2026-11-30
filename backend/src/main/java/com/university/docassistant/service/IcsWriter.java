package com.university.docassistant.service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * US-21: an iCalendar (RFC 5545) file, written by hand: VCALENDAR with PRODID and the X-WR-* names calendar apps
 * show, one VEVENT per event with a stable UID (a re-import updates the event instead of adding a copy), times in UTC
 * ("Z"), a 1-day VALARM. TEXT values are escaped (backslash, ";", ",", line breaks), lines longer than 75 octets are
 * folded without splitting a UTF-8 character, every line ends with CRLF.
 */
public final class IcsWriter {

    static final String CRLF = "\r\n";
    static final int MAX_LINE_OCTETS = 75;
    static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    public static final String PRODID = "-//UniDocs//Deadline Calendar 1.0//RU";

    private IcsWriter() {
    }

    /** One deadline; {@code url} may be null. */
    public record IcsEvent(String uid, Instant start, Instant end, String summary, String description, String url) {
    }

    public static String write(String calendarName, String timeZone, Instant stamp, List<IcsEvent> events) {
        StringBuilder out = new StringBuilder(256 + events.size() * 400);
        line(out, "BEGIN:VCALENDAR");
        line(out, "VERSION:2.0");
        line(out, "PRODID:" + PRODID);
        line(out, "CALSCALE:GREGORIAN");
        line(out, "METHOD:PUBLISH");
        line(out, "X-WR-CALNAME:" + escape(calendarName));
        line(out, "X-WR-TIMEZONE:" + timeZone);
        // Subscribed calendars: ask clients to refresh hourly (Google decides on its own, usually every few hours).
        line(out, "REFRESH-INTERVAL;VALUE=DURATION:PT1H");
        line(out, "X-PUBLISHED-TTL:PT1H");
        String dtstamp = UTC.format(stamp);
        for (IcsEvent event : events) {
            line(out, "BEGIN:VEVENT");
            line(out, "UID:" + event.uid());
            line(out, "DTSTAMP:" + dtstamp);
            line(out, "DTSTART:" + UTC.format(event.start()));
            line(out, "DTEND:" + UTC.format(event.end()));
            line(out, "SUMMARY:" + escape(event.summary()));
            if (event.description() != null) {
                line(out, "DESCRIPTION:" + escape(event.description()));
            }
            if (event.url() != null) {
                line(out, "URL;VALUE=URI:" + event.url());
            }
            line(out, "TRANSP:TRANSPARENT");
            line(out, "BEGIN:VALARM");
            line(out, "ACTION:DISPLAY");
            line(out, "DESCRIPTION:" + escape(event.summary()));
            // A day before the end: the event ends at the deadline.
            line(out, "TRIGGER;RELATED=END:-P1D");
            line(out, "END:VALARM");
            line(out, "END:VEVENT");
        }
        line(out, "END:VCALENDAR");
        return out.toString();
    }

    /** RFC 5545 3.3.11 TEXT: "\" -> "\\", ";" -> "\;", "," -> "\,", any line break -> "\n". */
    static String escape(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(text.length() + 8);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '\\' -> out.append("\\\\");
                case ';' -> out.append("\\;");
                case ',' -> out.append("\\,");
                case '\r' -> {
                    out.append("\\n");
                    if (i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                        i++;
                    }
                }
                case '\n' -> out.append("\\n");
                default -> {
                    // Other control characters are not allowed in a content line.
                    if (c >= 0x20 || c == '\t') {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }

    /**
     * RFC 5545 3.1: a content line of more than 75 octets is split into lines of at most 75 octets (CRLF included
     * separately), each continuation starting with one space, which counts towards its 75. Never inside a UTF-8
     * character (a surrogate pair stays whole too).
     */
    static String fold(String line) {
        byte[] bytes = line.getBytes(StandardCharsets.UTF_8);
        if (bytes.length <= MAX_LINE_OCTETS) {
            return line;
        }
        StringBuilder out = new StringBuilder(line.length() + line.length() / 70 * 3);
        int octets = 0;
        int limit = MAX_LINE_OCTETS;
        for (int i = 0; i < line.length(); ) {
            int codePoint = line.codePointAt(i);
            int chars = Character.charCount(codePoint);
            int size = utf8Length(codePoint);
            if (octets + size > limit) {
                out.append(CRLF).append(' ');
                octets = 0;
                limit = MAX_LINE_OCTETS - 1;   // The leading space.
            }
            out.append(line, i, i + chars);
            octets += size;
            i += chars;
        }
        return out.toString();
    }

    private static int utf8Length(int codePoint) {
        if (codePoint < 0x80) {
            return 1;
        }
        if (codePoint < 0x800) {
            return 2;
        }
        return codePoint < 0x10000 ? 3 : 4;
    }

    private static void line(StringBuilder out, String content) {
        out.append(fold(content)).append(CRLF);
    }
}
