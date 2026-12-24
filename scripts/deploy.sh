#!/usr/bin/env bash
# Kurz: Web-App auf dem Server veröffentlichen (mit Vorschau und Rückfrage)
#
# Aufruf: ./dev deploy --vorschau     nur zeigen, was sich ändern würde
#         ./dev deploy                prüfen, Vorschau, Rückfrage, Datenbank sichern, übertragen
#         ./dev deploy --ohne-check   ohne vorheriges ./dev check
# Der Zugang wird beim ersten Mal abgefragt und lokal in .deploy.conf gespeichert.
source "$(dirname "${BASH_SOURCE[0]}")/lib/gemeinsam.sh"
source "$WURZEL/scripts/lib/deploy_config.sh"
hilfe_bei_bedarf "$0" "$@"
abhaengigkeiten_pruefen
braucht ssh rsync curl

vorschau=0; check=1
for option in "$@"; do
    case "$option" in
        --vorschau) vorschau=1 ;;
        --ohne-check) check=0 ;;
        *) fehler "Unbekannte Option: $option" ;;
    esac
done
deploy_config_laden

if [[ "$vorschau" == 0 ]]; then
    [[ -t 0 ]] || fehler "Veröffentlichen geht nur mit Rückfrage im Terminal. Ohne Terminal: --vorschau"
    [[ -z "$(git status --porcelain -- public)" ]] || fehler "In public/ gibt es nicht committete Änderungen."
    [[ "$check" == 0 ]] || bash scripts/check.sh
fi

meldung "Auslieferung zusammenstellen (ohne Entwicklungspakete)"
paket="build/deploy"
mkdir -p "$paket"
rsync -a --delete --delete-excluded --exclude=/vendor/ --exclude=/config.php --exclude=/uploads/ \
    --exclude=/info.php --exclude=/test.html public/ "$paket/"
werkzeug composer install --working-dir="$paket" --no-dev --optimize-autoloader --no-interaction --no-progress --quiet

# Dateien, die dem Server gehören und nie überschrieben oder gelöscht werden.
uebertragen() {
    rsync -rltz --checksum --delete-after --delay-updates --chmod=D755,F644 --itemize-changes \
        -e 'ssh -o BatchMode=yes -o ConnectTimeout=15' \
        --exclude=/config.php --exclude=/uploads/ --exclude=/app/ --exclude=/.well-known/ \
        --exclude=/.php-ini --exclude=/.php-version --exclude=/.htaccess --exclude=/.user.ini \
        "$@" "$paket/" "$DEPLOY_ZIEL:$DEPLOY_PFAD/"
}

meldung "Vorschau der Änderungen auf dem Server"
aenderungen="$(uebertragen --dry-run | grep -vE '^\.|^cd' || true)"
if [[ -z "$aenderungen" ]]; then
    meldung "Der Server ist bereits aktuell."
    exit 0
fi
grep -vE ' vendor/|deleting +vendor/' <<< "$aenderungen" || true
echo "    dazu Dateien in vendor/: $(grep -cE ' vendor/|deleting +vendor/' <<< "$aenderungen" || true)"
[[ "$vorschau" == 0 ]] || exit 0

bestaetigen "Diese Änderungen jetzt veröffentlichen?" || fehler "Abgebrochen, der Server ist unverändert."
meldung "Datenbank sichern"
server_skript scripts/lib/server_sichern.sh "$DEPLOY_PFAD"
meldung "Übertragen"
uebertragen > build/deploy.log
server_skript scripts/lib/server_cache_leeren.sh "$DEPLOY_PFAD"

# Erster Aufruf spielt auch anstehende Migrationen ein.
status="$(curl -s -o /dev/null -w '%{http_code}' --max-time 60 "$DEPLOY_URL/login.php" || true)"
[[ "$status" == 200 ]] || fehler "Die App antwortet mit Status $status. Protokoll: build/deploy.log, Sicherung: ~/backups/einkauf auf dem Server"
meldung "Veröffentlicht: $DEPLOY_URL"
