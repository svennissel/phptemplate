#!/usr/bin/env bash
# Kurz: Dienstkonto für Push-Nachrichten lokal oder auf dem Server hinterlegen
#
# Aufruf: ./dev push-key <dienstkonto.json>             für die lokale Entwicklung
#         ./dev push-key <dienstkonto.json> --server    auf dem Server, neben dem Web-Verzeichnis und mit Rückfrage
# Die Datei kommt aus der Firebase-Konsole (docs/projekt/BETRIEB.md, „Push einrichten“) und ist geheim.
source "$(dirname "${BASH_SOURCE[0]}")/lib/gemeinsam.sh"
hilfe_bei_bedarf "$0" "$@"
[[ $# -ge 1 && $# -le 2 && ( $# -eq 1 || "$2" == --server ) ]] || fehler "Aufruf: ./dev push-key <dienstkonto.json> [--server]"
abhaengigkeiten_pruefen
datei="$1"
[[ -f "$datei" ]] || fehler "Die Datei $datei gibt es nicht."

# shellcheck disable=SC2016 # PHP-Variablen
projekt="$(docker run --rm -i einkauf-web php -r '
    $d = json_decode(stream_get_contents(STDIN), true);
    if (($d["type"] ?? "") !== "service_account" || !isset($d["client_email"], $d["token_uri"]) || !openssl_pkey_get_private($d["private_key"] ?? "")) exit(1);
    echo $d["project_id"];
' < "$datei")" || fehler "Das ist kein Dienstkonto. Gesucht ist die Datei aus 'Projekteinstellungen → Dienstkonten', nicht google-services.json."

if [[ "${2:-}" == --server ]]; then
    source "$WURZEL/scripts/lib/deploy_config.sh"
    braucht ssh
    deploy_config_laden
    ziel="$(dirname "$DEPLOY_PFAD")/einkauf-firebase"
    bestaetigen "Dienstkonto des Projekts '$projekt' auf $DEPLOY_HOST hinterlegen?" || fehler "Abgebrochen, der Server ist unverändert."
    ssh -o BatchMode=yes -o ConnectTimeout=15 "$DEPLOY_ZIEL" \
        "umask 077 && mkdir -p $ziel && cat > $ziel/dienstkonto.json.teil && mv $ziel/dienstkonto.json.teil $ziel/dienstkonto.json" < "$datei"
else
    umask 077
    mkdir -p .lokal/firebase
    cp "$datei" .lokal/firebase/dienstkonto.json
fi
meldung "Dienstkonto des Projekts '$projekt' hinterlegt."
