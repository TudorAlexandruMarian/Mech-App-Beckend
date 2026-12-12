#!/usr/bin/env bash
# Daily MySQL backup, kept for 14 days. Install with: crontab -e  ->
#   30 3 * * * /home/<user>/mech/Mech-App-Beckend/deploy/backup.sh >> /home/<user>/mech/backups/backup.log 2>&1
set -euo pipefail
cd "$(dirname "$0")"
BACKUP_DIR="${BACKUP_DIR:-$HOME/mech/backups}"
KEEP_DAYS="${KEEP_DAYS:-14}"
mkdir -p "$BACKUP_DIR"
file="$BACKUP_DIR/merch-$(date +%F-%H%M).sql.gz"
docker compose exec -T db sh -c 'exec mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --routines --no-tablespaces merch' | gzip > "$file.tmp"
mv "$file.tmp" "$file"
find "$BACKUP_DIR" -name 'merch-*.sql.gz' -mtime +"$KEEP_DAYS" -delete
echo "$(date -Is) backup ok: $file ($(du -h "$file" | cut -f1))"
