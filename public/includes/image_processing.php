<?php
/**
 * Hilfsfunktionen für die Bildverarbeitung.
 */

const PROFILE_IMAGE_SIZE = 200;
const PROFILE_THUMBNAIL_SIZE = 30;
const MAX_IMAGE_PIXELS = 50_000_000;

/**
 * Verarbeitet ein hochgeladenes Profilbild: quadratisch zuschneiden, als WebP in zwei Größen speichern.
 *
 * @param array<string, mixed> $file Das Element aus $_FILES
 * @param list<string>|null $crop Ausschnitt [x1, y1, x2, y2], sonst die quadratische Mitte
 * @param string $targetDir Zielverzeichnis relativ zu public/
 * @return string|null Dateiname, oder null, wenn die Datei kein lesbares Bild ist
 */
function processProfileImage(array $file, ?array $crop = null, string $targetDir = 'uploads/logos/'): ?string {
    $path = $file['tmp_name'] ?? '';
    if (!is_string($path) || $path === '' || !is_uploaded_file($path)) {
        return null;
    }
    $info = @getimagesize($path);
    if (!$info || $info[0] * $info[1] > MAX_IMAGE_PIXELS) {
        return null;
    }
    [$width, $height] = $info;
    $source = match ($info['mime']) {
        'image/jpeg' => @imagecreatefromjpeg($path),
        'image/png'  => @imagecreatefrompng($path),
        'image/gif'  => @imagecreatefromgif($path),
        'image/webp' => @imagecreatefromwebp($path),
        'image/avif' => function_exists('imagecreatefromavif') ? @imagecreatefromavif($path) : false,
        default      => false,
    };
    if (!$source) {
        return null;
    }

    $size = min($width, $height);
    [$x, $y] = [intdiv($width - $size, 2), intdiv($height - $size, 2)];
    if ($crop !== null) {
        [$x1, $y1, $x2, $y2] = array_map(intval(...), $crop);
        $x1 = max(0, min($width - 1, $x1));
        $y1 = max(0, min($height - 1, $y1));
        $cropSize = min($x2 - $x1, $y2 - $y1, $width - $x1, $height - $y1);
        if ($cropSize > 0) {
            [$x, $y, $size] = [$x1, $y1, $cropSize];
        }
    }

    $directory = __DIR__ . '/../' . $targetDir;
    if (!is_dir($directory) && !mkdir($directory, 0775, true) && !is_dir($directory)) {
        return null;
    }
    $name = bin2hex(random_bytes(12));
    $targets = [$name . '.webp' => [PROFILE_IMAGE_SIZE, 80], $name . '_30.webp' => [PROFILE_THUMBNAIL_SIZE, 50]];
    foreach ($targets as $filename => [$targetSize, $quality]) {
        $target = imagecreatetruecolor($targetSize, $targetSize);
        imagealphablending($target, false);
        imagesavealpha($target, true);
        imagecopyresampled($target, $source, 0, 0, $x, $y, $targetSize, $targetSize, $size, $size);
        if (!imagewebp($target, $directory . $filename, $quality)) {
            return null;
        }
    }
    return $name . '.webp';
}
