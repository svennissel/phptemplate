#!/usr/bin/env bash
# Kurz: Protokolle der Entwicklungsumgebung anzeigen
#
# Aufruf: ./dev logs [dienst] [docker-optionen]     z. B. ./dev logs web -f
source "$(dirname "${BASH_SOURCE[0]}")/lib/gemeinsam.sh"
hilfe_bei_bedarf "$0" "$@"
braucht docker
compose logs --tail=100 "$@"
