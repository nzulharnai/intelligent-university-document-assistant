package com.university.docassistant.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;

/** The hash of one journal entry (US-19), computed independently here from its documented canonical form. */
class AuditHashTest {

    private static final LocalDateTime AT = LocalDateTime.of(2026, 11, 29, 16, 5, 7, 123_456_000);

    @Test
    void theGenesisIsSixtyFourZeros() {
        assertThat(AuditHash.GENESIS).hasSize(64).matches("0+");
    }

    @Test
    void theHashIsSha256OfTheLengthPrefixedFieldsInOrder() throws Exception {
        String canonical = "64:" + AuditHash.GENESIS
                + "26:2026-11-29T16:05:07.123456"
                + "11:dean@uni.kz"
                + "9:GRADE_SET"
                + "14:Task 7: 8 -> 9"
                + "4:TASK"
                + "1:7";
        String expected = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(canonical.getBytes(StandardCharsets.UTF_8)));

        String hash = AuditHash.compute(AuditHash.GENESIS, AT, "dean@uni.kz", "GRADE_SET", "Task 7: 8 -> 9", "TASK", 7L);

        assertThat(hash).isEqualTo(expected).hasSize(64).matches("[0-9a-f]+");
    }

    @Test
    void missingValuesAreEmptyTextAndCyrillicIsUtf8() throws Exception {
        String canonical = "64:" + AuditHash.GENESIS + "26:2026-11-29T16:05:07.123456" + "0:" + "17:ASSIGNMENT_CLOSED"
                + "6:Срок 1" + "0:" + "0:";
        String expected = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(canonical.getBytes(StandardCharsets.UTF_8)));

        assertThat(AuditHash.compute(AuditHash.GENESIS, AT, null, "ASSIGNMENT_CLOSED", "Срок 1", null, null))
                .isEqualTo(expected);
    }

    @Test
    void everyFieldAndThePreviousHashChangeIt() {
        String base = AuditHash.compute(AuditHash.GENESIS, AT, "a@uni.kz", "X", "d", "TASK", 1L);

        assertThat(AuditHash.compute("1".repeat(64), AT, "a@uni.kz", "X", "d", "TASK", 1L)).isNotEqualTo(base);
        assertThat(AuditHash.compute(AuditHash.GENESIS, AT.plusNanos(1_000), "a@uni.kz", "X", "d", "TASK", 1L))
                .isNotEqualTo(base);
        assertThat(AuditHash.compute(AuditHash.GENESIS, AT, "b@uni.kz", "X", "d", "TASK", 1L)).isNotEqualTo(base);
        assertThat(AuditHash.compute(AuditHash.GENESIS, AT, "a@uni.kz", "Y", "d", "TASK", 1L)).isNotEqualTo(base);
        assertThat(AuditHash.compute(AuditHash.GENESIS, AT, "a@uni.kz", "X", "e", "TASK", 1L)).isNotEqualTo(base);
        assertThat(AuditHash.compute(AuditHash.GENESIS, AT, "a@uni.kz", "X", "d", "USER", 1L)).isNotEqualTo(base);
        assertThat(AuditHash.compute(AuditHash.GENESIS, AT, "a@uni.kz", "X", "d", "TASK", 2L)).isNotEqualTo(base);
        assertThat(AuditHash.compute(AuditHash.GENESIS, AT, "a@uni.kz", "X", "d", "TASK", 1L)).isEqualTo(base);
    }

    @Test
    void textMovedBetweenNeighbouringFieldsChangesTheHash() {
        // With plain concatenation both would hash "...ab" + "c" == "...a" + "bc".
        assertThat(AuditHash.compute(AuditHash.GENESIS, AT, null, "ACTION", "ab", "c", null))
                .isNotEqualTo(AuditHash.compute(AuditHash.GENESIS, AT, null, "ACTION", "a", "bc", null));
    }

    @Test
    void csvFieldsAreQuotedAndFormulasDefused() {
        assertThat(AuditJournalService.csvField(null)).isEmpty();
        assertThat(AuditJournalService.csvField("Лекция 1")).isEqualTo("Лекция 1");
        assertThat(AuditJournalService.csvField("a;b")).isEqualTo("\"a;b\"");
        assertThat(AuditJournalService.csvField("say \"hi\"")).isEqualTo("\"say \"\"hi\"\"\"");
        assertThat(AuditJournalService.csvField("line\nbreak")).isEqualTo("\"line\nbreak\"");
        assertThat(AuditJournalService.csvField("=HYPERLINK(\"x\")")).isEqualTo("\"'=HYPERLINK(\"\"x\"\")\"");
        assertThat(AuditJournalService.csvField("-1")).isEqualTo("'-1");
    }
}
