# shellcheck shell=bash
# Adresse und Zertifikat der lokalen Entwicklungsumgebung.

EINKAUF_PORT="${EINKAUF_PORT:-8473}"
LOKALE_ADRESSE="https://localhost:$EINKAUF_PORT"
export EINKAUF_PORT LOKALE_ADRESSE

# Legt das Zertifikat in .lokal/ an (nicht versioniert) und erneuert es, wenn es in 30 Tagen abläuft.
zertifikat_sicherstellen() {
    local tls="$WURZEL/.lokal/tls" ca="$WURZEL/.lokal/android/raw/lokale_ca.pem" stelle
    braucht mkcert openssl
    stelle="$(mkcert -CAROOT)/rootCA.pem"
    if [[ -f "$stelle" ]] && cmp -s "$stelle" "$ca" \
        && openssl x509 -checkend 2592000 -noout -in "$tls/server.pem" > /dev/null 2>&1; then
        return
    fi
    meldung "Zertifikat für localhost erzeugen"
    mkdir -p "$tls" "$(dirname "$ca")"
    chmod 700 "$WURZEL/.lokal"
    mkcert -cert-file "$tls/server.pem" -key-file "$tls/server.key" localhost 127.0.0.1 > /dev/null 2>&1 \
        || fehler "mkcert konnte kein Zertifikat erzeugen."
    # Nur das öffentliche Zertifikat der eigenen Stelle, damit die Debug-App dem lokalen Server vertraut.
    cp "$stelle" "$ca"
}
