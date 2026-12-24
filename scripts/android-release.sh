#!/usr/bin/env bash
# Kurz: Neue Fassung der Android-App veröffentlichen
#
# Aufruf: ./dev android-release <version> "<Änderungen>"   z. B. ./dev android-release 1.1 "Schnellerer Start"
#         ./dev android-release --vorschau                 aktuelle Fassung bauen und zeigen, was übertragen würde
# Erhöht die Version, prüft, baut, signiert und legt die App nach Rückfrage auf den Server. Die Handys holen sie sich selbst.
# Zurück zu einer alten Fassung geht nur als neue, höhere Version.
source "$(dirname "${BASH_SOURCE[0]}")/lib/gemeinsam.sh"
source "$WURZEL/scripts/lib/deploy_config.sh"
source "$WURZEL/scripts/lib/android.sh"
hilfe_bei_bedarf "$0" "$@"
android_pruefen
braucht ssh rsync curl
[[ $# -gt 0 ]] || fehler "Bitte Version und Änderungen angeben, siehe --help."
deploy_config_laden

vorschau=0; hinweise=""
if [[ "$1" == --vorschau ]]; then
    vorschau=1
else
    [[ "$1" =~ ^[0-9]+(\.[0-9]+){1,2}$ ]] || fehler "Ungültige Version: $1"
    [[ -t 0 ]] || fehler "Veröffentlichen geht nur mit Rückfrage im Terminal."
    [[ -z "$(git status --porcelain -- android public)" ]] || fehler "In android/ oder public/ gibt es nicht committete Änderungen."
    hinweise="${2:-}"
    code="$(android_version code)"
    # Die allererste Fassung behält ihre Nummer, danach muss sie über der veröffentlichten liegen.
    # Nur 404 heißt „noch nichts veröffentlicht“. Bei anderen Fehlern könnte die Nummer doppelt vergeben werden.
    antwort="$(curl -s --max-time 20 -w '\n%{http_code}' "$DEPLOY_URL/app/version.json" || true)"
    case "${antwort##*$'\n'}" in
        200) veroeffentlicht="$(sed -n 's/.*"versionCode":\([0-9]*\).*/\1/p' <<< "$antwort")"
             [[ -n "$veroeffentlicht" ]] || fehler "Die version.json auf dem Server ist nicht lesbar." ;;
        404) veroeffentlicht=0 ;;
        *) fehler "Die veröffentlichte Version lässt sich nicht abfragen. Bitte später noch einmal versuchen." ;;
    esac
    neu=$(( veroeffentlicht >= code ? veroeffentlicht + 1 : code ))
    bash scripts/android-test.sh
    # Bricht es vor dem Veröffentlichen ab, gilt wieder die alte Version.
    trap 'git checkout --quiet -- android/version.properties' EXIT
    sed -i "s/^code=.*/code=$neu/; s/^name=.*/name=$1/" android/version.properties
fi

android_paket_bauen
ablage="build/android/server"
rm -rf "$ablage"
mkdir -p "$ablage/app" "$ablage/.well-known"
cp "$PAKET" "$ablage/app/"
python3 - "$(android_version code)" "$(android_version name)" "$(sha256sum "$PAKET" | cut -d' ' -f1)" "$hinweise" > "$ablage/app/version.json" <<'PY'
import json, sys
code, name, digest, notes = sys.argv[1:]
print(json.dumps({"versionCode": int(code), "versionName": name, "file": f"app/einkauf-{code}.apk", "sha256": digest, "notes": notes},
                 ensure_ascii=False, separators=(",", ":")))
PY
# Bestätigt Android, dass Login-Links in dieser App geöffnet werden dürfen.
fingerabdruck="$(sed 's/../&:/g; s/:$//' <<< "${ZERTIFIKAT^^}")"
cat > "$ablage/.well-known/assetlinks.json" <<JSON
[{"relation":["delegate_permission/common.handle_all_urls"],
  "target":{"namespace":"android_app","package_name":"it.nissel.einkauf","sha256_cert_fingerprints":["$fingerabdruck"]}}]
JSON

# version.json zuletzt, damit kein Handy eine noch fehlende Datei sucht.
uebertragen() {
    rsync -rtz --checksum --chmod=D755,F644 --itemize-changes -e 'ssh -o BatchMode=yes -o ConnectTimeout=15' "$@"
}
ziel="$DEPLOY_ZIEL:$DEPLOY_PFAD/"
meldung "Vorschau"
cat "$ablage/app/version.json"
uebertragen --dry-run "$ablage/" "$ziel"
[[ "$vorschau" == 0 ]] || exit 0

bestaetigen "Version $1 jetzt für alle Handys veröffentlichen?" || fehler "Abgebrochen, der Server ist unverändert."
uebertragen --exclude=version.json "$ablage/" "$ziel"
trap - EXIT
uebertragen "$ablage/app/version.json" "${ziel}app/"
curl -fs --max-time 20 "$DEPLOY_URL/app/version.json" | cmp -s - "$ablage/app/version.json" || fehler "Der Server liefert die neue version.json nicht aus."
meldung "Veröffentlicht. Jetzt android/version.properties committen."
