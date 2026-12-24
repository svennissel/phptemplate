#!/usr/bin/env bash
# Kurz: Alle Container anhalten (Entwicklungsdaten bleiben erhalten)
#
# Aufruf: ./dev stop
source "$(dirname "${BASH_SOURCE[0]}")/lib/gemeinsam.sh"
hilfe_bei_bedarf "$0" "$@"
braucht docker
compose down --remove-orphans
