# shellcheck shell=bash
# Startet und befüllt die Testumgebung. Sie ist vollständig von der Entwicklungsumgebung getrennt:
# eigene Datenbank im Arbeitsspeicher, eigene Kopie des Codes, Netz nur zwischen den Containern.

testumgebung_starten() {
    abhaengigkeiten_pruefen
    mkdir -p build
    meldung "Testumgebung starten"
    compose up -d --wait --quiet-pull --quiet-build test-db test-web playwright
}

testcode_uebertragen() {
    config_erzeugen test-db einkauf_test root test ../cache/twig > build/config.test.php
    # Statt Firebase antwortet tests/hilfsmittel/firebase.php
    echo "const PUSH_SERVER = 'http://127.0.0.1:8099';" >> build/config.test.php
    compose exec -T test-web bash -euc '
        rm -rf /srv/abdeckung/* /srv/app/cache /srv/app/einkauf-firebase /srv/app/public/uploads /srv/installer/cache /srv/installer/public/config.php
        rsync -rltO --delete --exclude=/config.php --exclude=/uploads /repo/public/ /srv/app/public/
        rsync -rltO --delete /repo/tests /repo/phpunit.xml /repo/scripts /srv/app/
        rsync -rltO --delete --exclude=/config.php --exclude=/uploads /repo/public/ /srv/installer/public/
        cp /build/config.test.php /srv/app/public/config.php
    '
}

testdatenbank_anlegen() {
    {
        echo "DROP DATABASE IF EXISTS einkauf_test; CREATE DATABASE einkauf_test CHARACTER SET utf8mb4;"
        echo "DROP DATABASE IF EXISTS einkauf_installer; CREATE DATABASE einkauf_installer CHARACTER SET utf8mb4;"
        echo "USE einkauf_test;"
        cat public/sql/schema.sql tests/daten/testnutzer.sql
    } | compose exec -T test-db mariadb -uroot -ptest
}

testumgebung_vorbereiten() {
    testumgebung_starten
    testcode_uebertragen
    testdatenbank_anlegen
}

phpunit_ausfuehren() {
    compose exec -T test-web php public/vendor/bin/phpunit "$@"
}

playwright_ausfuehren() {
    compose exec -T playwright npx playwright test "$@"
}
