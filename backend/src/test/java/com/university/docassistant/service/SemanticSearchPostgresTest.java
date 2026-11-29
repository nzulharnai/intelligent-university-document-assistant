package com.university.docassistant.service;

import com.university.docassistant.config.AiProperties;
import com.university.docassistant.config.DocumentSearchSchema;
import com.university.docassistant.config.JpaSettings;
import com.university.docassistant.config.PrivacyProperties;
import com.university.docassistant.dto.DocumentAnswerResponse;
import com.university.docassistant.dto.SourceSnippetDto;
import com.university.docassistant.entity.AiStatus;
import com.university.docassistant.entity.Course;
import com.university.docassistant.entity.Document;
import com.university.docassistant.entity.DocumentCategory;
import com.university.docassistant.entity.DocumentChunk;
import com.university.docassistant.entity.DocumentType;
import com.university.docassistant.entity.DocumentVisibility;
import com.university.docassistant.entity.Role;
import com.university.docassistant.entity.User;
import com.university.docassistant.repository.DocumentChunkRepository;
import com.university.docassistant.repository.DocumentChunkRepository.ChunkHit;
import com.university.docassistant.security.AccessControlService;
import com.university.docassistant.security.AccessControlService.Scope;
import com.university.docassistant.util.PgArrays;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Hybrid Q&A retrieval on PostgreSQL: the embedding column and its backfill (ChunkEmbeddingIndexer), the cosine
 * similarity queries, and DocumentQnaService fusing them with full-text search. The embedder is switchable per test:
 * the real multilingual-e5-small (that test is skipped without the model files), a fake that makes every text
 * equally similar (access checks, no model needed), or none at all (the full-text fallback). Opt-in like every
 * *PostgresTest (README "Тесты"), only ever against doc_assistant_test.
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfSystemProperty(named = "it.db.url", matches = ".+")
@Import({JpaSettings.class, DocumentQnaService.class, SemanticChunkSearch.class, DocumentPrivacyService.class, AuditService.class,
        SemanticSearchPostgresTest.Beans.class})
@EnableConfigurationProperties(PrivacyProperties.class)
class SemanticSearchPostgresTest {

    private static final String STUDENT = "s@uni.kz";
    /** No word of it (nor its stem) is in LECTURES[0], the lecture on normalization. */
    private static final String SYNONYM_QUESTION = "как убрать избыточность в таблицах";

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getProperty("it.db.url"));
        registry.add("spring.datasource.username", () -> System.getProperty("it.db.user", "postgres"));
        registry.add("spring.datasource.password", () -> System.getProperty("it.db.password", ""));
    }

    /** The embedder the beans see; {@code delegate} null = no model. */
    static class SwitchableEmbedder implements TextEmbedder {
        TextEmbedder delegate;

        @Override
        public boolean isReady() {
            return delegate != null && delegate.isReady();
        }

        @Override
        public Optional<float[]> embedQuery(String text) {
            return isReady() ? delegate.embedQuery(text) : Optional.empty();
        }

        @Override
        public List<float[]> embedPassages(List<String> texts) {
            if (!isReady()) {
                throw new IllegalStateException("no model");
            }
            return delegate.embedPassages(texts);
        }
    }

    /** Every text gets the same vector: every chunk is a perfect match, so only the access filter can drop one. */
    static class SameVectorEmbedder implements TextEmbedder {
        static float[] vector() {
            float[] vector = new float[384];
            vector[0] = 1;
            return vector;
        }

        @Override
        public boolean isReady() {
            return true;
        }

        @Override
        public Optional<float[]> embedQuery(String text) {
            return Optional.of(vector());
        }

        @Override
        public List<float[]> embedPassages(List<String> texts) {
            return texts.stream().map(text -> vector()).toList();
        }
    }

    @TestConfiguration
    static class Beans {
        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }

        @Bean
        AiProperties aiProperties() {
            return new AiProperties(true, "key", "m", "http://x", Duration.ofSeconds(1), Duration.ofSeconds(1),
                    1000, 1, 1, 2, 1);
        }

        @Bean
        SwitchableEmbedder embedder() {
            return new SwitchableEmbedder();
        }
    }

    private static OnnxTextEmbedder realModel;

    @MockBean
    private AccessControlService access;
    @MockBean
    private AiClientService ai;
    @MockBean
    private DocumentService documentService;

    @Autowired
    private DocumentQnaService service;
    @Autowired
    private DocumentChunkRepository chunks;
    @Autowired
    private SwitchableEmbedder embedder;
    @Autowired
    private EntityManager em;
    @Autowired
    private JdbcTemplate jdbc;

    private User student;
    private Course course;
    private Course otherCourse;

    @BeforeEach
    void setUp() {
        new DocumentSearchSchema(jdbc).run(null);
        User teacher = persist(User.builder().email("t@uni.kz").fullName("Teacher").role(Role.ROLE_TEACHER)
                .createdAt(LocalDateTime.now()).build());
        student = persist(User.builder().email(STUDENT).fullName("Student").role(Role.ROLE_STUDENT)
                .createdAt(LocalDateTime.now()).build());
        course = persist(Course.builder().title("Базы данных").code("DB").teacher(teacher).build());
        otherCourse = persist(Course.builder().title("Чужой курс").code("XX").teacher(teacher).build());
        when(access.currentUser(STUDENT)).thenReturn(student);
        when(access.scope(student)).thenReturn(new Scope(false, List.of(course.getId()), false));
        when(ai.isConfigured()).thenReturn(true);
        when(ai.chat(anyString(), anyString())).thenReturn(Optional.of("Ответ без ссылок."));
    }

    @AfterEach
    void noModel() {
        embedder.delegate = null;
    }

    @Test
    void aQuestionInOtherWordsFindsTheLectureOnNormalization() {
        assumeTrue(OnnxTextEmbedderModelTest.modelInstalled(), "embedding model is not installed");
        Document lecture = lectureCourse();
        useRealModel();
        assertThat(indexer().embedMissing()).isEqualTo(lectureFragments().size());

        // Full-text search alone: no shared word with the lecture on normalization ("таблиц" is only in the JOIN one).
        List<ChunkHit> byWords = chunks.searchInCourses(List.of(course.getId()), false,
                DocumentQnaService.toTsQuery(SYNONYM_QUESTION).orElseThrow(), 20);
        assertThat(byWords).extracting(ChunkHit::getChunkIndex).doesNotContain(0);

        DocumentAnswerResponse response = service.askCourse(course.getId(), SYNONYM_QUESTION, STUDENT);

        assertThat(systemPromptSent()).contains("Нормализация отношений");
        // The model cited nothing, so the whole context is the source: the normalization fragment is among them,
        // with its place in the document as before (e66cd06).
        assertThat(response.sources()).anySatisfy(source -> {
            assertThat(source.documentId()).isEqualTo(lecture.getId());
            assertThat(source.chunkIndex()).isZero();
            assertThat(source.startOffset()).isZero();
            assertThat(source.text()).startsWith("Лекция 5. Нормализация отношений");
        });
    }

    @Test
    void withoutTheModelSearchIsFullTextAsBefore() {
        lectureCourse();
        assertThat(indexer().embedMissing()).as("nothing to compute without a model").isZero();

        // A question sharing words works exactly as before...
        DocumentAnswerResponse byWords = service.askCourse(course.getId(), "Когда сдаётся лабораторная работа 2?",
                STUDENT);
        assertThat(byWords.sources()).extracting(SourceSnippetDto::text)
                .anySatisfy(text -> assertThat(text).contains("Лабораторная работа 2"));
        assertThat(systemPromptSent()).doesNotContain("Нормализация отношений");

        // ...and one without a shared word gets the usual "no information", the AI is not even asked, no error.
        DocumentAnswerResponse none = service.askCourse(course.getId(), "куда пропадает избыточность", STUDENT);
        assertThat(none.answer()).isEqualTo(DocumentQnaService.NO_ANSWER);
        assertThat(none.sources()).isEmpty();
    }

    @Test
    void aChunkWithoutAnEmbeddingYetIsStillFoundByItsWords() {
        Document syllabus = document(course, "syllabus.pdf", DocumentVisibility.COURSE_STUDENTS);
        chunk(syllabus, 0, "Экзамен по базам данных пройдёт 20 декабря.");
        flushAndClear();
        embedder.delegate = new SameVectorEmbedder(); // ready, but the backfill has not run

        DocumentAnswerResponse response = service.askCourse(course.getId(), "Когда экзамен?", STUDENT);

        assertThat(response.sources()).extracting(SourceSnippetDto::documentId).containsExactly(syllabus.getId());
    }

    @Test
    void semanticSearchNeverReachesTeacherOnlyOrOtherCoursesDocuments() {
        Document lecture = document(course, "lecture.pdf", DocumentVisibility.COURSE_STUDENTS);
        Document key = document(course, "exam-key.pdf", DocumentVisibility.TEACHER_ONLY);
        Document foreign = document(otherCourse, "foreign.pdf", DocumentVisibility.COURSE_STUDENTS);
        chunk(lecture, 0, "Открытая лекция курса.");
        chunk(key, 0, "Ответы к экзамену: вариант А.");
        chunk(foreign, 0, "Материал чужого курса.");
        flushAndClear();
        embedder.delegate = new SameVectorEmbedder();
        assertThat(indexer().embedMissing()).isEqualTo(3);
        String vector = PgArrays.toRealArray(SameVectorEmbedder.vector());

        // Every chunk is a perfect match by meaning; only the access filter decides.
        assertThat(chunks.semanticInCourses(List.of(course.getId()), false, vector, 20))
                .extracting(ChunkHit::getDocumentId).containsExactly(lecture.getId());
        assertThat(chunks.semanticInCourses(List.of(course.getId()), true, vector, 20))
                .extracting(ChunkHit::getDocumentId).containsExactlyInAnyOrder(lecture.getId(), key.getId());
        assertThat(chunks.semanticInCourses(List.of(course.getId()), false, vector, 20).get(0).getScore())
                .isEqualTo(1.0);

        DocumentAnswerResponse response = service.askAll("что-нибудь", STUDENT);

        assertThat(systemPromptSent()).contains("Открытая лекция курса.")
                .doesNotContain("Ответы к экзамену", "чужого курса");
        assertThat(response.sources()).extracting(SourceSnippetDto::documentId).containsExactly(lecture.getId());
    }

    @Test
    void theBackfillIsIdempotentAndSoIsTheMigration() {
        Document lecture = document(course, "lecture.pdf", DocumentVisibility.COURSE_STUDENTS);
        chunk(lecture, 0, "Первый фрагмент.");
        chunk(lecture, 1, "Второй фрагмент.");
        flushAndClear();
        embedder.delegate = new SameVectorEmbedder();
        ChunkEmbeddingIndexer indexer = indexer();

        assertThat(indexer.embedMissing()).isEqualTo(2);
        assertThat(indexer.embedMissing()).as("a second run computes nothing").isZero();
        assertThat(jdbc.queryForObject("SELECT cardinality(embedding) FROM document_chunks WHERE chunk_index = 0",
                Integer.class)).isEqualTo(384);
        // The migration may run again at every start.
        new DocumentSearchSchema(jdbc).run(null);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM document_chunks WHERE embedding IS NOT NULL",
                Long.class)).isEqualTo(2);
    }

    // --- helpers ---------------------------------------------------------------------------------------------------

    private ChunkEmbeddingIndexer indexer() {
        return new ChunkEmbeddingIndexer(jdbc, embedder, Runnable::run, 4);
    }

    private void useRealModel() {
        if (realModel == null) {
            realModel = new OnnxTextEmbedder(true, OnnxTextEmbedderModelTest.MODEL_DIR.toString());
            assertThat(realModel.load()).isTrue();
        }
        embedder.delegate = realModel;
    }

    /** The databases course: the model test's lectures plus more of the same course, one chunk each. */
    private static List<String> lectureFragments() {
        List<String> fragments = new ArrayList<>(OnnxTextEmbedderModelTest.LECTURES);
        fragments.add("Лекция 9. Резервное копирование. Полная копия базы делается раз в неделю, инкрементальная "
                + "каждый день; журнал упреждающей записи позволяет восстановить данные на любой момент.");
        fragments.add("Лекция 4. Ограничения целостности. Первичный ключ уникален, внешний ключ ссылается на строку "
                + "другого отношения, CHECK проверяет значение при вставке.");
        fragments.add("Лекция 10. Права доступа. Команда GRANT выдаёт пользователю привилегии на объект, REVOKE "
                + "отзывает их; роли объединяют привилегии.");
        fragments.add("Лекция 6. Представления. VIEW — сохранённый запрос, к которому обращаются как к отношению; "
                + "материализованное представление хранит результат.");
        return fragments;
    }

    /** One document per fragment would hide the chunk index; here all are chunks of one lecture notes file. */
    private Document lectureCourse() {
        Document notes = document(course, "lectures.pdf", DocumentVisibility.COURSE_STUDENTS);
        List<String> fragments = lectureFragments();
        int offset = 0;
        for (int i = 0; i < fragments.size(); i++) {
            chunk(notes, i, offset, fragments.get(i));
            offset += fragments.get(i).length() + 1;
        }
        flushAndClear();
        return notes;
    }

    private String systemPromptSent() {
        ArgumentCaptor<String> system = ArgumentCaptor.forClass(String.class);
        verify(ai, org.mockito.Mockito.atLeastOnce()).chat(system.capture(), anyString());
        return system.getValue();
    }

    private Document document(Course owner, String name, DocumentVisibility visibility) {
        return persist(Document.builder().originalFileName(name).storedFileName(UUID.randomUUID().toString())
                .contentType("application/pdf").fileSize(1L).category(DocumentCategory.LECTURE)
                .type(DocumentType.OTHER).aiStatus(AiStatus.DONE).visibility(visibility).course(owner)
                .owner(owner.getTeacher()).maskedText("text").uploadedAt(LocalDateTime.now()).build());
    }

    private void chunk(Document document, int index, String content) {
        chunk(document, index, index * 100, content);
    }

    private void chunk(Document document, int index, int start, String content) {
        DocumentChunk chunk = new DocumentChunk();
        chunk.setDocument(document);
        chunk.setChunkIndex(index);
        chunk.setStartOffset(start);
        chunk.setEndOffset(start + content.length());
        chunk.setContent(content);
        persist(chunk);
    }

    private <T> T persist(T entity) {
        em.persist(entity);
        return entity;
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }
}
