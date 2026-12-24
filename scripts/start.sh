#!/usr/bin/env bash
# Kurz: App lokal starten und Login-Links anzeigen
#
# Aufruf: ./dev start
# Der Port lässt sich mit EINKAUF_PORT ändern (Standard 8473). Das Zertifikat erzeugt mkcert; einmalig „mkcert -install“
# lässt Browser ihm vertrauen.
source "$(dirname "${BASH_SOURCE[0]}")/lib/gemeinsam.sh"
source "$WURZEL/scripts/lib/lokal.sh"
hilfe_bei_bedarf "$0" "$@"
abhaengigkeiten_pruefen

zertifikat_sicherstellen
mkdir -p .lokal/firebase
docker compose up -d --wait --build --quiet-build db web
if [[ ! -f public/config.php ]]; then
    meldung "public/config.php für die lokale Umgebung anlegen"
    config_erzeugen db einkauf einkauf einkauf "" > public/config.php
fi
db() { docker compose exec -T db mariadb -ueinkauf -peinkauf einkauf "$@"; }
if [[ -z "$(db -N -e "SHOW TABLES LIKE 'meta_info'")" ]]; then
    meldung "Datenbank mit Schema und Testnutzern füllen"
    cat public/sql/schema.sql tests/daten/testnutzer.sql | db
fi

basis="$LOKALE_ADRESSE"
meldung "Einkauf läuft: $basis"
echo "    Test User:  $basis/login.php?hash=test-user-hash-123456"
echo "    Admin User: $basis/login.php?hash=admin-user-hash-123456"
