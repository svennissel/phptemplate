#!/usr/bin/env bash
# Kurz: Dokumentation gegen das Projekt prüfen
#
# Aufruf: ./dev docs
# Findet tote Links, undokumentierte Befehle und Seiten, Anforderungen ohne Test und veraltete Schema-Angaben.
source "$(dirname "${BASH_SOURCE[0]}")/lib/gemeinsam.sh"
hilfe_bei_bedarf "$0" "$@"
abhaengigkeiten_pruefen
werkzeug php scripts/lib/doku_pruefen.php
