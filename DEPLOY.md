# Развёртывание на сервере (Docker Compose)

Постоянный сайт `https://<ПОДДОМЕН>.duckdns.org` на одном Linux-сервере: **Ubuntu 24.04, amd64, 2 vCPU, 4 GB RAM**.

Что запускается (`deploy/docker-compose.yml`):

| Контейнер  | Что делает                                                                                  | Данные (volume)           |
|------------|---------------------------------------------------------------------------------------------|---------------------------|
| `postgres` | PostgreSQL 16, наружу не открыт                                                              | `pgdata`                  |
| `backend`  | Spring Boot (Java 21, `-Xmx1536m`), Tesseract OCR (rus, kaz, eng), не root                    | `uploads`, `models`       |
| `caddy`    | HTTPS (Let's Encrypt, автоматически), собранный фронтенд, `/api/*` → `backend:8080`           | `caddy_data`, `caddy_config` |

Все секреты — только в `deploy/.env` на сервере. В git их нет; `application.yml` тоже не нужен: образ берёт
`application.example.yml` и профиль `prod` (`backend/src/main/resources/application-prod.yml`).

---

## 1. Домен DuckDNS и порты

1. На <https://www.duckdns.org> войдите, создайте поддомен и укажите в поле **current ip** публичный IPv4 сервера.
2. Проверьте с любого компьютера: `ping <ПОДДОМЕН>.duckdns.org` — должен отвечать IP сервера.
3. Откройте порты **80** и **443** (TCP, для HTTP/3 ещё 443/UDP) в панели хостинга (Security Group / Firewall),
   и, если включён `ufw`, на самом сервере:

   ```bash
   sudo ufw allow OpenSSH
   sudo ufw allow 80/tcp
   sudo ufw allow 443/tcp
   sudo ufw allow 443/udp
   ```

   Порт 80 нужен Caddy для получения сертификата — без него HTTPS не заработает.

## 2. Swap-файл на 2 GB (на всякий случай)

Сборка бэкенда (Maven) и фронтенда (npm) плюс работающие контейнеры на 4 GB RAM — впритык. Swap защищает от
внезапного OOM:

```bash
sudo fallocate -l 2G /swapfile
sudo chmod 600 /swapfile
sudo mkswap /swapfile
sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
echo 'vm.swappiness=10' | sudo tee /etc/sysctl.d/99-swappiness.conf
sudo sysctl --system
free -h          # строка Swap: 2.0Gi
```

## 3. Установка Docker на Ubuntu 24.04

Официальный репозиторий Docker (в нём есть Compose v2 — команда `docker compose`):

```bash
sudo apt-get update
sudo apt-get install -y ca-certificates curl
sudo install -m 0755 -d /etc/apt/keyrings
sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
sudo chmod a+r /etc/apt/keyrings/docker.asc
echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo "$VERSION_CODENAME") stable" \
  | sudo tee /etc/apt/sources.list.d/docker.list > /dev/null
sudo apt-get update
sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin

# docker без sudo (после этого выйдите из SSH и зайдите снова)
sudo usermod -aG docker $USER
```

Проверка: `docker run --rm hello-world` и `docker compose version`.

## 4. Загрузка проекта архивом

На своём компьютере (Windows, PowerShell, в папке проекта) соберите архив из последнего коммита — `git archive`
кладёт только файлы из git, без `node_modules`, `target`, локальных `.env` и `application.yml`:

```powershell
git archive --format=tar.gz -o unidocs.tar.gz HEAD
scp unidocs.tar.gz <user>@<IP-сервера>:~
```

Незакоммиченные изменения в архив не попадают — сначала закоммитьте нужное.

На сервере:

```bash
mkdir -p ~/unidocs
tar -xzf ~/unidocs.tar.gz -C ~/unidocs
cd ~/unidocs/deploy
```

## 5. Заполнение `.env`

```bash
cd ~/unidocs/deploy
cp .env.example .env
chmod 600 .env

# секреты (каждая команда печатает одно значение)
openssl rand -base64 32    # -> JWT_SECRET
openssl rand -base64 32    # -> STORAGE_ENCRYPTION_KEY (другое значение!)
openssl rand -hex 24       # -> DB_PASSWORD

nano .env
```

Обязательно заполнить:

| Переменная               | Значение                                                                            |
|--------------------------|-------------------------------------------------------------------------------------|
| `DOMAIN`                 | `<ПОДДОМЕН>.duckdns.org` (без `https://`)                                            |
| `DB_PASSWORD`            | из `openssl rand -hex 24`; задаётся **до первого запуска** и потом не меняется        |
| `JWT_SECRET`             | из `openssl rand -base64 32`                                                         |
| `STORAGE_ENCRYPTION_KEY` | из `openssl rand -base64 32`; **сохраните копию вне сервера** — без ключа файлы не прочитать |
| `AI_API_KEY`             | ключ Groq `gsk_...` (пусто — сайт работает без ИИ)                                   |

Необязательно: `DEMO_SEED=true` — демо-аккаунты (`teacher@demo.kz`, `student@demo.kz`, …, пароль `Demo12345`) и
курсы для показа; почта `MAIL_*` (пусто — регистрация новых пользователей по коду из письма недоступна, вход
существующих работает); Google-вход `GOOGLE_CLIENT_ID/SECRET` — redirect URI в Google Cloud Console:
`https://<ПОДДОМЕН>.duckdns.org/login/oauth2/code/google`. `PUBLIC_URL` и `CORS_ALLOWED_ORIGINS` можно оставить
пустыми — подставится `https://$DOMAIN`.

Без `DOMAIN`, `DB_PASSWORD`, `JWT_SECRET` или `STORAGE_ENCRYPTION_KEY` `docker compose` не запустится и назовёт
пропущенную переменную.

## 6. Запуск

```bash
cd ~/unidocs/deploy
docker compose up -d --build
```

Первая сборка занимает 5–15 минут (Maven и npm скачивают зависимости). Затем:

- `postgres` становится healthy, после него стартует `backend`;
- при **первом** старте `backend` скачивает модель семантического поиска (~470 MB) в volume `models` и проверяет
  SHA-256; при следующих стартах только проверяет. Если скачать не удалось — в логе
  `WARNING: the model is not available`, сайт работает на полнотекстовом поиске, попытка повторится при
  следующем старте (`docker compose restart backend`);
- Caddy получает сертификат Let's Encrypt (обычно до минуты).

Сайт: `https://<ПОДДОМЕН>.duckdns.org`.

```bash
docker compose ps                  # все три контейнера Up, postgres (healthy)
```

## 7. Логи

```bash
cd ~/unidocs/deploy
docker compose logs -f backend     # бэкенд (Ctrl+C — выход)
docker compose logs -f caddy       # сертификат, запросы
docker compose logs --tail=200     # последние строки всех контейнеров
docker stats                       # память и CPU
```

Бэкенд готов, когда в логе есть `Started DocAssistantApplication`. Типичные проблемы:

- `Could not resolve placeholder 'JWT_SECRET'` и т.п. — не заполнена переменная в `.env`;
- Caddy пишет об ошибке ACME/challenge — DuckDNS указывает не на этот сервер или закрыт порт 80;
- `password authentication failed` — `DB_PASSWORD` изменили после первого запуска (пароль хранится в `pgdata`).

## 8. Обновление

На своём компьютере — новый архив (`git archive ...`, `scp`, как в п. 4). На сервере:

```bash
cd ~/unidocs/deploy
sh backup.sh                                   # сначала бэкап
cp .env ~/env.keep                             # .env не входит в архив
cd ~ && rm -rf ~/unidocs && mkdir ~/unidocs && tar -xzf ~/unidocs.tar.gz -C ~/unidocs
cp ~/env.keep ~/unidocs/deploy/.env && chmod 600 ~/unidocs/deploy/.env && rm ~/env.keep
cd ~/unidocs/deploy
docker compose up -d --build
docker image prune -f                          # удалить старые образы
```

Данные (база, файлы, модель, сертификаты) лежат в volumes и при пересборке не теряются. Не выполняйте
`docker compose down -v` — флаг `-v` удаляет volumes вместе с данными.

## 9. Бэкап

```bash
sh ~/unidocs/deploy/backup.sh
```

В `~/backups` появятся файлы с датой и временем:

- `db_ГГГГ-ММ-ДД_ЧЧ-ММ.sql.gz` — дамп PostgreSQL (`pg_dump`);
- `uploads_ГГГГ-ММ-ДД_ЧЧ-ММ.tar.gz` — загруженные файлы (зашифрованы ключом `STORAGE_ENCRYPTION_KEY`);
- `env_ГГГГ-ММ-ДД_ЧЧ-ММ` — копия `.env` с ключом шифрования (доступна только вам).

Бэкапы старше 14 дней удаляются (`KEEP_DAYS=30 sh backup.sh` — хранить 30 дней, `0` — не удалять).
Ежедневно в 03:30 — `crontab -e` и строка:

```
30 3 * * * sh $HOME/unidocs/deploy/backup.sh >> $HOME/backups/backup.log 2>&1
```

Копируйте бэкапы и с сервера, например с Windows: `scp <user>@<IP>:~/backups/* .\backups\`.

Восстановление (в `~/unidocs/deploy`, контейнеры запущены):

```bash
docker compose stop backend
gunzip -c ~/backups/db_<ДАТА>.sql.gz | docker compose exec -T postgres psql -U postgres -d doc_assistant_db
docker compose run --rm --no-deps -v ~/backups:/backups --entrypoint sh backend \
  -c 'tar xzf /backups/uploads_<ДАТА>.tar.gz -C /app'
docker compose start backend
```

Дамп восстанавливается в пустую базу (новый сервер или после `docker volume rm unidocs_pgdata`); `.env` с тем же
`STORAGE_ENCRYPTION_KEY` обязателен, иначе файлы не прочитать.

## 10. Остановка

```bash
docker compose stop        # остановить (данные сохраняются)
docker compose up -d       # запустить снова
```

После перезагрузки сервера контейнеры поднимаются сами (`restart: unless-stopped`).
