# shellcheck shell=bash
# Lädt die Zugangsdaten zum Server aus .deploy.conf (nicht versioniert) und fragt fehlende Werte ab.

DEPLOY_DATEI="$WURZEL/.deploy.conf"

_deploy_wert() { [[ ! -f "$DEPLOY_DATEI" ]] || sed -n "s/^$1=//p" "$DEPLOY_DATEI" | head -1; }

# Argumente: Name, Frage, Vorgabe, erlaubtes Muster
_deploy_abfragen() {
    local name="$1" frage="$2" vorgabe="$3" muster="$4" wert
    wert="$(_deploy_wert "$name")"
    while [[ ! "$wert" =~ $muster ]]; do
        [[ -z "$wert" ]] || echo "Ungültiger Wert: $wert" >&2
        read -r -p "$frage${vorgabe:+ [$vorgabe]}: " wert || fehler "Eingabe abgebrochen, $name fehlt in .deploy.conf."
        wert="${wert:-$vorgabe}"
    done
    printf -v "$name" '%s' "$wert"
}

deploy_config_laden() {
    [[ -f "$DEPLOY_DATEI" ]] || meldung "Zugang zum Server einrichten (wird nur lokal in .deploy.conf gespeichert)"
    _deploy_abfragen DEPLOY_HOST "Server (Hostname)" "" '^[A-Za-z0-9.-]+$'
    _deploy_abfragen DEPLOY_USER "SSH-Benutzer" "" '^[A-Za-z0-9._-]+$'
    _deploy_abfragen DEPLOY_PFAD "Zielverzeichnis, relativ zum Home-Verzeichnis" "$DEPLOY_HOST" '^[A-Za-z0-9_-][A-Za-z0-9._/-]*$'
    _deploy_abfragen DEPLOY_URL "Adresse der App" "https://$DEPLOY_HOST" '^https://[A-Za-z0-9./:-]+$'
    [[ "$DEPLOY_PFAD" != *..* ]] || fehler "Das Zielverzeichnis darf kein '..' enthalten."
    (
        umask 077
        printf 'DEPLOY_HOST=%s\nDEPLOY_USER=%s\nDEPLOY_PFAD=%s\nDEPLOY_URL=%s\n' \
            "$DEPLOY_HOST" "$DEPLOY_USER" "$DEPLOY_PFAD" "$DEPLOY_URL" > "$DEPLOY_DATEI"
    )
    DEPLOY_ZIEL="$DEPLOY_USER@$DEPLOY_HOST"
}

# Führt ein lokales Skript mit Argumenten auf dem Server aus.
server_skript() {
    local skript="$1"; shift
    ssh -o BatchMode=yes -o ConnectTimeout=15 "$DEPLOY_ZIEL" bash -s -- "$(printf '%q ' "$@")" < "$skript"
}
