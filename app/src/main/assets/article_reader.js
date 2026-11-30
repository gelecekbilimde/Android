// Yazı sayfasına uygulamanın eklediği betik: görselleri yükler, içindekileri çıkarır,
// kaynakçayı ekler ve sayfa içi bağlantıları uygulamaya iletir. Köprü: window.GBReader (Android).
(function () {
  'use strict';

  // 1) Görseller: tembel yükleme eklentilerinin (EWWW, a3, Jetpack...) asıl adreslerini src'ye taşı.
  function fixImages() {
    var imgs = document.querySelectorAll('img');
    for (var i = 0; i < imgs.length; i++) {
      var img = imgs[i];
      var lazy = img.getAttribute('data-src') || img.getAttribute('data-lazy-src') || img.getAttribute('data-orig-file');
      if (lazy && (!img.getAttribute('src') || img.getAttribute('src').indexOf('data:') === 0)) img.setAttribute('src', lazy);
      var lazySet = img.getAttribute('data-srcset') || img.getAttribute('data-lazy-srcset');
      if (lazySet) img.setAttribute('srcset', lazySet);
      img.removeAttribute('loading');
      img.classList.remove('lazyload', 'lazy');
    }
  }

  // 2) Sitenin kendi içindekiler kutusu uygulamada çalışmıyor (bağlantıları "#undefined");
  //    gizlenir, yerine uygulamanın yüzen İçindekiler menüsü kullanılır.
  function hideSiteToc() {
    var boxes = document.querySelectorAll(
      '.wp-block-stackable-table-of-contents, .stk-block-table-of-contents, #ez-toc-container, .ez-toc-container, #toc_container, .lwptoc'
    );
    for (var i = 0; i < boxes.length; i++) boxes[i].style.display = 'none';
  }

  function headings() {
    var list = document.querySelectorAll('h2, h3, h4');
    var out = [];
    for (var i = 0; i < list.length; i++) {
      var h = list[i];
      if (h.offsetParent === null) continue; // gizli
      var text = (h.textContent || '').replace(/\s+/g, ' ').trim();
      if (!text) continue;
      if (!h.id) h.id = 'gb-h-' + i;
      out.push({ id: h.id, level: parseInt(h.tagName.substring(1), 10), text: text });
    }
    return out;
  }

  function reportToc() {
    if (window.GBReader && GBReader.onToc) GBReader.onToc(JSON.stringify(headings()));
  }

  // Uygulama bir başlığa gitmek istediğinde: başlığın sayfa içindeki konumunu (CSS pikseli) bildir.
  window.gbScrollTo = function (id) {
    var el = document.getElementById(id);
    if (!el) return;
    var y = el.getBoundingClientRect().top + window.pageYOffset;
    if (window.GBReader && GBReader.onScrollTarget) GBReader.onScrollTarget(y);
  };

  // 3) Kaynakça: REST yanıtında yok; uygulama sitedeki sayfadan alıp buraya ekler.
  window.gbAppendSources = function (html) {
    if (document.getElementById('gb-kaynakca')) return;
    var section = document.createElement('section');
    section.id = 'gb-kaynakca';
    section.innerHTML = html;
    document.body.appendChild(section);
    reportToc();
  };

  // 4) Sayfa içi bağlantılar (#...) uygulamanın kaydırmasıyla çalışsın.
  document.addEventListener('click', function (e) {
    var a = e.target.closest ? e.target.closest('a[href^="#"]') : null;
    if (!a) return;
    e.preventDefault();
    var id = decodeURIComponent(a.getAttribute('href').substring(1));
    if (id && id !== 'undefined') window.gbScrollTo(id);
  }, true);

  // Test sürümünde (GB Test) görsel durumunu sayfanın sonuna yaz: hangi görsel yüklenmedi, neden.
  window.gbImageReport = function () {
    var imgs = document.querySelectorAll('img');
    var lines = [];
    for (var i = 0; i < imgs.length; i++) {
      var im = imgs[i];
      var cs = window.getComputedStyle(im);
      var src = (im.currentSrc || im.getAttribute('src') || '').split('/').pop();
      lines.push((i + 1) + ') ' + src + ' | yüklendi=' + (im.complete && im.naturalWidth > 0) +
        ' doğal=' + im.naturalWidth + 'x' + im.naturalHeight + ' ekranda=' + im.offsetWidth + 'x' + im.offsetHeight +
        ' display=' + cs.display + ' visibility=' + cs.visibility + ' opacity=' + cs.opacity +
        (im.getAttribute('data-gb-error') ? ' HATA=' + im.getAttribute('data-gb-error') : ''));
    }
    var box = document.getElementById('gb-debug') || document.createElement('pre');
    box.id = 'gb-debug';
    box.style.cssText = 'white-space:pre-wrap;font-size:11px !important;border:1px dashed #888;padding:8px;margin-top:24px';
    box.textContent = 'GB Test görsel raporu (' + navigator.userAgent.replace(/.*Chrome\//, 'Chrome ').split(' ').slice(0, 2).join(' ') + '):\n' + lines.join('\n');
    document.body.appendChild(box);
  };
  document.addEventListener('error', function (e) {
    var t = e.target;
    if (t && t.tagName === 'IMG') {
      t.setAttribute('data-gb-error', (t.currentSrc || t.src || '').split('/').pop());
      // Kaynağı artık olmayan (ör. başka sitede silinmiş) görsel boş bir kutu bırakmasın.
      var fig = t.closest ? t.closest('figure') : null;
      if (fig && fig.querySelectorAll('img').length === 1) fig.style.display = 'none';
      else t.style.display = 'none';
    }
  }, true);

  fixImages();
  hideSiteToc();
  reportToc();
  // Görseller yüklendikçe yükseklik değişir; uygulama sayfa boyunu yeniden ölçsün.
  window.addEventListener('load', function () {
    if (window.GBReader && GBReader.onContentLoaded) GBReader.onContentLoaded(document.body.scrollHeight);
  });
})();
