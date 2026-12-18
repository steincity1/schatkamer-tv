(function () {
  if (window.__skTv) return;
  window.__skTv = true;

  // ---------- Stijl: duidelijke focusrand voor de afstandsbediening ----------
  var css =
    'a:focus,button:focus,input:focus,select:focus,textarea:focus,[tabindex]:focus,[role=button]:focus{' +
    'outline:4px solid #00d4ff!important;outline-offset:3px!important;' +
    'box-shadow:0 0 0 10px rgba(0,212,255,.35)!important;border-radius:6px;}' +
    '::-webkit-scrollbar{display:none}';
  var st = document.createElement('style');
  st.textContent = css;
  (document.head || document.documentElement).appendChild(st);

  // ---------- Cookiemelding automatisch weigeren ----------
  var tries = 0;
  var cookieTimer = setInterval(function () {
    tries++;
    var btns = document.querySelectorAll('button');
    for (var i = 0; i < btns.length; i++) {
      if (/cookies weigeren/i.test(btns[i].textContent || '')) {
        btns[i].click();
        clearInterval(cookieTimer);
        return;
      }
    }
    if (tries > 40) clearInterval(cookieTimer);
  }, 500);

  // ---------- Navigeren met pijltjes ----------
  var SEL = 'a[href],button:not([disabled]),input:not([type=hidden]),select,textarea,' +
    '[tabindex]:not([tabindex="-1"]),[role=button]';

  function skip(el) {
    var label = (el.getAttribute('aria-label') || '') + ' ' + (el.textContent || '');
    if (/^\s*(Navigeer naar|Meer opties voor|Sla over|Ga naar de hoofdinhoud)/i.test(el.getAttribute('aria-label') || el.textContent || '')) return true;
    if (/Sla over|Ga naar de hoofdinhoud/i.test(label) && el.tagName === 'A' && (el.getAttribute('href') || '').charAt(0) === '#') return true;
    if (el.closest('[aria-hidden="true"]')) return true;
    return false;
  }

  function visible(el) {
    var r = el.getBoundingClientRect();
    if (r.width < 4 || r.height < 4) return false;
    var s = getComputedStyle(el);
    return s.visibility !== 'hidden' && s.display !== 'none' && s.opacity !== '0';
  }

  function focusables(cur) {
    var list = document.querySelectorAll(SEL), out = [];
    for (var i = 0; i < list.length; i++) {
      var e = list[i];
      if (e === cur || skip(e) || !visible(e)) continue;
      out.push(e);
    }
    return out;
  }

  function doFocus(el) {
    try { el.focus({ preventScroll: true }); } catch (e) { el.focus(); }
    try { el.scrollIntoView({ block: 'center', inline: 'center', behavior: 'smooth' }); }
    catch (e) { el.scrollIntoView(); }
  }

  function move(dir) {
    var cur = document.activeElement;
    if (!cur || cur === document.body || cur === document.documentElement || !visible(cur)) cur = null;
    var all = focusables(cur);
    if (!cur) {
      for (var i = 0; i < all.length; i++) {
        var r0 = all[i].getBoundingClientRect();
        if (r0.top >= 0 && r0.top < innerHeight) { doFocus(all[i]); return; }
      }
      if (all.length) doFocus(all[0]);
      return;
    }
    var cr = cur.getBoundingClientRect();
    var cx = cr.left + cr.width / 2, cy = cr.top + cr.height / 2;
    var best = null, bestScore = Infinity;
    for (var j = 0; j < all.length; j++) {
      var e = all[j];
      if (cur.contains(e) || e.contains(cur)) continue;
      var r = e.getBoundingClientRect();
      var px = r.left + r.width / 2, py = r.top + r.height / 2;
      var main, cross;
      if (dir === 'right') { if (px <= cx + 2 || r.left < cr.left + 2) continue; main = Math.max(0, r.left - cr.right); cross = Math.abs(py - cy); main += cross * 3; }
      else if (dir === 'left') { if (px >= cx - 2 || r.right > cr.right - 2) continue; main = Math.max(0, cr.left - r.right); cross = Math.abs(py - cy); main += cross * 3; }
      else if (dir === 'down') { if (py <= cy + 2 || r.top < cr.top + 2) continue; main = Math.max(0, r.top - cr.bottom); cross = Math.abs(px - cx); main = main * 2 + cross; }
      else { if (py >= cy - 2 || r.bottom > cr.bottom - 2) continue; main = Math.max(0, cr.top - r.bottom); cross = Math.abs(px - cx); main = main * 2 + cross; }
      if (main < bestScore) { bestScore = main; best = e; }
    }
    if (best) doFocus(best);
    else if (dir === 'up') window.scrollBy({ top: -innerHeight * 0.6, behavior: 'smooth' });
    else if (dir === 'down') window.scrollBy({ top: innerHeight * 0.6, behavior: 'smooth' });
  }

  var KEYS = { ArrowUp: 'up', ArrowDown: 'down', ArrowLeft: 'left', ArrowRight: 'right' };
  window.addEventListener('keydown', function (ev) {
    var dir = KEYS[ev.key];
    var a = document.activeElement;
    var typing = a && (a.tagName === 'INPUT' || a.tagName === 'TEXTAREA');
    if (dir) {
      if (typing && (dir === 'left' || dir === 'right')) return;
      if (document.fullscreenElement) return;
      ev.preventDefault();
      ev.stopPropagation();
      move(dir);
      return;
    }
    if ((ev.key === 'Enter' || ev.keyCode === 23) && a && a !== document.body &&
        a.tagName !== 'A' && a.tagName !== 'BUTTON' && !typing) {
      ev.preventDefault();
      a.click();
    }
  }, true);

  // ---------- Video doorgeven aan de eigen speler van de app ----------
  function isProgramPage() {
    return /\/(aflevering|programma|fragment)\//.test(location.pathname) ||
      /\/(programma|serie)\/\d+/.test(location.pathname);
  }

  window.__skPauseAll = function () {
    var m = document.querySelectorAll('video,audio');
    for (var i = 0; i < m.length; i++) { try { m[i].pause(); } catch (e) {} }
  };

  window.__skFallback = function () {
    window.__skFallbackUrl = location.href;
    var v = document.querySelector('video') || document.querySelector('audio');
    if (!v) return;
    try { v.play(); } catch (e) {}
    try { if (v.requestFullscreen) v.requestFullscreen(); } catch (e) {}
  };

  document.addEventListener('play', function (e) {
    var v = e.target;
    if (!v || (v.tagName !== 'VIDEO' && v.tagName !== 'AUDIO')) return;
    if (window.__skFallbackUrl === location.href) return;
    if (!isProgramPage()) return;
    if (v.muted && v.loop) return; // achtergrondvideo's overslaan
    try { window.SchatkamerTV.onMediaPlay(v.currentSrc || v.src || '', location.href); } catch (err) {}
  }, true);
})();
