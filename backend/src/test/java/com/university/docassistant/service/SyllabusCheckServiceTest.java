package com.university.docassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.university.docassistant.config.AiProperties;
import com.university.docassistant.dto.SyllabusCheckDtos.SyllabusCheckResponse;
import com.university.docassistant.entity.Course;
import com.university.docassistant.entity.Document;
import com.university.docassistant.entity.DocumentCategory;
import com.university.docassistant.entity.DocumentVisibility;
import com.university.docassistant.entity.AiStatus;
import com.university.docassistant.entity.NotificationType;
import com.university.docassistant.entity.Role;
import com.university.docassistant.entity.SyllabusCheck;
import com.university.docassistant.entity.SyllabusCheckStatus;
import com.university.docassistant.entity.SyllabusDetection;
import com.university.docassistant.entity.SyllabusSection;
import com.university.docassistant.entity.SyllabusSectionResult;
import com.university.docassistant.entity.User;
import com.university.docassistant.exception.ApiException;
import com.university.docassistant.repository.CourseRepository;
import com.university.docassistant.repository.DocumentRepository;
import com.university.docassistant.repository.EnrollmentRepository;
import com.university.docassistant.repository.SyllabusCheckRepository;
import com.university.docassistant.repository.SyllabusCheckRepository.CheckSource;
import com.university.docassistant.repository.UserRepository;
import com.university.docassistant.security.AccessControlService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * US-17, SyllabusCheckService with the AI mocked: the AI is asked only for what the keywords missed and only with the
 * masked text; a quote it made up is rejected; its failure keeps the keyword result as FAILED; an unchanged text is
 * never sent again; a new INCOMPLETE result notifies the teacher, and a mail problem does not break the check; a
 * student gets 403.
 */
class SyllabusCheckServiceTest {

    private static final long DOC_ID = 7L;
    private static final long COURSE_ID = 3L;
    private static final long TEACHER_ID = 2L;

    private final SyllabusCheckRepository checks = mock(SyllabusCheckRepository.class);
    private final DocumentRepository documents = mock(DocumentRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final EnrollmentRepository enrollments = mock(EnrollmentRepository.class);
    private final AuditService audit = mock(AuditService.class);
    private final AccessControlService access = new AccessControlService(users, mock(CourseRepository.class),
            documents, enrollments, audit);
    private final AiClientService ai = mock(AiClientService.class);
    private final AiProperties aiProperties = mock(AiProperties.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private final AtomicReference<SyllabusCheck> stored = new AtomicReference<>();

    private final SyllabusCheckService service = new SyllabusCheckService(checks, documents, access, ai, aiProperties,
            notifications, mock(JdbcTemplate.class), entityManager, new ObjectMapper(),
            Clock.fixed(Instant.parse("2026-11-30T10:00:00Z"), ZoneOffset.UTC), mock(PlatformTransactionManager.class));

    @BeforeEach
    void setUp() {
        when(ai.isConfigured()).thenReturn(true);
        when(aiProperties.maxInputChars()).thenReturn(15_000);
        when(documents.lockById(DOC_ID)).thenReturn(Optional.of(DOC_ID));
        when(entityManager.getReference(Document.class, DOC_ID)).thenReturn(Document.builder().id(DOC_ID).build());
        when(entityManager.getReference(Course.class, COURSE_ID)).thenReturn(Course.builder().id(COURSE_ID).build());
        // The repository keeps the latest check, as the unique document_id does.
        when(checks.findByDocumentId(DOC_ID)).thenAnswer(call -> Optional.ofNullable(stored.get()));
        when(checks.save(any(SyllabusCheck.class))).thenAnswer(call -> {
            stored.set(call.getArgument(0));
            return call.getArgument(0);
        });
    }

    private static CheckSource syllabus(String maskedText) {
        return new CheckSource(DOC_ID, DocumentCategory.SYLLABUS, "Силлабус CSS305.docx", maskedText, COURSE_ID,
                "CSS305", "Веб-разработка", TEACHER_ID);
    }

    private static SyllabusSectionResult section(SyllabusCheck check, SyllabusSection section) {
        return check.getSections().stream().filter(result -> result.section() == section).findFirst().orElseThrow();
    }

    @Test
    void aCompleteSyllabusNeedsNoAi() {
        SyllabusCheck check = service.check(syllabus(SyllabusKeywordsTest.INF210)).check();

        assertThat(check.getStatus()).isEqualTo(SyllabusCheckStatus.COMPLETE);
        assertThat(check.getSections()).hasSize(4).allMatch(SyllabusSectionResult::found)
                .allMatch(result -> result.method() == SyllabusDetection.KEYWORD)
                .allMatch(result -> result.quote().length() <= SyllabusSectionResult.MAX_QUOTE_LENGTH);
        verify(ai, never()).chatJson(anyString(), anyString());
        verifyNoInteractions(notifications);
    }

    @Test
    void theAiIsAskedOnlyAboutMissingSectionsAndOnlySeesTheMaskedText() {
        String masked = SyllabusKeywordsTest.CSS305 + "Пишите на [e-mail скрыт].\n";
        when(ai.chatJson(anyString(), anyString())).thenReturn(Optional.of("{\"sections\": []}"));

        service.check(syllabus(masked));

        verify(ai).chatJson(eq(SyllabusCheckService.SYSTEM_PROMPT), argThatAsks(masked));
    }

    private static String argThatAsks(String masked) {
        return org.mockito.ArgumentMatchers.argThat(message -> message.contains("CONTACTS, GRADING, LITERATURE")
                && !message.contains("SCHEDULE") && message.endsWith(masked));
    }

    @Test
    void aQuoteTheAiMadeUpIsRejected() {
        // The AI claims a grading policy and literature that are not in the text.
        when(ai.chatJson(anyString(), anyString())).thenReturn(Optional.of("""
                {"sections": [
                  {"id": "GRADING", "found": true, "quote": "Итоговая оценка: проекты 50%, экзамен 50%."},
                  {"id": "LITERATURE", "found": true, "quote": "Флэнаган Д. JavaScript. Подробное руководство."},
                  {"id": "CONTACTS", "found": false, "quote": null}
                ]}"""));

        SyllabusCheck check = service.check(syllabus(SyllabusKeywordsTest.CSS305)).check();

        assertThat(check.getStatus()).isEqualTo(SyllabusCheckStatus.INCOMPLETE);
        assertThat(section(check, SyllabusSection.GRADING).found()).isFalse();
        assertThat(section(check, SyllabusSection.LITERATURE).found()).isFalse();
        assertThat(section(check, SyllabusSection.GRADING).quote()).isNull();
        assertThat(section(check, SyllabusSection.SCHEDULE).method()).isEqualTo(SyllabusDetection.KEYWORD);
    }

    @Test
    void aRealQuoteIsAcceptedWhateverItsCaseAndSpacing() {
        String text = SyllabusKeywordsTest.CSS305 + "Связь со мной:\nпишите в  Telegram @css305_teacher, отвечаю в будни.\n";
        when(ai.chatJson(anyString(), anyString())).thenReturn(Optional.of("""
                {"sections": [{"id": "CONTACTS", "found": true,
                  "quote": "«пишите в Telegram @CSS305_teacher, отвечаю в будни»"}]}"""));

        SyllabusCheck check = service.check(syllabus(text)).check();

        SyllabusSectionResult contacts = section(check, SyllabusSection.CONTACTS);
        assertThat(contacts.found()).isTrue();
        assertThat(contacts.method()).isEqualTo(SyllabusDetection.AI);
        assertThat(check.getStatus()).isEqualTo(SyllabusCheckStatus.INCOMPLETE); // grading and literature still missing
    }

    @Test
    void aQuoteTooShortToProveAnythingIsRejected() {
        assertThat(SyllabusCheckService.occursIn("Неделя", SyllabusKeywords.normalize(SyllabusKeywordsTest.CSS305)))
                .isFalse();
        assertThat(SyllabusCheckService.occursIn("Неделя 2. CSS: селекторы",
                SyllabusKeywords.normalize(SyllabusKeywordsTest.CSS305))).isTrue();
    }

    @Test
    void anAiFailureKeepsTheKeywordResultAsFailedAndALaterCheckAsksAgain() {
        when(ai.chatJson(anyString(), anyString())).thenReturn(Optional.empty()); // 429 after retries, or a timeout

        SyllabusCheck check = service.check(syllabus(SyllabusKeywordsTest.CSS305)).check();

        assertThat(check.getStatus()).isEqualTo(SyllabusCheckStatus.FAILED);
        assertThat(check.getMessage()).contains("ИИ сейчас недоступен").contains("«Политика оценивания»");
        assertThat(section(check, SyllabusSection.SCHEDULE).found()).isTrue();
        verifyNoInteractions(notifications);

        when(ai.chatJson(anyString(), anyString())).thenReturn(Optional.of("{\"sections\": []}"));
        assertThat(service.check(syllabus(SyllabusKeywordsTest.CSS305)).check().getStatus())
                .isEqualTo(SyllabusCheckStatus.INCOMPLETE);
        verify(ai, times(2)).chatJson(anyString(), anyString());
    }

    @Test
    void anUnreadableAnswerIsAFailureToo() {
        when(ai.chatJson(anyString(), anyString())).thenReturn(Optional.of("Извините, не могу помочь."));

        assertThat(service.check(syllabus(SyllabusKeywordsTest.CSS305)).check().getStatus())
                .isEqualTo(SyllabusCheckStatus.FAILED);
    }

    @Test
    void anUnchangedSyllabusIsNotSentToTheAiAgainNorReported() {
        when(ai.chatJson(anyString(), anyString())).thenReturn(Optional.of("{\"sections\": []}"));

        assertThat(service.check(syllabus(SyllabusKeywordsTest.CSS305)).reused()).isFalse();
        SyllabusCheckService.CheckRun again = service.check(syllabus(SyllabusKeywordsTest.CSS305));

        assertThat(again.reused()).isTrue();
        assertThat(again.check().getStatus()).isEqualTo(SyllabusCheckStatus.INCOMPLETE);
        verify(ai, times(1)).chatJson(anyString(), anyString());
        verify(notifications, times(1)).notify(anyList(), any(), anyString(), anyString(), anyString());

        // A changed text is checked again.
        service.check(syllabus(SyllabusKeywordsTest.CSS305 + "Литература: MDN Web Docs.\n"));
        verify(ai, times(2)).chatJson(anyString(), anyString());
    }

    @Test
    void anIncompleteSyllabusNotifiesItsTeacherWithTheMissingSections() {
        when(ai.chatJson(anyString(), anyString())).thenReturn(Optional.of("{\"sections\": []}"));

        service.check(syllabus(SyllabusKeywordsTest.CSS305));

        verify(notifications).notify(eq(List.of(TEACHER_ID)), eq(NotificationType.SYLLABUS_INCOMPLETE),
                contains("CSS305"),
                contains("«Контакты преподавателя», «Политика оценивания», «Список литературы»"),
                eq("/documents/" + DOC_ID));
    }

    @Test
    void aNotificationFailureDoesNotBreakTheCheck() {
        when(ai.chatJson(anyString(), anyString())).thenReturn(Optional.of("{\"sections\": []}"));
        doThrow(new IllegalStateException("mail is not configured"))
                .when(notifications).notify(anyList(), any(), anyString(), anyString(), anyString());

        assertThat(service.check(syllabus(SyllabusKeywordsTest.CSS305)).check().getStatus())
                .isEqualTo(SyllabusCheckStatus.INCOMPLETE);
    }

    @Test
    void withoutAiTheKeywordsDecideAndTheCheckRunsAgainOnceTheAiIsOn() {
        when(ai.isConfigured()).thenReturn(false);

        SyllabusCheck check = service.check(syllabus(SyllabusKeywordsTest.CSS305)).check();

        assertThat(check.getStatus()).isEqualTo(SyllabusCheckStatus.INCOMPLETE);
        assertThat(check.getMessage()).contains("только по ключевым словам");
        verify(ai, never()).chatJson(anyString(), anyString());

        when(ai.isConfigured()).thenReturn(true);
        when(ai.chatJson(anyString(), anyString())).thenReturn(Optional.of("{\"sections\": []}"));
        assertThat(service.check(syllabus(SyllabusKeywordsTest.CSS305)).reused()).isFalse();
        verify(ai).chatJson(anyString(), anyString());
    }

    @Test
    void aDocumentWithoutTextFailsWithoutCallingTheAi() {
        SyllabusCheck check = service.check(syllabus(null)).check();

        assertThat(check.getStatus()).isEqualTo(SyllabusCheckStatus.FAILED);
        assertThat(check.getMessage()).isEqualTo(SyllabusCheckService.NO_TEXT_MESSAGE);
        verify(ai, never()).chatJson(anyString(), anyString());
    }

    @Test
    void aStudentOfTheCourseGets403AndNothingIsChecked() {
        User student = User.builder().id(9L).email("s@uni.kz").role(Role.ROLE_STUDENT).build();
        Course course = Course.builder().id(COURSE_ID).teacher(User.builder().id(TEACHER_ID).build()).build();
        when(users.findByEmail("s@uni.kz")).thenReturn(Optional.of(student));
        when(enrollments.existsByStudentIdAndCourseId(9L, COURSE_ID)).thenReturn(true);
        when(documents.findWithOwnerById(DOC_ID)).thenReturn(Optional.of(Document.builder().id(DOC_ID).course(course)
                .category(DocumentCategory.SYLLABUS).visibility(DocumentVisibility.COURSE_STUDENTS).aiStatus(AiStatus.DONE)
                .build()));

        assertThatThrownBy(() -> service.get(DOC_ID, "s@uni.kz")).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        assertThatThrownBy(() -> service.recheck(DOC_ID, "s@uni.kz")).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        assertThatThrownBy(() -> service.summary("s@uni.kz", true, null)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        verifyNoInteractions(ai);
        verify(checks, never()).save(any());
    }

    @Test
    void theCourseTeacherReadsTheResult() {
        User teacher = User.builder().id(TEACHER_ID).email("t@uni.kz").role(Role.ROLE_TEACHER).build();
        Course course = Course.builder().id(COURSE_ID).teacher(teacher).build();
        when(users.findByEmail("t@uni.kz")).thenReturn(Optional.of(teacher));
        when(documents.findWithOwnerById(DOC_ID)).thenReturn(Optional.of(Document.builder().id(DOC_ID).course(course)
                .category(DocumentCategory.SYLLABUS).build()));
        when(checks.findCheckSource(DOC_ID)).thenReturn(Optional.of(syllabus(SyllabusKeywordsTest.INF210)));

        SyllabusCheckResponse unchecked = service.get(DOC_ID, "t@uni.kz");
        assertThat(unchecked.status()).isNull();
        assertThat(unchecked.sections()).hasSize(4).allMatch(section -> section.hint() != null);

        SyllabusCheckResponse checked = service.recheck(DOC_ID, "t@uni.kz");
        assertThat(checked.status()).isEqualTo(SyllabusCheckStatus.COMPLETE);
        assertThat(checked.sections()).allMatch(section -> section.found() && section.hint() == null);
    }
}
