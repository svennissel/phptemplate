#!/usr/bin/env bash
# Läuft auf dem Server: sichert die Datenbank der App vor einer Veröffentlichung.
# Argument: Zielverzeichnis relativ zum Home-Verzeichnis. Behält die letzten 10 Sicherungen.
set -euo pipefail
cd "$HOME/$1"

wert() { sed -n "s/^const $1 = '\(.*\)';.*/\1/p" config.php | sed "s/\\\\\(['\\\\]\)/\1/g"; }
[[ -f config.php ]] || { echo "Noch keine config.php auf dem Server, nichts zu sichern."; exit 0; }

ordner="$HOME/backups/einkauf"
umask 077
mkdir -p "$ordner"
datei="$ordner/$(date +%Y%m%d-%H%M%S).sql.gz"
programm="$(command -v mariadb-dump || command -v mysqldump)"
MYSQL_PWD="$(wert DATABASE_PASSWORD)" "$programm" --single-transaction --no-tablespaces \
    -h "$(wert DATABASE_HOST)" -u "$(wert DATABASE_USER)" "$(wert DATABASE)" | gzip > "$datei.teil"
gzip -dc "$datei.teil" | tail -n 5 | grep -q 'Dump completed' || { echo "Sicherung ist unvollständig." >&2; exit 1; }
mv "$datei.teil" "$datei"
find "$ordner" -maxdepth 1 -name '*.sql.gz' | sort -r | tail -n +11 | xargs -r rm --
echo "Datenbank gesichert: ~/backups/einkauf/$(basename "$datei")"
