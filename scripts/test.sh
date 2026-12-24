#!/usr/bin/env bash
# Kurz: Tests ausführen (alle, php oder e2e)
#
# Aufruf: ./dev test                      alle Tests, PHP und Browser gleichzeitig
#         ./dev test php [optionen]       nur PHPUnit, z. B. --filter Vorschlag
#         ./dev test e2e [optionen]       nur Playwright, z. B. tests/e2e/profil.spec.ts
# Die Tests laufen immer gegen die getrennte Testumgebung, nie gegen eine andere Website.
source "$(dirname "${BASH_SOURCE[0]}")/lib/gemeinsam.sh"
source "$WURZEL/scripts/lib/testumgebung.sh"
hilfe_bei_bedarf "$0" "$@"

auswahl="${1:-alle}"
[[ $# -gt 0 ]] && shift
[[ "$auswahl" =~ ^(alle|php|e2e)$ ]] || fehler "Unbekannte Auswahl '$auswahl' (alle, php oder e2e)."

testumgebung_vorbereiten
case "$auswahl" in
    php) phpunit_ausfuehren "$@" ;;
    e2e) playwright_ausfuehren "$@" ;;
    alle)
        ergebnis=0
        phpunit_ausfuehren > build/phpunit.log 2>&1 & php_pid=$!
        playwright_ausfuehren || ergebnis=1
        wait "$php_pid" || ergebnis=1
        cat build/phpunit.log
        exit "$ergebnis"
        ;;
esac
