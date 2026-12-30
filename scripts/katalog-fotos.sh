#!/usr/bin/env bash
# Kurz: Produktfotos der Kataloge für die App laden, auf Wunsch auch auf den Server
#
# Aufruf: ./dev katalog-fotos             fehlende Fotos in public/uploads/katalog/ laden
#         ./dev katalog-fotos --server    zusätzlich auf den Server übertragen, mit Rückfrage
# Von dort nimmt sie der Bau der App mit. Nicht mehr genannte Fotos meldet das Skript.
# Quelle ist photo_source in public/includes/catalogs/*.json. Die Fotos gehören den Herstellern und kommen nie ins Repository.
source "$(dirname "${BASH_SOURCE[0]}")/lib/gemeinsam.sh"
hilfe_bei_bedarf "$0" "$@"
[[ $# -eq 0 || ( $# -eq 1 && "$1" == --server ) ]] || fehler "Aufruf: ./dev katalog-fotos [--server]"
abhaengigkeiten_pruefen
braucht curl file

ordner="public/uploads/katalog"
mkdir -p "$ordner"
# shellcheck disable=SC2016 # PHP-Variablen
liste="$(werkzeug php -r '
    foreach (glob("public/includes/catalogs/*.json") as $datei) {
        $katalog = json_decode(file_get_contents($datei), true, flags: JSON_THROW_ON_ERROR);
        foreach ([...$katalog["products"], ...$katalog["suggestions"] ?? []] as $p) {
            if (!preg_match("/^[a-z0-9-]+\.webp$/", $p["photo"]) || !preg_match("~^https://s7d1\.scene7\.com/[^\s?\"]+$~", $p["photo_source"])) exit(1);
            echo $p["photo"], "\t", $p["photo_source"], "\n";
        }
    }
')" || fehler "Ein Katalog ist ungültig."

# 400 Pixel genügen für die Kacheln und halten die App klein.
auftrag=()
while IFS=$'\t' read -r foto quelle; do
    [[ -f "$ordner/$foto" ]] || auftrag+=(-o "$ordner/$foto.teil" "$quelle?wid=400&hei=400&fmt=webp&qlt=75")
done <<< "$liste"
if [[ ${#auftrag[@]} -gt 0 ]]; then
    meldung "$(( ${#auftrag[@]} / 3 )) Fotos laden"
    curl -sSfL --proto '=https' --max-time 30 --retry 2 --parallel --parallel-max 6 "${auftrag[@]}" || fehler "Nicht alle Fotos ließen sich laden."
    for teil in "$ordner"/*.teil; do
        [[ "$(file -b --mime-type "$teil")" == image/webp ]] || fehler "$(basename "$teil" .teil) ist kein WebP-Bild."
        mv "$teil" "${teil%.teil}"
    done
fi
for datei in "$ordner"/*; do
    grep -q "^$(basename "$datei")"$'\t' <<< "$liste" || meldung "Nicht mehr im Katalog, kann gelöscht werden: $datei"
done
meldung "Alle Produktfotos liegen in $ordner."

if [[ "${1:-}" == --server ]]; then
    source "$WURZEL/scripts/lib/deploy_config.sh"
    braucht ssh rsync
    deploy_config_laden
    bestaetigen "Produktfotos auf $DEPLOY_HOST übertragen?" || fehler "Abgebrochen, der Server ist unverändert."
    rsync -rltz --chmod=D755,F644 --include='*.webp' --exclude='*' -e 'ssh -o BatchMode=yes -o ConnectTimeout=15' \
        "$ordner/" "$DEPLOY_ZIEL:$DEPLOY_PFAD/uploads/katalog/"
    meldung "Übertragen."
fi
