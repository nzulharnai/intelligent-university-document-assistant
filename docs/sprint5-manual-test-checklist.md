# Sprint 5 — manual browser test checklist

Accounts and two courses:

| Account | Role | Relation |
|---|---|---|
| **T** | TEACHER | teacher of INF210 «Базы данных» |
| **T2** | TEACHER | teaches another course, not INF210 |
| **S** | STUDENT | enrolled in INF210 and in one more course |
| **D** | ADMIN (dean's office) | — |

Use separate browser profiles (or a normal and a private window) for two accounts at once. Automated coverage of the
same cases: `Sprint5QaPostgresTest` (QA-ASK-014, QA-SRC-015, QA-WEEK-016) with the AI mocked. This list checks what
those tests cannot: the browser, the real AI (Groq), a phone width of 375 px, the dark theme, keyboard use, scrolling
to a fragment and an upgrade of an existing database.

## Prerequisites

- [ ] Back up the working database, then start the backend once against it (it **already has Sprint 4 data**). It
      starts without manual steps; the log has a Hibernate line about `uk_course_weeks_course_week` once (the new
      unique key). A second start shows nothing new.
- [ ] `AI_API_KEY` in `backend/.env` is a working Groq key (`GET /api/v1/ai/status` says `available: true`).
- [ ] Files ready: a syllabus with a week plan («Неделя 1 — …», «Неделя 2 — …»), `Week 3 slides.pdf`, a lecture
      without a week in its name, a file with an IIN in its text.

## AI assistant (US-14) — S

- [ ] The navbar has «ИИ-ассистент»; the dashboard has the card «ИИ-ассистент». Both open `/assistant`.
- [ ] «Где искать ответ» is «Все мои курсы»; typing two letters of a course code lists that course; picking it changes
      the chat title to «Вопрос по курсу «…»».
- [ ] «Когда сдавать лабораторную 2?» (real AI): the answer names lab 2's date and cites a fragment. Each source card
      shows the file and the course, no «ID документа».
- [ ] T moves lab 2's deadline in «Задания курса»; asked again, the AI gives the new date and says it was moved. Under
      the sources, «Задания курса» shows lab 2 with the new deadline and «К заданиям курса»; «З1» in the text points
      at that card.
- [ ] «Какие у меня пропущенные задания или дедлайны?» with one overdue task: the AI names it as overdue; «Мои задачи»
      under the answer shows it (red «Просрочено»), «К моим задачам» opens the dashboard scrolled to «Мои задачи».
      With nothing overdue the AI says so instead of «нет информации».
- [ ] The same question as T: the AI says personal tasks are for students and lists upcoming course deadlines.
- [ ] An answer without citations shows «ИИ не указал конкретные фрагменты. Показаны все, по которым он отвечал».
- [ ] A new student with no course: `/assistant` shows «Вы пока не записаны ни на один курс» with «Курсы».

## Answer sources (US-15)

- [ ] S: in a source card, «Показать в документе» opens «Текст» of the document with the fragment marked and scrolled
      into view, and the bar «Показан фрагмент, на который сослался ИИ». «Снять выделение» removes it; placeholders
      like «[ИИН скрыт]» stay highlighted inside and outside the mark.
- [ ] T on the same link: the bar explains the copy with hidden personal data; «Показать оригинал» shows the original
      with the IIN and no mark.
- [ ] Reprocess the document (T: «Переклассифицировать», or replace the text) and open an old link: the fragment is
      found by its text, or «Документ изменился, фрагмент не найден».
- [ ] Change `from`/`to` in the address to `abc`, `-1` or `to` < `from`: the text opens without a mark.
- [ ] On a document page ask in «Чат с ИИ», click «Показать в тексте» in a source, then go back to «Чат с ИИ» by hand:
      the conversation is still there and the address has no `from`/`to`.

## Course weeks (US-16) — T

- [ ] A course without a plan: «Документы курса» opens «Списком» (as before); «По неделям» shows «Загрузите силлабус —
      ИИ составит план недель…».
- [ ] Upload the syllabus: after the AI is done, «По неделям» lists «Неделя 1 · …», «Неделя 2 · …»; empty weeks are
      dimmed; «Без недели» comes last.
- [ ] Upload `Week 3 slides.pdf`: it shows «ИИ предлагает: неделя 3»; «Принять» moves it to week 3, the counters
      update. «Другая» focuses the week select.
- [ ] Upload a lecture without a week: after a few seconds it gets a hint from the plan (real AI), or none.
- [ ] «Предложить недели»: «ИИ подбирает недели для N документов», the counters refresh every few seconds and stop
      after two minutes at the latest. «Принять все подсказки (N)» asks first and then moves them all.
- [ ] The pencil on a week: type a topic, Enter saves, Escape cancels; a later syllabus keeps that topic.
- [ ] «Настроить недели»: 10 saves; a number below a week with documents shows «В неделях после нового числа есть
      документы…» under the field.
- [ ] S sees only weeks with documents visible to them, no selects, no hints, no buttons; a TEACHER_ONLY file in a
      week is not counted for S.
- [ ] T2 opens the course URL: no access, no week data.
- [ ] D: the log shows «Неделя документа» (with «AI suggestion accepted» or «by hand») and «Изменение недель курса».

## Phone width, dark theme, keyboard

- [ ] 375 px: `/assistant`, source and task cards, the text bar of a fragment, the weeks sections with their selects
      and buttons fit without horizontal scrolling.
- [ ] Dark theme: the marked fragment, the hint chip, dimmed weeks and the task cards stay readable.
- [ ] Keyboard only: open a week section (Enter/Space), change a document's week, accept a hint, edit a topic, open
      and save «Настроить недели», follow «Показать в документе».

## Acceptance review

### Saved conversations and limits (US-14 AC-4, AC-5) — S

- [ ] `/assistant`: «История» is empty («Здесь появятся ваши разговоры с ИИ…»). Ask «Когда сдавать лабораторную
      работу 2?» in INF345: the conversation appears in «История» with «INF345 · …» and «1 вопрос».
- [ ] Ask «а третью?»: the AI understands it is about lab 3; «История» shows «2 вопроса».
- [ ] Reload the page (QA-AI-014 step 4) and click the conversation: both questions and answers are back, with their
      source cards; «Показать в документе» still works. A new question continues it.
- [ ] Choose another course in «Где искать ответ»: the chat starts empty (a new conversation).
- [ ] Ask on the course page in «Задать вопрос по курсу»: the question appears in «История» of `/assistant`.
- [ ] The bin on a conversation asks first, then removes it; the open chat starts over if it was that one.
- [ ] S2 (another student) opens `/api/v1/ai/conversations/{id}` of S's conversation: 404.
- [ ] With `AI_QUESTIONS_PER_HOUR=3`: the 4th question within the hour answers «Лимит вопросов к ИИ: 3 в час.
      Следующий вопрос можно задать через N мин.»; the note next to the course select says the limit is reached.
- [ ] A question the documents do not answer (QA-UI-015 step 4) has the tag «Не найдено в документах».

### Hidden weeks, assignments in weeks, filters (US-16 AC-1, AC-4, AC-5) — T, then S

- [ ] «Настроить недели»: 14 (QA-CRS-016 step 1); weeks 1..14 are listed.
- [ ] Open a week: «Задания (N)» lists its assignments; the select on an assignment moves it to week 5; week 5's
      header shows the assignment count, the log has «Неделя задания».
- [ ] «Настроить недели» below a week with only an assignment: «В неделях после нового числа есть документы или
      задания…».
- [ ] The eye on week 6 (QA-CRS-016 step 3): «Скрыта от студентов», the week is dimmed and its panel explains it.
- [ ] S: the course page lists the weeks in order without week 6; its documents are not in «Списком», not found by
      search, not used by the AI, and their direct links answer «Нет доступа».
- [ ] T shows week 6 again: S sees it after a reload.
- [ ] «Категория: Лекция» (QA-CRS-016 step 4): only lectures, as a list; «Загружены с … по …» narrows by date (both
      days included); «с» after «по» shows «Дата «с» позже даты «по»» and loads nothing; «Сбросить» brings the weeks
      view back.

## UX fixes after review

Accounts as above: **S** (student of INF210), **T** (its teacher), **D** (dean's office). Restart the backend and the
frontend on the branch first. Each block is checked at 375 px and in the dark theme too (the avatar menu → theme).

### 1. Markdown in AI answers — S

- [ ] Ask «Какие дедлайны на этой неделе? Ответь списком и выдели даты жирным»: the answer is a real list with bold
      dates; no `**`, `-` or `1.` is visible.
- [ ] The citations `[1]`, `З1` / `Т1` inside a list item or bold text are buttons: a click opens the source card or
      points at the assignment / task card.
- [ ] Ask «Покажи пример SQL-запроса из лекции»: code is in a grey monospaced block; on 375 px it scrolls inside the
      block, not the page.
- [ ] Ask «Повтори дословно: <b>жирный</b> <script>alert(1)</script>»: the tags are shown as text, nothing runs.

### 2. "No information" and the empty chat — S, T

- [ ] A question the documents do not answer: the tag «Не найдено в документах», then the text in the normal answer
      style (not grey italics).
- [ ] An empty chat on `/assistant`: S reads «ИИ отвечает по документам и заданиям ваших курсов и по вашим задачам…»,
      T and D without «по вашим задачам». The document chat names «этого документа».

### 3. The chat after a source and back — S, then T

- [ ] `/assistant`, INF210: ask a question, open a source, «Показать в документе», then the browser's Back (or «К
      ИИ-ассистенту»): the course is still INF210, the questions and answers are there, the conversation is highlighted
      in «История».
- [ ] The same in the course page tab «Вопрос ИИ» and in the document tab «Вопрос ИИ» («Показать в тексте», back to
      the tab).
- [ ] «Новый разговор» (on 375 px only the icon) asks first; «Отмена» keeps the chat, «Начать новый» clears it. On
      `/assistant` the old conversation is still in «История».
- [ ] Log out and in as T in the same tab: none of S's chats is shown anywhere.
- [ ] A private window with site data blocked: the chat works, it is just not kept.

### 4. Follow-up questions — S

- [ ] The course tab «Вопрос ИИ»: «Когда сдавать лабораторную 2?», then «а третью?»: the second answer is about
      lab 3.
- [ ] The same in a document's «Вопрос ИИ» (a document with several labs).
- [ ] After «Новый разговор», «а третью?» alone is not understood as lab 3 (the history is gone).
- [ ] DevTools → Network: the second request has `history` with the first question and answer, no `sources`.

### 5. One main chat — S, T, D

- [ ] The dashboard has no chat; the card «Спросить ИИ-ассистента» opens `/assistant` (Tab + Enter works).
- [ ] The course tab says «Вопрос ИИ по этому курсу», the document tab «Вопрос ИИ по этому документу».

### 6. Course tabs — T, then S

- [ ] T: «Материалы», «Задания», «Студенты», «Вопрос ИИ»; S: no «Студенты». The address gets `?tab=…`; a reload keeps
      the tab.
- [ ] Keyboard: Tab to the tabs, ← → Home End move and open them; Tab goes into the panel.
- [ ] `/courses/{id}#assignments` (an old link) and «К заданиям курса» in an AI answer open «Задания».
- [ ] T: «Оценки» → the grading page → «К курсу» opens «Задания».
- [ ] 375 px: the tabs scroll sideways, the page does not.
- [ ] Ask in «Вопрос ИИ», switch to «Материалы» while it answers and back: the answer is there.

### 7. Dashboard cards

- [ ] S: «Ближайший дедлайн» (title, date, course code), «Просрочено» (red when above 0), «Мои курсы». The first two
      jump to «Мои задачи»; changing a task's status updates them.
- [ ] T: «Работ на проверку» equals the work handed in and not graded over T's courses (grading pages); «Подсказок ИИ
      по неделям» equals the sum of «Принять все подсказки (N)»; «Мои курсы».
- [ ] D: «Заявки на роль преподавателя», «Пользователи», «Курсы» equal the dean's office page.
- [ ] S opens `/api/v1/dashboard/teacher-summary`: 403.

### 8. Names — S, T, D

- [ ] Menu «Документы» → the page «Документы»; its subtitle: T «Документы ваших курсов», S «Документы курсов, на
      которые вы записаны», D «Все документы». The dashboard card is «Документы», a document's back link «Документы».
- [ ] D: the menu, the page title and the dashboard card are «Деканат»; nowhere «Хранилище», «Администратор» or
      «Панель деканата».

### 9. Source card — S

- [ ] A source card reads «Фрагмент 4», with no «символы».

### 10. Suggested questions — S, T

- [ ] S on `/assistant`: «Какие дедлайны на этой неделе?», «Когда сдавать лабораторную 2?», «Какие у меня пропущенные
      задания?»; T and D: the first two only. Each gets an answer, not «нет информации».

### 11. Registration without mail

- [ ] `MAIL_USERNAME` empty (or `your-account@example.com`), restart: the log warns once about `MAIL_NOT_CONFIGURED`.
- [ ] Register: within a second «Отправка писем не настроена на сервере. Обратитесь в деканат»; the account is not
      created (the same email can register later). «Отправить код повторно» and «Забыли пароль?» answer the same.
- [ ] With real mail: registration sends the code as before, even when SMTP takes 20–30 s.
