#!/usr/bin/env bash
# Kurz: Startprofil der Android-App auf einem angeschlossenen Gerät neu aufzeichnen
#
# Aufruf: ./dev android-profile
# Braucht ./dev start mit mindestens einem Einkaufzettel und genau einen laufenden Emulator, nie ein echtes Handy:
# Die Aufzeichnung ersetzt eine installierte App und löscht sie am Ende samt Daten.
# Nötig nach größeren Änderungen an der Oberfläche. Ergebnis liegt unter android/app/src/release/generated/ und wird committet.
source "$(dirname "${BASH_SOURCE[0]}")/lib/gemeinsam.sh"
source "$WURZEL/scripts/lib/android.sh"
source "$WURZEL/scripts/lib/lokal.sh"
hilfe_bei_bedarf "$0" "$@"
android_pruefen
geraet="$("$ANDROID_HOME/platform-tools/adb" get-serialno)" || fehler "Es muss genau ein Emulator laufen. Bei mehreren Geräten: ANDROID_SERIAL setzen."
[[ "$geraet" == emulator-* ]] || fehler "$geraet ist kein Emulator. Auf einem Handy würde die App samt Daten gelöscht."
"$ANDROID_HOME/platform-tools/adb" reverse "tcp:$EINKAUF_PORT" "tcp:$EINKAUF_PORT" > /dev/null
gradle :app:generateReleaseBaselineProfile "-Peinkauf.server=$LOKALE_ADRESSE" \
    "-Pandroid.testInstrumentationRunnerArguments.loginLink=$LOKALE_ADRESSE/login.php?hash=test-user-hash-123456" \
    -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR
meldung "Profil aufgezeichnet."
