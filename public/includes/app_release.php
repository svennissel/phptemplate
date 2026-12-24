<?php
/**
 * Veröffentlichte Android-App. Die Dateien in app/ legt ./dev android-release ab.
 */

/** @return array{file:string, versionName:string}|null null, solange keine App veröffentlicht ist */
function getAppRelease(): ?array {
    $release = json_decode((string)@file_get_contents(__DIR__ . '/../app/version.json'), true);
    if (!is_string($release['file'] ?? null) || !is_string($release['versionName'] ?? null)) {
        return null;
    }
    return ['file' => $release['file'], 'versionName' => $release['versionName']];
}

/** Öffnet den Login-Link in der installierten App statt im Browser. */
function getAppLoginUrl(string $loginUrl): string {
    [$scheme, $rest] = explode('://', $loginUrl, 2);
    return "intent://$rest#Intent;scheme=$scheme;package=it.nissel.einkauf;end";
}
