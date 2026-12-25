#!/usr/bin/env bash
# Kurz: Emulator starten, Android-App bauen, installieren und öffnen
#
# Aufruf: ./dev android-start             erster angelegter Emulator, oder der schon laufende
#         ./dev android-start <name>      bestimmter Emulator, Namen zeigt --liste
#         ./dev android-start --liste
# Startet auch den lokalen Server. Die App ist nach der ersten Installation als „Test User“ angemeldet.
# Nach Änderungen am Code einfach erneut aufrufen: Der Emulator bleibt offen, die Daten der App bleiben erhalten.
source "$(dirname "${BASH_SOURCE[0]}")/lib/gemeinsam.sh"
source "$WURZEL/scripts/lib/android.sh"
source "$WURZEL/scripts/lib/lokal.sh"
hilfe_bei_bedarf "$0" "$@"
android_pruefen
emulator="$ANDROID_HOME/emulator/emulator"
[[ -x "$emulator" ]] || fehler "Der Emulator fehlt. In Android Studio unter 'SDK Manager → SDK Tools' installieren."
namen="$("$emulator" -list-avds | grep -E '^[A-Za-z0-9._-]+$' || true)"
[[ -n "$namen" ]] || fehler "Es gibt noch keinen Emulator. In Android Studio unter 'Device Manager' einen anlegen."
if [[ "${1:-}" == --liste ]]; then
    echo "$namen"
    exit 0
fi
name="${1:-$(head -1 <<< "$namen")}"
grep -qxF -- "$name" <<< "$namen" || fehler "Emulator '$name' gibt es nicht. Vorhanden: ${namen//$'\n'/, }"

paket="it.nissel.einkauf.debug"
adb() { "$ANDROID_HOME/platform-tools/adb" "$@"; }

# Laufender Emulator mit diesem Namen, ohne Angabe irgendeiner. Angeschlossene Handys bleiben unberührt.
laufender_emulator() {
    local geraet
    for geraet in $(adb devices | sed -n 's/^\(emulator-[0-9]*\)\t.*/\1/p'); do
        if [[ -z "$1" || "$(adb -s "$geraet" emu avd name 2> /dev/null | head -1 | tr -d '\r')" == "$1" ]]; then
            printf '%s' "$geraet"
            return
        fi
    done
}

bash scripts/start.sh

geraet="$(laufender_emulator "${1:-}")"
if [[ -z "$geraet" ]]; then
    meldung "Emulator $name starten"
    mkdir -p build
    # Eigene Sitzung, damit er offen bleibt, wenn das Terminal schließt.
    setsid nohup "$emulator" -avd "$name" > build/emulator.log 2>&1 < /dev/null &
    prozess=$!
    for ((i = 0; i < 120; i++)); do
        geraet="$(laufender_emulator "$name")"
        [[ -z "$geraet" ]] || break
        kill -0 "$prozess" 2> /dev/null || fehler "Der Emulator ist nicht gestartet. Protokoll: build/emulator.log"
        sleep 1
    done
    [[ -n "$geraet" ]] || fehler "Der Emulator meldet sich nicht. Protokoll: build/emulator.log"
fi
export ANDROID_SERIAL="$geraet"

meldung "App bauen"
gradle -q :app:assembleDebug

for ((i = 0; i < 180; i++)); do
    [[ "$(adb shell getprop sys.boot_completed 2> /dev/null | tr -d '\r')" != 1 ]] || break
    sleep 1
done
((i < 180)) || fehler "Android ist im Emulator nicht fertig gestartet. Protokoll: build/emulator.log"

# Ein fortgesetzter Emulator hält seine alte Verbindung zu Google für offen und seine Uhr geht nach. Push käme erst Minuten später an.
if [[ "$(adb shell settings get global airplane_mode_on | tr -d '\r')" == 0 ]]; then
    adb shell "cmd connectivity airplane-mode enable; sleep 1; cmd connectivity airplane-mode disable" > /dev/null
fi
adb shell "sleep 2; cmd network_time_update_service force_refresh" > /dev/null || true

meldung "App auf $geraet installieren und öffnen"
adb reverse "tcp:$EINKAUF_PORT" "tcp:$EINKAUF_PORT" > /dev/null
neu=1
[[ -z "$(adb shell pm list packages "$paket")" ]] || neu=0
adb install -r android/app/build/outputs/apk/debug/app-debug.apk > /dev/null
if [[ "$neu" == 1 ]]; then
    adb shell "am start -W -a android.intent.action.VIEW -d '$LOKALE_ADRESSE/login.php?hash=test-user-hash-123456' $paket" > /dev/null
else
    adb shell am start -W -n "$paket/it.nissel.einkauf.MainActivity" > /dev/null
fi
meldung "Die App läuft."
