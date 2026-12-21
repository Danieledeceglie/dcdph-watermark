<?php
// Pagina galleria pubblica: legge gallery.json e mostra le foto con anteprima a schermo intero.
require __DIR__ . '/lib.php';
$items = dcd_load();
$subjects = array_values(array_unique(array_filter(array_map(function ($i) { return $i['subject']; }, $items))));
sort($subjects, SORT_NATURAL | SORT_FLAG_CASE);
$filter = isset($_GET['soggetto']) ? dcd_cut($_GET['soggetto'], 80) : '';
if ($filter !== '') $items = array_values(array_filter($items, function ($i) use ($filter) { return strcasecmp($i['subject'], $filter) === 0; }));
$per = max(12, (int)(isset($cfg['per_page']) ? $cfg['per_page'] : 60));
$page = max(1, (int)(isset($_GET['p']) ? $_GET['p'] : 1));
$pages = max(1, (int)ceil(count($items) / $per));
$view = array_slice($items, ($page - 1) * $per, $per);
$title = isset($cfg['title']) ? $cfg['title'] : 'Galleria';
function q($extra) { global $filter; $a = array_merge($filter !== '' ? ['soggetto' => $filter] : [], $extra); return $a ? '?' . http_build_query($a) : './'; }
?><!DOCTYPE html>
<html lang="it">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title><?= dcd_h($title) ?></title>
<style>
:root { --bg:#151311; --card:#221f1c; --text:#eae1d9; --muted:#a8998a; --amber:#e0a458; }
* { box-sizing: border-box; }
body { margin:0; background:var(--bg); color:var(--text); font-family: system-ui, -apple-system, "Segoe UI", Roboto, sans-serif; }
header { padding: 40px 20px 16px; text-align:center; }
h1 { margin:0; font-weight:700; letter-spacing:.02em; font-size: clamp(1.6rem, 4vw, 2.6rem); }
h1 span { color: var(--amber); }
.sub { color: var(--muted); margin-top:6px; }
nav.tags { display:flex; flex-wrap:wrap; gap:8px; justify-content:center; padding: 8px 20px 20px; }
nav.tags a { color:var(--text); text-decoration:none; padding:6px 14px; border-radius:999px; background:var(--card); font-size:.9rem; }
nav.tags a.on { background:var(--amber); color:#1f1b18; }
.grid { columns: 4 260px; column-gap: 12px; padding: 0 16px 40px; max-width: 1600px; margin: 0 auto; }
.grid a { display:block; margin:0 0 12px; break-inside: avoid; position:relative; border-radius:14px; overflow:hidden; background:var(--card); }
.grid img { width:100%; display:block; transition: transform .4s ease; }
.grid a:hover img { transform: scale(1.03); }
.grid .who { position:absolute; left:10px; bottom:10px; background:rgba(0,0,0,.55); padding:3px 10px; border-radius:999px; font-size:.8rem; }
.pager { text-align:center; padding-bottom:40px; }
.pager a { color: var(--amber); margin: 0 12px; }
.empty { text-align:center; color: var(--muted); padding: 60px 20px; }
#lb { position:fixed; inset:0; background:rgba(0,0,0,.92); display:none; align-items:center; justify-content:center; flex-direction:column; z-index:10; }
#lb.on { display:flex; }
#lb img { max-width:94vw; max-height:84vh; border-radius:8px; }
#lb p { color:var(--text); max-width:90vw; text-align:center; white-space:pre-line; }
#lb button { position:absolute; top:16px; right:20px; background:none; border:0; color:#fff; font-size:2rem; cursor:pointer; }
#lb .nav { top:50%; font-size:2.6rem; }
#lb .prev { left:12px; right:auto; } #lb .next { right:12px; }
</style>
</head>
<body>
<header>
  <h1><?= dcd_h($title) ?><span>.</span></h1>
  <div class="sub"><?= count($items) ?> foto<?= $filter !== '' ? ' · ' . dcd_h($filter) : '' ?></div>
</header>
<?php if ($subjects): ?>
<nav class="tags">
  <a href="./" class="<?= $filter === '' ? 'on' : '' ?>">Tutte</a>
  <?php foreach ($subjects as $s): ?>
  <a href="?soggetto=<?= urlencode($s) ?>" class="<?= strcasecmp($s, $filter) === 0 ? 'on' : '' ?>"><?= dcd_h($s) ?></a>
  <?php endforeach; ?>
</nav>
<?php endif; ?>
<?php if (!$view): ?>
<div class="empty">Nessuna foto ancora pubblicata.</div>
<?php else: ?>
<main class="grid">
  <?php foreach ($view as $i => $it): ?>
  <a href="<?= dcd_h($it['file']) ?>" data-i="<?= $i ?>" data-cap="<?= dcd_h($it['caption']) ?>">
    <img src="<?= dcd_h($it['thumb']) ?>" alt="<?= dcd_h($it['subject'] ?: 'Foto') ?>" loading="lazy"
         width="<?= (int)$it['w'] ?>" height="<?= (int)$it['h'] ?>">
    <?php if ($it['subject']): ?><span class="who"><?= dcd_h($it['subject']) ?></span><?php endif; ?>
  </a>
  <?php endforeach; ?>
</main>
<?php endif; ?>
<?php if ($pages > 1): ?>
<div class="pager">
  <?php if ($page > 1): ?><a href="<?= dcd_h(q(['p' => $page - 1])) ?>">← Precedenti</a><?php endif; ?>
  <span><?= $page ?> / <?= $pages ?></span>
  <?php if ($page < $pages): ?><a href="<?= dcd_h(q(['p' => $page + 1])) ?>">Successive →</a><?php endif; ?>
</div>
<?php endif; ?>
<div id="lb" role="dialog" aria-modal="true">
  <button class="close" aria-label="Chiudi">×</button>
  <button class="nav prev" aria-label="Precedente">‹</button>
  <img alt="">
  <p></p>
  <button class="nav next" aria-label="Successiva">›</button>
</div>
<script>
(function () {
  var links = Array.prototype.slice.call(document.querySelectorAll('.grid a'));
  var lb = document.getElementById('lb'), img = lb.querySelector('img'), cap = lb.querySelector('p'), cur = 0;
  function show(i) { cur = (i + links.length) % links.length; img.src = links[cur].href; cap.textContent = links[cur].dataset.cap || ''; lb.classList.add('on'); }
  links.forEach(function (a, i) { a.addEventListener('click', function (e) { e.preventDefault(); show(i); }); });
  lb.querySelector('.close').onclick = function () { lb.classList.remove('on'); };
  lb.querySelector('.prev').onclick = function (e) { e.stopPropagation(); show(cur - 1); };
  lb.querySelector('.next').onclick = function (e) { e.stopPropagation(); show(cur + 1); };
  lb.addEventListener('click', function (e) { if (e.target === lb) lb.classList.remove('on'); });
  document.addEventListener('keydown', function (e) {
    if (!lb.classList.contains('on')) return;
    if (e.key === 'Escape') lb.classList.remove('on');
    if (e.key === 'ArrowLeft') show(cur - 1);
    if (e.key === 'ArrowRight') show(cur + 1);
  });
  var x0 = null;
  lb.addEventListener('touchstart', function (e) { x0 = e.touches[0].clientX; });
  lb.addEventListener('touchend', function (e) { if (x0 === null) return; var d = e.changedTouches[0].clientX - x0; if (Math.abs(d) > 50) show(cur + (d < 0 ? 1 : -1)); x0 = null; });
})();
</script>
</body>
</html>
