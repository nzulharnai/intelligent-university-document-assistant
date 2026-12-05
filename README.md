# UniDocs Assistant

[![CI](https://github.com/nzulharnai/intelligent-university-document-assistant/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/nzulharnai/intelligent-university-document-assistant/actions/workflows/ci.yml)

Course document vault with AI classification, deadline extraction, Q&A over all of a user's courses with
links to the cited fragments, and course documents organized by week.
Backend: Spring Boot 3 (Java 21) + PostgreSQL. Frontend: React + Vite.

## Run locally

Prerequisites: Docker, JDK 21, Node.js 20+. Maven does not need to be installed: the Maven Wrapper
(`backend/mvnw`, `backend/mvnw.cmd`) downloads Maven 3.9.9 into `~/.m2/wrapper` on first run.

```bash
# 1. Database (PostgreSQL 16 on localhost:5432)
docker-compose up -d

# 2. Backend config: secrets come from backend/.env, never from committed files
cp backend/src/main/resources/application.example.yml backend/src/main/resources/application.yml
cp backend/.env.example backend/.env
#    then edit backend/.env: AI_API_KEY (Groq), MAIL_*, GOOGLE_* as needed

# 3. Backend on http://localhost:8080 (run from backend/ so backend/.env is picked up)
cd backend
./mvnw spring-boot:run          # macOS / Linux / Git Bash
.\mvnw.cmd spring-boot:run      # Windows PowerShell or cmd

# 4. Frontend on http://localhost:5173 (in a second terminal)
cd frontend
npm install
npm run dev
```

Uploaded files are stored in `backend/uploads/` (set `UPLOAD_DIR` to change it); this folder is git-ignored.
Without an AI key the app still works, just without classification, deadline extraction, Q&A and the AI week
plan (an explicit "Неделя N" / "Week N" in a file name still gives a week hint).

## Демо по публичной ссылке

Сайт можно показать по публичной ссылке через Cloudflare Quick Tunnel: без аккаунта и без настройки DNS. Хватает
**одного** туннеля на порт фронтенда. Фронтенд обращается к API по относительному пути `/api`, а Vite перенаправляет
его на `http://localhost:8080` (`frontend/vite.config.js`). Локально всё работает как раньше.

**1. Установить cloudflared (Windows, один раз):**

```powershell
winget install Cloudflare.cloudflared
# затем открыть новое окно PowerShell, чтобы cloudflared появился в PATH
cloudflared --version
```

**2. Запустить туннель на порт 5173** (в отдельном окне, оставить открытым):

```powershell
cloudflared tunnel --url http://localhost:5173
```

В выводе появится адрес вида `https://<случайные-слова>.trycloudflare.com`. Это и есть публичная ссылка.
При каждом запуске туннеля адрес новый.

**3. Запустить backend с двумя переменными** (в том же окне PowerShell, перед запуском):

```powershell
cd backend
$env:CORS_ALLOWED_ORIGIN_PATTERNS = "https://*.trycloudflare.com"         # разрешить origin туннеля (по умолчанию выключено)
$env:PUBLIC_URL = "https://<случайные-слова>.trycloudflare.com"           # адрес из шага 2, без / в конце
$env:DEMO_SEED = "true"                                                    # по желанию: демо-аккаунты и курсы
$b = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
$env:JWT_SECRET = [Convert]::ToBase64String($b)                            # обязательно, см. ниже
.\mvnw.cmd spring-boot:run
```

**`JWT_SECRET` обязателен для публичной ссылки.** Без него токены подписываются секретом разработчика из
`application.example.yml`, а он лежит в открытом репозитории: любой мог бы подделать вход под любым аккаунтом.
Поэтому `JwtSecretGuard` останавливает запуск, если задан `PUBLIC_URL` или `CORS_ALLOWED_ORIGIN_PATTERNS`, а
`JWT_SECRET` — нет. Локально (без этих переменных) секрет разработчика по-прежнему работает, в логе одно
предупреждение. Новый секрет при каждом запуске значит, что после перезапуска всем нужно войти заново.

| Переменная | Зачем | По умолчанию |
|---|---|---|
| `CORS_ALLOWED_ORIGIN_PATTERNS` | Запросы со страницы туннеля приходят с origin `https://….trycloudflare.com`. Без этой настройки backend отвечает 403 «Invalid CORS request». Можно перечислить несколько шаблонов через запятую | пусто, шаблоны не разрешены |
| `PUBLIC_URL` | Адрес в ссылке-подписке календаря (US-21, «Календарь» → «Подписка»). Google Calendar забирает её со своих серверов, поэтому нужен публичный адрес. Путь `/api/...` тоже проходит через туннель и прокси Vite | пусто, адрес берётся из запроса (`localhost:8080`) |

Переменные действуют только в этом окне PowerShell. `.env` и `application.yml` менять не нужно.

**4. Запустить фронтенд как обычно:** `cd frontend`, затем `npm run dev`. `VITE_BACKEND_URL` **не задавать**:
тогда API идёт через `/api`. Откройте адрес туннеля на телефоне или другом компьютере.

Ограничения:

- **Вход через Google по туннелю не работает**: OAuth-клиент в Google Cloud зарегистрирован на `localhost`. Входите по
  email и паролю, например демо-аккаунтами с паролем `Demo12345`.
- Сменился адрес туннеля — перезапустите backend с новым `PUBLIC_URL`. Ссылка-подписка календаря выдаётся заново.
- Ссылка открывается у любого, кто её знает. После показа остановите туннель (Ctrl+C) и не показывайте реальные данные.
- Если страница грузится медленно, вместо dev-сервера можно запустить собранную версию: `npm run build`, затем
  `npm run preview -- --port 5173`. Прокси и разрешённые хосты настроены и для неё.

## Демо-данные

Для показа спринтов 5 и 6: три курса с документами в `demo-data/` (по папке на курс, «Положение о пересдаче» из
«Общее» идёт в INF210), студенты, задания, сдачи и оценки. Всё, кроме пользователей, создаётся через настоящий API.

### Аккаунты (пароль у всех `Demo12345`)

Таблица описывает данные из скриптов (`scripts/demo-users.sql` + `scripts/seed-demo.mjs`). Seed при запуске
(`app.demo.seed`, ниже) записывает всех шестерых студентов на все три курса, а сдачи и оценки у него свои.

| Email | Роль | Что у него есть |
|---|---|---|
| `admin@demo.kz` | Деканат | всё |
| `teacher@demo.kz` | Преподаватель | ведёт INF210 «Базы данных» и CSS305 «Веб-разработка» |
| `teacher2@demo.kz` | Преподаватель (Айдын Шокпарбай) | ведёт MAT101 «Математический анализ» |
| `student@demo.kz` | Студент | все три курса; одна работа INF210 сдана вовремя, есть просроченная задача |
| `student1@demo.kz` | Студент (Алия Нурланова) | все три курса; по работе в каждом, все оценены |
| `student2@demo.kz` | Студент (Дмитрий Соколов) | все три курса; по работе в каждом, оценена только INF210 |
| `student3@demo.kz` | Студент (Ержан Бекмуханов) | все три курса, ничего не сдал |
| `student4@demo.kz` | Студент (Екатерина Иванова) | INF210 и CSS305 |
| `student5@demo.kz` | Студент (Мадина Сатпаева) | только MAT101 |

### Seed при запуске backend (`app.demo.seed`)

Самый быстрый способ для спринта 6: backend сам создаёт пользователей, курсы, задания, запись, сдачи и оценки
(`DemoDataSeeder`). По умолчанию выключено. Включается переменной `DEMO_SEED=true` (в `backend/.env` или окружении)
или прямо в `application.yml`:

```yaml
app:
  demo:
    seed: ${DEMO_SEED:false}   # true = заполнить демо-данные при старте
```

```powershell
cd backend
$env:DEMO_SEED = "true"; .\mvnw.cmd spring-boot:run
```

В логе: `Demo seed: 9 user(s), 3 course(s), 8 assignment(s), 18 enrollment(s), 48 task(s), 24 hand-in(s), 12 grade(s)
created`, при следующем старте — `Demo seed: everything is already there, nothing created`. Seed идемпотентный:
пользователи ищутся по email, курсы по коду, задания по курсу и названию, запись — `ON CONFLICT DO NOTHING`, сдача и
оценка пишутся только в задачу, которую никто ещё не трогал. Существующие строки не меняются: если курс уже ведёт
другой преподаватель, в логе будет WARN, а курс останется как есть. Работает в одной транзакции.

Что создаётся (если ещё нет): `admin@demo.kz` (деканат, ROLE_ADMIN), `teacher@demo.kz`, `teacher2@demo.kz`,
`student@demo.kz`, `student1..5@demo.kz` с паролем `Demo12345` (BCrypt) и подтверждённым email; курсы INF210 и CSS305 (`teacher@demo.kz`) и MAT101
(`teacher2@demo.kz`); все шесть студентов записаны на все три курса с датой записи 01.09.2026. Задания (срок 23:59):

| Курс | Задание | Срок | Макс. |
|---|---|---|---|
| INF210 | Лабораторная работа 1 - ER-модель | 20.11.2026 | 10 |
| INF210 | Лабораторная работа 2 - Нормализация | 28.11.2026 | 10 |
| INF210 | Рубежный контроль 1 | 05.12.2026 | 30 |
| INF210 | Лабораторная работа 3 - SQL-запросы | 12.12.2026 | 10 |
| CSS305 | Проект 1 - Адаптивная вёрстка | 23.11.2026 | 20 |
| CSS305 | Проект 2 - SPA на React | 10.12.2026 | 20 |
| MAT101 | Домашнее задание 1 - Пределы | 21.11.2026 | 10 |
| MAT101 | Домашнее задание 2 - Производная | 30.11.2026 | 10 |

Сдачи (небольшой `.txt` от имени студента) и оценки с отзывом подобраны так, что в журнале оценок каждого курса есть
все четыре состояния: оценено, «Ждёт оценки» (в том числе сдача с опозданием), «—» (срок не наступил) и «Просрочено».
У `student@demo.kz` в INF210 «Лабораторная работа 2» просрочена. Состояния считаются от текущей даты: после 30.11.2026
23:59 «—» по ДЗ 2 MAT101 станет «Просрочено». **Документы seed не создаёт** — загрузите их руками из `demo-data/`
(по папке на курс). Это класс `DemoDataSeeder`, тест —
`DemoDataSeederPostgresTest`.

### Как заполнить через API (скрипты)

Нужны запущенные PostgreSQL и backend (`http://localhost:8080`) с рабочим `AI_API_KEY`: тип документов, задания,
план и подсказки недель делает ИИ. Почта не нужна. Из корня репозитория в PowerShell:

```powershell
# 1. Пользователи (почта не настроена, регистрация через API не работает): pgcrypto, bcrypt, повторный запуск безопасен
$env:PGPASSWORD = "postgres_password"
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" -h localhost -U postgres -d doc_assistant_db -f scripts/demo-users.sql

# 2. Курсы, документы, недели, запись, сдачи и оценки (Node 18+, без зависимостей)
node scripts/seed-demo.mjs
```

Скрипт идемпотентный: при повторном запуске он находит уже созданное и ничего не дублирует. Между загрузками он
ждёт 7 с (лимит Groq), затем опрашивает статус документов раз в 5 с, не дольше 10 минут. Документы с «Нужна
проверка» или без типа, курсы без плана недель и вручную созданные задания он перечисляет в «Замечаниях». Если в
INF210 нет просроченной задачи, срок одного задания переносится на три дня назад. Задачи студентов, записанных до
этого, становятся просроченными, а не «Срок прошёл до записи». В конце печатается сводка: курсы, коды-приглашения,
студенты, документы с типом и неделей, задания и задачи по состояниям.

### Что показывать

- **US-14 ИИ-ассистент** (student@demo.kz → «ИИ-ассистент»): «Какие дедлайны на этой неделе?», «Когда сдавать
  лабораторную 2?», затем «а третью?» (уточняющий вопрос), «Какие у меня пропущенные задания?» — ответ называет
  просроченную задачу со ссылкой «Т1». Перезагрузите страницу: разговор есть в «Истории».
- **US-15 Источник ответа**: в ответе раскройте источник → «Показать в документе»: фрагмент подсвечен во вкладке
  «Текст»; «Назад» возвращает к тому же чату.
- **US-16 Недели курса** (teacher@demo.kz → INF210 → «Материалы» → «По неделям»): план из силлабуса, документы по
  неделям, «Без недели», скрытие недели «глазом»; под student@demo.kz скрытой недели нет.
- **US-17 Проверка силлабуса** (teacher@demo.kz → силлабус INF210 — «Полный»; силлабус CSS305 — «Неполный»: нет
  контактов, политики оценивания и литературы, в колокольчике уведомление). admin@demo.kz → «Силлабусы»: сводка по
  курсам с переключателем «Только неполные».
- **Задания и оценки** (teacher@demo.kz → INF210 → «Задания» → «Оценки»): «Сдано» и «Оценено» с отзывом; на Панели
  преподавателя — «Работ на проверку». Под student1@demo.kz — оценки и отзывы в «Мои задачи».
- **US-18 Журнал оценок** (teacher@demo.kz → INF210 → «Журнал оценок»): студенты × задания, «Ждёт оценки» ведёт к
  оцениванию этой сдачи, после оценки «К журналу оценок» показывает новый балл; «Скачать Excel» —
  `INF210_оценки_<дата>.xlsx`, выгрузка видна admin@demo.kz в «Журнале действий». teacher2@demo.kz журнала INF210 не
  видит.
- **US-21 Календарь** (student@demo.kz → «Календарь»): дедлайны месяца цветом статуса (просрочено, сдано, скоро);
  teacher@demo.kz видит «сдали N из M», то же — у заданий курса. «Скачать .ics» импортируется в Google Calendar;
  «Подписка» даёт личную ссылку `/api/v1/public/calendar/<токен>.ics` — Google забирает её со своих серверов, поэтому
  она работает, только если бэкенд доступен из интернета (`PUBLIC_URL`, например через туннель ngrok/cloudflared).
- **Роли**: student5@demo.kz видит только MAT101; teacher2@demo.kz не видит курсов teacher@demo.kz; admin@demo.kz —
  «Деканат» с пользователями и журналом.

## Спринт 6: новые эндпоинты

Все под `/api/v1`, с JWT (`Authorization: Bearer …`), кроме публичной ссылки календаря.

| Метод и путь | Кто | Что |
|---|---|---|
| `GET /documents/{id}/syllabus-check` | преподаватель курса, ADMIN | US-17: результат проверки силлабуса (`COMPLETE` / `INCOMPLETE` / `FAILED`, разделы с цитатами) |
| `POST /documents/{id}/syllabus-check` | преподаватель курса, ADMIN | US-17: проверить заново (неизменённый текст повторно в ИИ не отправляется) |
| `GET /admin/syllabi?onlyIncomplete=true&courseId=` | ADMIN | US-17: сводка деканата по силлабусам |
| `GET /courses/{id}/gradebook` | преподаватель курса, ADMIN | US-18: журнал оценок (студенты × задания, итог, %, средние) |
| `GET /courses/{id}/gradebook.xlsx` | преподаватель курса, ADMIN | US-18: тот же журнал в Excel; пишется в журнал действий как `GRADEBOOK_EXPORTED` |
| `GET /admin/audit?from&to&actor&action&courseId&page&size` | ADMIN | US-19: журнал действий, новые сверху |
| `GET /admin/audit/verify` | ADMIN | US-19: проверка цепочки хешей (целостность журнала) |
| `GET /admin/audit/actions` | ADMIN | US-19: список типов действий для фильтра |
| `GET /admin/audit/export?from&to&actor&action&courseId` | ADMIN | US-19: CSV для Excel (UTF-8 с BOM, `;`) |
| `GET /calendar?from&to` | студент, преподаватель | US-21: дедлайны своих курсов (`yyyy-MM-dd`, не больше 366 дней) |
| `GET /calendar.ics` | студент, преподаватель | US-21: файл iCalendar для импорта |
| `GET /calendar/subscribe-link` | студент, преподаватель | US-21: личная ссылка подписки |
| `POST /calendar/subscribe-link/reset` | студент, преподаватель | US-21: новая ссылка, старая сразу отвечает 404 |
| `GET /public/calendar/{token}.ics` | без входа | US-21: календарь по ссылке подписки |

У `GET /courses/{id}/assignments` для преподавателя курса и ADMIN появились `submittedCount` / `studentCount`
(«сдали N из M»). Подробности — в [CHANGELOG.md](CHANGELOG.md).

### Как проверить, что журнал действий нельзя изменить

`AuditLogMigration` при старте вешает на `audit_log` триггеры `audit_log_no_update_delete` (BEFORE UPDATE OR
DELETE) и `audit_log_no_truncate` (BEFORE TRUNCATE). Проверка в рабочей базе (ничего не меняется: каждая команда
отклоняется):

```powershell
$env:PGPASSWORD = "postgres_password"
$psql = "C:\Program Files\PostgreSQL\18\bin\psql.exe"
& $psql -h localhost -U postgres -d doc_assistant_db -c "SELECT tgname FROM pg_trigger WHERE tgrelid = 'audit_log'::regclass AND NOT tgisinternal"
& $psql -h localhost -U postgres -d doc_assistant_db -c "UPDATE audit_log SET action = 'X' WHERE id = (SELECT min(id) FROM audit_log)"
& $psql -h localhost -U postgres -d doc_assistant_db -c "DELETE FROM audit_log"
& $psql -h localhost -U postgres -d doc_assistant_db -c "TRUNCATE audit_log"
```

Первая команда выводит оба триггера, каждая из трёх следующих — `ERROR: audit_log is append-only`. (С
docker-compose: `docker exec doc_assistant_postgres psql -U postgres -d doc_assistant_db -c "…"`.) Целостность
цепочки: admin@demo.kz → «Журнал действий» → «Проверить целостность» (или `GET /api/v1/admin/audit/verify`). То же
автоматически проверяет `AuditChainPostgresTest`.

## Семантический поиск (модель эмбеддингов)

ИИ-ассистент ищет фрагменты и по словам, и по смыслу: «как убрать избыточность в таблицах» находит лекцию о
нормализации, даже без общих слов. Модель `intfloat/multilingual-e5-small` (русский, казахский, английский) работает
внутри backend, без внешнего API. Поставьте её один раз (≈ 470 МБ с Hugging Face, проверка SHA-256; повторный запуск
ничего не скачивает) из корня репозитория:

```powershell
powershell -ExecutionPolicy Bypass -File scripts\download-model.ps1   # Windows; macOS / Linux: sh scripts/download-model.sh
```

Модель ложится в `backend/models/multilingual-e5-small/` (в git не попадает). Без неё приложение запускается как
обычно и ищет только по словам. После старта уже загруженные документы досчитываются в фоне; в логе видно, сколько
фрагментов уже получили эмбеддинги: `Semantic search: N of M chunk(s) have embeddings`. Настройки — `app.embedding` в
`application.example.yml`.

## OCR (распознавание сканов)

Сканы PDF и изображения без текстового слоя распознаются Tesseract в фоне после загрузки (не в запросе загрузки).
По умолчанию OCR выключен; без него сканы просто остаются без текста.

Установка на Windows:

1. Скачайте установщик сборки UB Mannheim: <https://github.com/UB-Mannheim/tesseract/wiki>
   (`tesseract-ocr-w64-setup-5.x.x.exe`).
2. В установщике на шаге «Choose Components» раскройте **Additional language data (download)** и отметьте
   **Russian** и **Kazakh** (английский ставится всегда). Путь оставьте `C:\Program Files\Tesseract-OCR`.
3. Если языки не были выбраны, скачайте `rus.traineddata` и `kaz.traineddata` из
   <https://github.com/tesseract-ocr/tessdata> в папку `C:\Program Files\Tesseract-OCR\tessdata`.
4. Проверьте в PowerShell — в списке должны быть `eng`, `kaz`, `rus`:

   ```powershell
   & "C:\Program Files\Tesseract-OCR\tesseract.exe" --list-langs
   ```

5. Добавьте в `backend/.env` и перезапустите backend:

   ```dotenv
   OCR_ENABLED=true
   OCR_TESSERACT_PATH=C:\Program Files\Tesseract-OCR
   ```

При запуске в логе появится `OCR ready: Tesseract with rus+kaz+eng …`. Если Tesseract или язык не найден — одно
предупреждение `OCR is enabled but cannot run … Missing: …`, и приложение работает без OCR.

Необязательные настройки (`backend/.env.example`): `OCR_LANGUAGES` (по умолчанию `rus+kaz+eng`), `OCR_TIMEOUT`
(`120s` на документ), `OCR_MAX_PAGES` (распознаются первые 20 страниц). Проверка на настоящем Tesseract:
`.\mvnw.cmd test -Dtest=TikaOcrEngineSmokeTest -Docr.tesseract.path=C:/PROGRA~1/Tesseract-OCR` (короткий путь без
пробелов — Maven Wrapper не принимает путь с пробелом в кавычках).

## Тесты

Обычный прогон не требует базы данных. Тесты на PostgreSQL и настоящем Tesseract в нём пропускаются (skipped):

```powershell
cd backend
.\mvnw.cmd test
cd ..\frontend
npm run lint
npm run build
```

### Тесты на PostgreSQL

`*PostgresTest` проверяют на настоящем PostgreSQL 16 native SQL: выдачу заданий (`fanOut`), синхронизацию задач,
поиск по `text_tsv` (по `masked_text`), фильтры видимости для студентов, выборку фрагментов, заданий и личных задач
для ИИ-ассистента, недели курса и миграции схемы. Они запускаются только с
`-Dit.db.url` и работают в **отдельной** базе `doc_assistant_test` в контейнере docker-compose.

> **Никогда не указывайте `doc_assistant_db`.** Тесты создают схему заново и удаляют её после прогона
> (`ddl-auto=create-drop`): все таблицы рабочей базы были бы удалены.

Из корня репозитория в PowerShell:

```powershell
# 1. База docker-compose (контейнер doc_assistant_postgres, порт 5432)
docker-compose up -d

# 2. Отдельная тестовая база, один раз; doc_assistant_db не затрагивается
if (-not (docker exec doc_assistant_postgres psql -U postgres -tAc "SELECT 1 FROM pg_database WHERE datname = 'doc_assistant_test'")) { docker exec doc_assistant_postgres psql -U postgres -c "CREATE DATABASE doc_assistant_test" }

# 3. Все тесты на PostgreSQL
cd backend
.\mvnw.cmd test "-Dtest=*PostgresTest" "-Dsurefire.failIfNoSpecifiedTests=false" "-Dit.db.url=jdbc:postgresql://localhost:5432/doc_assistant_test" "-Dit.db.user=postgres" "-Dit.db.password=postgres_password"
```

Пароль `postgres_password` — тот же, что в `docker-compose.yml`, для локального контейнера.

**Если PostgreSQL установлен прямо в Windows** (не в контейнере), создайте тестовую базу с локалью UTF-8: с
`LC_CTYPE=C` полнотекстовый поиск не распознаёт кириллицу, и тесты поиска и ИИ-ассистента падают (в контейнере
локаль уже правильная).

```powershell
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" -h localhost -U postgres -c "CREATE DATABASE doc_assistant_test TEMPLATE template0 ENCODING 'UTF8' LC_COLLATE 'en-US' LC_CTYPE 'en-US'"
```

**Если порт 5432 занят** локально установленным PostgreSQL, контейнер docker-compose на нём не запустится. Тогда
поднимите тот же сервис на порту 5433. Обычный контейнер `doc_assistant_postgres` в это время должен быть остановлен:
оба используют один том с данными.

```powershell
docker-compose run -d --rm -p 5433:5432 --name doc_assistant_postgres_it postgres
# шаг 2 с doc_assistant_postgres_it вместо doc_assistant_postgres, шаг 3 с localhost:5433
docker stop doc_assistant_postgres_it   # после прогона
```

### CI

GitHub Actions (`.github/workflows/ci.yml`) проверяет каждый push и pull request в `main` и `feature/**`: все тесты
backend вместе с тестами на PostgreSQL (сервис-контейнер PostgreSQL 16 с базой `doc_assistant_test`), затем
`npm ci`, `npm run lint` и `npm run build` во frontend. Секреты не нужны: ИИ, вход через Google, почта, OCR и S3
выключены. Результат — во вкладке **Actions** репозитория и в значке CI вверху README; при падении тестов отчёты
Surefire прикладываются к запуску (артефакт `surefire-reports`).
