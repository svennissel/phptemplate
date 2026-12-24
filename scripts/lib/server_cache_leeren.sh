#!/usr/bin/env bash
# Läuft auf dem Server: entfernt kompilierte Twig-Templates. Argument: Zielverzeichnis relativ zum Home-Verzeichnis.
set -euo pipefail
cd "$HOME/$1"
[[ -f config.php ]] || exit 0
cache="$(sed -n "s/^const TWIG_CACHE_DIR = '\(.*\)';.*/\1/p" config.php)"
[[ -n "$cache" && -d "$cache" ]] || { echo "Kein Twig-Cache vorhanden."; exit 0; }
# Nur Dateien, die genau dem Ablageschema von Twig entsprechen: <2 Zeichen>/<Hash>.php
anzahl="$(find "$cache" -mindepth 2 -maxdepth 2 -type f -regextype posix-extended \
    -regex '.*/[0-9a-f]{2}/[0-9a-f]{32,128}\.php' -print -delete | wc -l)"
echo "Twig-Cache geleert ($anzahl Dateien)."
