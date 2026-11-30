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

## Демо-данные

Для показа спринтов 5 и 6: три курса с документами в `demo-data/` (по папке на курс, «Положение о пересдаче» из
«Общее» идёт в INF210), студенты, задания, сдачи и оценки. Всё, кроме пользователей, создаётся через настоящий API.

### Аккаунты (пароль у всех `Demo12345`)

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

### Как заполнить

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
