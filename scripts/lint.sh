#!/usr/bin/env bash
# Kurz: Code statisch prüfen (PHP-Syntax, PHPStan, Twig, Shell, TypeScript)
#
# Aufruf: ./dev lint
source "$(dirname "${BASH_SOURCE[0]}")/lib/gemeinsam.sh"
hilfe_bei_bedarf "$0" "$@"
abhaengigkeiten_pruefen

werkzeug bash -euo pipefail -c '
    echo "PHP-Syntax";  find public tests scripts -name "*.php" -not -path "*/vendor/*" -print0 | xargs -0 -P4 -n10 php -l > /dev/null
    echo "Shell";       shellcheck -x -e SC1091 dev scripts/*.sh scripts/lib/*.sh
    echo "Twig";        php scripts/lib/twig_pruefen.php
    echo "PHPStan";     php -d memory_limit=1G public/vendor/bin/phpstan analyse --no-progress --configuration=phpstan.neon
' &
php_pid=$!
docker run --rm --user "$HOST_UID:$HOST_GID" -v "$WURZEL:/repo" -w /repo node:24-alpine \
    sh -ec 'echo "JavaScript"; for f in public/js/*.js; do node --check "$f"; done; echo "TypeScript"; node_modules/.bin/tsc --noEmit -p tsconfig.json'
wait "$php_pid"
meldung "Statische Prüfung bestanden."
