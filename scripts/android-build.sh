#!/usr/bin/env bash
# Kurz: Signierte Android-App bauen, auf Wunsch auf ein angeschlossenes Handy spielen
#
# Aufruf: ./dev android-build                 nur bauen
#         ./dev android-build --install       danach über USB installieren
# Ergebnis: build/android/einkauf-<code>.apk
source "$(dirname "${BASH_SOURCE[0]}")/lib/gemeinsam.sh"
source "$WURZEL/scripts/lib/android.sh"
hilfe_bei_bedarf "$0" "$@"
android_pruefen
android_paket_bauen
[[ "${1:-}" != --install ]] || "$ANDROID_HOME/platform-tools/adb" install -r "$PAKET"
