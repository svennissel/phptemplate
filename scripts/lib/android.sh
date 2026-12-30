# shellcheck shell=bash
# Gemeinsames für die Android-Skripte: SDK finden und Gradle starten.

android_sdk() {
    local sdk="${ANDROID_HOME:-$HOME/Android/Sdk}"
    [[ -d "$sdk/platforms" ]] || return 1
    printf '%s' "$sdk"
}

android_pruefen() {
    braucht java
    ANDROID_HOME="$(android_sdk)" || fehler "Android-SDK fehlt. Android Studio installieren oder ANDROID_HOME setzen."
    export ANDROID_HOME
}

gradle() { "$WURZEL/android/gradlew" --project-dir "$WURZEL/android" --console=plain "$@"; }

android_version() { sed -n "s/^$1=//p" "$WURZEL/android/version.properties"; }

# Baut die signierte App und setzt PAKET auf die fertige Datei.
android_paket_bauen() {
    local angaben="${EINKAUF_SIGNATUR:-$HOME/.config/einkauf/signatur.properties}" werkzeuge
    [[ -f "$angaben" ]] || fehler "Signaturschlüssel fehlt. Bitte zuerst: ./dev android-key"
    grep -qs '^DEPLOY_URL=' "$WURZEL/.deploy.conf" || fehler "Server-Adresse fehlt. Bitte zuerst: ./dev deploy --vorschau"
    # Die Fotos stehen nicht im Repository, gehören aber fest in die App.
    bash "$WURZEL/scripts/katalog-fotos.sh"
    meldung "Android-App bauen"
    gradle -q :app:assembleRelease
    mkdir -p "$WURZEL/build/android"
    PAKET="$WURZEL/build/android/einkauf-$(android_version code).apk"
    cp "$WURZEL/android/app/build/outputs/apk/release/app-release.apk" "$PAKET"
    werkzeuge="$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 | sort -V | tail -1)"
    ZERTIFIKAT="$("$werkzeuge/apksigner" verify --print-certs "$PAKET" | sed -n 's/^.*certificate SHA-256 digest: //p' | head -1)"
    [[ "$ZERTIFIKAT" =~ ^[0-9a-f]{64}$ ]] || fehler "Die App ist nicht richtig signiert."
    meldung "Fertig: ${PAKET#"$WURZEL"/}"
}
