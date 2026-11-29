package com.university.docassistant.service;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The real multilingual-e5-small model: skipped unless scripts/download-model.* has put it into
 * backend/models/multilingual-e5-small (the default app.embedding.model-dir; tests run from backend/).
 */
class OnnxTextEmbedderModelTest {

    static final Path MODEL_DIR = Path.of("models/multilingual-e5-small");

    /** Fragments of a databases course without the words of the questions below. */
    static final List<String> LECTURES = List.of(
            "Лекция 5. Нормализация отношений. Отношение находится в первой нормальной форме, если все его "
                    + "атрибуты атомарны. Во второй нормальной форме каждый неключевой атрибут полностью зависит от "
                    + "первичного ключа. Третья нормальная форма исключает транзитивные зависимости. Декомпозиция "
                    + "отношения устраняет дублирование данных и аномалии обновления, вставки и удаления.",
            "Лекция 7. Индексы. Индекс B-дерева ускоряет выборку строк по значению столбца, но замедляет "
                    + "вставку и обновление. Хеш-индекс подходит только для проверки на равенство.",
            "Лекция 8. Транзакции. Транзакция обладает свойствами ACID: атомарность, согласованность, изоляция и "
                    + "долговечность. Уровни изоляции: READ COMMITTED, REPEATABLE READ, SERIALIZABLE.",
            "Лекция 3. Язык SQL. Оператор JOIN соединяет строки двух таблиц по условию, GROUP BY группирует "
                    + "строки, HAVING фильтрует группы.",
            "Лекция 1. Введение. Система управления базами данных хранит данные и обеспечивает к ним доступ "
                    + "многих пользователей.",
            "Лабораторная работа 2 сдаётся до 20 декабря через систему.");

    private static OnnxTextEmbedder embedder;
    private static List<float[]> lectures;

    static boolean modelInstalled() {
        return Files.isRegularFile(MODEL_DIR.resolve(OnnxTextEmbedder.MODEL_FILE))
                && Files.isRegularFile(MODEL_DIR.resolve(OnnxTextEmbedder.TOKENIZER_FILE));
    }

    @BeforeAll
    static void load() {
        assumeTrue(modelInstalled(), "embedding model is not installed (scripts/download-model.*)");
        embedder = new OnnxTextEmbedder(true, MODEL_DIR.toString());
        assertThat(embedder.load()).isTrue();
        lectures = embedder.embedPassages(LECTURES);
    }

    @Test
    void vectorsAreUnitLengthWith384Dimensions() {
        float[] query = embedder.embedQuery("Что такое нормализация?").orElseThrow();
        assertThat(query).hasSize(384);
        assertThat(dot(query, query)).isCloseTo(1.0, org.assertj.core.data.Offset.offset(1e-4));
        assertThat(lectures).allSatisfy(vector -> assertThat(vector).hasSize(384));
    }

    @Test
    void aQuestionInOtherWordsFindsTheFragmentThatMeansIt() {
        assertThat(rank("что такое нормальные формы", 0)).isEqualTo(1);
        assertThat(rank("как ускорить поиск строк", 1)).isEqualTo(1);
        assertThat(rank("какие свойства у транзакции", 2)).isEqualTo(1);
        assertThat(rank("когда сдавать лабу", 5)).isEqualTo(1);
        // The hard case of the task: no shared word, and "таблицах" pulls towards SQL. Not first, but in the
        // top three of six: hybrid search then puts it into the AI context (see SemanticSearchPostgresTest).
        assertThat(rank("как убрать избыточность в таблицах", 0)).isLessThanOrEqualTo(3);
        // Kazakh: "what are normal forms of a relation?"
        assertThat(rank("қатынастың қалыпты формалары деген не", 0)).isEqualTo(1);
    }

    /** 1-based place of fragment {@code expected} among LECTURES for {@code question}. */
    private static int rank(String question, int expected) {
        float[] query = embedder.embedQuery(question).orElseThrow();
        double target = dot(query, lectures.get(expected));
        int place = 1;
        for (float[] vector : lectures) {
            if (dot(query, vector) > target) {
                place++;
            }
        }
        return place;
    }

    static double dot(float[] a, float[] b) {
        double sum = 0;
        for (int i = 0; i < a.length; i++) {
            sum += a[i] * b[i];
        }
        return sum;
    }
}
