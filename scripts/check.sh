#!/usr/bin/env bash
# Kurz: Vollständige Prüfung vor jedem Commit (lint, docs, coverage, android-test)
#
# Aufruf: ./dev check
# Führt genau das aus, was auch GitHub bei jedem Push prüft.
source "$(dirname "${BASH_SOURCE[0]}")/lib/gemeinsam.sh"
source "$WURZEL/scripts/lib/android.sh"
hilfe_bei_bedarf "$0" "$@"
abhaengigkeiten_pruefen

mkdir -p build
ergebnis=0
bash scripts/lint.sh > build/lint.log 2>&1 & lint_pid=$!
bash scripts/docs.sh > build/docs.log 2>&1 & docs_pid=$!
bash scripts/coverage.sh || ergebnis=1
# Nach den Web-Tests, damit die Messwerte und Zeiten beider Teile nicht vom anderen abhängen.
if android_sdk > /dev/null; then
    TESTUMGEBUNG_BEREIT=1 bash scripts/android-test.sh > build/android-test.log 2>&1 || { ergebnis=1; grep -vE '^(> Task|$)' build/android-test.log | tail -60; }
elif [[ -n "${CI:-}" ]]; then
    fehler "Android-SDK fehlt."
else
    android_fehlt=1
fi
wait "$lint_pid" || ergebnis=1
wait "$docs_pid" || ergebnis=1
cat build/lint.log build/docs.log
[[ "$ergebnis" == 0 ]] || fehler "Prüfung nicht bestanden."
[[ -z "${android_fehlt:-}" ]] || meldung "Achtung: Android-SDK fehlt, die App wurde nicht geprüft."
meldung "Alles in Ordnung."
