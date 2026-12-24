#!/usr/bin/env bash
# Kurz: Android-App prüfen: Unit-, Oberflächen- und Vertragstests, Lint
#
# Aufruf: ./dev android-test                          alles
#         ./dev android-test --tests '*SyncEngine*'   nur passende Tests, ohne Lint
# Der Vertragstest läuft gegen den echten PHP-Code in der Testumgebung.
source "$(dirname "${BASH_SOURCE[0]}")/lib/gemeinsam.sh"
source "$WURZEL/scripts/lib/testumgebung.sh"
source "$WURZEL/scripts/lib/android.sh"
hilfe_bei_bedarf "$0" "$@"
android_pruefen

# In ./dev check steht die Testumgebung schon bereit.
[[ -n "${TESTUMGEBUNG_BEREIT:-}" ]] || testumgebung_vorbereiten
adresse="$(docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' "$(compose ps -q test-web)")"
export EINKAUF_TESTSERVER="http://$adresse/"

if [[ $# -gt 0 ]]; then
    gradle :app:testDebugUnitTest "$@"
else
    gradle :app:testDebugUnitTest :app:lintDebug --continue
fi
meldung "Android-Prüfung bestanden."
