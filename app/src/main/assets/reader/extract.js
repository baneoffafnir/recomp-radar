// Runs inside the loaded page: finds the article and rebuilds it as plain, attribute-free HTML.
// The result is shown with JavaScript switched off and a strict content policy, so nothing from the page can run.
(function () {
  var BAD = /(share|social|related|newsletter|subscribe|comment|promo|advert|(^|[\s_-])ads?([\s_-]|$)|sponsor|cookie|consent|popup|modal|sidebar|breadcrumb|author-?box|tags|recommend|read-?more|outbrain|taboola|paywall)/i;
  var PROMO = /want to see ads|premium member|affiliate link|may earn (a )?(small )?commission|sign up for our newsletter|follow us on/i;
  var BLOCKS = 'p,div,ul,ol,h1,h2,h3,h4,h5,figure,blockquote,pre,table,section,article';
  function len(e) { return (e.textContent || '').replace(/\s+/g, ' ').trim().length; }
  function score(e) { var s = 0, ps = e.querySelectorAll('p'); for (var i = 0; i < ps.length; i++) { var l = len(ps[i]); if (l > 50) s += l; } return s; }
  function esc(t) { return String(t).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;'); }
  function abs(u) { try { return new URL(u, location.href).href; } catch (e) { return ''; } }
  function meta(p) { var m = document.querySelector('meta[property="' + p + '"],meta[name="' + p + '"]'); return m ? (m.getAttribute('content') || '').trim() : ''; }
  function imgSrc(im) {
    var s = im.getAttribute('data-src') || im.getAttribute('data-lazy-src') || im.getAttribute('data-original') || '';
    var set = im.getAttribute('data-srcset') || im.getAttribute('srcset') || '';
    if (!s && set) { var parts = set.split(','); s = parts[parts.length - 1].trim().split(' ')[0]; }
    if (!s) s = im.currentSrc || im.getAttribute('src') || '';
    s = abs(s);
    var w = parseInt(im.getAttribute('width') || '0', 10);
    return /^https:/.test(s) && !/\.svg|pixel|spacer|1x1|emoji|avatar|gravatar/i.test(s) && !(w > 0 && w < 80) ? s : '';
  }

  var cands = Array.prototype.slice.call(document.querySelectorAll(
    'article,main,[itemprop="articleBody"],.entry-content,.post-content,.article-body,.article-content,.article__body,.post-body,.markdown-body,.message-body,.bbWrapper,.content,#content'));
  var best = null, top = 0;
  cands.forEach(function (e) { var s = score(e); if (s > top) { top = s; best = e; } });
  // a tighter container inside the best one that still holds nearly all of the text
  cands.forEach(function (e) { if (best && e !== best && best.contains(e) && score(e) >= top * 0.85) best = e; });
  if (best) best.querySelectorAll('div,section,article').forEach(function (e) { if (best.contains(e) && score(e) >= top * 0.85) best = e; });
  if (!best || top < 500) {
    var sums = new Map();
    document.querySelectorAll('p').forEach(function (p) { var l = len(p); if (l > 50) sums.set(p.parentElement, (sums.get(p.parentElement) || 0) + l); });
    sums.forEach(function (v, k) { if (v > top) { top = v; best = k; } });
  }
  if (!best || top < 500) return JSON.stringify({ chars: top || 0 });

  var title = meta('og:title') || (document.querySelector('h1') || {}).textContent || document.title || '';
  title = title.trim().replace(/\s+[|·]\s+[^|·]+$/, '');
  var seen = {}, out = [];
  function pic(s, cap) { if (!s || seen[s]) return; seen[s] = 1; out.push('<figure><img src="' + esc(s) + '">' + (cap ? '<figcaption>' + esc(cap) + '</figcaption>' : '') + '</figure>'); }
  function inline(n) {
    var h = '';
    n.childNodes.forEach(function (c) {
      if (c.nodeType === 3) { h += esc(c.textContent); return; }
      if (c.nodeType !== 1) return;
      var t = c.tagName;
      if (/^(SCRIPT|STYLE|NOSCRIPT|BUTTON|SVG|FORM|IFRAME|svg)$/.test(t)) return;
      if (t === 'A') { var href = abs(c.getAttribute('href') || ''); var x = inline(c); h += /^https?:/.test(href) ? '<a href="' + esc(href) + '">' + x + '</a>' : x; }
      else if (t === 'B' || t === 'STRONG') h += '<b>' + inline(c) + '</b>';
      else if (t === 'I' || t === 'EM') h += '<i>' + inline(c) + '</i>';
      else if (t === 'CODE') h += '<code>' + esc(c.textContent) + '</code>';
      else if (t === 'BR') h += '<br>';
      else if (t === 'IMG') { var s = imgSrc(c); if (s && !seen[s]) { seen[s] = 1; h += '<img src="' + esc(s) + '">'; } }
      else h += inline(c);
    });
    return h;
  }
  function video(c) {
    var m = (c.getAttribute('src') || c.getAttribute('data-src') || '').match(/youtube(?:-nocookie)?\.com\/embed\/([\w-]{11})/);
    if (m) out.push('<a class="yt" href="https://www.youtube.com/watch?v=' + m[1] + '"><img src="https://i.ytimg.com/vi/' + m[1] + '/hqdefault.jpg"><span>▶ Watch video</span></a>');
  }
  function walk(e) {
    for (var c = e.firstElementChild; c; c = c.nextElementSibling) {
      var t = c.tagName, name = (typeof c.className === 'string' ? c.className : '') + ' ' + (c.id || '');
      if (t === 'IFRAME') { video(c); continue; }
      if (/^(SCRIPT|STYLE|NOSCRIPT|BUTTON|FORM|NAV|ASIDE|FOOTER|SVG|svg|SELECT|INPUT|TEXTAREA|DIALOG)$/.test(t)) continue;
      if (c.hidden || c.getAttribute('aria-hidden') === 'true') continue;
      if (BAD.test(name) && t !== 'ARTICLE' && t !== 'MAIN' && t !== 'P') continue;
      if (t === 'P') { var h = inline(c).trim(); if (h && !PROMO.test(c.textContent)) out.push('<p>' + h + '</p>'); }
      else if (/^H[1-6]$/.test(t)) { var x = c.textContent.replace(/\s+/g, ' ').trim(); if (x && x !== title) out.push('<h3>' + esc(x) + '</h3>'); }
      else if (t === 'UL' || t === 'OL') {
        var li = '';
        for (var k = c.firstElementChild; k; k = k.nextElementSibling) if (k.tagName === 'LI') li += '<li>' + inline(k) + '</li>';
        if (li) out.push('<' + t.toLowerCase() + '>' + li + '</' + t.toLowerCase() + '>');
      }
      else if (t === 'BLOCKQUOTE') out.push('<blockquote>' + inline(c) + '</blockquote>');
      else if (t === 'PRE') out.push('<pre>' + esc(c.textContent) + '</pre>');
      else if (t === 'IMG') pic(imgSrc(c), '');
      else if (t === 'FIGURE' || t === 'PICTURE') {
        var im = c.querySelector('img'), fr = c.querySelector('iframe'), cap = c.querySelector('figcaption');
        if (im) pic(imgSrc(im), cap ? cap.textContent.trim() : ''); else if (fr) video(fr); else walk(c);
      }
      else if (t === 'TABLE') {
        var rows = '';
        c.querySelectorAll('tr').forEach(function (r) {
          var cells = ''; r.querySelectorAll('th,td').forEach(function (d) { cells += '<td>' + esc(d.textContent.replace(/\s+/g, ' ').trim()) + '</td>'; });
          if (cells) rows += '<tr>' + cells + '</tr>';
        });
        if (rows) out.push('<table>' + rows + '</table>');
      }
      else if (PROMO.test(c.textContent) && len(c) < 300) continue;
      else if (!c.querySelector(BLOCKS) && len(c) > 80) { if (!PROMO.test(c.textContent)) out.push('<p>' + inline(c).trim() + '</p>'); }   // text straight in a div, as in forum posts
      else walk(c);
    }
  }
  walk(best);
  var hero = abs(meta('og:image'));
  if (!/^https:/.test(hero) || seen[hero]) hero = '';
  return JSON.stringify({ chars: top, title: title, site: (meta('og:site_name') || location.hostname.replace(/^www\./, '')).replace(/\s+[|·–-]\s+.*$/, ''), hero: hero, html: out.join('') });
})();
