# Sprint 6 — manual browser test checklist

Demo accounts from `scripts/demo-users.sql` (README «Демо-данные»): **T** `teacher@demo.kz` teaches INF210, CSS305 and
MAT101; **S** `student@demo.kz` is enrolled in INF210; **D** is the ADMIN (dean's office) account.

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
