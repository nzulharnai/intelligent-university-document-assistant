# Спринт 6: карта кода и тестов

Где лежит код каждой истории, какой фрагмент показать преподавателю, какие тесты его проверяют и как запустить
только эти тесты. Номера строк — по ветке `feature/ui-polish`. Код бэкенда спринта 6 в ней такой же, как в
`feature/sprint6`.

- Бэкенд — пути от `backend/src/main/java/com/university/docassistant/`, тесты — от
  `backend/src/test/java/com/university/docassistant/`.
- Фронтенд — пути от `frontend/src/`.
- Строки метода указаны от его объявления до закрывающей скобки, без аннотаций над ним.

## Как запускать тесты

Нужен запущенный PostgreSQL на `localhost:5432` с базой `doc_assistant_test` (как в README, раздел «Тесты на
PostgreSQL»). Без параметров `it.db.*` классы `*PostgresTest` пропускаются. Каждую команду можно вставить в
PowerShell целиком: она сама переходит в `backend` и выставляет JAVA_HOME на JetBrains Runtime 21.

Все команды ниже проверены 01.12.2026. В каждом разделе указано, сколько тестов прошло: везде 0 ошибок и 0 пропусков.
Шаблон `Класс*` запускает и вложенные (`@Nested`) классы теста. `Класс#метод1+метод2` запускает только эти
методы.

---

## US-17. Проверка полноты силлабуса

**В интерфейсе:**
- преподаватель или деканат → документ-силлабус → карточка «Проверка силлабуса»;
- деканат → «Силлабусы» (`/admin/syllabi`).

| Слой | Файл | Метод / компонент | Строки |
|---|---|---|---|
| API | `controller/SyllabusCheckController.java` | `get` — `GET /api/v1/documents/{id}/syllabus-check` | 33–35 |
| API | `controller/SyllabusCheckController.java` | `recheck` — `POST /api/v1/documents/{id}/syllabus-check` | 40–42 |
| API | `controller/SyllabusCheckController.java` | `summary` — `GET /api/v1/admin/syllabi` | 47–51 |
| Сервис | `service/SyllabusCheckService.java` | `afterDocumentProcessed` — запуск после загрузки | 137–146 |
| Сервис | `service/SyllabusCheckService.java` | `evaluate` — сначала словарь, потом ИИ только по недостающим разделам | 239–293 |
| Сервис | `service/SyllabusCheckService.java` | `occursIn` — цитата ИИ должна быть в тексте | 363–366 |
| Сервис | `service/SyllabusCheckService.java` | `notifyTeacher` — уведомление о неполном силлабусе | 413–427 |
| Словарь | `service/SyllabusKeywords.java` | `RULES` — заголовки и подсказки на рус./каз./англ. | 59–126 |
| Словарь | `service/SyllabusKeywords.java` | `find`, `matchesClues` | 132–159, 166–172 |
| Фронтенд | `components/SyllabusCheckCard.jsx` | `SyllabusCheckCard`, показана в `pages/DocumentPage.jsx` (строка 177) | |
| Фронтенд | `pages/SyllabiPage.jsx` | `SyllabiPage`, маршрут `/admin/syllabi` | |

**Ключевой фрагмент:** `service/SyllabusCheckService.java` 280–289 и 363–366 — цитата ИИ, которой нет в тексте
документа, отклоняется, поэтому ИИ не может «придумать» раздел.

**Тесты:**
- `service/SyllabusKeywordsTest`:
  - вложенные `Russian`, `Kazakh`, `English` — каждый раздел на трёх языках;
  - `NoFalseHits`: `anAssignmentsMaximumScoreIsNotAGradingPolicy`, `oneMentionOfAWeekIsNotAPlan`,
    `aTeacherOrARoomAloneAreNotContacts`;
  - `theCompleteDemoSyllabusHasAllFourSections`.
- `service/SyllabusCheckServiceTest`:
  - `aCompleteSyllabusNeedsNoAi`;
  - `theAiIsAskedOnlyAboutMissingSectionsAndOnlySeesTheMaskedText`;
  - `aQuoteTheAiMadeUpIsRejected`;
  - `aRealQuoteIsAcceptedWhateverItsCaseAndSpacing`;
  - `aQuoteTooShortToProveAnythingIsRejected`;
  - `anIncompleteSyllabusNotifiesItsTeacherWithTheMissingSections`;
  - `aStudentOfTheCourseGets403AndNothingIsChecked`.
- `service/SyllabusCheckPostgresTest`: `checksAreStoredReadBackAndSummarizedForTheDeansOffice`,
  `theTeacherIsNotifiedOnceAndTheCheckGoesWithItsDocument`.
- `controller/SyllabusCheckControllerSecurityTest`: `aStudentGets403Everywhere`,
  `aTeacherReachesTheDocumentButNotTheSummary`.
- `service/SyllabusDemoDataTest`: `inf210IsComplete`, `mat101IsComplete`, `css305LacksContactsGradingAndLiterature`.

**Команда** (проверено: 57 тестов):

```powershell
cd C:\Users\Akzhol\Downloads\PMprojects\intelligent-university-document-assistant\backend
$env:JAVA_HOME = "C:\Users\Akzhol\.jdks\jbr-21.0.11"
.\mvnw.cmd test "-Dtest=SyllabusKeywordsTest*,SyllabusCheckServiceTest,SyllabusCheckPostgresTest,SyllabusCheckControllerSecurityTest,SyllabusDemoDataTest" "-Dsurefire.failIfNoSpecifiedTests=false" "-Dit.db.url=jdbc:postgresql://localhost:5432/doc_assistant_test" "-Dit.db.user=postgres" "-Dit.db.password=postgres_password"
```

---

## US-18. Журнал оценок курса

**В интерфейсе:** преподаватель курса или деканат → курс → вкладка «Журнал оценок» → «Скачать Excel».

| Слой | Файл | Метод / компонент | Строки |
|---|---|---|---|
| API | `controller/GradebookController.java` | `gradebook` — `GET /api/v1/courses/{courseId}/gradebook` | 32–34 |
| API | `controller/GradebookController.java` | `export` — `GET /api/v1/courses/{courseId}/gradebook.xlsx` | 38–46 |
| Сервис | `service/GradebookService.java` | `gradebook` — проверка прав (`GRADE_WORK`) | 60–64 |
| Сервис | `service/GradebookService.java` | `export` — .xlsx и запись `GRADEBOOK_EXPORTED` в журнал | 67–77 |
| Сервис | `service/GradebookService.java` | `build` — три запроса, итоги и средние | 79–124 |
| Сервис | `service/GradebookService.java` | `cell` — состояние ячейки | 132–148 |
| Excel | `service/GradebookXlsxWriter.java` | `write`; `studentRow` с формулами `SUM` и % | 69–79; 207–228 |
| Фронтенд | `components/CourseGradebook.jsx` | `CourseGradebook`; вкладка в `pages/CoursePage.jsx` (строки 60, 144–145) | |
| Фронтенд | `utils/gradebook.js` | `filterStudents`, `fileNameFromDisposition`, `gradingLink` | |

**Ключевой фрагмент:** `service/GradebookService.java` 79–86 — весь журнал курса строится тремя запросами
(задания, студенты, ячейки) при любом числе студентов.

**Тесты:**
- `service/GradebookPostgresTest`:
  - `cellsTotalsAndAveragesOfEveryState`;
  - `theXlsxHoldsTheSameNumbersAndIsJournaled`;
  - `anotherTeacherAndStudentsAreRefused`;
  - `aCourseWithoutAssignmentsOrStudentsIsEmptyNotBroken`.
- Фронтенд: `utils/gradebook.test.js`.

**Команда** (проверено: 4 теста):

```powershell
cd C:\Users\Akzhol\Downloads\PMprojects\intelligent-university-document-assistant\backend
$env:JAVA_HOME = "C:\Users\Akzhol\.jdks\jbr-21.0.11"
.\mvnw.cmd test "-Dtest=GradebookPostgresTest" "-Dsurefire.failIfNoSpecifiedTests=false" "-Dit.db.url=jdbc:postgresql://localhost:5432/doc_assistant_test" "-Dit.db.user=postgres" "-Dit.db.password=postgres_password"
```

---

## US-19. Журнал действий (аудит)

**В интерфейсе:** деканат → «Журнал» (`/admin/audit`): фильтры, «Проверить целостность», «Скачать CSV».

| Слой | Файл | Метод / компонент | Строки |
|---|---|---|---|
| API | `controller/AuditController.java` | `list` — `GET /api/v1/admin/audit` | 43–53 |
| API | `controller/AuditController.java` | `verify` — `GET /api/v1/admin/audit/verify` | 56–58 |
| API | `controller/AuditController.java` | `actions` — `GET /api/v1/admin/audit/actions` | 61–63 |
| API | `controller/AuditController.java` | `export` — `GET /api/v1/admin/audit/export` (CSV) | 67–84 |
| Запись | `service/AuditService.java` | `record` — запись события; `append` — вставка с хешем | 132–143; 145–160 |
| Хеш | `service/AuditHash.java` | `compute` — SHA-256 записи | 31–45 |
| Проверка | `service/AuditJournalService.java` | `verify` — проход по цепочке | 110–139 |
| Проверка | `service/AuditJournalService.java` | `list`, `exportCsv` | 87–93, 146–156 |
| База | `config/AuditLogMigration.java` | `run` — колонки, цепочка старых записей, триггеры | 52–79 |
| Событие | `service/SubmissionService.java` | `download` — пишет `SUBMISSION_DOWNLOADED` | 198–209 |
| Фронтенд | `pages/AuditPage.jsx` | `AuditPage`, маршрут `/admin/audit` | |

**Ключевой фрагмент:** `config/AuditLogMigration.java` 68–77 — триггеры PostgreSQL отклоняют `UPDATE`, `DELETE` и
`TRUNCATE` на `audit_log`, поэтому запись нельзя изменить даже прямым SQL.

**Тесты:**
- `service/AuditHashTest`:
  - `theHashIsSha256OfTheLengthPrefixedFieldsInOrder`;
  - `everyFieldAndThePreviousHashChangeIt`;
  - `textMovedBetweenNeighbouringFieldsChangesTheHash`;
  - `csvFieldsAreQuotedAndFormulasDefused`.
- `service/AuditChainPostgresTest`:
  - `threeEventsMakeAnIntactChain`;
  - `aManualUpdateIsRefusedByTheTrigger`;
  - `deleteAndTruncateAreRefusedByTheTriggers`;
  - `anEntryChangedBehindTheTriggersBreaksTheChainThere`;
  - `aDeletedEntryBreaksTheChainAtTheNextOne`;
  - `concurrentWritersNeverTakeTheSamePreviousHash`;
  - `theJournalFiltersAndTheExportIsRecorded`.
- `controller/AuditControllerSecurityTest`:
  - вложенный `Controller`: `aStudentGets403Everywhere`, `aTeacherGets403Too`, `theDeanVerifies`;
  - вложенный `Service`: `aTeacherIsRefusedAndTheAttemptIsJournaled`.
- `qa/Sprint4QaPostgresTest`, вложенный `SubmissionDownloadJournal`: `downloadJournaled`.

**Команда** (проверено: 19 тестов):

```powershell
cd C:\Users\Akzhol\Downloads\PMprojects\intelligent-university-document-assistant\backend
$env:JAVA_HOME = "C:\Users\Akzhol\.jdks\jbr-21.0.11"
.\mvnw.cmd test "-Dtest=AuditHashTest,AuditChainPostgresTest,AuditControllerSecurityTest*,Sprint4QaPostgresTest*SubmissionDownloadJournal" "-Dsurefire.failIfNoSpecifiedTests=false" "-Dit.db.url=jdbc:postgresql://localhost:5432/doc_assistant_test" "-Dit.db.user=postgres" "-Dit.db.password=postgres_password"
```

---

## US-21. Календарь сроков сдачи

**В интерфейсе:** студент или преподаватель → «Календарь» (`/calendar`): «Скачать .ics», «Подписка» → «Сбросить ссылку».

| Слой | Файл | Метод / компонент | Строки |
|---|---|---|---|
| API | `controller/CalendarController.java` | `calendar` — `GET /api/v1/calendar` | 60–64 |
| API | `controller/CalendarController.java` | `download` — `GET /api/v1/calendar.ics` | 68–70 |
| API | `controller/CalendarController.java` | `subscribeLink` — `GET /api/v1/calendar/subscribe-link` | 74–77 |
| API | `controller/CalendarController.java` | `resetLink` — `POST /api/v1/calendar/subscribe-link/reset` | 81–87 |
| API | `controller/CalendarController.java` | `subscription` — `GET /api/v1/public/calendar/{token}.ics`, без входа | 91–93 |
| API | `controller/CalendarController.java` | `link` — адрес подписки из `PUBLIC_URL` | 95–101 |
| Сервис | `service/CalendarService.java` | `calendar`; `ics` | 80–94; 111–124 |
| Сервис | `service/CalendarService.java` | `status` студента; `teacherEvents` («сдали N из M») | 191–203; 205–220 |
| Токен | `service/CalendarTokenService.java` | `getOrCreate`, `reset`, `resolve` | 58–74, 78–82, 86–91 |
| Токен | `service/CalendarTokenService.java` | `newToken`, `hash`, `encrypt` | 97–101, 103–110, 112–124 |
| Формат | `service/IcsWriter.java` | `write`, `escape`, `fold` | 29–66, 69–96, 103–125 |
| Фронтенд | `pages/CalendarPage.jsx` | `CalendarPage`, маршрут `/calendar` | |
| Фронтенд | `components/CalendarSubscribeDialog.jsx` | `CalendarSubscribeDialog` | |
| Фронтенд | `utils/calendar.js` | `monthGrid`, `groupByDay`, `toneOf` | |

**Ключевой фрагмент:**
- `service/IcsWriter.java` 42–62 — событие с постоянным `UID` и временем в UTC, поэтому повторный импорт не создаёт
  дублей;
- `service/CalendarTokenService.java` 97–124 — токен из `SecureRandom`, в базе только его SHA-256 и копия под
  AES-GCM.

**Тесты:**
- `service/CalendarPostgresTest`:
  - `aStudentSeesOnlyTheCoursesTheyAreEnrolledInWithTheirOwnState`;
  - `theTeacherSeesHowManyHandedIn`;
  - `theSubscriptionTokenIsHashedStableAndDeadAfterAReset`;
  - `aBadRangeIsRefused`.
- `service/IcsWriterTest`:
  - `escapesBackslashSemicolonCommaAndEveryLineBreak`;
  - `foldsLongLinesAtSeventyFiveOctetsWithoutSplittingCharacters`;
  - `writesACalendarWithUtcTimesStableUidsAlarmAndCrlf`;
  - `summaryFallsBackToTheCourseTitleWithoutACode`;
  - `anEmptyCalendarIsStillValid`.
- Фронтенд: `utils/calendar.test.js`, `utils/status.test.js`.

**Команда** (проверено: 9 тестов):

```powershell
cd C:\Users\Akzhol\Downloads\PMprojects\intelligent-university-document-assistant\backend
$env:JAVA_HOME = "C:\Users\Akzhol\.jdks\jbr-21.0.11"
.\mvnw.cmd test "-Dtest=CalendarPostgresTest,IcsWriterTest" "-Dsurefire.failIfNoSpecifiedTests=false" "-Dit.db.url=jdbc:postgresql://localhost:5432/doc_assistant_test" "-Dit.db.user=postgres" "-Dit.db.password=postgres_password"
```

---

## Коротко: US-14, US-15, US-16 (спринт 5)

### US-14. Вопросы ИИ по своим курсам

**В интерфейсе:** «ИИ-ассистент» (`/assistant`): вопрос по всем курсам или по одному, «История», лимит вопросов.

| Слой | Файл | Метод / компонент | Строки |
|---|---|---|---|
| API | `controller/AiController.java` | `ask` — `POST /api/v1/ai/ask`; `conversations`, `conversation`, `deleteConversation`, `limits` | 64–68; 72–93 |
| Сервис | `service/AiConversationService.java` | `ask` — разговор, история, лимит; `save` | 98–130; 208–240 |
| Лимит | `service/AiQuestionLimiter.java` | `acquire` — 30 в час и 200 в сутки на пользователя | 67–101 |
| Поиск | `service/DocumentQnaService.java` | `askAll`, `answerFromCourses` — ответ по всем курсам пользователя | 264–275, 277–301 |
| Фронтенд | `pages/AssistantPage.jsx`, `components/AiChat.jsx`, `components/CourseChat.jsx` | `AssistantPage`, `AiChat`, `CourseChat` | |

**Ключевой фрагмент:** `service/AiQuestionLimiter.java` 67–101 — личный лимит вопросов к ИИ с временем, когда можно
спросить снова.

**Тесты:**
- `service/AiConversationServiceTest` (11): `aContinuedConversationKeepsItsScopeAndGivesTheModelTheEarlierTurns`,
  `anotherUsersConversationIsNotFound`, `aFailedAnswerIsNotSavedAndDoesNotCountAgainstTheLimit` и другие.
- `service/AiQuestionLimiterTest` (5): `theHourlyLimitStopsTheNextQuestionAndSaysWhenToAskAgain`,
  `theDailyLimitCountsTheLast24Hours` и другие.
- `qa/Sprint5AcceptancePostgresTest`: `aConversationIsSavedListedReadAgainAndContinued`,
  `conversationsGoWithTheirCourseAndTheirUser`.
- Фронтенд: `utils/chatHistory.test.js`.

**Команда** (проверено: 18 тестов):

```powershell
cd C:\Users\Akzhol\Downloads\PMprojects\intelligent-university-document-assistant\backend
$env:JAVA_HOME = "C:\Users\Akzhol\.jdks\jbr-21.0.11"
.\mvnw.cmd test "-Dtest=AiConversationServiceTest,AiQuestionLimiterTest,Sprint5AcceptancePostgresTest#aConversationIsSavedListedReadAgainAndContinued+conversationsGoWithTheirCourseAndTheirUser" "-Dsurefire.failIfNoSpecifiedTests=false" "-Dit.db.url=jdbc:postgresql://localhost:5432/doc_assistant_test" "-Dit.db.user=postgres" "-Dit.db.password=postgres_password"
```

### US-15. Источник ответа

**В интерфейсе:** под ответом ИИ — источники, «Показать в документе» (подсвеченный фрагмент во вкладке «Текст»),
пометка «Не найдено в документах».

| Слой | Файл | Метод / компонент | Строки |
|---|---|---|---|
| Поиск | `service/DocumentQnaService.java` | `fuse` — Reciprocal Rank Fusion полнотекстового и семантического поиска | 346–361 |
| Источники | `service/DocumentQnaService.java` | `cited` — только процитированные источники | 698–729 |
| Источники | `service/DocumentQnaService.java` | `checkQuote`, `locate` — цитата и её место в тексте | 799–815, 840–874 |
| Фронтенд | `components/AiChat.jsx` | источники, «Не найдено в документах» (строка 425), «Показать в документе» (строка 769) | |
| Фронтенд | `components/DocumentTextPanel.jsx`, `utils/fragments.js` | `DocumentTextPanel` — подсветка; `fragmentLink`, `locateFragment` | |

**Ключевой фрагмент:** `service/DocumentQnaService.java` 346–361 — объединение двух поисков по местам в выдаче, а не
по несравнимым баллам.

**Тесты:**
- `service/DocumentQnaServiceTest` (50): `answersFromRelevantChunksAndReturnsOnlyCitedSources`,
  `noInformationAnswerHasNoSources` и другие.
- `service/DocumentQnaPostgresTest` (5): `studentQuestionNeverGetsTeacherOnlyOrOtherCourses` и другие.
- `service/SemanticSearchPostgresTest` (5): `aQuestionInOtherWordsFindsTheLectureOnNormalization`,
  `semanticSearchNeverReachesTeacherOnlyOrOtherCoursesDocuments` и другие.
- Фронтенд: `utils/fragments.test.js`.

**Команда** (проверено: 60 тестов):

```powershell
cd C:\Users\Akzhol\Downloads\PMprojects\intelligent-university-document-assistant\backend
$env:JAVA_HOME = "C:\Users\Akzhol\.jdks\jbr-21.0.11"
.\mvnw.cmd test "-Dtest=DocumentQnaServiceTest,DocumentQnaPostgresTest,SemanticSearchPostgresTest" "-Dsurefire.failIfNoSpecifiedTests=false" "-Dit.db.url=jdbc:postgresql://localhost:5432/doc_assistant_test" "-Dit.db.user=postgres" "-Dit.db.password=postgres_password"
```

### US-16. Недели курса

**В интерфейсе:** курс → «Материалы» → «По неделям»: план из силлабуса, перенос документов и заданий, скрытые недели,
фильтры.

| Слой | Файл | Метод / компонент | Строки |
|---|---|---|---|
| API | `controller/CourseWeekController.java` | `weeks`, `updateWeeksCount`, `setTopic`, `setHidden`, `acceptAll`, `suggest`, `setDocumentWeek`, `acceptSuggestion` (`/api/v1/courses/{id}/weeks…`, `/api/v1/documents/{id}/week…`) | 40–86 |
| Сервис | `service/CourseWeekService.java` | `setHidden`; `setDocumentWeek`; `acceptAll`; `overview` | 126–142; 146–160; 181–193; 221–245 |
| План | `service/CourseWeekPlanService.java` | `planFromSyllabus` — темы недель из силлабуса | 106–129 |
| Фронтенд | `components/CourseDocuments.jsx` | `CourseDocuments`, `WeeksView` (строка 345), `DocumentFilters` (строка 246) | |

**Ключевой фрагмент:** `service/CourseWeekService.java` 126–142 — скрыть или показать неделю может только тот, кто
управляет курсом (`Permission.MANAGE_COURSE`). Что скрытая неделя с её документами пропадает только у студентов,
проверяет `aHiddenWeekAndItsDocumentsAreGoneForTheStudentOnly`.

**Тесты:**
- `service/CourseWeekServiceTest` (8): `studentsAndTeachersOfOtherCoursesCannotChangeWeeks`,
  `aStudentNeverGetsTheSuggestedWeekOfADocument` и другие.
- `service/CourseWeeksPostgresTest` (7), `service/CourseWeekPlanServiceTest` (6).
- `qa/Sprint5AcceptancePostgresTest`:
  - `aHiddenWeekAndItsDocumentsAreGoneForTheStudentOnly`;
  - `aSyllabusPlanDoesNotShowAHiddenWeekAgain`;
  - `assignmentsAreCountedInTheirWeeksAndHoldTheWeeksCount`;
  - `documentsAreFilteredByCategoryAndUploadDate`.

**Команда** (проверено: 25 тестов):

```powershell
cd C:\Users\Akzhol\Downloads\PMprojects\intelligent-university-document-assistant\backend
$env:JAVA_HOME = "C:\Users\Akzhol\.jdks\jbr-21.0.11"
.\mvnw.cmd test "-Dtest=CourseWeekServiceTest,CourseWeeksPostgresTest,CourseWeekPlanServiceTest,Sprint5AcceptancePostgresTest#aHiddenWeekAndItsDocumentsAreGoneForTheStudentOnly+aSyllabusPlanDoesNotShowAHiddenWeekAgain+assignmentsAreCountedInTheirWeeksAndHoldTheWeeksCount+documentsAreFilteredByCategoryAndUploadDate" "-Dsurefire.failIfNoSpecifiedTests=false" "-Dit.db.url=jdbc:postgresql://localhost:5432/doc_assistant_test" "-Dit.db.user=postgres" "-Dit.db.password=postgres_password"
```

---

## Тесты фронтенда

Из корня проекта. Проверено: везде 0 ошибок.

| Файл | Истории | Тестов |
|---|---|---|
| `utils/gradebook.test.js` | US-18 | 4 |
| `utils/calendar.test.js` | US-21 | 4 |
| `utils/status.test.js` | US-18, US-21 (единые статусы) | 6 |
| `utils/chatHistory.test.js` | US-14 | 9 |
| `utils/fragments.test.js` | US-15 | 3 |

```powershell
cd C:\Users\Akzhol\Downloads\PMprojects\intelligent-university-document-assistant\frontend
node --test src/utils/gradebook.test.js src/utils/calendar.test.js src/utils/status.test.js src/utils/chatHistory.test.js src/utils/fragments.test.js
```
