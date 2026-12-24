# shellcheck shell=bash
# Gemeinsame Funktionen aller Skripte. Einbinden mit:
#   source "$(dirname "${BASH_SOURCE[0]}")/lib/gemeinsam.sh"
set -euo pipefail

WURZEL="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$WURZEL"

HOST_UID="$(id -u)"
HOST_GID="$(id -g)"
export HOST_UID HOST_GID

meldung() { printf '\033[1;34m==>\033[0m %s\n' "$*"; }
fehler() { printf '\033[1;31mFehler:\033[0m %s\n' "$*" >&2; exit 1; }

# Zeigt bei --help den Kommentarblock am Skriptanfang.
hilfe_bei_bedarf() {
    local skript="$1"; shift
    local arg
    for arg in "$@"; do
        [[ "$arg" == "--" ]] && return 0
        if [[ "$arg" == "--help" || "$arg" == "-h" ]]; then
            sed -n '2,/^[^#]/{/^#/s/^# \{0,1\}//p}' "$skript"
            exit 0
        fi
    done
}

braucht() {
    local programm
    for programm in "$@"; do
        command -v "$programm" >/dev/null 2>&1 || fehler "Das Programm '$programm' ist nicht installiert."
    done
}

# Fragt nach einer ausdrücklichen Bestätigung. Ohne Terminal gilt: nein.
bestaetigen() {
    local antwort
    [[ -t 0 ]] || return 1
    read -r -p "$1 [ja/NEIN] " antwort
    [[ "$antwort" == "ja" ]]
}

compose() { docker compose --progress quiet --profile test "$@"; }

# Führt einen Befehl als aktueller Benutzer in einem Wegwerf-Container mit dem Projekt aus.
werkzeug() {
    docker run --rm --user "$HOST_UID:$HOST_GID" -e HOME=/tmp -v "$WURZEL:/repo" -w /repo einkauf-web "$@"
}

# Erzeugt eine config.php aus der Vorlage. Argumente: Host Datenbank Benutzer Passwort Twig-Cache
config_erzeugen() {
    sed -e "s|{DATABASE_HOST}|$1|" -e "s|{DATABASE}|$2|" -e "s|{DATABASE_USER}|$3|" \
        -e "s|{DATABASE_PASSWORD}|$4|" -e "s|{TWIG_CACHE_DIR}|$5|" public/config-template.php
}

abhaengigkeiten_pruefen() {
    braucht docker
    docker image inspect einkauf-web >/dev/null 2>&1 || fehler "Umgebung fehlt. Bitte zuerst: ./dev setup"
    [[ -f public/vendor/autoload.php && -d node_modules/@playwright ]] \
        || fehler "Pakete fehlen. Bitte zuerst: ./dev setup"
}
