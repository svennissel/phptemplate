#!/usr/bin/env bash
# Kurz: Signaturschlüssel der Android-App einmalig anlegen
#
# Aufruf: ./dev android-key
# Legt Schlüssel und Passwort in ~/.config/einkauf/ ab, nie im Repository. Ohne diesen Schlüssel sind keine Updates mehr
# möglich: Den Ordner danach an zwei getrennten Orten sichern.
source "$(dirname "${BASH_SOURCE[0]}")/lib/gemeinsam.sh"
hilfe_bei_bedarf "$0" "$@"
braucht keytool openssl

angaben="${EINKAUF_SIGNATUR:-$HOME/.config/einkauf/signatur.properties}"
schluessel="$(dirname "$angaben")/einkauf.jks"
[[ ! -e "$angaben" && ! -e "$schluessel" ]] || fehler "Es gibt schon einen Schlüssel in $(dirname "$angaben"). Er wird nicht überschrieben."

umask 077
mkdir -p "$(dirname "$angaben")"
PASSWORT="$(openssl rand -hex 24)"
export PASSWORT
keytool -genkeypair -keystore "$schluessel" -alias einkauf -keyalg RSA -keysize 4096 -validity 18250 \
    -dname "CN=Einkauf" -storepass:env PASSWORT -keypass:env PASSWORT 2>/dev/null
printf 'datei=%s\nalias=einkauf\npasswort=%s\n' "$schluessel" "$PASSWORT" > "$angaben"
meldung "Schlüssel angelegt: $(dirname "$angaben")"
echo "    Jetzt den ganzen Ordner an zwei getrennten Orten sichern, z. B. Passwortmanager und externer Datenträger."
