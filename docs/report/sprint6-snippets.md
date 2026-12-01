# Спринт 6: фрагменты кода для отчёта

Настоящие фрагменты из ветки `feature/ui-polish`: код взят из файлов дословно, номера строк указаны по этой ветке.
Файлы бэкенда во фрагментах 1–7 такие же, как в `feature/sprint6`. Фрагменты фронтенда (8) появились в
`feature/ui-polish` вместе с единой дизайн-системой.
Бэкенд — пути от `backend/src/main/java/com/university/docassistant/`, фронтенд — от `frontend/src/`.
Примеры ответа API и файла .ics получены с локального сервера с демо-данными (`DEMO_SEED=true`).

---

## 1. US-19: журнал действий нельзя изменить — триггеры в PostgreSQL

`config/AuditLogMigration.java`, строки 68–77

```java
jdbc.execute("CREATE OR REPLACE FUNCTION " + FUNCTION + "() RETURNS trigger LANGUAGE plpgsql AS $$\n"
        + "BEGIN\n  RAISE EXCEPTION 'audit_log is append-only';\nEND\n$$");
if (!triggerExists(ROW_TRIGGER)) {
    jdbc.execute("CREATE TRIGGER " + ROW_TRIGGER + " BEFORE UPDATE OR DELETE ON audit_log "
            + "FOR EACH ROW EXECUTE FUNCTION " + FUNCTION + "()");
}
if (!triggerExists(TRUNCATE_TRIGGER)) {
    jdbc.execute("CREATE TRIGGER " + TRUNCATE_TRIGGER + " BEFORE TRUNCATE ON audit_log "
            + "FOR EACH STATEMENT EXECUTE FUNCTION " + FUNCTION + "()");
}
```

При каждом запуске приложение создаёт функцию `audit_log_append_only`, которая всегда выбрасывает ошибку
`audit_log is append-only`. Она подключена к двум триггерам: построчному `audit_log_no_update_delete`
(`BEFORE UPDATE OR DELETE`) и `audit_log_no_truncate` (`BEFORE TRUNCATE`) на всю таблицу. Поэтому изменить или
удалить запись журнала нельзя даже прямым SQL-запросом.

---

## 2. US-19: хеш записи и проверка цепочки

### 2.1 Вычисление SHA-256 хеша записи

`service/AuditHash.java`, строки 31–45

```java
public static String compute(String prevHash, LocalDateTime createdAt, String actorEmail, String action,
                             String details, String targetType, Long targetId) {
    StringBuilder text = new StringBuilder(256);
    for (String part : new String[]{prevHash, createdAt == null ? null : TIME.format(createdAt), actorEmail,
            action, details, targetType, targetId == null ? null : targetId.toString()}) {
        String value = part == null ? "" : part;
        text.append(value.length()).append(':').append(value);
    }
    try {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.toString().getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
        throw new IllegalStateException("SHA-256 is not available", e);
    }
}
```

Хеш считается от хеша предыдущей записи и полей текущей. Каждое поле записывается как «длина:текст», поэтому текст
нельзя незаметно перенести из одного поля в соседнее. Результат — 64 шестнадцатеричных символа SHA-256.

### 2.2 Проверка цепочки (кнопка «Проверить целостность»)

`service/AuditJournalService.java`, строки 125–138

```java
    if (rows.isEmpty()) {
        return new AuditVerifyResponse(true, checked, null);
    }
    for (ChainRow row : rows) {
        String expectedHash = AuditHash.compute(expectedPrev, row.createdAt(), row.actorEmail(), row.action(),
                row.details(), row.targetType(), row.targetId());
        if (!expectedPrev.equals(row.prevHash()) || !expectedHash.equals(row.hash())) {
            return new AuditVerifyResponse(false, checked, row.id());
        }
        expectedPrev = row.hash();
        checked++;
    }
    lastId = rows.get(rows.size() - 1).id();
}
```

Записи читаются по порядку id пачками. У каждой проверяется, что `prev_hash` совпадает с хешем предыдущей записи и что
её `hash` заново вычисляется из её полей. На первой несовпавшей записи проверка останавливается и возвращает её id.

---

## 3. US-17: проверка полноты силлабуса

### 3.1 Правило ключевых слов для раздела «Политика оценивания»

`service/SyllabusKeywords.java`, строки 76–95

```java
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
```

Раздел засчитывается, если строка содержит заголовок (первый список: «критерии оценивания», «бағалау», «grading
policy»). Иначе нужна связка в одной строке: доля в процентах и вид работы («Лабораторные работы — 35%»). Слова
заданы на русском, казахском и английском.

`service/SyllabusKeywords.java`, строки 166–172

```java
private static boolean matchesClues(Rules rules, String line) {
    if (rules.anchors().isEmpty()) {
        return false;
    }
    int anchors = count(rules.anchors(), line);
    return anchors >= 1 && anchors + count(rules.clues(), line) >= 2;
}
```

Одного слова мало: нужна хотя бы одна опорная подсказка (anchor) и ещё одна подсказка в той же строке. Поэтому
«Максимальный балл: 20» в тексте задания не считается политикой оценивания.

### 3.2 Цитата ИИ должна действительно быть в тексте

`service/SyllabusCheckService.java`, строки 280–289

```java
String normalizedText = SyllabusKeywords.normalize(source.maskedText());
for (Map.Entry<SyllabusSection, String> quote : quotes.get().entrySet()) {
    if (!occursIn(quote.getValue(), normalizedText)) {
        log.info("Syllabus check of document {}: AI quote for {} is not in the text, rejected", source.id(),
                quote.getKey());
        continue;
    }
    results.put(quote.getKey(), SyllabusSectionResult.found(quote.getKey(), quote.getValue().strip(),
            chunkOf(quote.getValue(), passages), SyllabusDetection.AI));
}
```

`service/SyllabusCheckService.java`, строки 363–366

```java
static boolean occursIn(String quote, String normalizedText) {
    String needle = trimQuote(SyllabusKeywords.normalize(quote));
    return needle.length() >= MIN_QUOTE_LENGTH && normalizedText.contains(needle);
}
```

Для разделов, которые не нашлись по словарю, ИИ должен вернуть дословную цитату. Она сравнивается с текстом
документа после нормализации (регистр, ё/е, пробелы). Цитата короче минимума или отсутствующая в тексте отклоняется,
и раздел остаётся ненайденным, так что ИИ не может «придумать» раздел.

---

## 4. US-18: журнал оценок

### 4.1 Три запроса на весь журнал

`service/GradebookService.java`, строки 79–86

```java
GradebookResponse build(Course course, LocalDateTime now) {
    List<GradebookColumn> columns = assignmentRepository.findGradebookColumns(course.getId());
    List<GradebookStudentRow> students = enrollmentRepository.findGradebookStudents(course.getId());
    Map<Long, Map<Long, GradebookTaskRow>> byStudent = new HashMap<>();
    for (GradebookTaskRow row : taskRepository.findGradebookCells(course.getId())) {
        // Ordered by id: should a student have two tasks of one assignment, the newest one counts.
        byStudent.computeIfAbsent(row.studentId(), id -> new HashMap<>()).put(row.assignmentId(), row);
    }
```

Журнал курса строится тремя запросами при любом числе студентов: столбцы (задания), строки (записанные студенты),
ячейки (задачи студентов с оценками). Ячейки раскладываются в память по студенту и заданию.

### 4.2 Состояние ячейки

`service/GradebookService.java`, строки 132–148

```java
static GradebookCell cell(GradebookColumn column, GradebookTaskRow task, LocalDateTime now) {
    if (task == null) {
        return new GradebookCell(column.id(), null, CellStatus.NOT_SUBMITTED, null, null, false);
    }
    CellStatus status;
    if (task.status() == TaskStatus.GRADED) {
        status = CellStatus.GRADED;
    } else if (task.submittedAt() != null) {
        status = CellStatus.SUBMITTED;
    } else if (column.deadline() != null && now.isAfter(column.deadline()) && !task.deadlineBeforeEnrollment()) {
        status = CellStatus.LATE;
    } else {
        status = CellStatus.NOT_SUBMITTED;
    }
    return new GradebookCell(column.id(), task.taskId(), status,
            status == CellStatus.GRADED ? plain(task.score()) : null, task.submittedAt(), task.late());
}
```

Порядок проверки: оценено, затем сдано и ждёт оценки, затем просрочено (срок прошёл, а студент записался до срока),
иначе «—». Ячейка с оценкой несёт сам балл.

### 4.3 Формула `SUM` в Excel

`service/GradebookXlsxWriter.java`, строки 221–227

```java
if (assignments > 0) {
    int r = row.getRowNum();
    formula(row, totalCol, "SUM(" + range(r) + ")", boldNumber, 6);
    String max = "SUM(" + absoluteRange(MAX_ROW) + ")";
    formula(row, percentCol, "IF(" + max + "=0,\"\",ROUND(SUMIF(" + absoluteRange(MAX_ROW) + ",\">0\","
            + range(r) + ")/" + max + "*100,1))", percent, 5);
}
```

«Итого» в .xlsx — живая формула `=SUM(…)` по строке студента, а «%» — сумма оценок по заданиям с максимальным баллом,
делённая на сумму максимумов. Если преподаватель поправит оценку в Excel, итог пересчитается.

---

## 5. US-21: событие календаря в формате iCalendar

### 5.1 Сборка VEVENT

`service/IcsWriter.java`, строки 42–62

```java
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
```

Для каждого срока пишется событие с постоянным `UID`, временем в UTC и напоминанием за сутки до срока (`VALARM`). Файл
собирается без сторонних библиотек: текст экранируется по RFC 5545, длинные строки переносятся по 75 байт.

### 5.2 Пример сгенерированного события

Ответ `GET /api/v1/calendar.ics` для student@demo.kz (начало первого события, `VALARM` и конец опущены):

```text
BEGIN:VEVENT
UID:assignment-1@unidocs
DTSTAMP:20261201T062327Z
DTSTART:20261120T182900Z
DTEND:20261120T185900Z
SUMMARY:INF210: Лабораторная работа 1 - ER-модель
DESCRIPTION:Курс: Базы данных\nСрок: 20.11.2026 23:59\nС
 татус: оценено\nОткрыть задание: http://localhos
 t:5173/courses/1?tab=assignments
URL;VALUE=URI:http://localhost:5173/courses/1?tab=assignments
…
```

`UID:assignment-1@unidocs` постоянный, поэтому повторный импорт обновляет событие, а не создаёт копию. Срок 23:59 по
Алматы (UTC+5) записан как `18:59Z`. Длинное описание перенесено на строки, начинающиеся с пробела.

---

## 6. US-21: токен ссылки-подписки

`service/CalendarTokenService.java`, строки 97–110

```java
String newToken() {
    byte[] bytes = new byte[TOKEN_BYTES];
    random.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
}

static String hash(String token) {
    try {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
        return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException ex) {
        throw new IllegalStateException(ex);
    }
}
```

`service/CalendarTokenService.java`, строки 112–124

```java
String encrypt(String token) {
    try {
        byte[] iv = new byte[IV_LENGTH];
        random.nextBytes(iv);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        byte[] ciphertext = cipher.doFinal(token.getBytes(StandardCharsets.US_ASCII));
        return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + ciphertext.length)
                .put(iv).put(ciphertext).array());
    } catch (GeneralSecurityException ex) {
        throw new IllegalStateException("Could not encrypt the calendar token", ex);
    }
}
```

Токен — 32 случайных байта из `SecureRandom` (43 символа base64url). В базе хранится его SHA-256: по нему ищется
владелец при запросе подписки. Рядом лежит копия, зашифрованная AES-256-GCM со случайным IV, чтобы показать владельцу
ту же ссылку ещё раз. Из одной утёкшей базы рабочую ссылку не получить: ключ шифрования выводится из секрета
сервера, которого в базе нет.

---

## 7. Семантический поиск: Reciprocal Rank Fusion

`service/DocumentQnaService.java`, строки 346–361

```java
static List<ChunkHit> fuse(List<ChunkHit> fullText, List<ChunkHit> semantic) {
    Map<String, ChunkHit> hits = new LinkedHashMap<>();
    Map<String, Double> scores = new HashMap<>();
    for (List<ChunkHit> ranking : List.of(fullText, semantic)) {
        for (int i = 0; i < ranking.size(); i++) {
            ChunkHit hit = ranking.get(i);
            String key = hit.getDocumentId() + ":" + hit.getChunkIndex();
            hits.putIfAbsent(key, hit);
            scores.merge(key, 1.0 / (RRF_K + i + 1), Double::sum);
        }
    }
    List<String> keys = new ArrayList<>(hits.keySet());
    // A stable sort: ties stay in first-seen order.
    keys.sort(Comparator.comparingDouble((String key) -> scores.get(key)).reversed());
    return keys.stream().map(hits::get).toList();
}
```

Результаты полнотекстового и семантического поиска объединяются по местам, а не по баллам: фрагмент получает сумму
`1 / (60 + место)` по каждому списку, где он есть. Найденное обоими поисками поднимается наверх. Баллы двух
поисков несравнимы и не используются.

---

## 8. Фронтенд: единые статусы

### 8.1 Карта статусов

`frontend/src/utils/status.js`, строки 16–22

```js
const LABELS = {
  overdue: { student: 'Просрочено', teacher: 'Просрочено' },
  soon: { student: 'Скоро', teacher: 'Скоро' },
  submitted: { student: 'Сдано', teacher: 'Ждёт оценки' },
  graded: { student: 'Оценено', teacher: 'Оценено' },
  upcoming: { student: 'Впереди', teacher: 'Впереди' },
}
```

`frontend/src/utils/status.js`, строки 71–77

```js
export function statusOf({ status, deadline = null, excused = false } = {}, now = new Date()) {
  if (status === 'GRADED') return 'graded'
  if (status === 'SUBMITTED' || status === 'COMPLETED') return 'submitted'
  if (status === 'OVERDUE' || status === 'LATE') return 'overdue'
  if (excused) return 'upcoming'
  return deadlineStatus(deadline, now)
}
```

Пять состояний, у каждого свой цвет на всех страницах: просрочено (красный), скоро (жёлтый), сдано (синий), оценено
(зелёный), впереди (серый). `statusOf` переводит любой статус API (задачи, календаря, журнала оценок) в одно из них.
Сданная работа подписана для студента «Сдано», для преподавателя «Ждёт оценки».

### 8.2 Компонент StatusBadge

`frontend/src/components/ui/StatusBadge.jsx`, строки 21–40

```jsx
export default function StatusBadge({
  status, audience = 'student', label, late = false, size = 'sm', title, className = '', ...props
}) {
  if (!ICONS[status]) return null
  // Late: the alarm clock takes the place of the state's icon (as in TaskStateBadge); the colour stays.
  const Icon = late ? AlarmClock : ICONS[status]
  const text = label ?? statusLabel(status, audience)
  const lateMark = late && !String(text).includes(LATE_LABEL)
  return (
    <span
      className={`${badgeClass(`status-${status}`, size)} ${className}`}
      title={title ?? (lateMark ? `${text}, ${LATE_LABEL}` : undefined)}
      {...props}
    >
      <Icon aria-hidden="true" />
      {text}
      {lateMark && <span className="sr-only">, {LATE_LABEL}</span>}
    </span>
  )
}
```

Бейдж берёт цвет и значок по состоянию, поэтому цвет никогда не единственный признак. Сдача с опозданием не меняет
цвет: значок заменяется будильником, а экранный диктор и подсказка добавляют «с опозданием».

---

## 9. Пример ответа API: `GET /api/v1/courses/{id}/gradebook`

Ответ для teacher@demo.kz, курс INF210 (демо-данные). Сокращено: 1 из 4 заданий, 1 из 6 студентов, 2 из 4 ячеек.

```json
{
  "courseId": 1,
  "courseCode": "INF210",
  "courseTitle": "Базы данных",
  "assignments": [
    {
      "id": 1,
      "title": "Лабораторная работа 1 - ER-модель",
      "deadline": "2026-11-20T23:59:00",
      "maxScore": 10,
      "status": "ACTIVE",
      "average": 7.75,
      "graded": 4
    }
  ],
  "students": [
    {
      "id": 5,
      "fullName": "Алия Нурланова",
      "email": "student1@demo.kz",
      "cells": [
        {
          "assignmentId": 1,
          "taskId": 24,
          "status": "GRADED",
          "score": 10,
          "submittedAt": "2026-11-19T18:30:00",
          "late": false
        },
        {
          "assignmentId": 2,
          "taskId": 5,
          "status": "SUBMITTED",
          "score": null,
          "submittedAt": "2026-11-27T18:30:00",
          "late": false
        }
      ],
      "total": 10,
      "percent": 16.7
    }
  ],
  "maxTotal": 60,
  "averageTotal": 8.33,
  "averagePercent": 13.9,
  "generatedAt": "2026-12-01T11:23:27.0814012"
}
```

`cells` идут в том же порядке, что и `assignments`. `status` ячейки — `GRADED`, `SUBMITTED`, `LATE` или
`NOT_SUBMITTED`. `percent` — доля набранного от суммы максимальных баллов (`maxTotal`). Средние считаются только по
выставленным оценкам.
