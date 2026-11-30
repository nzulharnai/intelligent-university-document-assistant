# Sprint 6 — manual browser test checklist

Demo data (README «Демо-данные»): start the backend once with `DEMO_SEED=true` (or run the scripts), then upload the
documents from `demo-data/` by hand. **T** `teacher@demo.kz` teaches INF210 and CSS305, `teacher2@demo.kz` MAT101;
**S** `student@demo.kz` and `student1..5@demo.kz` are enrolled in all three courses (with the seed); **D** is the ADMIN
(dean's office) account `admin@demo.kz`.

## Demo seed (`app.demo.seed`)

- [ ] On a fresh database with `DEMO_SEED=true` the log has `Demo seed: 9 user(s), 3 course(s), 8 assignment(s), …`;
      a restart logs `Demo seed: everything is already there, nothing created` and nothing appears twice.
- [ ] Without the setting (default false) there is no «Demo seed» line at all.
- [ ] T → INF210 → «Журнал оценок»: every state is there — grades, «Ждёт оценки», «—», «Просрочено» (student@demo.kz,
      «Лабораторная работа 2»). The same in CSS305 and, under teacher2@demo.kz, in MAT101.

## US-21 Календарь дедлайнов

Automated coverage: `IcsWriterTest`, `CalendarPostgresTest`, `calendar.test.js`. This list checks the browser and
Google Calendar.

### Student (S)

- [ ] The navbar has «Календарь». The current month, Monday first, today highlighted; ‹ › change the month, «Сегодня»
      comes back. Overdue INF210 work is a red chip, handed-in work green, a deadline ≤ 3 days away yellow.
- [ ] A click on a day lists its deadlines (time, course code, state); a click on one opens the course's «Задания».
- [ ] 375 px wide: no grid, a list by date; dark theme readable.
- [ ] «Скачать .ics» downloads `unidocs-deadlines.ics`; it opens in a text editor with CRLF lines starting
      `BEGIN:VCALENDAR`.
- [ ] «Подписка»: the link `…/api/v1/public/calendar/<43 chars>.ics`, «Копировать» → «Скопировано»; the link opens in a
      private window without login. Closing and opening the dialog shows the same link. «Сбросить ссылку» → confirm →
      a new link; the old one now answers 404.

### Teacher (T)

- [ ] «Календарь» shows the assignments of INF210/CSS305/MAT101 with «сдали N из M»; a click opens grading.
- [ ] Course → «Задания»: each assignment has «сдали N из M»; a click opens the grading page.
- [ ] D (ADMIN) has no «Календарь» item.

### Google Calendar

- [ ] Import: calendar.google.com → ⚙ Настройки → «Импорт и экспорт» → choose the .ics → a calendar → «Импорт».
      Events «INF210: …» at the right local time (23:59 Almaty), description with the link.
- [ ] Import the same file again: no duplicates (same UID).
- [ ] Subscription (needs a public URL, e.g. `PUBLIC_URL=https://<tunnel>`): «Другие календари → + → По URL», paste
      the link; the calendar «UniDocs — дедлайны» appears (Google may take minutes to hours to refresh).

## US-18 Журнал оценок курса

Automated coverage: `GradebookPostgresTest` (every cell state, totals, %, averages, the .xlsx read back with POI,
`GRADEBOOK_EXPORTED`, 403 for another teacher and a student, an empty course) and `gradebook.test.js`. This list
checks the browser and Excel.

### Teacher (T)

- [ ] INF210 → tab **«Журнал оценок»** (after «Задания»). One row per enrolled student, one column per assignment by
      deadline (title, «до дд.мм.гггг чч:мм · из N»), then «Итого» and «%». The last row is «Средний балл».
- [ ] Cells: a grade as a number; «Ждёт оценки» (yellow) for work handed in; «Просрочено» (red) — student@demo.kz
      has one; «—» while there is still time. A late hand-in has the alarm-clock mark.
- [ ] Narrow the window: the table scrolls sideways with the «Студент» column and the header pinned; with many
      students it scrolls down with the header and «Средний балл» pinned.
- [ ] Search «соколов» (and «SOKOLOV@»-style parts of the e-mail): only Дмитрий Соколов is left; nonsense gives «Нет
      студентов по запросу …».
- [ ] Click «Ждёт оценки»: the grading page of that assignment opens on «Ждут оценки» with that student's dialog
      already open. Grade it, close the dialog, click «К журналу оценок»: the new grade, total, % and average are
      there without reloading the page. Browser «Назад» shows them too.
- [ ] «Скачать Excel»: the file is `INF210_оценки_<today>.xlsx` (Cyrillic name intact). In Excel: the title line with
      code, course and export time; the header block and the ФИО column stay in place when scrolling; grades are
      numbers (right-aligned, summable); empty grey and light-red cells; «Итого» is `=SUM(…)`; change a grade in
      the file and «Итого», «%» and «Средний балл» follow.
- [ ] CSS305 works the same. A new course without assignments: «В курсе пока нет заданий»; with assignments but
      without students: «На курсе пока нет студентов»; «Скачать Excel» still gives a valid file.

### Others

- [ ] teacher2@demo.kz: INF210 is not available, and `GET /api/v1/courses/<INF210 id>/gradebook` (and `.xlsx`) answers
      403. student@demo.kz: no «Журнал оценок» tab; the same URLs answer 403.
- [ ] admin@demo.kz: the tab is there for every course. «Журнал действий» lists «Выгрузка журнала оценок» by
      teacher@demo.kz with the course; the filter by that course finds it.

## US-17 Проверка полноты силлабуса

Automated coverage: `SyllabusKeywordsTest` (the dictionary in Russian, Kazakh and English, and words that must not
count alone), `SyllabusDemoDataTest` (the real demo `.docx` files through Tika and the chunker), `SyllabusCheckServiceTest`
(the AI mocked: a made-up quote is rejected, an AI failure gives FAILED, an unchanged text is not sent again, the
teacher is notified once, a student gets 403), `SyllabusCheckControllerSecurityTest`, `SyllabusCheckPostgresTest`
(jsonb, the summary, the notification constraint, delete cascade). This list checks the browser and the real AI.

### Prerequisites

- [ ] Restart the backend on the working database. The log has no errors; the new table `syllabus_checks` is created
      by Hibernate, `notifications_type_check` is rebuilt (`SyllabusCheckMigration`). Syllabi uploaded earlier are
      checked once in the background: `Syllabus check: N syllabus(es) uploaded before it were checked`.
- [ ] For a clean run instead: `node scripts/seed-demo.mjs` on an empty database (README «Как заполнить»).

### Teacher (T) — document page

- [ ] Open «Силлабус INF210 Базы данных.docx». Under the header: the card «Проверка силлабуса», badge **«Полный»**,
      four ✓ rows, each «найден по ключевым словам». «Показать, где найдено» on «Политика оценивания» shows
      «Политика оценивания Лабораторные работы — 35%, …» and «Фрагмент текста № 1».
- [ ] Open «Силлабус CSS305 Веб-разработка.docx». Badge **«Неполный»**; ✓ only «Календарный план по неделям»; ✗
      «Контакты преподавателя», «Политика оценивания», «Список литературы», each with a hint what to add. The
      assignments' «Максимальный балл: 20» does **not** count as a grading policy.
- [ ] The bell has «Силлабус неполный: CSS305» naming the three missing sections; a click opens the document.
- [ ] «Проверить заново» on CSS305 without changing it: toast «Документ не менялся с прошлой проверки — результат
      прежний», the date does not change, no second notification; the backend log has no AI request for it.
- [ ] A lecture or an assignment document has no card.
- [ ] Phone width 375 px and the dark theme: the card and the quotes are readable; ✓/✗ have their own icons, not only
      colors; «Показать, где найдено» works from the keyboard (Tab, Enter).

### AI failure and without AI

- [ ] Stop the AI (`AI_ENABLED=false`, restart), upload a copy of CSS305 as «Силлабус» by hand: badge «Неполный», a
      note «ИИ не подключён: разделы искались только по ключевым словам». Turn the AI back on: «Проверить заново»
      runs the check again (one AI request in the log).
- [ ] With a wrong `AI_API_KEY` (or a spent Groq limit) «Проверить заново» on a changed CSS305: badge «Проверка не
      завершена», the ✓ for the plan is kept, the other rows show «?» and the message «ИИ сейчас недоступен … Нажмите
      «Проверить заново» позже.» The upload itself still works.

### Student (S)

- [ ] The INF210 syllabus page has no card. `GET /api/v1/documents/{id}/syllabus-check` and
      `GET /api/v1/admin/syllabi` with S's token answer **403**.

### Dean's office (D) — «Силлабусы»

- [ ] The navbar has «Силлабусы» (`/admin/syllabi`). «Только неполные» is on: CSS305 with «Неполный» and «Контакты
      преподавателя, Политика оценивания, Список литературы», the teacher's name and the check time.
- [ ] Off: INF210 and MAT101 «Полный» appear too. The course filter «INF210» leaves only INF210.
- [ ] A click on a row opens the document; «К силлабусам» leads back.
- [ ] T (a teacher) does not see «Силлабусы» and gets 403 from `/api/v1/admin/syllabi`.

## UI/UX: единая дизайн-система (`feature/ui-polish`)

Automated coverage: `status.test.js`, `calendar.test.js`. Check each block in the light and the dark theme; the
keyboard checks with Tab only.

### One colour per state

Legend: red «Просрочено», yellow «Скоро» (hourglass, due within 3 calendar days), blue «Сдано» / «Ждёт оценки»,
green «Оценено», grey «Впереди» / not handed in yet. A late hand-in keeps its colour and shows the alarm clock.

- [ ] S → «Мои задачи» and the dashboard: overdue task red with the red edge; handed-in task blue; graded green with
      the score; «Не начато» / «В работе» grey with different icons; task type badges («Экзамен», «Контроль»,
      «Практика»…) grey, each with its own icon.
- [ ] S → «Календарь»: the same colours in the grid, the dots, the day list and the legend (five entries); a deadline
      on the third day from today is yellow up to 23:59 of that day.
- [ ] T → INF210 → «Журнал оценок»: «Ждёт оценки» blue (a link to grading), «Просрочено» red with ⚠, a late grade
      with a grey alarm clock; the same course in T's «Календарь» (legend: three entries, «Все сдали» blue).
- [ ] T → an assignment's «Оценки»: rows say «Не сдано» / «Ждёт оценки» / «Оценено»; no separate «С опозданием»
      badge (the clock is inside); «Макс. балл» and «После срока…» are grey.
- [ ] T → the course's «Задания»: «Оценки», «Изменить», «Закрыть» / «Открыть снова» are neutral buttons; «сдали N
      из M» grey, blue when everybody handed in.
- [ ] Dashboard: «Просрочено» (S) red when > 0, grey at 0; «Работ на проверку» (T) blue when > 0, grey at 0.
- [ ] A task whose deadline passed before S enrolled: «Срок истёк до записи на курс»; the tooltip says whether it can
      still be handed in.

### Texts

- [ ] No «дедлайн» in the interface except the sample questions to the AI; «Email» everywhere (profile, dean's
      office users table); a task without a deadline says «Без срока».
- [ ] S's menu: «Мои задачи». D's menu: «Журнал», the tooltip «Журнал действий»; in the burger menu «Журнал действий».

### Layout and components

- [ ] 1024 px wide (DevTools): the menu of S, T and D on one line, no label on two lines; 1280 px the same.
- [ ] 375 px: the bell's panel fits the screen; «Журнал оценок» shows the narrow «Студент» column with the full name
      in the tooltip; «Журнал действий» and «Силлабусы» show cards (from 640 px the tables).
- [ ] Course, document and invite pages that fail («Курс не найден», «Нет доступа к документу») and the 403 page
      look alike: icon in a circle, title, text, a button.
- [ ] Dialogs (grading, editing an assignment, confirmations): the title is the size of a card title.
- [ ] The course tabs and the calendar's day card load with grey skeleton rows, not a spinner.

### Keyboard and console

- [ ] Tab through the dashboard, a course page and the document page: every button and link shows a solid blue ring
      with a small gap, clearly visible in both themes; the delete-conversation icon in «ИИ-ассистент» becomes fully
      visible on focus.
- [ ] DevTools → Console on each page above (as S, T and D): no errors, no React warnings.
