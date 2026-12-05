package com.university.docassistant.service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The one dictionary of journal actions with their Russian names (US-19): GET /admin/audit/actions serves it to the
 * journal page (table and filter) and the CSV export uses it, so a name is changed here only. An action missing here
 * is shown by its code.
 */
public final class AuditActions {

    public static final Map<String, String> LABELS;

    static {
        Map<String, String> labels = new LinkedHashMap<>();
        labels.put(AuditService.LOGIN_SUCCESS, "Вход в систему");
        labels.put(AuditService.LOGIN_FAILED, "Неудачная попытка входа");
        labels.put(AuditService.LOGIN_LOCKED, "Блокировка входа");
        labels.put(AuditService.PASSWORD_RESET, "Сброс пароля");
        labels.put(AuditService.ACCESS_DENIED, "Отказ в доступе");
        labels.put(AuditService.DOCUMENT_UPLOADED, "Загрузка документа");
        labels.put(AuditService.DOCUMENT_VIEWED, "Просмотр документа");
        labels.put(AuditService.DOCUMENT_DOWNLOADED, "Скачивание документа");
        labels.put(AuditService.DOCUMENT_DELETED, "Удаление документа");
        labels.put(AuditService.DOCUMENT_CLASSIFIED, "Классификация документа");
        labels.put(AuditService.DOCUMENT_CATEGORY_SET, "Тип документа указан вручную");
        labels.put(AuditService.DOCUMENT_WEEK_SET, "Неделя документа");
        labels.put(AuditService.OCR_RETRY_REQUESTED, "Повторное распознавание скана");
        labels.put(AuditService.BATCH_IMPORTED, "Пакетный импорт");
        labels.put(AuditService.PII_ORIGINAL_VIEWED, "Просмотр оригинала с личными данными");
        labels.put(AuditService.PII_ORIGINAL_ALLOWED, "Студентам разрешён оригинал");
        labels.put(AuditService.PII_ORIGINAL_DENIED, "Студентам закрыт оригинал");
        labels.put(AuditService.COURSE_CREATED, "Создание курса");
        labels.put(AuditService.COURSE_TEACHER_CHANGED, "Смена преподавателя курса");
        labels.put(AuditService.COURSE_WEEKS_CHANGED, "Изменение недель курса");
        labels.put(AuditService.COURSE_INVITE_REGENERATED, "Новая ссылка на курс");
        labels.put(AuditService.COURSE_JOIN_FAILED, "Неудачная запись по ссылке");
        labels.put(AuditService.STUDENT_ENROLLED, "Запись студента на курс");
        labels.put(AuditService.STUDENT_UNENROLLED, "Отчисление студента с курса");
        labels.put(AuditService.ASSIGNMENT_CREATED, "Создание задания");
        labels.put(AuditService.ASSIGNMENT_PUBLISHED, "Публикация заданий из документа");
        labels.put(AuditService.ASSIGNMENT_DEADLINE_CHANGED, "Перенос срока задания");
        labels.put(AuditService.ASSIGNMENT_WEEK_SET, "Неделя задания");
        labels.put(AuditService.ASSIGNMENT_CLOSED, "Закрытие задания");
        labels.put(AuditService.ASSIGNMENT_REOPENED, "Повторное открытие задания");
        labels.put(AuditService.ASSIGNMENT_DELETED, "Удаление задания");
        labels.put(AuditService.SUBMISSION_UPLOADED, "Сдача решения");
        labels.put(AuditService.SUBMISSION_DOWNLOADED, "Скачивание сданной работы");
        labels.put(AuditService.GRADE_SET, "Выставление оценки");
        labels.put(AuditService.GRADE_REMOVED, "Снятие оценки");
        labels.put(AuditService.GRADEBOOK_EXPORTED, "Выгрузка журнала оценок");
        labels.put(AuditService.CALENDAR_LINK_RESET, "Сброс ссылки на календарь");
        labels.put(AuditService.TASK_SUBMITTED, "Сдача решения (до US-19)");
        labels.put(AuditService.TASK_GRADED, "Оценка работы (до US-19)");
        labels.put(AuditService.TASK_UNGRADED, "Снятие оценки (до US-19)");
        labels.put(AuditService.AI_QUESTION_ASKED, "Вопрос ИИ-ассистенту");
        labels.put(AuditService.REMINDERS_RUN, "Запуск напоминаний о сроках");
        labels.put(AuditService.ROLE_CHANGED, "Смена роли");
        labels.put(AuditService.TEACHER_REQUEST_APPROVED, "Заявка преподавателя одобрена");
        labels.put(AuditService.TEACHER_REQUEST_REJECTED, "Заявка преподавателя отклонена");
        labels.put(AuditService.USER_DELETED, "Удаление пользователя");
        labels.put(AuditService.PROFILE_UPDATED, "Изменение профиля");
        labels.put(AuditService.AUDIT_EXPORTED, "Выгрузка журнала");
        LABELS = Map.copyOf(labels);
    }

    /** Names of the objects of AuditTarget, for the "Объект" column. */
    public static final Map<String, String> TARGET_LABELS = Map.of(
            AuditTarget.DOCUMENT, "Документ",
            AuditTarget.COURSE, "Курс",
            AuditTarget.ASSIGNMENT, "Задание",
            AuditTarget.TASK, "Задача студента",
            AuditTarget.SUBMISSION, "Сданная работа",
            AuditTarget.USER, "Пользователь",
            AuditTarget.AUDIT_LOG, "Журнал");

    private AuditActions() {
    }

    public static String label(String action) {
        return LABELS.getOrDefault(action, action);
    }

    public static String target(String type, Long id) {
        if (type == null) {
            return id == null ? null : "#" + id;
        }
        String name = TARGET_LABELS.getOrDefault(type, type);
        return id == null ? name : name + " #" + id;
    }
}
