package com.university.docassistant.service;

import com.university.docassistant.entity.SyllabusSection;
import com.university.docassistant.service.SyllabusKeywords.Hit;
import com.university.docassistant.service.SyllabusKeywords.Passage;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** US-17, step 1: the dictionary finds each section by its Russian, Kazakh and English wording, and only then. */
class SyllabusKeywordsTest {

    /** The text of demo-data/INF210 Базы данных/Силлабус INF210 Базы данных.docx, as Tika extracts it. */
    static final String INF210 = """
            Силлабус курса «Базы данных» (INF210), осенний семестр 2026
            Контакты преподавателя
            Преподаватель: Akzholtay Chamen. Email: teacher@demo.kz. Консультации: вторник и четверг, 15:00–16:30, аудитория 305.
            Расписание по неделям
            Неделя 1. Введение в базы данных и СУБД
            Неделя 2. Реляционная модель данных
            Неделя 3. Нормализация: 1НФ, 2НФ, 3НФ
            Задания и сроки
            Лабораторная работа 1 — проектирование схемы базы данных. Срок сдачи: 20.11.2026 23:59. Максимальный балл: 10.
            Рубежный контроль — письменная работа. Срок: 05.12.2026 10:00. Максимальный балл: 25.
            Политика оценивания
            Лабораторные работы — 35%, рубежный контроль — 25%, итоговый экзамен — 40%.
            Литература
            1. Дейт К. Дж. Введение в системы баз данных. 2. Документация PostgreSQL: postgresql.org/docs.
            """;

    /** demo-data/CSS305 Веб-разработка/Силлабус CSS305 Веб-разработка.docx: a plan and assignments, nothing else. */
    static final String CSS305 = """
            Силлабус курса «Веб-разработка» (CSS305)
            Темы по неделям
            Неделя 1. HTML: структура страницы и семантика
            Неделя 2. CSS: селекторы, Flexbox и Grid
            Неделя 3. JavaScript: основы и работа с DOM
            Задания
            Проект 1 — адаптивный лендинг на HTML и CSS. Срок сдачи: 23.11.2026 23:59. Максимальный балл: 20.
            Проект 2 — список задач на React. Срок сдачи: 10.12.2026 23:59. Максимальный балл: 30.
            """;

    private static Optional<Hit> find(SyllabusSection section, String text) {
        return SyllabusKeywords.find(section, List.of(new Passage(0, text)));
    }

    private static List<SyllabusSection> missing(String text) {
        return Arrays.stream(SyllabusSection.values()).filter(section -> find(section, text).isEmpty()).toList();
    }

    @Test
    void theCompleteDemoSyllabusHasAllFourSections() {
        assertThat(missing(INF210)).isEmpty();
        assertThat(find(SyllabusSection.GRADING, INF210)).get().extracting(Hit::quote).asString()
                .startsWith("Политика оценивания").contains("35%");
        assertThat(find(SyllabusSection.CONTACTS, INF210)).get().extracting(Hit::quote).asString()
                .contains("teacher@demo.kz");
    }

    @Test
    void theIncompleteDemoSyllabusLacksContactsGradingAndLiterature() {
        assertThat(missing(CSS305)).containsExactly(SyllabusSection.CONTACTS, SyllabusSection.GRADING,
                SyllabusSection.LITERATURE);
    }

    @Nested
    class Russian {

        @ParameterizedTest
        @ValueSource(strings = {"КОНТАКТЫ", "Контактная информация: см. ниже", "Офис-часы: среда 14:00",
                "Часы консультаций — по записи", "E-mail: [e-mail скрыт], телефон: [телефон скрыт]",
                "Преподаватель — Иванов И. И., почта ivanov@uni.kz"})
        void contacts(String line) {
            assertThat(find(SyllabusSection.CONTACTS, line)).isPresent();
        }

        @ParameterizedTest
        @ValueSource(strings = {"Политика оценивания", "Критерии оценки работ", "Итоговая оценка складывается так",
                "Распределение баллов по видам работ", "Балльно-рейтинговая система",
                "Лабораторные — 30 %, экзамен — 40 %"})
        void grading(String line) {
            assertThat(find(SyllabusSection.GRADING, line)).isPresent();
        }

        @ParameterizedTest
        @ValueSource(strings = {"Календарный план", "Календарно-тематический план курса", "Темы по неделям"})
        void schedule(String line) {
            assertThat(find(SyllabusSection.SCHEDULE, line)).isPresent();
        }

        @Test
        void numberedWeeksCountFromTwoLines() {
            assertThat(find(SyllabusSection.SCHEDULE, "Неделя 1. Введение\nНеделя 2. Модели")).isPresent();
            assertThat(find(SyllabusSection.SCHEDULE, "1-я неделя: введение\n2-я неделя: модели")).isPresent();
        }

        @ParameterizedTest
        @ValueSource(strings = {"Список литературы", "Основная литература:", "ЛИТЕРАТУРА",
                "Рекомендуемые источники"})
        void literature(String line) {
            assertThat(find(SyllabusSection.LITERATURE, line)).isPresent();
        }
    }

    @Nested
    class Kazakh {

        @Test
        void contacts() {
            assertThat(find(SyllabusSection.CONTACTS, "Оқытушымен байланыс")).isPresent();
            assertThat(find(SyllabusSection.CONTACTS, "Кеңес беру уақыты: сейсенбі 15:00")).isPresent();
        }

        @Test
        void grading() {
            assertThat(find(SyllabusSection.GRADING, "Бағалау саясаты")).isPresent();
            assertThat(find(SyllabusSection.GRADING, "Емтихан — 40%, тапсырма — 60%")).isPresent();
        }

        @Test
        void schedule() {
            assertThat(find(SyllabusSection.SCHEDULE, "Күнтізбелік-тақырыптық жоспар")).isPresent();
            assertThat(find(SyllabusSection.SCHEDULE, "1-апта. Кіріспе\n2-апта. Реляциялық модель")).isPresent();
            assertThat(find(SyllabusSection.SCHEDULE, "Апта 1: кіріспе\nАпта 2: SQL")).isPresent();
        }

        @Test
        void literature() {
            assertThat(find(SyllabusSection.LITERATURE, "Әдебиеттер тізімі")).isPresent();
            assertThat(find(SyllabusSection.LITERATURE, "Негізгі оқулық: Дейт К.")).isPresent();
        }
    }

    @Nested
    class English {

        @Test
        void contacts() {
            assertThat(find(SyllabusSection.CONTACTS, "Office hours: Tue 3-4 pm")).isPresent();
            assertThat(find(SyllabusSection.CONTACTS, "Contact information")).isPresent();
            assertThat(find(SyllabusSection.CONTACTS, "Instructor: J. Smith, email: smith@uni.edu")).isPresent();
        }

        @Test
        void grading() {
            assertThat(find(SyllabusSection.GRADING, "Grading policy")).isPresent();
            assertThat(find(SyllabusSection.GRADING, "Assessment criteria")).isPresent();
            assertThat(find(SyllabusSection.GRADING, "Midterm 30%, final exam 40%, labs 30%")).isPresent();
        }

        @Test
        void schedule() {
            assertThat(find(SyllabusSection.SCHEDULE, "Course schedule")).isPresent();
            assertThat(find(SyllabusSection.SCHEDULE, "Week 1: Intro\nWeek 2: SQL")).isPresent();
        }

        @Test
        void literature() {
            assertThat(find(SyllabusSection.LITERATURE, "References")).isPresent();
            assertThat(find(SyllabusSection.LITERATURE, "Reading list")).isPresent();
            assertThat(find(SyllabusSection.LITERATURE, "Required textbook: Database System Concepts")).isPresent();
        }
    }

    /** Words that occur in any syllabus must not pass for a section on their own. */
    @Nested
    class NoFalseHits {

        @Test
        void anAssignmentsMaximumScoreIsNotAGradingPolicy() {
            assertThat(find(SyllabusSection.GRADING,
                    "Лабораторная работа 1 — схема БД. Срок сдачи: 20.11.2026. Максимальный балл: 10.")).isEmpty();
        }

        @Test
        void oneMentionOfAWeekIsNotAPlan() {
            assertThat(find(SyllabusSection.SCHEDULE, "Неделя 7 — рубежный контроль")).isEmpty();
            // Overlapping chunks repeat a line: still one line.
            assertThat(SyllabusKeywords.find(SyllabusSection.SCHEDULE, List.of(
                    new Passage(0, "Неделя 7 — рубежный контроль"), new Passage(1, "Неделя 7 — рубежный контроль"))))
                    .isEmpty();
        }

        @Test
        void aTeacherOrARoomAloneAreNotContacts() {
            assertThat(find(SyllabusSection.CONTACTS, "Лекции ведёт преподаватель в аудитории 305")).isEmpty();
        }

        @Test
        void wordsAreMatchedFromTheirStart() {
            // "контакт" inside "бесконтактный" is not the heading.
            assertThat(find(SyllabusSection.CONTACTS, "Бесконтактная оплата в столовой")).isEmpty();
        }
    }

    @Test
    void theQuoteOfAHeadingGoesOnWithTheTextBelowIt() {
        Hit hit = find(SyllabusSection.LITERATURE, "Литература\n1. Дейт К. Дж. Введение в системы баз данных.").orElseThrow();
        assertThat(hit.quote()).isEqualTo("Литература 1. Дейт К. Дж. Введение в системы баз данных.");
        assertThat(hit.chunkIndex()).isZero();
    }

    @Test
    void normalizeIgnoresCaseYoAndSpacing() {
        assertThat(SyllabusKeywords.normalize("  Учёба\n\tИДЁТ ")).isEqualTo(" учеба идет ");
    }
}
