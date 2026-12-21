<?php
// Funzioni comuni della galleria DCD (compatibile PHP 7.4+).
$cfg = require __DIR__ . '/config.php';

function dcd_json_path() { return __DIR__ . '/gallery.json'; }

function dcd_load() {
    $p = dcd_json_path();
    if (!is_file($p)) return [];
    $data = json_decode((string)file_get_contents($p), true);
    return is_array($data) ? $data : [];
}

/** Modifica la lista sotto lock esclusivo, così due invii contemporanei non si sovrascrivono. */
function dcd_update(callable $fn) {
    $lock = fopen(__DIR__ . '/gallery.lock', 'c');
    flock($lock, LOCK_EX);
    $items = $fn(dcd_load());
    $tmp = dcd_json_path() . '.tmp';
    file_put_contents($tmp, json_encode(array_values($items), JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES | JSON_PRETTY_PRINT));
    rename($tmp, dcd_json_path());
    flock($lock, LOCK_UN);
    fclose($lock);
    return $items;
}

function dcd_cut($s, $len) {
    $s = trim(strip_tags((string)$s));
    return function_exists('mb_substr') ? mb_substr($s, 0, $len) : substr($s, 0, $len);
}

function dcd_h($s) { return htmlspecialchars((string)$s, ENT_QUOTES, 'UTF-8'); }
