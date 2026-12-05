# Changelog

## Final audit fixes

Branch `audit/final-submission`. Issue register: `deliverables/02-issue-register.md` of the audit package.

- **Sessions end on a password reset (ISS-02).** Tokens carry `pwd`, an HMAC-SHA256 (under the signing key) of the
  password hash they were issued for; `JwtAuthenticationFilter` rejects a token whose stamp no longer matches, so a
  reset by e-mail code logs out every earlier session. Google accounts (no password) get no stamp; tokens issued
  before this change have none and keep working until they expire (24 h).
- **Password resets are journaled (ISS-03):** new action `PASSWORD_RESET` («Сброс пароля»).
- **Public demo needs its own JWT secret (ISS-01).** `JwtSecretGuard` stops the startup when the public development
  secret from `application.example.yml` would be used while `PUBLIC_URL` or `CORS_ALLOWED_ORIGIN_PATTERNS` is set;
  on localhost it only warns. README «Демо по публичной ссылке» sets `JWT_SECRET`.
- **Frontend loads pages on demand (ISS-04):** every page except the login page is a `React.lazy` chunk; the main
  bundle went from 716 kB to 411 kB and the Vite "chunks larger than 500 kB" warning is gone.
- **Removed unused Vite template files (ISS-05):** `src/assets/hero.png`, `react.svg`, `vite.svg`, `public/icons.svg`.
- **Tests:** `JwtAuthenticationFilterTest` (11), `JwtSecretGuardTest` (5), `PasswordResetTest` (9, the first tests of
  the reset flow); `LoginRateLimitTest` and `TeacherRequestTest` follow the new `generateToken` signature.

## UI/UX: единая дизайн-система

Frontend only (branch `feature/ui-polish`): no backend, API, routing or permission changes, no new dependencies, the
palette unchanged. Manual checks: [docs/sprint6-manual-test-checklist.md](docs/sprint6-manual-test-checklist.md),
section «UI/UX».

- **Tokens** (`index.css`). Five task-state colours as aliases of the palette, so the dark theme needs nothing new:
  `status-overdue` red, `status-soon` yellow, `status-submitted` blue, `status-graded` green, `status-upcoming` grey
  (each with `-soft` and `-fg`). Type steps `text-title-mobile` 24, `text-card-title` 16, `text-control` 14,
  `text-caption` 12, `text-micro` 11 (used in the files that changed anyway); `radius-chip` 6 px.
- **One look per state** (`utils/status.js`, `StatusBadge`, `TaskStateBadge`). «Мои задачи», the dashboard, the
  calendar, the gradebook, the grading page and the AI chat show the same state the same way: handed in («Сдано»,
  for the teacher «Ждёт оценки») blue, graded green, overdue red, soon yellow (hourglass), not handed in yet grey
  («Не начато» / «В работе» differ by icon). A late hand-in keeps its colour and gets the alarm clock. One «скоро»
  rule: due within 3 calendar days (the calendar used 72 hours). Task types («Экзамен», «Контроль», «Практика»…) are
  neutral badges with their own icons; buttons and rule badges no longer use the state colours.
- **Texts.** «Срок прошёл до записи» → «Срок истёк до записи на курс», with a tooltip that depends on whether the
  assignment still takes late work. «Дедлайн» → «срок сдачи» (it stays in the sample questions to the AI); «Email»
  everywhere; «Без срока»; the student's menu item «Мои задачи» like the page; the dean's office «Журнал» has the
  tooltip «Журнал действий». The grading page speaks the teacher's words («Не сдано», «Ждёт оценки»). The
  CALENDAR_LINK_INVALID and NOT_A_SYLLABUS errors have Russian text.
- **Components.** `PageContainer` (four widths, two paddings) on every page; `PageMessage` for «не найдено» / «нет
  доступа» / 403; `CourseCode`; `SkeletonList` for the course tabs and the calendar; `Button` variant
  `danger-outline`; hand-made buttons and badges moved to `Button` / `Badge` / `badgeClass`. Headings in two levels
  (page section 20 px, card and dialog 16 px; dialogs were 18 px); page titles 24 / 28 px; radii from the tokens.
- **Accessibility.** The shared keyboard focus ring was a 35 % tint (1.6:1 against white): now a solid 2 px primary
  ring with a 2 px gap (4.8:1, 6.3:1 in the dark theme) in Button and the 30 places that copied it. The
  delete-conversation icon becomes fully visible on keyboard focus too.
- **375 px.** The notifications panel spans the screen under the header (it started 80 px off the left edge); the
  gradebook's pinned «Студент» column is 9rem below sm; the audit log and the syllabi list are cards below sm
  (DocumentVaultPage and AdminPage keep their tables). **1024 px:** nav links are px-2 from lg, px-3 from xl and
  never wrap, so the dean's office menu (seven items, «ИИ-ассистент» wrapped) fits on one line (measured in headless
  Chrome).
- **Tests.** `status.test.js` (states, labels, the calendar-day «скоро» rule); `calendar.test.js` updated for
  `submitted` / `graded` and calendar days.

## Sprint 6 — demo seed and documentation

- **Demo seed.** `DemoDataSeeder`, only with `app.demo.seed=true` (`DEMO_SEED`, default false; in
  `application.example.yml`). Runs on `ApplicationReadyEvent`, so after every startup migration, in one transaction; a
  failure is logged and the app keeps running. Creates what is missing: admin@ (ROLE_ADMIN), teacher@, teacher2@, student@ and
  student1..5@demo.kz (Demo12345, BCrypt, e-mail confirmed); INF210 and CSS305 (teacher@demo.kz), MAT101
  (teacher2@demo.kz); every student in every course, enrolled 01.09.2026; 8 assignments with deadlines 20.11–12.12.2026
  at 23:59; hand-ins (a small `.txt` through `StorageService`) and grades with feedback so that each course's gradebook
  has every state (graded, waiting for a grade, «—», «Просрочено»). Idempotent: users by e-mail, courses by code,
  assignments by course and title (`AssignmentTitles.normalize`), enrollments `ON CONFLICT DO NOTHING`, hand-ins and
  grades only on untouched tasks; existing rows are never changed (a course with another teacher gets a WARN). No
  documents. Test: `DemoDataSeederPostgresTest` (counts, the four states per course, BCrypt, a second run creates
  nothing, existing account and course kept).
- **US-19: hand-in downloads journaled.** `SubmissionService.download` writes `SUBMISSION_DOWNLOADED` («Скачивание
  сданной работы») for every file served (the student's own included), with target `SUBMISSION` («Сданная работа»),
  the submission id and the course; a refusal (403) or a missing file writes none. Tests: `SubmissionServiceTest`,
  `Sprint4QaPostgresTest` (the audit_log columns).
- **README.** «Seed при запуске backend», the Sprint 6 endpoints, how to check the `audit_log` triggers.

## Sprint 6 — US-21 deadline calendar

Manual checks: [docs/sprint6-manual-test-checklist.md](docs/sprint6-manual-test-checklist.md).

- **API.** `GET /calendar?from&to` (yyyy-MM-dd, both included, at most 366 days; without them the current month).
  A student gets the assignments of the courses they are still enrolled in with their own state (`GRADED`,
  `SUBMITTED`, `OVERDUE` as «Мои задачи» decides it, `NOT_SUBMITTED`); a teacher (and ADMIN) the assignments of the
  courses they teach with `submittedCount` / `studentCount` («сдали N из M»). Each event has the in-app `link`.
- **iCalendar.** `GET /calendar.ics`: the last month and the next six, written by hand (`IcsWriter`, no library):
  PRODID, `X-WR-CALNAME:UniDocs — дедлайны`, `X-WR-TIMEZONE:Asia/Almaty` (the app zone), one VEVENT per assignment
  with `UID:assignment-<id>@unidocs` (stable, so a re-import or a refresh updates instead of duplicating), DTSTAMP,
  DTSTART/DTEND in UTC (the event ends at the deadline, 30 minutes long), `SUMMARY:<КОД>: <название>`, DESCRIPTION
  with the course, deadline, state and the link, `URL`, a VALARM a day before. TEXT escaping of `\ ; ,` and line
  breaks, folding at 75 octets without splitting a UTF-8 character, CRLF.
- **Subscription.** `GET /calendar/subscribe-link` creates or returns the user's token (32 bytes of SecureRandom,
  base64url); table `calendar_tokens` holds its SHA-256 (lookup) and an AES-GCM copy under a key derived from
  `app.jwt.secret` (so the same link comes back; never stored in the clear). `POST /calendar/subscribe-link/reset`
  issues a new one, the old one is 404 (`CALENDAR_LINK_INVALID`) at once; journaled as `CALENDAR_LINK_RESET`.
  `GET /public/calendar/{token}.ics` needs no login: SecurityConfig permits only `GET /api/v1/public/calendar/*`.
  New setting `app.public-url` (`PUBLIC_URL`): the backend origin for the link; empty = taken from the request.
- **«Сдали N из M».** `GET /courses/{id}/assignments` carries `submittedCount` / `studentCount` for the course's
  teacher and ADMIN (two extra queries per page); students do not get them.
- **Frontend.** «Календарь» in the navbar (student, teacher): month grid Monday first with ‹ › and «Сегодня», chips
  coloured by state (просрочено red, сдано green, ≤ 3 days yellow), a click on a day lists its deadlines with links;
  below 640 px a list by date. «Скачать .ics»; «Подписка» dialog with the link, «Копировать», the Google Calendar steps
  («Другие календари → + → По URL»), the warning that it only works when the site is reachable from the internet, and
  «Сбросить ссылку». On the course's assignments the teacher sees «сдали N из M», a link to grading.
- **Tests.** `IcsWriterTest` (escaping, folding of Cyrillic and emoji, UTC times, stable UID, CRLF),
  `CalendarPostgresTest` (no other or left courses for a student, own states, teacher's counts, the .ics window, token
  stored hashed, same link again, 404 after reset, bad ranges), `calendar.test.js` (grid, tones).

## Sprint 6 — US-18 course gradebook

Manual checks: [docs/sprint6-manual-test-checklist.md](docs/sprint6-manual-test-checklist.md).

- **API.** `GET /courses/{id}/gradebook` and `GET /courses/{id}/gradebook.xlsx`, for the course teacher and ADMIN
  (`Permission.GRADE_WORK` through `AccessControlService`); students and other teachers get 403. Three queries
  whatever the course size: the assignments (all of them, closed ones too, by deadline), the enrolled students (by
  name) and every task of the course's assignments of those students.
- **Cells.** `GRADED` (the grade), `SUBMITTED` («Ждёт оценки», with `late` for a late hand-in), `LATE` («Просрочено»:
  nothing handed in after the deadline, not for a student who enrolled after it) and `NOT_SUBMITTED` («—»). Per student
  the sum of the grades and the % of the max scores (assignments without a max score are not in the %); per assignment
  the average of its grades.
- **Excel.** One sheet «Оценки»: course code, title and export time on top, the header block (assignments, deadlines,
  max scores) and the ФИО column frozen, widths by content, grades as numbers, «не сдано» an empty grey cell,
  «просрочено» light red, «ждёт оценки» light yellow, «Итого» `=SUM(…)`, «%» and «Средний балл» as formulas too,
  evaluated before saving. File name `<КОД>_оценки_<дд.мм.гггг>.xlsx` with `filename*=UTF-8''…`; CORS now exposes
  `Content-Disposition` so the browser keeps that name. Every download is journaled as `GRADEBOOK_EXPORTED`
  («Выгрузка журнала оценок») with the course's `course_id`.
- **Dependencies.** `org.apache.poi:poi-ooxml` 5.5.1. All POI modules (also Tika's `poi-scratchpad`) are kept at that
  version, with commons-io 2.21.0, commons-lang3 3.19.0 and commons-codec 1.20.0: with Spring Boot's commons-lang3
  3.13 Tika's PDF/Office parsing failed with `NoSuchMethodError`.
- **Frontend.** Course page tab «Журнал оценок» (teacher, ADMIN): the table scrolls both ways with the header, the
  student column and the averages row pinned; «Ждёт оценки» opens the grading page with that hand-in in the dialog
  (`?task=…&from=gradebook`, «К журналу оценок» back); search by name or e-mail; «Скачать Excel»; empty states
  «В курсе пока нет заданий» / «На курсе пока нет студентов». The tab loads again whenever it is shown and when the
  window gets the focus back, so new grades appear without reloading the page.
- **Tests.** `GradebookPostgresTest` (2 students × 2 assignments with every state: cells, totals, %, averages; the
  .xlsx read back with POI, formulas evaluated, fills and freeze panes; the journal entry; another teacher and a
  student get 403; an empty course), `gradebook.test.js` (search, file name from Content-Disposition).

## Sprint 6 — US-17 syllabus completeness check

Manual checks: [docs/sprint6-manual-test-checklist.md](docs/sprint6-manual-test-checklist.md).

- **Four required sections** (`SyllabusSection`): teacher's contacts, grading policy, week-by-week plan, literature.
  Only documents of the existing category `SYLLABUS` are checked; no new category was needed.
- **Step 1, no AI.** `SyllabusKeywords` is the one dictionary (Russian, Kazakh, English), searched over the document's
  chunks line by line: a heading («Политика оценивания», «Әдебиет», «Office hours») is enough; clue words count only
  together (an e-mail with «консультации», a share in % with «экзамен»), and numbered weeks only from two lines. So the
  «Максимальный балл: 20» under an assignment is not a grading policy, and one «Неделя 7» is not a plan.
- **Step 2, AI.** Only for the sections step 1 missed: one `chatJson` over `masked_text` asking for an exact quote per
  section. The quote must occur in the text (case, ё and spacing normalized, at least 12 characters); otherwise the
  section stays missing.
- **Storage.** `syllabus_checks`, one row per document (unique `document_id`, removed with the document or course):
  status COMPLETE / INCOMPLETE / FAILED, `checked_at`, sections as jsonb (found, quote up to 300 characters, chunk,
  page — null, chunks carry no pages —, method KEYWORD / AI). The SHA-256 of the dictionary version and the masked
  text is kept: the same text gives the stored result without calling the AI (unless it was FAILED, or keyword-only
  and the AI is now on).
- **When.** After every background processing of a document (upload, OCR, reclassify, re-analysis), in the same AI
  thread, never failing it; at startup once for syllabi uploaded before (`SyllabusCheckBackfill`); by hand with
  `POST /documents/{id}/syllabus-check`.
- **Failures.** A rate limit, timeout or unreadable AI answer keeps the keyword result and makes the check FAILED with
  a message; «Проверить заново» repeats it. Without AI the keywords decide (INCOMPLETE with a note).
- **Notification.** A new INCOMPLETE result sends `SYLLABUS_INCOMPLETE` to the course teacher (bell, and e-mail if on)
  with the missing sections; an unchanged result is not sent again; a mail problem never fails the check.
  `SyllabusCheckMigration` rebuilds `notifications_type_check` so existing databases accept the new type.
- **API.** `GET`/`POST /documents/{id}/syllabus-check` for the course teacher and ADMIN (409 `NOT_A_SYLLABUS` for
  other documents); `GET /admin/syllabi?onlyIncomplete=&courseId=` for ADMIN. A student gets 403 from all of them.
- **Frontend.** The card «Проверка силлабуса» on a syllabus page (badge «Полный» / «Неполный», ✓/✗ per section,
  «Показать, где найдено» with the quote, a hint for what is missing, «Проверить заново»); the admin page «Силлабусы»
  (`/admin/syllabi`) with «Только неполные», a course filter and rows that open the document.
- **Tests.** `SyllabusKeywordsTest`, `SyllabusDemoDataTest` (INF210 and MAT101 complete, CSS305 without contacts,
  grading and literature, from the real demo files), `SyllabusCheckServiceTest` (AI mocked: a made-up quote rejected,
  AI failure, no second AI call, notification, student 403), `SyllabusCheckControllerSecurityTest`,
  `SyllabusCheckPostgresTest`.

## Sprint 5 — semantic search in the AI assistant

The teacher's remark: search by meaning, not only by words. Manual checks: "Semantic search" in
[docs/sprint5-manual-test-checklist.md](docs/sprint5-manual-test-checklist.md).

- **Hybrid retrieval.** `DocumentQnaService` takes the top 20 chunks of full-text search (`text_tsv`, as before) and
  the top 20 by meaning (`SemanticChunkSearch`: the question's vector against the chunks', cosine similarity), merges
  them by Reciprocal Rank Fusion (k = 60, `fuse`) and puts the best 8 (course) or 5 (document) into the prompt.
  Duplicates are dropped as before. Both searches get the same allowed courses and the same filter for students
  (`VISIBLE_TO_STUDENTS_SQL`) in WHERE, so other chunks are never ranked at all. Sources, citations and quote checks
  work unchanged.
- **Local embeddings.** `OnnxTextEmbedder`: `intfloat/multilingual-e5-small` (384 dimensions, ~100 languages including
  Russian and Kazakh) in ONNX through `dev.langchain4j:langchain4j-embeddings` 1.24.1-beta34. No external API, no
  pgvector; the jar grows by ~90 MB (ONNX Runtime and the tokenizer for all platforms). The model is loaded once in
  the background (~9 s on the development laptop), where a chunk takes ~60 ms on the CPU and a question less.
- **The model is installed by a script**, `scripts/download-model.ps1` / `.sh`: a fixed Hugging Face revision
  (`614241f6…`), the SHA-256 of `model.onnx` and `tokenizer.json` checked, already-correct files not downloaded again,
  `backend/models/` git-ignored. Settings: `app.embedding.enabled`, `model-dir`, `batch-size`, `min-similarity`.
- **Storage.** `document_chunks.embedding real[]`, added by `DocumentSearchSchema` (idempotent, with a partial index on
  the chunks still to embed). The vector is computed from the chunk's content, which is cut from `masked_text`.
- **Backfill and new documents.** `ChunkEmbeddingIndexer`, on one background thread: after startup for every chunk
  without a vector (in batches of 32, progress in the log every 10 s, then
  `Semantic search: N of M chunk(s) have embeddings`); after each `DocumentChunkService.index` (upload, OCR,
  re-masking), after commit. Startup and uploads never wait for it.
- **Fallback.** Without the model files, with `app.embedding.enabled=false`, if the model fails to load or a question
  cannot be embedded, or for chunks not embedded yet: full-text search alone, exactly as before, with one WARN in the
  log and nothing shown to the user.
- **Quality, honestly.** On a databases lecture set e5-small puts "что такое нормальные формы", "как ускорить поиск
  строк", "когда сдавать лабу" and a Kazakh question about normal forms first. For "как убрать избыточность в таблицах"
  the normalization fragment is third of six ("в таблицах" pulls towards the JOIN lecture), which is enough to bring it
  into the context; before, full-text search did not find it at all. `multilingual-e5-base` and `bge-m3` (2–5 times
  larger) did no better on this question.
- **Tests.** `OnnxTextEmbedderModelTest` (the real model; skipped without it), `OnnxTextEmbedderTest` (no model, no
  error), `DocumentQnaServiceTest` (RRF, a fragment found only by meaning with its verified quote, the same allowed
  courses), `SemanticSearchPostgresTest` (the synonym question finds the normalization lecture through the hybrid;
  without the model it is full-text as before; teacher-only and other courses' chunks are never returned even when
  they are a perfect match; the backfill and the migration are idempotent).

## Sprint 5 — UX fixes, second review

The teacher's next remarks: sources the user can check, quick scrolling, a shorter dashboard, a clearer task card,
long file names. Manual checks: "UX fixes, second review" in
[docs/sprint5-manual-test-checklist.md](docs/sprint5-manual-test-checklist.md).

### Checkable sources (US-15)

- **A quote per cited fragment.** The system prompt (rule 11) asks the model to back every statement citing [n] with
  an exact word-for-word quote from that fragment, at most 300 characters, and to answer as JSON
  `{"answer": "…", "citations": [{"fragment": n, "quote": "…"}]}`. The reply is read leniently
  (`DocumentQnaService.parseReply`): a ```` ```json ```` fence or text around the object is fine; plain text, broken
  JSON or an object without `answer` is the answer itself, without quotes, as before. A fragment the model quoted is a
  source even when it forgot the [n] in the text. The request still goes through `chat` (not JSON mode), so a model
  that answers in plain text keeps working.
- **The server checks each quote** (`checkQuote`): it must occur in the fragment's text, ignoring case and runs of
  spaces and line breaks; quotation marks and an ellipsis at the ends are dropped. `SourceSnippetDto` has `quote` (the
  fragment's own text when found; the model's text, masked, when not), `quoteVerified`, `quoteStart` / `quoteEnd`
  (in the masked text, like the fragment's offsets), and the document's `weekNumber` and `uploadedAt` (the chunk
  queries select them). Answers saved before read with `quoteVerified: false`.
- **The source card** shows the quote marked inside the fragment and "✓ Цитата найдена в документе", or "Не удалось
  подтвердить цитату — проверьте источник сами" (with the model's quote, "в тексте фрагмента её нет"); under the name:
  the course, "Фрагмент N", "Неделя N", "загружен ДД.ММ.ГГГГ". "Открыть документ" became "Открыть файл" (the document's
  "Просмотр", with the same rights as before).
- **"Показать в документе"** adds `qfrom` / `qto` to the address: the "Текст" tab marks the quote strongly and the rest
  of the fragment lightly ("Выделена цитата, на которую сослался ИИ; вокруг — весь фрагмент"); the marks are readable
  in the dark theme too. Without a confirmed quote the whole fragment is marked as before.

### Pages

- **"Наверх" / "Вниз"** (`components/ScrollButtons.jsx`, on every page): only on a page longer than two screens;
  "Наверх" after scrolling half a screen, "Вниз" until the end. Bottom right, above the chat input (it is marked
  `data-scroll-avoid` and the buttons rise above it), aria-labels, the focus ring, no animation under
  `prefers-reduced-motion`. The AI chat has "К последнему сообщению" when its history is scrolled up.
- **Tasks.** The dashboard shows "Ближайшие задачи": the 5 nearest still to hand in and "Все задачи (N)". The new page
  `/tasks` (students; also "Задачи" in the menu) has "Все", "К сдаче", "Просрочено", "Сдано", "Оценено" in the address
  (`?state=`), the course and a search over title, description and course (in the browser, over at most 1 000 loaded
  tasks). The dashboard's cards and the AI chat's task cards open it. The right column of the student's dashboard is
  sticky. "Ближайшие дедлайны" (the same tasks again) is gone.
- **Task card.** One row: the status on the left, "Сдать" / "Сдать заново" on the right (the reason it is blocked under
  it). The student's own status select says "отмечаете сами; «Сдано» и «Оценено» поставит система". "Моё решение: 1"
  is "Мои сдачи (1)", shown once something is handed in. The submissions logic moved to `hooks/useTaskSubmissions`.
- **File names** are cut in the middle with the extension kept ("Силлабус INF210…данных.docx",
  `utils/fileNames.js`, `components/FileName.jsx`); the full name is the tooltip and what a screen reader reads.
- **Self-audit fixes:** the menu labels from 1024 px; no keyboard hint under the chat input on a phone; "Курсы" shows
  "Не удалось загрузить курсы" with "Повторить" instead of a toast over an empty page; the upload's course field is red
  only after a try without a course; a week picked by hand says where the document went; an empty course says what
  to do; "Практическая работа 4" instead of "Practice 04".

### Tests

650 backend tests with PostgreSQL (`doc_assistant_test`), 0 failures, 1 skipped (the real-Tesseract smoke test); 36
frontend unit tests (`npm test`). New: `DocumentQnaServiceTest` (a real quote is confirmed with its place, across
line breaks and spaces; an invented one is not; a quoted fragment is a source; replies without quotes, broken JSON and
plain text read as before; the prompt asks for quotes), `DocumentQnaPostgresTest` (the chunk query gives the upload
date and week), `utils/fragments.test.js` (qfrom/qto), `utils/fileNames.test.js`. The `ChunkHit` stubs of three test
classes got the two new getters; no expectation changed.

### Known limitations

- Whether the model really gives quotes depends on the model; without them every source says "Не удалось подтвердить
  цитату — проверьте источник сами".
- A quote is looked for inside its fragment only, not across two neighbouring fragments.
- The task search runs in the browser over the tasks loaded for the filter (at most 1 000).

## Sprint 5 — UX fixes after review

The teacher did not accept Sprint 5 (US-14, US-15, US-16): the site was hard to use. This section fixes the UI and UX
problems found in the review. Manual browser checks per role: the "UX fixes after review" section of
[docs/sprint5-manual-test-checklist.md](docs/sprint5-manual-test-checklist.md).

| # | Problem | Now |
|---|---|---|
| 1 | AI answers showed `**`, `-` and `1.` as text | Markdown rendered safely; citations stay clickable inside it |
| 2 | A "no information" answer was grey italics; the empty chat said the AI reads documents only | an answer like any other (with the tag "Не найдено в документах"); the empty chat names documents, assignments and the student's tasks |
| 3 | The chat was gone after "Показать в документе" and back | kept in the browser tab; "Новый разговор" starts over |
| 4 | "а третья?" after "когда сдавать лабораторную 2?" was not understood outside a saved conversation | every chat sends its last messages; they reach the AI as separate messages |
| 5 | Four AI chats, three with the same look and different names | one main chat on "ИИ-ассистент"; the dashboard links to it; the course and document chats say their scope |
| 6 | The course page was one long column | tabs "Материалы", "Задания", "Студенты", "Вопрос ИИ", kept in the address |
| 7 | Dashboard cards "Всего файлов", "Доступ", "Текущие права доступа" said nothing useful | per role, what needs attention now |
| 8 | "Хранилище", "Хранилище документов", "Документы", "Панель деканата", "Деканат" for the same places | one name per place |
| 9 | "Фрагмент №4 · символы 2 389–3 367" | "Фрагмент 4" |
| 10 | Suggested questions that often got "нет информации" | questions answered from assignments and tasks |
| 11 | Registration without mail waited 15 s for "Сервер не ответил вовремя" | 503 `MAIL_NOT_CONFIGURED` at once with a clear text |

### AI chat (US-14, US-15)

- **Markdown (1).** `components/MarkdownText.jsx` with the parser `utils/markdown.js`, no new dependencies and no
  `dangerouslySetInnerHTML`: paragraphs, bulleted and numbered lists with one nested level, `**bold**`, `*italic*`,
  `_italic_`, `` `code` ``, fenced code blocks, headings and a rule. It builds React elements, so HTML in an answer is
  shown as text. Bracketed text is never parsed for emphasis, so `[1]`, `[2, 3]`, `[file_2.pdf, фрагмент 3]`,
  `[задание N]` and `[задача N]` stay buttons inside bold text and list items. Unit tests: `npm test` (Node's built-in
  runner, also in CI).
- **"No information" (2)** has the normal answer style; the tag "Не найдено в документах" stays. The empty chat says
  "ИИ отвечает по документам и заданиям ваших курсов" (a student: "… и по вашим задачам") "Под ответом видно, откуда он
  взят"; the document chat names its document.
- **The chat survives a source and the way back (3).** `utils/chatHistory.js` keeps the chat on screen in
  `sessionStorage` under "endpoint | course or all | user id", at most the last 30 messages, every access in
  try/catch (a blocked or full storage just means the chat is not kept). The assistant page also keeps the course
  picked in "Где искать ответ". "Новый разговор" in the chat header asks first (ConfirmDialog), then clears the chat;
  a saved conversation stays in "История". Logging out, or a 401, removes every kept chat. A document opened from the
  assistant page links back "К ИИ-ассистенту".
- **Follow-ups everywhere (4).**
  - `POST /ai/ask`, `/courses/{id}/ask` and `/documents/{id}/ask` take an optional `history`: `[{role: "user" |
    "assistant", text}]`. The server keeps the last 6 messages with a known role and a text, each cut to 2 000
    characters; other messages are dropped, never an error.
  - A saved conversation's own turns win over the sent history (they are what was really answered).
  - The earlier turns go to the AI as separate `user` / `assistant` messages between the system prompt and the
    question (`AiClientService.chat(system, history, user)`), both masked like the question
    (`DocumentPrivacyService.maskQuestion`). The system prompt then ends with `[ПРЕДЫДУЩИЕ СООБЩЕНИЯ ДИАЛОГА]`: they
    only explain the question, facts and citations come from the blocks of this prompt. This replaces the
    `[ПРЕДЫДУЩИЕ ВОПРОСЫ ЭТОГО ДИАЛОГА]` block in the user message and its 600-character answers.
  - The fragment search adds the previous question's words, now in the document chat too.
  - The user, the course (`authorizeCourse`) or the document (`getViewable`) and the scope are checked before any
    of this, so the history never widens what is searched or sent.
  - The frontend sends the conversation's questions and answers, without sources and without failed questions.
- **One main chat (5).** The dashboard has no chat; the card "Спросить ИИ-ассистента" opens `/assistant`. The course
  chat is "Вопрос ИИ по этому курсу" (the "Вопрос ИИ" tab), the document chat "Вопрос ИИ по этому документу" (the
  document tab "Вопрос ИИ").
- **Source card (9):** "Фрагмент 4"; the character offsets are only in the link.
- **Suggested questions (10)** on "ИИ-ассистент": "Какие дедлайны на этой неделе?", "Когда сдавать лабораторную 2?" and,
  for a student, "Какие у меня пропущенные задания?".

### Course page (US-16) and dashboard

- **Tabs (6).** "Материалы" (upload and documents by week), "Задания", "Студенты" (the course's teacher and ADMIN only)
  and "Вопрос ИИ", in `?tab=`; the old `/courses/{id}#assignments` opens "Задания". WAI-ARIA tabs: the arrows, Home and
  End move between them; the panels stay mounted, so a question in flight or a half-filled form survives a switch.
  Links from the AI chat, an upload and the grading page open "Задания"; a document opened from a tab links back to it.
- **Dashboard cards (7)**, each a link to where to act:
  - student: "Ближайший дедлайн" (title and date), "Просрочено", "Мои курсы";
  - teacher: "Работ на проверку" (handed in, not graded, students still enrolled), "Подсказок ИИ по неделям" (not
    accepted), "Мои курсы";
  - dean's office: "Заявки на роль преподавателя", "Пользователи", "Курсы".

  New `GET /api/v1/dashboard/teacher-summary` → `{toReview, weekSuggestions, courses}` for the teacher's cards:
  `GRADE_WORK` (403 for a student), over the courses of `AccessControlService.scope` (taught ones; all for ADMIN).
  The other cards use `/tasks/upcoming`, `/tasks/my/summary`, `/courses`, `/admin/teacher-requests` and `/admin/stats`.
- **Names (8).** "Документы" for the menu item, the page, its back link and the dashboard card (no "Хранилище"); its
  subtitle is "Документы ваших курсов" (teacher), "Документы курсов, на которые вы записаны" (student), "Все документы"
  (dean's office). The admin page and its card are "Деканат", as in the menu and the role name; "Курсы" on the
  dashboard and the join page.

### Registration without mail (11)

- `EmailService.requireConfigured()`: when `MAIL_USERNAME` is empty or the example value (`your-…`,
  `…@example.com/.org/.net`), registration, a new verification code and password reset answer at once with 503
  `MAIL_NOT_CONFIGURED` "Отправка писем не настроена на сервере. Обратитесь в деканат", before anything is written. The
  startup log warns once. Password reset answers the same for every address, so it still reveals no accounts.
- The frontend waits 45 s (not 15 s) for registration and a new code, which go through SMTP.

### API and error codes

| Change | Who |
|---|---|
| `history` (optional) in `POST /ai/ask`, `/courses/{id}/ask`, `/documents/{id}/ask` | as before for each endpoint |
| `GET /api/v1/dashboard/teacher-summary` | TEACHER, ADMIN; 403 for STUDENT |
| `MAIL_NOT_CONFIGURED` (503), Russian text in `CODE_MESSAGES` | registration, new code, password reset |

No database changes.

### Tests

644 backend tests with PostgreSQL (`doc_assistant_test`), 0 failures, 1 skipped (the real-Tesseract smoke test); 29
frontend unit tests (`npm test`). New: `utils/markdown.test.js`, `utils/chatHistory.test.js`, `MailNotConfiguredTest`,
`DashboardServiceTest`; new cases in `DocumentQnaServiceTest` (history as separate masked messages, the 6 messages and
2 000 characters, document follow-ups, no other course through the history, a foreign course refused before any
search), `AiConversationServiceTest` (the sent history for a new conversation, saved turns win), `AiClientServiceTest`
(the messages of the request), `GradingPostgresTest` and `CourseWeeksPostgresTest` (the dashboard counts).

Changed expectations of existing tests (item 4 changes the prompt format):
`DocumentQnaServiceTest.aFollowUpIsSearchedWithThePreviousQuestionAndSeesTheEarlierTurnsMasked` became
`…AndSendsTheEarlierTurnsAsMaskedMessages` (the turns are separate messages, not a block in the user message), and
`withoutHistoryThePromptIsTheQuestionAlone` became `withoutHistoryTheQuestionIsTheOnlyMessage` (no two-argument
`userPrompt`; the 600-character limit is now 2 000).

### Known limitations

- The chat kept for "Показать в документе" lives in the browser tab (`sessionStorage`): another tab or a closed
  browser starts empty; saved conversations are still in "История".
- An answer that arrives after the user left the page is not kept (the question is).
- The local PostgreSQL tests need `doc_assistant_test` with a UTF-8 locale (see README): with `LC_CTYPE=C` the Russian
  full-text search finds nothing and 4 Sprint 5 search tests fail.

## Sprint 5 — acceptance review

The Sprint 5 stories checked against their acceptance criteria in `UniDocs_UserStories_Sprints.xlsx`; what the
section below left open is added here. Manual browser checks: the "Acceptance review" section of
[docs/sprint5-manual-test-checklist.md](docs/sprint5-manual-test-checklist.md). The QA sheets name the cases
QA-AI-014, QA-UI-015 and QA-CRS-016; `Sprint5QaPostgresTest` calls them QA-ASK-014, QA-SRC-015 and QA-WEEK-016.

| Criterion | Before | Now |
|---|---|---|
| US-14 AC-4 Conversations are saved and can be continued later | the chat lived only in the browser tab | saved per user, "История" on the assistant page |
| US-14 AC-5 Per-user limits protect the shared AI quota | only a cap on questions in flight for everyone | 30 questions an hour and 200 a day per user, with the time of the next one |
| US-15 AC-4 An answer without sources is clearly marked | grey italic text | the tag "Не найдено в документах" |
| US-16 AC-1 Documents **and assignments** move between weeks | documents only | assignments too |
| US-16 AC-4 Hidden sections are visible only to the teacher | no hiding | a week can be hidden with its documents |
| US-16 AC-5 Documents can be filtered by category and date | no filter on the course page | category and upload dates |

### US-14 — Saved conversations and question limits

- **Every question to `POST /ai/ask` is saved** with the answer as it was shown (text, sources, assignments, tasks) in
  a conversation of the asking user. The answer has `conversationId`; sending it back continues that conversation in
  the scope it was started with (one course or all of the user's courses; a `courseId` sent with it is ignored).
- **Follow-ups.** The last three turns of the conversation go into the prompt as `[ПРЕДЫДУЩИЕ ВОПРОСЫ ЭТОГО ДИАЛОГА]`,
  masked like the question, each answer cut to 600 characters, marked as context for understanding the question
  only: facts still come only from the blocks of the current prompt. The previous question's words are added to the
  search, so "а третью?" after "Когда сдавать лабораторную 2?" finds the labs.
- **Endpoints, own conversations only** (another user's id is 404 `CONVERSATION_NOT_FOUND`, like a missing one):
  - `GET /ai/conversations` (latest question first, paged, at most 50 a page): title (the first question, at most
    120 characters), course, created and updated time, number of questions;
  - `GET /ai/conversations/{id}`: the conversation with its turns in reading order (at most 100);
  - `DELETE /ai/conversations/{id}`;
  - a conversation holds at most 100 questions, then 409 `CONVERSATION_FULL` "Начните новый разговор".
- **The AI is still called outside any transaction;** the turn is written afterwards in a short one. A question the AI
  could not answer (503) leaves no turn. A conversation deleted in another tab while the AI answered: the answer is
  shown and not saved.
- **Limits (AC-5).** `AiQuestionLimiter` counts every question of a user - the assistant, the course chat and the
  document chat together - in the last hour and the last 24 hours: `app.ai.questions-per-hour`
  (`AI_QUESTIONS_PER_HOUR`, default 30) and `app.ai.questions-per-day` (`AI_QUESTIONS_PER_DAY`, default 200); 0 turns a
  limit off. Over a limit: 429 `AI_QUESTION_LIMIT` "Лимит вопросов к ИИ: 30 в час. Следующий вопрос можно задать через
  12 мин." with `Retry-After`. A question refused (403) or not answered (503) is given back. `GET /ai/limits` returns
  what is left this hour and today.
- **Frontend.**
  - "ИИ-ассистент" has "История": the conversations with their course and number of questions, "Новый" for a new
    one, a click opens one with its sources and continues it, the bin deletes it after a confirmation. Choosing
    another course starts a new conversation. "Осталось N вопросов из 30 в этот час" next to the course select,
    highlighted when three or fewer are left.
  - The course page chat and the dashboard chat ask through `/ai/ask` too, so their questions are saved and
    appear in "История"; within one visit they continue one conversation.
  - A question over the limit shows the server's text in the chat with "Повторить".

### US-15 — "Не найдено в документах"

- An answer the documents do not hold (`hasAnswer: false`) has the tag "Не найдено в документах" above the text.

### US-16 — Assignments in weeks, hidden weeks, filters

- **Assignments in weeks (AC-1).** `assignments.week_number`; `PATCH /assignments/{id}/week` `{"week": n | null}`
  for the course teacher and ADMIN (400 `WEEK_OUT_OF_RANGE` outside 1..weeks count). The students' tasks do not
  change. An AI assignment moved by the teacher is "taken over", so a re-analysis of its document still recognizes it.
  Audited as `ASSIGNMENT_WEEK_SET` "Неделя задания". `AssignmentResponse` has `weekNumber`. The weeks overview counts
  assignments per week (`assignmentCount`) and in "Без недели" (`withoutWeekAssignmentCount`); a student also gets
  the weeks that hold only assignments. `WEEK_IN_USE` now also covers weeks with assignments.
- **Hidden weeks (AC-4).** `course_weeks.hidden`; `PUT /courses/{id}/weeks/{week}/visibility` `{"hidden": true |
  false}` (`MANAGE_COURSE`), audited as `COURSE_WEEKS_CHANGED`. For a student a hidden week and its documents are gone
  everywhere: the weeks overview, the course's documents, search, Q&A retrieval, access by id and the status poll.
  The rule is in the shared `VISIBLE_TO_STUDENTS[_SQL]` and in `AccessControlService.can`. The teacher and ADMIN see the
  week, marked. The topic, the plan and the week's documents and assignments stay; a later syllabus plan never shows
  the week again.
- **Filters (AC-5).** `GET /documents` takes `category` and `from` / `to` (upload dates, `YYYY-MM-DD`, both days
  included; `from` after `to` is 400 `INVALID_PARAMETER`).
- **Frontend.**
  - A week header has an eye button for the teacher: "Скрыть от студентов" / "Показать студентам"; a hidden week is
    dimmed with "Скрыта от студентов", and its panel says students do not see it anywhere.
  - An opened week shows "Задания (N)" above its documents: title, deadline, "Закрыто"; the teacher gets a week
    select on each and a link to its grades. The header counts assignments next to documents.
  - "Документы курса" has a filter bar: "Категория", "Загружены с … по …" and "Сбросить". While a filter is set the
    documents are one list.

### Database (applied automatically at startup, safe with existing data)

| Change | How existing rows are handled |
|---|---|
| `ai_conversations` (user, course, title, created_at, updated_at) | new table; deleted with its user and with its course (`ON DELETE CASCADE`) |
| `ai_conversation_turns` (conversation, question, answer_json, created_at) | new table; deleted with its conversation |
| `assignments.week_number` | nullable: every existing assignment is "Без недели" |
| `course_weeks.hidden` | NOT NULL with `DEFAULT false`: no week is hidden |

No startup migration is needed (`ddl-auto=update` adds all of it).

### Error codes and audit actions

- New error codes, each with a Russian text in `CODE_MESSAGES`: `AI_QUESTION_LIMIT`, `CONVERSATION_NOT_FOUND`,
  `CONVERSATION_FULL`.
- New audit action with a Russian label in the admin log: `ASSIGNMENT_WEEK_SET`.

### Tests

627 backend tests with PostgreSQL (CI green), 1 skipped (the real-Tesseract smoke test). New: `Sprint5AcceptancePostgresTest` (saved conversations with the cascades, hidden weeks in the student's lists and
overview, assignment weeks and `WEEK_IN_USE`, the filters), `AiConversationServiceTest`, `AiQuestionLimiterTest`, new
cases in `DocumentQnaServiceTest` (follow-ups) and `AssignmentEditTest` (assignment weeks).

### Known limitations

- The limits are counted in memory, per server instance, and start again after a restart.
- The document chat (the "Чат с ИИ" tab of a document) is not saved; the assistant, the course chat and the
  dashboard chat are.
- An assignment in a hidden week stays in the students' "Мои задачи" and "Задания курса": hiding a week hides its
  section and documents, not the work students have to do.
- The weeks view loads at most 100 assignments of a course.
- The UI of this review was checked by lint and build in CI only, not in a browser; see the manual checklist.

## Sprint 5 — Ask my courses, answer sources, course weeks

US-14 Ask My Courses in Plain Language, US-15 Show Where an Answer Comes From, US-16 Course Sections by Week. Manual
browser checks: [docs/sprint5-manual-test-checklist.md](docs/sprint5-manual-test-checklist.md). The acceptance cases
QA-ASK-014, QA-SRC-015 and QA-WEEK-016 are `Sprint5QaPostgresTest`: the real services, access control, full-text
search and chunking on PostgreSQL with real commits, a fixed clock, and the AI, mail and file storage mocked.

### US-14 — Questions about the courses

- **Numbers count in the search.** `toTsQuery` keeps numbers of any length ("лабораторная 2" now searches for "2");
  other words still need two characters. Only letters and digits get through, so the expression stays safe.
- **Current assignments in the prompt.** A new block `[АКТУАЛЬНЫЕ ЗАДАНИЯ КУРСА]` lists up to 30 ACTIVE assignments
  of the courses already authorized for the question (a document question: the assignments found in that document):
  course, title, deadline "ДД.ММ.ГГГГ ЧЧ:ММ" or "срок не указан", max score, whether late work is accepted. Titles
  sharing words with the question come first, then the nearest upcoming deadlines. Titles are masked. The prompt
  says a date in the block wins over a date in a document and that the answer must say the deadline was moved; the
  answer cites assignments as `[задание N]`.
- **The student's own tasks and the current date** (found when "какие у меня пропущенные задания?" got "нет
  информации"):
  - the prompt starts with "Сейчас: ДД.ММ.ГГГГ ЧЧ:ММ" from the shared `Clock`;
  - for a STUDENT, `[МОИ ЗАДАЧИ]` lists up to 40 of their own tasks in the authorized courses, overdue first, then
    the nearest deadline: course, title, deadline, state in words (не начато, в работе, сдано, сдано с опозданием,
    оценено, просрочено, срок прошёл до записи, задание закрыто), score and max score. "Просрочено" is the same
    `TaskRepository.OVERDUE` condition as the "Просрочено" filter of "Мои задачи"; the other states follow
    TaskStateBadge. Titles are masked. Only the current user's tasks are read, after the access check;
  - a TEACHER or ADMIN gets no such block; the prompt says personal tasks are for students, and the model then lists
    the upcoming course deadlines;
  - new rules: questions about one's tasks, overdue work and upcoming deadlines are answered from `[МОИ ЗАДАЧИ]` and
    `[АКТУАЛЬНЫЕ ЗАДАНИЯ КУРСА]`, cited as `[задача N]` and `[задание N]`; "no overdue tasks" is an answer, and the
    "нет информации" sentence is only for when no block holds the answer.
- **The question goes to the AI** when at least one block is not empty: fragments, assignments or tasks.
- **Duplicate fragments.** Fragments with the same text (a file uploaded twice) are kept once; three times as many
  are fetched, so the next best fragment takes the freed place.
- **Response.** `SourceSnippetDto` has `courseId` and `courseTitle`. `DocumentAnswerResponse` has `assignments`
  (number, assignmentId, courseId, courseTitle, title, deadline) and `tasks` (number, taskId, courseId, courseTitle,
  title, deadline, state) - only the cited ones - and `citedExplicitly` (the model cited a fragment, an assignment or
  a task). When the model cites only an assignment or a task, `sources` are empty; when it cites nothing, they are the
  whole context, as before.
- **Unchanged:** authorization before retrieval, the masked question, the semaphore and the 503 codes.
- **Frontend.**
  - A page `/assistant` "ИИ-ассистент" for every role (navbar item, dashboard card): "Все мои курсы" or one course
    (`AiChat` got an optional `courseId`, sent in the body); without courses an empty state with a link to "Курсы".
  - Source cards show the course instead of "ID документа".
  - "Задания курса" and "Мои задачи" cards under the sources; `[задание N]` and `[задача N]` in the text are buttons
    like `[n]`; a task card links to "Мои задачи" on the dashboard (`/dashboard#my-tasks`).
  - "ИИ не указал конкретные фрагменты. Показаны все, по которым он отвечал" when `citedExplicitly` is false.

### US-15 — From an answer to its fragment

- **`GET /documents/{id}/text?masked=true`** gives any role the masked copy, which is what Q&A fragments are cut from,
  so a source's offsets point into it. Without the parameter nothing changes (the teacher and ADMIN get the
  original); the access check is the same.
- **"Показать в документе"** in a source card opens `/documents/{id}?tab=text&from=…&to=…` with the fragment's text in
  the router state. The "Текст" tab then loads the masked copy, marks the range, scrolls to it and shows "Показан
  фрагмент, на который сослался ИИ" with "Снять выделение". The teacher also gets an explanation of the copy and
  "Показать оригинал". Placeholders of personal data stay highlighted inside the mark.
- **Stale links.** When the text at the offsets is not the fragment's, the fragment is found by its text; when it is
  not there, the text is shown without a mark and "Документ изменился, фрагмент не найден". `from` and `to` must be
  whole numbers with 0 ≤ from < to, otherwise they are ignored.
- **The document chat keeps its history.** It stays mounted while the document page is open (hidden on other tabs)
  and its sources have "Показать в тексте". Picking a tab by hand drops `from` and `to` from the address.

### US-16 — Course weeks

- **Weeks.** A course has 15 weeks by default, 1..30. A week from the AI is only a hint: it moves nothing until the
  course teacher or ADMIN accepts it, and a student never gets it. A document without a week is normal. Hints for
  documents uploaded before this sprint are computed only when the teacher asks ("Предложить недели"), never at startup.
- **The plan from a syllabus** (`CourseWeekPlanService`): after the analysis of a SYLLABUS, in the same background
  thread, one `chatJson` per part of the masked text answers `{"weeks":[{"week":1,"topic":"..."}]}` (a long text is
  split like `AiTaskExtractionService`). The prompt forbids inventing weeks, treats the text as data and keeps topics
  in the document's language. Weeks outside 1..30, repeats and empty topics are dropped; topics the teacher edited are
  never overwritten (an atomic `INSERT … ON CONFLICT … WHERE edited_by_teacher = false`). A plan with more weeks
  raises the weeks count (at most 30). Then the course's documents without a week and without a hint get one, one by one.
- **The hint for one document** (`WeekSuggestionService`), for LECTURE, ASSIGNMENT and OTHER with text and no week:
  - without the AI: an explicit "Неделя N", "Week N" or "N апта" in the file name or the first 400 characters, N
    within the weeks count, gives N with confidence 1; "Лекция N" is not a week;
  - otherwise, with a plan and a configured AI: one `chatJson` with the plan, the masked file name, the AI summary and
    topics and the first 1 500 characters of the masked text, answering `{"week": n | null, "confidence": 0..1}`.
    Below 0.5 nothing is stored.

  The hint is stored only while the document has no week, so a week set by hand always wins.
- **Where it runs.** After classification and analysis in `DocumentProcessingService` (also after OCR), after an
  analysis queued in `DocumentAnalysisService`, and in a job of its own (`weeksAsync`) for a document with a category
  picked by hand that gets no other job. A failure is logged only: it never marks a document FAILED or holds up its
  assignments, and the services never throw.
- **Endpoints.** Changes need `MANAGE_COURSE`; reading is for the course's members.
  - `GET /courses/{id}/weeks` returns `weeksCount`, the weeks with topic and document count, and the count without a
    week; the teacher also gets every week and `pendingSuggestions`. A student gets only the weeks with documents
    they can see, counted over those (`VISIBLE_TO_STUDENTS_SQL`), and no `pendingSuggestions`.
  - `PUT /courses/{id}/weeks` `{weeksCount}`: below a week a document is in, 409 `WEEK_IN_USE`. Topics and hints past
    the new count are removed.
  - `PUT /courses/{id}/weeks/{week}` `{topic}`: sets or (blank) clears the topic and marks it `edited_by_teacher`.
  - `PATCH /documents/{id}/week` `{"week": n | null}`: sets or clears the week and clears the hint; outside
    1..weeksCount, 400 `WEEK_OUT_OF_RANGE`.
  - `POST /documents/{id}/week/accept`: the hint becomes the week; without one, 409 `WEEK_NO_SUGGESTION`.
  - `POST /courses/{id}/weeks/accept-all` returns `{accepted}`.
  - `POST /courses/{id}/weeks/suggest`: 202 `{documents}`, the hints are computed in the background; 503
    `AI_NOT_CONFIGURED` or `AI_QUEUE_FULL`.
  - `GET /documents` takes `week` (a number or `none`) with `courseId`; anything else, 400 `WEEK_OUT_OF_RANGE`.
    `DocumentResponse` has `weekNumber` and `suggestedWeek` (always null for a student).
- **Audit.** `DOCUMENT_WEEK_SET` "Неделя документа" names the week and whether it was set by hand or an AI suggestion
  was accepted (accept-all writes one record listing the documents); `COURSE_WEEKS_CHANGED` "Изменение недель курса"
  for the weeks count and topics.
- **Frontend.** "Документы курса" switches between "По неделям" and "Списком". "Списком" is the list as before;
  "По неделям" is the default when the course has a plan or a document with a week.
  - Collapsible sections "Неделя N · тема" with their document count, then "Без недели"; a section loads its
    documents when opened. The document row is one component, used by both views.
  - A student sees only the weeks with documents they can see and changes nothing. The teacher sees every week, empty
    ones dimmed.
  - For the teacher:
    - a week select on each document ("Без недели" or 1..weeksCount);
    - "ИИ предлагает: неделя N" with "Принять" and "Другая";
    - "Принять все подсказки (N)", after a confirmation;
    - "Предложить недели", then "ИИ подбирает недели для N документов" while the counters refresh every 4 s for up
      to two minutes;
    - the week's topic edited in its header (Enter saves, Escape cancels);
    - "Настроить недели", with `WEEK_IN_USE` shown under the field;
    - "Загрузите силлабус — ИИ составит план недель и предложит неделю для каждого документа" while the course has no
      plan.

    Sections and counters reload after an upload.

### Database (applied automatically at startup, safe with existing data)

| Change | How existing rows are handled |
|---|---|
| `courses.weeks_count` | NOT NULL with `DEFAULT 15`: every existing course gets 15 weeks |
| `course_weeks` (course_id, week_number, topic ≤ 300, source_document_id, edited_by_teacher) | new table; unique (course_id, week_number); deleted with the course (`ON DELETE CASCADE`); `source_document_id` becomes null when the syllabus is deleted (`ON DELETE SET NULL`), the plan stays |
| `documents.week_number`, `suggested_week`, `suggested_week_confidence` | nullable: every existing document is "Без недели" without a hint |
| index `idx_documents_course_week` (course_id, week_number) | created by Hibernate |

No startup migration is needed (`ddl-auto=update` adds all of it). Checked on a copy of a Sprint 4 database: the first
start adds the columns, the table and the indexes; a second start changes nothing.

### Error codes and audit actions

- New error codes, each with a Russian text in `CODE_MESSAGES`: `WEEK_OUT_OF_RANGE`, `WEEK_IN_USE`,
  `WEEK_NO_SUGGESTION`.
- New audit actions, each with a Russian label in the admin log: `DOCUMENT_WEEK_SET`, `COURSE_WEEKS_CHANGED`.
- All 86 error codes and all 34 audit actions have Russian texts.

### Tests

602 backend tests with PostgreSQL, 92 of them on PostgreSQL; without a database those 92 and the real-Tesseract smoke
test are skipped. New for Sprint 5:
- `Sprint5QaPostgresTest`, `DocumentQnaPostgresTest`, `CourseWeeksPostgresTest`;
- `CourseWeekPlanServiceTest`, `WeekSuggestionServiceTest`, `CourseWeekServiceTest`;
- new cases in `DocumentQnaServiceTest` and `Sprint3QaTest` (QA-SEC-009: `masked=true`).

### Known limitations

- A week hint is computed once per document. A document that already has a hint is not suggested again by
  "Предложить недели", even after the plan changed; the teacher sets the week by hand.
- A new syllabus plan replaces the topics of weeks it names and keeps the others; weeks it no longer names are not
  removed.
- `[МОИ ЗАДАЧИ]` of a question about one document lists the student's tasks of that document's course, not only of
  that document.
- `?week=` is accepted without `courseId` too; the week numbers then match across courses.
- The UI of this sprint was checked by lint and build only, not in a browser; see the manual checklist.

## Sprint 4 — review fixes

Fixes from the review of Sprint 4, on top of the section below, and one change the course teacher asked for. Manual
browser checks: the "Review fixes" section of [docs/sprint4-manual-test-checklist.md](docs/sprint4-manual-test-checklist.md).

### Changed at the teacher's request: drafts removed, AI assignments are published immediately

- **No draft step (replaces US-08 drafts).** Assignments the AI finds in a syllabus or assignment file are created
  `ACTIVE` at once: every enrolled student gets the task and is told (`ASSIGNMENT_PUBLISHED`, one notification per
  analysis, listing the titles). The publication is audited as `ASSIGNMENT_PUBLISHED` ("Публикация заданий") without
  a user, naming the document.
- **Duplicates are skipped.** An AI assignment with the same normalized title (`AssignmentTitles.normalize`: "Лаб.
  работа №1" = "Лабораторная работа 1") and a deadline on the same day as an assignment the course already has (from
  another document, by hand, or found twice in one analysis) is not created; the log names both. Two assignments
  without a deadline count as the same day. Different numbers ("Лаб. 1" / "Лаб. 2") are never duplicates, and other
  courses are never compared. A re-analysis that only words a title differently keeps the existing assignment.
- **Removed:** the status `DRAFT`; `GET /api/v1/courses/{id}/assignments/drafts`, `POST /api/v1/assignments/{id}/publish`,
  `POST /api/v1/courses/{id}/assignments/publish` and `POST /api/v1/assignments/{id}/not-duplicate`; the "looks like"
  mark (`duplicate_of_id`); the error codes `ASSIGNMENT_NOT_DRAFT` and `ASSIGNMENT_IS_DRAFT`; `draftsCount` in the
  document status; the setting `app.ai.auto-publish-assignments` (`AI_AUTO_PUBLISH_ASSIGNMENTS`); the course page's
  "Черновики от ИИ" section.
- **Kept:** editing (`PATCH /api/v1/assignments/{id}`) with the task sync, close / reopen, delete only without student
  work, `DEADLINE_CHANGED` notifications, Rule B (exam answers never become assignments) and the review fixes below.
- **Frontend.** After an upload: "ИИ добавил N заданий из «файл»" with a link to the course's assignments. In
  "Задания курса" an AI assignment has the tag "Найдено ИИ" and its source document; the teacher edits, closes or
  deletes it there. The warning "ИИ обработал документ не полностью — проверьте задания вручную" moved there too.

### Changed

- **Students' course list (found re-joining a course).** `GET /api/v1/courses` answered 500 for every student:
  the query selected the course through `Enrollment`, so the default sort by `title` became `order by e.title`, and
  `Enrollment` has no title (Hibernate `UnknownPathException`). Joining by link opens the course page directly, so
  this showed only when the "Курсы" page was opened, e.g. after leaving and joining again. The student queries
  (`findByStudentId`, `searchByStudentId`) now select from `Course`. Re-joining gives back the old tasks with their
  hand-ins and grades and adds only the missing ones (`Sprint4QaPostgresTest` "Re-joining a course after leaving it").
- **Grading too early (US-11).** Grading a task with nothing handed in made it GRADED, and `SubmissionService` then
  refused the student's work with `SUBMISSION_ALREADY_GRADED` although the deadline had not passed. Now such a task
  is graded only when the assignment has no deadline, the deadline has passed by the shared clock, or the assignment
  is CLOSED; otherwise 409 `GRADE_TOO_EARLY` "Студент ещё может сдать работу до ДД.ММ.ГГГГ ЧЧ:ММ". The check runs
  under the task's row lock. At the deadline itself it is still too early, as a hand-in then is on time. Handed-in
  work is graded at any time; re-grading is unchanged. In the grading dialog "Сохранить" is disabled with the reason
  for such a student, and "Следующий студент" just moves on without saving.
- **Moving a deadline never makes on-time work late (US-10).** The deadline sync recomputed `tasks.late` both ways,
  so moving a deadline earlier marked work handed in on time as late. Now a deadline change can only clear it: new
  late = old late AND `submitted_at` after the new deadline. An extension (or removing the deadline) forgives late
  work, and moving the deadline back does not mark it late again. Hand-ins after the change are judged by the current
  deadline as usual. The 24-hour reminder is still cleared only when the deadline moves later.
- **Max score guard (US-11).** `PATCH /api/v1/assignments/{id}` refuses a `maxScore` below existing grades of the
  assignment with 400 `MAX_SCORE_BELOW_GRADES` "N оценок выше нового максимума — сначала измените их" (the noun agrees
  with N). Clearing `maxScore` is allowed while every grade is within 0..1000. The edit dialog shows the message
  under the field.
- **Closed assignments are not overdue (US-12).** The OVERDUE condition (the "Просрочено" filter and counter) counts
  only tasks of ACTIVE assignments; tasks without an assignment are unchanged. A never-handed-in task of a CLOSED
  assignment (for example closed because its document was deleted) shows the neutral chip "Задание закрыто" and is
  neither overdue nor "к сдаче".
- **Late enrollment (US-12, US-13).** A student who joined after an assignment's deadline used to get it as
  "Просрочено" at once. `tasks.deadline_before_enrollment` is set by the hand-out when the deadline is before the
  student's `enrolled_at`. Such tasks show "Срок прошёл до записи", are not overdue and get no reminder. With
  `allow_late` the student can still hand in, marked late as usual. A deadline moved to the enrollment time or later
  (or removed) clears the flag; a deadline change never sets it.
- **Enrollment time from the shared clock.** `course_students.enrolled_at` is now `LocalDateTime.now(clock)` in the
  app time zone, like deadlines, instead of the database's `now()`, so the two compare correctly.
- **Tests:** each test connection pool has at most 3 connections (`maven-surefire-plugin`). Every `*PostgresTest`
  class keeps its own context and pool for the whole run, and with 10 connections each they exceeded PostgreSQL's
  default `max_connections` of 100.

### Database (applied automatically at startup, safe with existing data)

| Change | How existing rows are handled |
|---|---|
| `tasks.deadline_before_enrollment` | NOT NULL with `DEFAULT false`; then `DeadlineBeforeEnrollmentMigration` sets it once |
| `assignments.status` | `AssignmentStatusMigration`: old `DRAFT` rows become `ACTIVE`, their courses' students get the tasks (no notifications); the check constraint is rebuilt with `ACTIVE`, `CLOSED` only |
| `assignments.duplicate_of_id` | dropped (the draft "looks like" mark) |

`AssignmentStatusMigration` runs first among the startup jobs, so nothing loads a row with the old status; a second
start finds no draft and rebuilds the same constraint. `DeadlineBeforeEnrollmentMigration` sets the flag for assignment tasks whose deadline is before the student's
`course_students.enrolled_at`; without an enrollment row or `enrolled_at` it stays false. It runs once per database:
it then writes a marker comment on the column, so a restart never sets the flag again where a deadline change cleared
it. The backfill and the marker are in one transaction.

### Tests

551 backend tests, 70 of them on PostgreSQL. New: `GradingDeadlinePostgresTest` (grading too early, under the real
row lock), `TaskOverduePostgresTest` (closed assignments, late enrollment, reminders, the migration); new cases in
`TaskSubmissionStatusPostgresTest` (late only cleared), `GradingPostgresTest`, `AssignmentEditTest` and
`GradingServiceTest`. Both new error codes have Russian texts in `CODE_MESSAGES`; all 85 error codes and all 32 audit
actions have Russian texts.

### Known limitations

- `GRADE_TOO_EARLY` follows the deadline only. For an assignment that accepts late work, grading a not-handed-in task
  after the deadline still makes it GRADED, which then refuses a late hand-in.
- The migration takes the current `enrolled_at`. A student who left a course and re-enrolled after a deadline gets
  that task marked "Срок прошёл до записи" although they were enrolled while it was open.
- The grading dialog decides "too early" by the browser's clock; the server's 409 is what counts.


## Sprint 4 — Submissions, grading, tracking, reminders

US-10 Submit Assignment Work, US-11 Grade and Give Feedback, US-12 Track My Assignments, US-13 Deadline Reminders.
Manual browser checks: [docs/sprint4-manual-test-checklist.md](docs/sprint4-manual-test-checklist.md). The
acceptance cases QA-SUB-010, QA-GRD-011, QA-UI-012 and QA-NOT-013 are `Sprint4QaPostgresTest`: the real services
on PostgreSQL with real commits, a fixed clock and mocked mail.

### US-10 — Submitting work

#### Honest submission lifecycle

- **Task statuses.** An assignment task is "Не начато" (PENDING) or "В работе" (IN_PROGRESS), which the student
  sets, then "Сдано" (SUBMITTED) and "Оценено" (GRADED), which only the system sets. A submission makes the task
  SUBMITTED, stores `tasks.submitted_at` (the latest submission) and `tasks.late` (after the deadline), in one
  transaction with the submission rows. A student who sets SUBMITTED, GRADED or COMPLETED by hand, or moves a
  submitted task back, gets 400 `TASK_STATUS_SYSTEM_ONLY`. COMPLETED is left only for legacy tasks without an
  assignment, which keep their free changes. "Ближайшие дедлайны" skip submitted and graded tasks.
- **Moved deadline.** When the deadline changes, `late` is computed again, so an extension removes the late mark.
- **Assignments** get `allow_late` (default true) and `max_score` (1..1000, optional) through
  `PATCH /assignments/{id}` (`allowLate: null` keeps the current value). Tasks get `score`, `feedback`, `graded_at`
  and `graded_by_id` for US-11. `TaskResponse` returns `submittedAt, late, score, maxScore, feedback, gradedAt,
  allowLate`, only to the task's own student.
- **Shared clock.** `ClockConfig` provides one `Clock` in `app.time-zone` (`APP_TIME_ZONE`, default `Asia/Almaty`).
  Submission times and the upcoming list use it.
- **Startup migration** `TaskSubmissionStatusMigration` (idempotent):
  - rebuilds `tasks_status_check`;
  - assignment tasks with a submission → SUBMITTED, with `submitted_at` and `late`;
  - assignment tasks marked COMPLETED without a submission → IN_PROGRESS;
  - legacy tasks stay as they are.
- **Access.** The "own task" check moved to `AccessControlService.authorizeOwnTask`, so denials are now audited.

#### Submission rules and the student UI

- **When a submission is accepted.**
  - The assignment must be ACTIVE (409 `ASSIGNMENT_CLOSED`, as before).
  - The task must not be GRADED (400 `SUBMISSION_ALREADY_GRADED`).
  - After the deadline, only if `allow_late`; otherwise 400 `SUBMISSION_DEADLINE_PASSED`, "Срок сдачи истёк ДД.ММ.ГГГГ ЧЧ:ММ…".

  Late means strictly after the deadline by the shared clock: 23:59:59 at a 23:59:59 deadline is on time. The checks
  run before any file is read and again under a row lock on the task (`SELECT … FOR UPDATE`), so concurrent hand-ins
  and a grade given at the same moment are handled correctly.
- **Versions.** Each hand-in (one request with all its files) is a new `task_submissions.version`. Earlier versions
  stay as history and are never deleted. `SubmissionResponse` has `version` and `current`. Rows from before
  versions existed are version 1 (column default).
- **Audit** `TASK_SUBMITTED`: "version N, K file(s) … , late".
- **Student UI.**
  - Status chip "Сдано с опозданием".
  - Button "Сдать" / "Сдать заново".
  - After the deadline a confirmation "Срок прошёл — работа будет отмечена как сданная с опозданием".
  - When the hand-in is not possible (late work forbidden, closed, graded), the button is disabled and the reason is
    shown next to it.
  - History: the current version first, earlier ones collapsed with their times.
- **Teacher.** The assignment edit dialog has "Разрешить сдачу после срока" and "Максимальный балл". The list of
  students' submissions shows the current version and collapses the earlier ones.

### US-11 — Grading and feedback

- **`PUT /tasks/{id}/grade`** `{score, feedback}`: the course teacher or ADMIN (new `Permission.GRADE_WORK`).
  - The score is 0..`max_score`, or 0..1000 when there is none, with at most one decimal; otherwise 400
    `GRADE_SCORE_INVALID`, which names the range. Feedback holds up to 2000 characters.
  - Any assignment task can be graded, including one with nothing handed in (0 for "не сдано"). The task becomes
    GRADED with `graded_at` (shared clock) and `graded_by`.
  - Re-grading is allowed. Legacy tasks give 400 `TASK_NOT_GRADABLE`.
  - The task row is locked, so a hand-in at the same moment is refused as already graded.
- **`DELETE /tasks/{id}/grade`** takes the grade back: SUBMITTED if something was handed in, otherwise PENDING. It
  does nothing for a task that is not graded.
- **Audit:** `TASK_GRADED` ("old -> new") and `TASK_UNGRADED`, with Russian labels in the admin log.
- **`GET /assignments/{id}/grading?state=ALL|NOT_SUBMITTED|SUBMITTED|LATE|GRADED&page&size`** (teacher, ADMIN):
  - the assignment header and the progress counts;
  - one page of enrolled students by name, with state, `submittedAt`, `late`, score, feedback and the files of the
    current version;
  - a fixed number of queries: rows, files of the whole page in one query, counts.
- **`NotificationEvents.taskGraded(taskId)`**, called after commit; empty until US-13.
- **Teacher page `/courses/:courseId/assignments/:id`**, reached by "Оценки" in the course's assignment list:
  - header with the deadline, the max score and whether late work is accepted;
  - "Сдали X из Y · с опозданием Z · оценено W";
  - filters, the list of students, and "Оценить" / "Изменить".
- **Grading dialog:** the current files, the score "из N", feedback, "Сохранить", "Следующий студент" (saves a
  changed grade first) and "Снять оценку" with confirmation.

### US-12 — "Мои задачи" for students

- **`GET /tasks/my`** filters:
  - `state=ALL|TO_DO|OVERDUE|NOT_STARTED|IN_PROGRESS|SUBMITTED|LATE|GRADED` replaces `status`;
  - `courseId`.

  Sorted by deadline (none last), then id; paged. "Просрочено" means nothing handed in and the deadline strictly
  before now by the shared clock. "К сдаче" means nothing handed in, the deadline not passed and the assignment
  still open. Only the current user's own tasks are returned.
- **`GET /tasks/my/summary`** returns `{toDo, overdue, graded}` over the same tasks.
- **"Мои задачи" page.**
  - Summary "К сдаче: N · Просрочено: M · Оценено: K"; each number applies its filter.
  - State chips and a course filter.
  - Empty states "Задач нет" and "По фильтру ничего не найдено" with "Сбросить фильтры". A failed load shows an
    error with "Повторить".
- **Task card.**
  - The course and a relative deadline hint: "Сегодня до 23:59", "Завтра до …", "Через 2 дня · …", "Просрочено на
    1 день · …".
  - Overdue work has a red edge and the "Просрочено" tag with an icon.
  - Graded work shows "8 / 10" and the teacher's feedback, which expands.

### US-13 — Notifications and deadline reminders

#### Notifications in the site and by e-mail

- **Table `notifications`** (user, type, title, body, link, created_at, read_at; deleted with its user) and
  `users.email_notifications` (default true). Types: `ASSIGNMENT_PUBLISHED`, `DEADLINE_CHANGED`,
  `DEADLINE_REMINDER_24H` (step 2), `TASK_GRADED`, `TEACHER_REQUEST_APPROVED`, `TEACHER_REQUEST_REJECTED`.
- **`NotificationService.notify`** writes the rows in the caller's transaction.
  - E-mails go out only after commit, on the new `mailTaskExecutor` (1–2 threads), and only to users who kept
    e-mails on.
  - A failed or refused e-mail is logged (user id, never the address) and does not undo or fail the action.
  - The e-mail is in the site's blue, with "Открыть в UniDocs" (`app.frontend-url` + link) and "Отключить письма
    можно в профиле".
- **Hooks.**
  - Publishing (a teacher's new assignment, or the AI assignments of one analysis) → `ASSIGNMENT_PUBLISHED` to
    enrolled students, one per student per action, listing the titles.
  - A moved deadline → `DEADLINE_CHANGED` with the old and the new date.
  - A grade → `TASK_GRADED` with "Оценка: 8.5 из 10". It is now sent inside the grading transaction; the e-mail
    still goes after commit.
  - A teacher-role request approved or rejected → the requester.
- **Endpoints, own notifications only:**
  - `GET /notifications` (newest first, paged);
  - `GET /notifications/unread-count`;
  - `POST /notifications/{id}/read` (404 `NOTIFICATION_NOT_FOUND` for an id that is not the user's);
  - `POST /notifications/read-all`;
  - `PATCH /users/me/preferences {emailNotifications}` (audited as `PROFILE_UPDATED`). `UserResponse` has
    `emailNotifications`.
- **Frontend.**
  - A bell in the navbar with the unread count, polled every 60 s and paused while the tab is hidden.
  - A panel with the latest 10; a click marks one read and opens its link. "Прочитать все".
  - A page `/notifications`.
  - "Присылать уведомления на почту" in "Профиль".

#### Deadline reminders

- **Scheduling** (`SchedulingConfig`, `@EnableScheduling`). The job runs on `app.notifications.reminder-cron`
  (`REMINDER_CRON`), by default every 15 minutes in `app.time-zone`; "-" turns it off.
- **What gets a reminder.** `DeadlineReminderService.sendDue()` sends `DEADLINE_REMINDER_24H` ("Срок сдачи «…» —
  завтра в 23:59" / "сегодня в 18:00") to tasks that match all of:
  - status PENDING or IN_PROGRESS;
  - a deadline within the next `app.notifications.reminder-hours` (`REMINDER_HOURS`, default 24);
  - an ACTIVE assignment;
  - a student still enrolled.
- **Once per task.** `tasks.reminder_sent_at` is claimed with an atomic
  `UPDATE … WHERE reminder_sent_at IS NULL AND <still due>`. Only the caller that gets the row sends, so a second
  run or a second instance sends nothing. A deadline moved later clears the claim, so the new deadline is
  reminded of again; one moved earlier keeps it.
- **Batches** of 100 by id, each in its own short transaction. A one-line log "Deadline reminders: N sent" when N >
  0. E-mails go after each batch commits, through `NotificationService`.
- **`POST /api/v1/admin/notifications/run-reminders`** (ADMIN) runs the job now and returns `{sent}`. It is audited
  as `REMINDERS_RUN` ("Запуск напоминаний о сроках").

### Upgrading an existing database

- **On the first start** `TaskSubmissionStatusMigration`:
  - rebuilds `tasks_status_check`;
  - turns assignment tasks with files into SUBMITTED, with `submitted_at` and `late`;
  - turns assignment tasks marked COMPLETED without files into IN_PROGRESS.

  It is idempotent; legacy tasks keep their status.
- **New columns come with defaults**, so existing rows stay valid:
  - `tasks.late` false;
  - `assignments.allow_late` true;
  - `task_submissions.version` 1 (all earlier files become version 1);
  - `users.email_notifications` true;
  - `tasks.reminder_sent_at`, `score`, `feedback`, `graded_*` and `assignments.max_score` stay null.
- **The first reminder run after the upgrade** reminds about every open task due within 24 hours, once.
- **New settings, all optional:**
  - `APP_TIME_ZONE` (default `Asia/Almaty`);
  - `REMINDER_CRON` (default every 15 minutes, `-` turns it off);
  - `REMINDER_HOURS` (default 24).

### Tests

530 backend tests with PostgreSQL. Without a database the 46 PostgreSQL tests and the real-Tesseract smoke test are
skipped. New for Sprint 4:
- `Sprint4QaPostgresTest`, `TaskSubmissionStatusPostgresTest`, `GradingPostgresTest`, `MyTasksPostgresTest`,
  `NotificationPostgresTest`, `DeadlineReminderPostgresTest`;
- `TaskStatusRulesTest`, `SubmissionServiceTest` (rules), `GradingServiceTest`, `MyTasksTest`,
  `NotificationServiceTest`.


## Sprint 3 — review fixes

> The AI draft step described in this section was removed in "Sprint 4 — review fixes" at the course teacher's
> request: AI assignments are now published at once.

Fixes from the review of Sprint 3, on top of the section below. Manual browser checks: the "Review fix" sections of
[docs/sprint3-manual-test-checklist.md](docs/sprint3-manual-test-checklist.md).

### Changed

- **Long documents are analyzed in full.** A text longer than `app.ai.max-input-chars` (now 15 000
  characters, about 5k tokens, so one call fits Groq's free per-minute token limit) used to be cut to one call that
  exceeded the limit; real syllabi over ~15 pages produced no drafts. Deadline extraction now splits the masked text
  on paragraph boundaries and sends the chunks one after another, with the usual retries. Their tasks are merged
  without duplicates (normalized title + deadline); summary and topics come from the first chunk that answered.
  Classification still reads only the beginning. If a chunk still fails, the drafts of the others are saved, existing
  assignments of the document are kept rather than removed, and `documents.ai_extraction_partial` is set: the drafts
  section shows "ИИ обработал документ не полностью — проверьте задания вручную". The next complete analysis clears it.
- **Inserts return only the new id (found by the PostgreSQL tests).** With JDBC generated keys the PostgreSQL driver
  appended `RETURNING *`, so every document insert also sent back the full `text_tsv` vector. Once
  `DocumentSearchSchema` added or rebuilt that column under a pooled connection, inserts failed with "cached plan must
  not change result type". `hibernate.jdbc.use_get_generated_keys=false`, set in code (`JpaSettings`, so it does
  not depend on the uncommitted `application.yml`), makes Hibernate use `INSERT … RETURNING id`.
- **CI** (`.github/workflows/ci.yml`): every push and pull request to `main` and `feature/**` runs all backend tests,
  including the PostgreSQL ones on a PostgreSQL 16 service container, and the frontend lint and build. It needs no
  secrets: AI, Google login, mail, OCR and S3 are off.
- **Google sign-in only when configured.** The Google client is registered only for a client ID that ends with
  `.apps.googleusercontent.com` and a non-empty secret, neither a placeholder (`GoogleLoginSettings`). Otherwise the
  app runs with password login, logs one warning naming the missing variable (never a value), and
  `GET /api/v1/auth/providers` answers `google: false`, so the login page hides the button instead of leading to
  Google's "invalid_client" error. A cancelled Google sign-in returns to the login page with "Вход через Google
  отменён"; other failures with "Не удалось войти через Google"; only the OAuth2 error code is logged.
- **Tests:** 444 backend tests. The 16 PostgreSQL tests (`*PostgresTest`) run in CI and on request (README
  "Тесты"); only the real-Tesseract smoke test stays opt-in. All 77 error codes have Russian texts and all 29 audit
  actions Russian labels.

### Security

- **Scans not checked for personal data.** A PDF or image with less than 100 characters of text and no
  successful OCR is treated as "personal data unknown": OCR queued, running or failed, or OCR switched off. Its
  `pii_count` of 0 counted no text, so it said nothing. For such a scan a student gets 403 `PII_ORIGINAL_RESTRICTED`
  ("Скан ещё не проверен на личные данные…") on view and download, unless the course teacher allowed the original.
  After a successful OCR the usual `pii_count` rule applies. `DocumentResponse.piiUnknown`; the teacher and ADMIN see
  the badge "Скан не проверен на личные данные".
- **Rule C covers failures.** Students never see a document whose AI classification failed
  (`ai_status FAILED`, which includes uploads while the AI is not configured) or whose OCR failed (`ocr_status FAILED`).
  An unrecognized scan typed `OTHER` from its file name is no longer visible to them. The rule
  (`AccessControlService.isHiddenFromStudents`, `DocumentRepository.VISIBLE_TO_STUDENTS[_SQL]`) applies to access by
  id, lists, search, course Q&A retrieval and the batch status poll. "Указать тип вручную" (`MANUAL`) makes the
  document visible according to its visibility. On the course page the teacher and ADMIN get "Требуют проверки: N",
  backed by `GET /api/v1/documents?courseId=…&needsReview=true`; for that course this needs `MANAGE_COURSE`. The upload
  result says why a file is hidden ("ИИ недоступен — укажите тип, чтобы студенты увидели файл").
- **Personal data.**
  - **Teacher phone.** Users have an optional phone, stored as digits only. Any user sets their name and phone in
    "Профиль" in the user menu (`PATCH /api/v1/users/me`; 400 `PHONE_INVALID`; audited as `PROFILE_UPDATED`,
    without values). The course teacher's phone stays readable in the course's documents, like their e-mail.
  - **Re-mask on change.** When a course gets another teacher, or its teacher changes their phone, the course's
    documents are marked outdated and re-masked on a background thread, with chunks rebuilt
    (`CoursePrivacyRemask`, `DocumentPrivacyBackfill.backfillCourses`).
  - **IINs in groups** (6+6 or 4+4+4 digits, one space or dash) follow the IIN rule. Dates, phones, card numbers and
    numbered orders are left alone. `PersonalDataMasker.VERSION` is 2, so stored texts are masked again at the next
    start.
  - **File names.** Students, and anyone who does not manage the course, see file names with personal data masked:
    in lists, search, the document page and text tab, Q&A sources, tasks and assignments, and the
    `Content-Disposition` of downloads. The course teacher and ADMIN see the real name.
  - **Q&A questions** are masked before they are sent to the AI.
  - **Fingerprint.** The public e-mail domains are sorted before hashing, so reordering them triggers no re-mask.
- **Encrypted document store (US-03).** The local storage encrypts every file, documents and task
  submissions alike, with AES-256-GCM when `STORAGE_ENCRYPTION_KEY` is set (`app.storage.encryption.enabled`, default:
  on exactly when a key is set). The format is a `UDENC` header with a version byte and a random 12-byte IV, then
  64 KiB segments, each a GCM message with its own tag. Both directions are streamed, so no file is ever held in memory
  whole, and downloads report the plaintext length. Changed, reordered or cut-off segments fail to decrypt.
  Files without the header are older plain files: they are still read as they are, and at startup
  `StorageEncryptionMigration` encrypts them through a temporary file and an atomic rename. It is idempotent and
  safe if interrupted. The application refuses to start with `enabled=true` and no key, or with a key that is not
  base64 of 32 bytes; the key is never logged. S3 puts carry server-side encryption (`app.storage.s3.sse`, default
  `AES256`; `none` for servers without SSE).

### Database (applied automatically at startup, safe with existing data)

| Change | How existing rows are handled |
|---|---|
| `documents.ai_extraction_partial` | NOT NULL with `DEFAULT false` |
| `users.phone` | nullable, digits only |

Checked by starting the committed Sprint 3 version on an empty database, adding users, a course, documents with
personal data, an active assignment with a student's task in progress and plain files, then starting this version
on it: the new columns were added with their defaults, the texts were masked again (`PersonalDataMasker` version 2)
and their chunks rebuilt, the files were encrypted, and the assignment and the task kept their status. A second start
had nothing to do; a start stopped during the startup jobs was finished by the next one.

### Configuration

New (all optional, defaults shown); see `application.example.yml` and `backend/.env.example`:

| Property | Env variable | Default |
|---|---|---|
| `app.storage.encryption.key` | `STORAGE_ENCRYPTION_KEY` | — (base64 of 32 bytes; encryption off without it) |
| `app.storage.encryption.enabled` | `STORAGE_ENCRYPTION_ENABLED` | empty = on when a key is set |
| `app.storage.s3.sse` | `S3_SSE` | `AES256` |

Changed default: `app.ai.max-input-chars` (`AI_MAX_INPUT_CHARS`) is now `15000` instead of `60000`; it is the size of one
deadline-extraction call, no longer a cut-off. Update your local `application.yml` if it still says `60000`.

### Known limitations

- Masking finds the formats it knows: IINs (also in 6+6 and 4+4+4 groups), KZ phones, e-mails and ID / passport
  numbers. Names and addresses stay, in texts and in file names: "Иванов_А.pdf" stays readable for students. An IIN
  in groups right after "№", "No" or "номер" is taken for an order number unless the "ИИН" label is there too.
- Only the course teacher's own e-mail and phone stay readable; a co-teacher's or a secretary's contacts are masked.
  E-mails cannot be changed in the profile. The background re-mask after a teacher or phone change takes a moment.
  Until it is done, students still see the old masking, and the next start finishes it if the server stopped.
- The AI's answer is shown as it comes. It is built only from masked text and a masked question, so it can only
  repeat a placeholder, but it is not masked again.
- OCR reads only the first 20 pages of a PDF; handwriting and low-quality scans may give poor text, shown as
  "Распознано со скана".
- Storage encryption: without `STORAGE_ENCRYPTION_KEY` the local files stay plain (the startup log warns). The key
  cannot be changed yet: files written with it are unreadable without it, so keep a backup. Tesseract's temporary
  page images during OCR are plain files in the system temp folder, deleted after recognition.
- The PostgreSQL tests (`*PostgresTest`, see README "Тесты") run in CI and locally only on request against
  `doc_assistant_test`, not in the normal local build. The upgrade check above used a small hand-made data set, not
  a copy of a real database.
- Q&A (course and document chat) calls the AI in the request thread, outside any transaction, with at most
  `app.ai.max-concurrent-questions` at once; the rest get 503 `AI_BUSY` after 2 seconds.
- Nothing in the app releases an `EXAM_ANSWERS` document to students: it stays `TEACHER_ONLY`, also after its type is
  changed by hand.
- A published assignment keeps its source document's id and (masked) name for students even after that document is
  hidden from them, e.g. typed `EXAM_ANSWERS` later; the document itself stays closed to them (403).

## Sprint 3 — Review of AI results, personal data protection, OCR

> The AI draft step described in this section was removed in "Sprint 4 — review fixes" at the course teacher's
> request: AI assignments are now published at once.

US-08 (the teacher reviews what the AI found before students see it), US-09 (personal data is masked for students,
search, Q&A and the AI), US-07 (scanned PDFs and images get their text by OCR), plus the UI audit fixes. Manual
browser checks: [docs/sprint3-manual-test-checklist.md](docs/sprint3-manual-test-checklist.md).

### Added

- **AI drafts (US-08).** Assignments and deadlines the AI finds in a syllabus or assignment are created as `DRAFT`:
  students do not see them and get no tasks until the course teacher publishes them. New status `DRAFT` next to
  `ACTIVE` and `CLOSED`. `app.ai.auto-publish-assignments=true` restores the Sprint 2 behavior (published at once).
- **Review endpoints** (course teacher or ADMIN, `MANAGE_ASSIGNMENTS`):
  - `GET /api/v1/courses/{id}/assignments/drafts`;
  - `POST /api/v1/assignments/{id}/publish` and `POST /api/v1/courses/{id}/assignments/publish` (several drafts, all
    or nothing; tasks are handed out once);
  - `PATCH /api/v1/assignments/{id}` (title, requirements, deadline; for `DRAFT`, `ACTIVE` and `CLOSED`);
  - `POST /api/v1/assignments/{id}/close` and `POST …/reopen`;
  - `POST /api/v1/assignments/{id}/not-duplicate`.
- **Edits reach the students' tasks without touching their progress:** title, description and deadline are copied
  into the tasks; statuses and submissions stay. A deadline change of a published assignment is audited with the old
  and new value (`ASSIGNMENT_DEADLINE_CHANGED`) and reported to `AssignmentEvents` (notifications follow in Sprint 4).
  An edited, closed or reopened assignment is "taken over" by the teacher: a later re-analysis of its document never
  changes, duplicates or removes it.
- **Duplicate drafts are marked, never merged:** a new draft that looks like an assignment already in the course
  (the same normalized title, or "Лаб. 1" vs "Лабораторная работа №1" with deadlines at most a day apart; different
  numbers never match) is flagged
  "Похоже на …". The teacher deletes it or clears the mark ("Это другое задание").
- **Masked copy of every text (US-09):** IIN, Kazakh phone numbers, e-mails and ID card / passport numbers are
  replaced with `[ИИН скрыт]`, `[телефон скрыт]`, `[e-mail скрыт]`, `[номер документа скрыт]` in
  `documents.masked_text`. The course teacher's e-mail and e-mails on `app.privacy.public-email-domains` stay readable.
  The AI (classification, deadline extraction, Q&A), snippets, Q&A chunks and full-text search use only the masked
  copy; file names are masked in everything sent to the AI. The original stays in `extracted_text`.
- **Text tab:** `GET /api/v1/documents/{id}/text` returns the original text to the course teacher and ADMIN and the
  masked text to everyone else. "Личные данные: N" badge on documents with personal data.
- **Original files with personal data:** a student gets 403 `PII_ORIGINAL_RESTRICTED` on view and download unless the
  course teacher allowed it (`POST /api/v1/documents/{id}/allow-original`, `…/deny-original`). Every opening of such an
  original, by the teacher, ADMIN or an allowed student, is audited (`PII_ORIGINAL_VIEWED`).
- **OCR for scans (US-07):** a PDF or image with less than 100 characters of text is queued for Tesseract (`rus+kaz+eng`,
  first 20 pages, 120 s timeout). OCR runs only in the background job: OCR → masking and Q&A chunks → classification
  → deadline drafts. The upload never runs it. A failure, a timeout or an empty result keeps the document and marks it
  `ocr_status = FAILED`. Tesseract and its languages are checked once at startup; documents waiting for OCR are queued
  again after a restart.
- **"Нужна проверка" for failed scans** (course teacher or ADMIN, `MANAGE_COURSE`):
  - `POST /api/v1/documents/{id}/category` ("Указать тип вручную"): same rules as an AI result;
  - `POST /api/v1/documents/{id}/ocr/retry` ("Повторить распознавание"): a type the AI chose is chosen again from the
    new text; a type chosen by hand stays.
  - Errors: 409 `DOCUMENT_BEING_PROCESSED`, 409 `OCR_NOT_FAILED`, 503 `OCR_UNAVAILABLE`.
- **Frontend:**
  - "Черновики от ИИ" on the course page (edit, delete, publish, publish all, duplicate mark);
  - "Изменить", "Закрыть задание" and "Открыть снова" on assignments;
  - the "Текст" tab, `PiiBadge`, the restricted-original notice and the "Разрешить студентам оригинал" switch;
  - "Распознаём скан…" while OCR runs, "Распознано со скана", the "Нужна проверка" panel and `SetCategoryDialog`;
  - the upload notice counts drafts for the teacher.
- **UI audit:**
  - responsive navbar with a burger menu and a user menu;
  - confirm dialogs for destructive actions;
  - one date format everywhere (`utils/dates.js`);
  - dialog focus handling (`useDialogFocus`), accessible labels, contrast fixes.
- **README:** section "OCR (распознавание сканов)" with the Windows setup of Tesseract (UB Mannheim, Russian and
  Kazakh language data).
- **Tests:** 364 backend tests (15 opt-in ones skipped by default). `Sprint3QaTest` mirrors QA-AI-008, QA-SEC-009 and
  QA-OCR-007 end to end, with the AI and Tesseract mocked and every request to the AI checked for personal data.

### Changed

- **Student work is never destroyed by teacher or admin actions.** An assignment whose students already worked on it
  (status changed or file handed in) is closed instead of deleted. This covers re-analysis, deleting its document and
  deleting it by hand (409 `ASSIGNMENT_HAS_ACTIVITY`, close it instead). A student who leaves a course keeps their tasks.
- **Upload parsing no longer runs Tika's built-in OCR;** scans go through the background OCR job instead.
- **Full-text search** runs over `masked_text`, so searching for an IIN or a phone number finds nothing.
- **Stable error codes:** every code in `ErrorCodes` has a Russian text in `CODE_MESSAGES`. New audit actions have
  Russian labels in the admin log.

### Security

- Rules A–C from Sprint 2 also cover the new paths: a type set by hand to `EXAM_ANSWERS` becomes `TEACHER_ONLY` and
  is never analyzed; a document being re-recognized is hidden from students again until it is classified.
- Every new endpoint is authorized in its service through `AccessControlService` and `Permission`; there are no role
  checks in the new controller methods.
- No AI or OCR call runs in a request thread or inside a database transaction. The only exception is Q&A (course
  and document chat), which calls the AI in the request thread as before. Jobs are submitted after commit.

### Database (applied automatically at startup, safe with existing data)

| Change | How existing rows are handled |
|---|---|
| `assignments.status` check constraint | rebuilt from the enum to accept `DRAFT` (`AssignmentStatusMigration`); rows keep their status |
| `assignments.ai_match_key`, `assignments.duplicate_of_id` | nullable; `duplicate_of_id` is `ON DELETE SET NULL` |
| `documents.masked_text`, `pii_types`, `pii_scan` | nullable; `DocumentPrivacyBackfill` masks every document with text at startup, 50 per batch, and again when the privacy settings change |
| `documents.pii_count`, `original_allowed_for_students`, `text_from_ocr` | NOT NULL with `DEFAULT 0` / `false` |
| `documents.ocr_status` | nullable (`null` = no OCR needed) |
| `documents.text_tsv` | dropped and recreated once over `masked_text` if it was generated from `extracted_text`; GIN index recreated |
| `document_chunks` | rebuilt from the masked text by the backfill |

### Configuration

New (all optional, defaults shown); see `application.example.yml`, `backend/.env.example` and the README:

| Property | Env variable | Default |
|---|---|---|
| `app.ai.auto-publish-assignments` | `AI_AUTO_PUBLISH_ASSIGNMENTS` | `false` |
| `app.privacy.enabled` | `PRIVACY_ENABLED` | `true` |
| `app.privacy.public-email-domains` | `PRIVACY_PUBLIC_EMAIL_DOMAINS` | — |
| `app.ocr.enabled` | `OCR_ENABLED` | `false` |
| `app.ocr.tesseract-path` | `OCR_TESSERACT_PATH` | — (PATH) |
| `app.ocr.languages` | `OCR_LANGUAGES` | `rus+kaz+eng` |
| `app.ocr.timeout` | `OCR_TIMEOUT` | `120s` |
| `app.ocr.max-pages` | `OCR_MAX_PAGES` | `20` |

### Known limitations

See "Sprint 3 — review fixes" below for the current list.

## Sprint 2 — gap closure

Closes the gaps between the Sprint 2 spec (US-04 course-bound upload, US-05 AI classification, US-06 ZIP import)
and the code. Manual browser checks: [docs/sprint2-manual-test-checklist.md](docs/sprint2-manual-test-checklist.md).

### Added

- **Background AI classification (US-05).** Uploads without a category are stored immediately as `OTHER` with
  `aiStatus = PENDING`; `DocumentProcessingService` classifies them on the AI executor (Groq,
  `openai/gpt-oss-120b`, JSON mode) and stores category, type and the model's confidence. An upload never waits for
  the AI. New `documents.ai_status`: `PENDING`, `PROCESSING`, `DONE`, `FAILED`, `MANUAL`.
- **Classification history with confidence:** `document_classifications` (one row per document).
- **Deadline extraction right after classification:** SYLLABUS and ASSIGNMENT documents are analyzed in the same
  background job; assignments are created for the course and handed out to enrolled students as tasks.
- **Startup recovery:** documents left `PROCESSING` by a restart go back to `PENDING` and are queued again
  (`AiProcessingRecovery`).
- **ZIP import history (US-06):** `batch_imports` records every archive (total vs. imported files, uploader);
  documents link to their import. `GET /api/v1/courses/{id}/imports` (course teacher, ADMIN).
- **Endpoints:** `GET /api/v1/documents/{id}/status` (aiStatus, category, confidence, assignments count),
  `POST /api/v1/documents/{id}/reclassify` (course teacher, ADMIN).
- **Content-based upload validation:** `FileTypeValidator` detects the real type with Apache Tika; a file whose bytes
  do not match its extension is refused ("Содержимое файла не соответствует расширению"); the detected type is stored.
- **Storage abstraction:** `StorageService` with `LocalStorageService` (default) and `S3StorageService`
  (`app.storage.driver=s3`, AWS S3 or MinIO, AWS SDK v2 2.54.20 with the JDK HTTP client).
- **Frontend:** per-file status in the upload panel ("Загружено" → "ИИ определяет тип…" → category · confidence),
  deadline notice with a link to the course's assignments, "Импортировано X из Y файлов" for ZIPs, `CategoryBadge`
  in all document lists, "Переклассифицировать" for teachers.
- **Maven Wrapper 3.3.4** (`backend/mvnw`, `mvnw.cmd`; Maven 3.9.9), works with paths containing spaces.
- **Tests:** 129 backend unit tests, including `Sprint2QaTest` mirroring QA-UPL-04, QA-ML-05, QA-UPL-06.

### Changed

- **Categories:** `SYLLABUS, ASSIGNMENT, LECTURE, EXAM_ANSWERS, REGULATION, OTHER`; the classifier picks only these.
  `TRANSCRIPT` and `THESIS` remain for old rows. `REGULATIONS` rows are renamed to `REGULATION` at startup.
- **AI model:** `openai/gpt-oss-120b`; the spec's `llama-3.3-70b-versatile` is not available to the project's Groq
  key. At startup the backend checks the configured model against `GET /models` and warns if it is missing.
- **AI client:** retries 429 and 5xx (Retry-After, else 2 s / 4 s, `app.ai.max-attempts`, default 3); new `chatJson`.
- **Stable error codes:** every error response carries `code` (66 codes in `ErrorCodes`; `ApiException` cannot be
  created without one). The frontend translates by code first (`CODE_MESSAGES` in `api/axios.js`), then by the old
  message translations, then a generic text. Removed the test endpoints `/api/v1/test/*` (`TestRoleController`).
- **Single upload** (`POST /documents/upload`) now accepts only the supported formats, like the multi-file upload.
- `UploadedDocument.aiClassified` is always `false` (classification happens after the response); kept for clients.

### Security

- **Login brute-force protection:** 5 failed logins per (email, client IP) within 15 min block that pair for 15 min;
  30 failures per IP (any emails) block the IP. An email is never locked globally. The block is checked before the
  password, a success resets the pair, lockouts are audited (`LOGIN_LOCKED`), the answer is 429 with minutes left.
  Client IP = TCP peer unless `app.security.trust-forwarded-for=true` (env `TRUST_FORWARDED_FOR`).
- **Course enrollment only by invitation link:** students can no longer enroll by the (sequential) course id.
  Each course has a secret `invite_code` (128-bit, URL-safe); students join via `/join/{code}`
  (`POST /api/v1/courses/join`), at most 10 wrong codes per user per 10 minutes (then 429), failures audited.
  Teachers/ADMIN read and regenerate the code (`GET /courses/{id}/invite`, `POST /courses/{id}/invite/regenerate`).
- **No teacher self-registration:** registration and Google sign-up always create `ROLE_STUDENT`. "Я преподаватель"
  only records a request (`users.teacher_requested`) that ADMIN approves or rejects in "Заявки преподавателей"
  (`GET /api/v1/admin/teacher-requests`, `POST …/{id}/approve`, `POST …/{id}/reject`, audited).
- **Rule A:** an `EXAM_ANSWERS` document is always `TEACHER_ONLY` — chosen by hand, found by the AI, or already in the
  database (forced at startup).
- **Rule B:** exam answers are never analyzed into assignments (`POST /analyze` → 400, background analysis skips them).
- **Rule C:** students never see a document while the AI is classifying it (`PENDING`/`PROCESSING`) — in single access
  checks, document lists, full-text search and course-wide Q&A.

### Database (applied automatically at startup, safe with existing data)

| Change | How existing rows are handled |
|---|---|
| `documents.ai_status` NOT NULL | Hibernate adds it with `DEFAULT 'DONE'` |
| `documents.batch_import_id` | nullable, `ON DELETE SET NULL` |
| `documents.category` check constraint | rebuilt from the enum; retired values → `OTHER`, `REGULATIONS` → `REGULATION` |
| `documents.type` backfill | set from category where a same-named type exists |
| `document_classifications`, `batch_imports` | new tables |

### Configuration

New (all optional, defaults shown) — see `application.example.yml` and `backend/.env.example`:

| Property | Env variable | Default |
|---|---|---|
| `app.ai.max-attempts` | `AI_MAX_ATTEMPTS` | `3` |
| `app.ai.max-concurrency` | `AI_MAX_CONCURRENCY` | `2` in the example (Groq free tier) |
| `app.storage.driver` | `STORAGE_DRIVER` | `local` |
| `app.storage.s3.bucket` / `region` / `endpoint` / `path-style-access` | `S3_BUCKET` / `S3_REGION` / `S3_ENDPOINT` / `S3_PATH_STYLE_ACCESS` | — / `eu-central-1` / — / `false` |

S3 credentials come from the AWS default chain (real environment variables or `~/.aws/credentials`), not from
`backend/.env`.

### Known limitations

- A document whose classification **FAILED** is shown to students with the uploader's visibility; if it really was
  exam answers, it is not hidden.
- **Reclassifying** a document into `EXAM_ANSWERS` keeps the assignments that were found in it earlier, so their
  titles and deadlines stay visible to students as tasks.
- Course Q&A calls the AI in the request thread (by design); with 429 retries a question can now wait up to ~40 s.
- The upload panel polls one status request per file every 2 s (a 15-file ZIP = 15 requests per tick).
- Not yet verified against a running PostgreSQL in CI: the JPQL queries and startup migrations are covered only by
  starting the app.
