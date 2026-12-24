#!/usr/bin/env bash
# Kurz: Lokale Entwicklungsdatenbank löschen und neu anlegen
#
# Aufruf: ./dev db-reset [--ja]
# Betrifft nur die lokale Docker-Datenbank, nie den Server.
source "$(dirname "${BASH_SOURCE[0]}")/lib/gemeinsam.sh"
hilfe_bei_bedarf "$0" "$@"
abhaengigkeiten_pruefen

[[ "${1:-}" == "--ja" ]] || bestaetigen "Alle lokalen Entwicklungsdaten löschen?" || fehler "Abgebrochen."
docker compose up -d --wait db
{
    echo "SET FOREIGN_KEY_CHECKS=0; DROP DATABASE einkauf; CREATE DATABASE einkauf CHARACTER SET utf8mb4; USE einkauf; SET FOREIGN_KEY_CHECKS=1;"
    cat public/sql/schema.sql tests/daten/testnutzer.sql
} | docker compose exec -T db mariadb -ueinkauf -peinkauf
meldung "Entwicklungsdatenbank neu angelegt."
