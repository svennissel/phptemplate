#!/usr/bin/env bash
# Kurz: Umgebung einrichten (Docker-Image, PHP- und Node-Pakete)
#
# Aufruf: ./dev setup
# Einmalig nach dem Klonen und nach Änderungen an docker/, composer.lock oder package-lock.json.
source "$(dirname "${BASH_SOURCE[0]}")/lib/gemeinsam.sh"
hilfe_bei_bedarf "$0" "$@"
braucht docker

mkdir -p build
meldung "Docker-Image bauen"
docker compose build web
meldung "PHP- und Node-Pakete installieren"
werkzeug composer install --working-dir=public --no-interaction --no-progress &
php_pid=$!
docker run --rm --user "$HOST_UID:$HOST_GID" -e HOME=/tmp -v "$WURZEL:/repo" -w /repo \
    "$(sed -n 's/^ *image: \(mcr.*playwright.*\)$/\1/p' docker-compose.yml)" npm ci --no-audit --no-fund
wait "$php_pid"
meldung "Fertig. Weiter mit ./dev start oder ./dev check"
