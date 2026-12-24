#!/usr/bin/env bash
# Kurz: Alle Tests ausführen, Abdeckung messen und Mindestwerte prüfen
#
# Aufruf: ./dev coverage
# Berichte: build/abdeckung/php/index.html und build/abdeckung/js/index.html
# Mindestwerte stehen in tests/abdeckung.json.
source "$(dirname "${BASH_SOURCE[0]}")/lib/gemeinsam.sh"
source "$WURZEL/scripts/lib/testumgebung.sh"
hilfe_bei_bedarf "$0" "$@"

rm -rf build/abdeckung
bash scripts/test.sh alle
meldung "Abdeckung auswerten"
compose exec -T test-web \
    php -d auto_prepend_file= -d memory_limit=1G tests/hilfsmittel/abdeckung_bericht.php
