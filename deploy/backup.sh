#!/bin/sh
# Backup of the production deployment: a PostgreSQL dump and an archive of the uploaded files, into ~/backups
# with the date and time in the file names. Run from any folder on the server: sh deploy/backup.sh
# Daily at 03:30 (crontab -e):  30 3 * * * sh /home/<user>/unidocs/deploy/backup.sh >> /home/<user>/backups/backup.log 2>&1
#
# Uploaded files are encrypted with STORAGE_ENCRYPTION_KEY: without deploy/.env the archive cannot be read, so a copy
# of .env (readable only by you) is stored next to it. Keep the backups off this server as well (scp, rsync).
set -eu

DEPLOY_DIR="$(cd "$(dirname "$0")" && pwd)"
BACKUP_DIR="${BACKUP_DIR:-$HOME/backups}"
KEEP_DAYS="${KEEP_DAYS:-14}"
STAMP="$(date +%Y-%m-%d_%H-%M)"

mkdir -p "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"
umask 077
cd "$DEPLOY_DIR"

echo "$(date '+%F %T') backup $STAMP -> $BACKUP_DIR"

# 1. Database: plain SQL, compressed. Restore: gunzip -c db_....sql.gz | docker compose exec -T postgres psql -U postgres -d doc_assistant_db
docker compose exec -T postgres pg_dump -U postgres -d doc_assistant_db --no-owner \
    | gzip > "$BACKUP_DIR/db_$STAMP.sql.gz.part"
mv "$BACKUP_DIR/db_$STAMP.sql.gz.part" "$BACKUP_DIR/db_$STAMP.sql.gz"

# 2. Uploaded files (the uploads volume, read from the running backend container).
docker compose exec -T backend tar czf - -C /app uploads > "$BACKUP_DIR/uploads_$STAMP.tar.gz.part"
mv "$BACKUP_DIR/uploads_$STAMP.tar.gz.part" "$BACKUP_DIR/uploads_$STAMP.tar.gz"

# 3. Settings with the encryption key.
cp "$DEPLOY_DIR/.env" "$BACKUP_DIR/env_$STAMP"

# Backups older than KEEP_DAYS days are removed (0 = keep everything).
if [ "$KEEP_DAYS" -gt 0 ]; then
    find "$BACKUP_DIR" -maxdepth 1 -type f \( -name 'db_*.sql.gz' -o -name 'uploads_*.tar.gz' -o -name 'env_*' \) \
        -mtime +"$KEEP_DAYS" -delete
fi

ls -lh "$BACKUP_DIR"/*_"$STAMP"*
echo "$(date '+%F %T') backup done"
