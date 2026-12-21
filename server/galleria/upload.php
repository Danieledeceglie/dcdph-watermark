<?php
// Endpoint usato dall'app DCD Watermark: ping, upload, delete. Richiede il token segreto.
header('Content-Type: application/json; charset=utf-8');
header('X-Content-Type-Options: nosniff');
header('Cache-Control: no-store');
require __DIR__ . '/lib.php';

function out($code, $data) {
    http_response_code($code);
    echo json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}

$token = isset($_SERVER['HTTP_X_DCD_TOKEN']) ? $_SERVER['HTTP_X_DCD_TOKEN'] : (isset($_POST['token']) ? $_POST['token'] : '');
$expected = isset($cfg['token']) ? (string)$cfg['token'] : '';
if ($expected === '' || strpos($expected, 'INCOLLA') === 0 || strlen($expected) < 24) {
    out(500, ['ok' => false, 'error' => 'Token non configurato in config.php']);
}
if (!is_string($token) || !hash_equals($expected, $token)) {
    usleep(300000); // rallenta i tentativi
    out(401, ['ok' => false, 'error' => 'Token non valido']);
}

$action = isset($_GET['action']) ? $_GET['action'] : 'upload';

if ($action === 'ping') {
    out(200, ['ok' => true, 'version' => 1, 'count' => count(dcd_load()),
        'upload_max' => ini_get('upload_max_filesize'), 'post_max' => ini_get('post_max_size')]);
}

if ($_SERVER['REQUEST_METHOD'] !== 'POST') out(405, ['ok' => false, 'error' => 'Metodo non consentito']);

if ($action === 'delete') {
    $id = preg_replace('/[^a-z0-9-]/', '', isset($_POST['id']) ? $_POST['id'] : '');
    $removed = null;
    dcd_update(function ($items) use ($id, &$removed) {
        return array_filter($items, function ($it) use ($id, &$removed) {
            if ($it['id'] === $id) { $removed = $it; return false; }
            return true;
        });
    });
    if ($removed) {
        @unlink(__DIR__ . '/' . $removed['file']);
        if ($removed['thumb'] !== $removed['file']) @unlink(__DIR__ . '/' . $removed['thumb']);
    }
    out(200, ['ok' => (bool)$removed]);
}

if (empty($_FILES['photo']) || $_FILES['photo']['error'] !== UPLOAD_ERR_OK) {
    $err = empty($_FILES['photo']) ? 'nessun file ricevuto (limite del server: ' . ini_get('post_max_size') . ')'
        : 'errore di caricamento ' . $_FILES['photo']['error'];
    out(400, ['ok' => false, 'error' => $err]);
}

$maxBytes = (int)(isset($cfg['max_mb']) ? $cfg['max_mb'] : 30) * 1024 * 1024;
if ($_FILES['photo']['size'] > $maxBytes) out(413, ['ok' => false, 'error' => 'Foto troppo grande']);

$types = [IMAGETYPE_JPEG => 'jpg', IMAGETYPE_PNG => 'png'];
if (defined('IMAGETYPE_WEBP')) $types[IMAGETYPE_WEBP] = 'webp';

function dcd_check($tmp, $types) {
    $info = @getimagesize($tmp);
    if (!$info || !isset($types[$info[2]])) return null;
    return ['w' => (int)$info[0], 'h' => (int)$info[1], 'ext' => $types[$info[2]]];
}

$main = dcd_check($_FILES['photo']['tmp_name'], $types);
if (!$main) out(415, ['ok' => false, 'error' => 'Il file non è un\'immagine JPEG, PNG o WebP']);

$id = date('Ymd-His') . '-' . bin2hex(random_bytes(4));
$file = 'foto/' . $id . '.' . $main['ext'];
if (!move_uploaded_file($_FILES['photo']['tmp_name'], __DIR__ . '/' . $file)) {
    out(500, ['ok' => false, 'error' => 'Impossibile salvare: controlla i permessi della cartella foto']);
}

$thumb = $file;
if (!empty($_FILES['thumb']) && $_FILES['thumb']['error'] === UPLOAD_ERR_OK) {
    $t = dcd_check($_FILES['thumb']['tmp_name'], $types);
    if ($t) {
        $thumbPath = 'foto/thumbs/' . $id . '.' . $t['ext'];
        if (move_uploaded_file($_FILES['thumb']['tmp_name'], __DIR__ . '/' . $thumbPath)) $thumb = $thumbPath;
    }
}

$entry = [
    'id' => $id,
    'file' => $file,
    'thumb' => $thumb,
    'w' => $main['w'],
    'h' => $main['h'],
    'subject' => dcd_cut(isset($_POST['subject']) ? $_POST['subject'] : '', 80),
    'caption' => dcd_cut(isset($_POST['caption']) ? $_POST['caption'] : '', 500),
    'date' => date('c'),
];
dcd_update(function ($items) use ($entry) { array_unshift($items, $entry); return $items; });

$base = (isset($_SERVER['HTTPS']) && $_SERVER['HTTPS'] !== 'off' ? 'https' : 'http') . '://' . $_SERVER['HTTP_HOST']
    . rtrim(dirname($_SERVER['SCRIPT_NAME']), '/');
out(200, ['ok' => true, 'id' => $id, 'url' => $base . '/' . $file, 'gallery' => $base . '/']);
