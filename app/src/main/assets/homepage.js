(function () {
  // Homepage tweaks: page side of three settings. Runs at document start (CSS, before any
  // paint) and again from onPageFinished; the guard limits it to one install per document.
  //  1. no suggestions: the "Suggested prompts" rows on the new-chat screen;
  //  2. the mode picker pick (mode + Thinking level) stays until the user picks another one
  //     by hand (their own taps only; stored in localStorage, key ge-hp);
  //  3. no intro wait: the intro animations of the new-chat screen are switched off.
  if (window.__geHP) return;
  var H = window.__geHP = { log: [] };
  function log(m) { try { H.log.push((Date.now() % 1e7) + ' ' + m); if (H.log.length > 80) H.log.shift(); } catch (e) {} }

  // ---------- CSS (no flash: injected before first paint, class-free) ----------
  var CSS = ''
    + 'suggestion-block, .above-input-area-container { display: none !important; }'
    // intro: the greeting, glow, top bar and composer fades of a new chat (final look kept)
    + 'modular-zero-state, modular-zero-state *, .lm-glow, .temp-chat-button, top-bar-actions,'
    + ' .mic-button-container, .xap-uploader-dropzone.chat-container, .ql-editor, input-area-v2 {'
    + ' animation-duration: 1ms !important; animation-delay: 0s !important;'
    + ' transition-duration: 1ms !important; transition-delay: 0s !important; }'
    // the mode menu is opened by script while this class is set: leave it invisible
    + 'html.ge-hp-busy .cdk-overlay-popover, html.ge-hp-busy .cdk-overlay-container {'
    + ' opacity: 0 !important; pointer-events: none !important; }';
  try {
    var st = document.createElement('style');
    st.id = 'ge-hp-css';
    st.textContent = CSS;
    (document.head || document.documentElement).appendChild(st);
  } catch (e) {}

  // ---------- mode picker ----------
  var KEY = 'ge-hp';
  var BTN = 'bard-mode-switcher button[aria-label^="Open mode picker"]';
  var MENU = '[data-test-id="bard-mode-popover-menu"]';
  var BUSY = 'button[aria-label*="Stop" i], [data-test-id*="stop" i], .stop-icon, mat-icon[fonticon="stop"]';
  function load() { try { return JSON.parse(localStorage.getItem(KEY)) || {}; } catch (e) { return {}; } }
  function save(patch) {
    try { var o = load(); for (var k in patch) o[k] = patch[k]; localStorage.setItem(KEY, JSON.stringify(o)); } catch (e) {}
  }
  function btn() { return document.querySelector(BTN); }
  function menu() { return document.querySelector(MENU); }
  function label() {
    var b = btn(); if (!b) return null;
    var m = /currently\s+(.*)$/i.exec(b.getAttribute('aria-label') || '');
    return m ? m[1].trim() : null;
  }
  function norm(s) { return (s || '').replace(/\s+/g, ' ').trim().toLowerCase(); }
  function sleep(ms) { return new Promise(function (r) { setTimeout(r, ms); }); }
  function replying() { try { return !!document.querySelector(BUSY); } catch (e) { return false; } }

  // Only the user's own taps (isTrusted): a mode row, or a Thinking level row, in the menu.
  document.addEventListener('click', function (e) {
    if (!e.isTrusted || busy) return;
    var t = e.target; if (!t || !t.closest || !t.closest(MENU)) return;
    var mode = t.closest('gem-menu-item[data-mode-id]');
    var lvl = t.closest('.expand-content gem-menu-item');
    if (mode) {
      var id = mode.getAttribute('data-mode-id');
      if (/^upsell/.test(id)) return;
      setTimeout(function () { save({ mode: id, lab: label() }); log('stored mode ' + id + ' ' + label()); }, 600);
    } else if (lvl) {
      var l = norm((lvl.querySelector('.label') || lvl).textContent);
      if (l) {
        save({ level: l }); log('stored level ' + l);
        setTimeout(function () { save({ lab: label() }); }, 600);
      }
    }
  }, true);

  var busy = false;
  async function waitFor(fn, ms) {
    for (var t = 0; t < ms; t += 30) { var v = fn(); if (v) return v; await sleep(30); }
    return null;
  }
  async function open() {
    var m = menu(); if (m) return m;
    var b = btn(); if (!b) return null;
    b.click();
    return await waitFor(menu, 900);
  }
  function close() { if (menu()) { var b = btn(); if (b) b.click(); } }
  async function applyLevel(want) {
    var m = await open(); if (!m) return;
    var row = m.querySelector('gem-menu-item.expandable');
    if (!row) return;
    if (!row.classList.contains('expanded')) { row.click(); await sleep(150); m = menu(); if (!m) return; }
    var items = m.querySelectorAll('.expand-content gem-menu-item');
    for (var i = 0; i < items.length; i++) {
      if (norm((items[i].querySelector('.label') || items[i]).textContent) !== want) continue;
      if (items[i].getAttribute('aria-checked') !== 'true') { items[i].click(); log('level -> ' + want); await sleep(250); }
      return;
    }
  }
  async function apply(want) {
    busy = true;
    var root = document.documentElement;
    var ed = document.querySelector('.ql-editor');
    var hadFocus = ed && document.activeElement === ed;
    root.classList.add('ge-hp-busy');
    try {
      if (want.mode) {
        var m = await open();
        var it = m && m.querySelector('gem-menu-item[data-mode-id="' + want.mode + '"]');
        if (it && it.getAttribute('aria-checked') !== 'true') { it.click(); log('mode -> ' + want.mode); await sleep(350); }
      }
      if (want.level) await applyLevel(want.level);
    } catch (e) { log('apply failed ' + e); }
    close();
    await sleep(200);
    close();
    root.classList.remove('ge-hp-busy');
    busy = false;
    if (hadFocus && ed) try { ed.focus(); } catch (e) {}
  }

  // One check per page load and per new-chat screen. The pathname + zero-state flips
  // make the key; nothing runs while a reply streams, the user has typed, or the menu is open.
  var zeroEpoch = 0, wasZero = false, verified = '';
  setInterval(function () {
    var z = !!document.querySelector('modular-zero-state');
    if (z && !wasZero) zeroEpoch++;
    wasZero = z;
    if (busy || document.hidden || !btn()) return;
    var key = location.pathname + '|' + zeroEpoch;
    if (key === verified) return;
    var want = load();
    if (!want.mode && !want.level) { verified = key; return; }
    if (want.lab && norm(want.lab) === norm(label())) { verified = key; return; } // both already as picked
    if (replying() || menu()) return;
    var ed = document.querySelector('.ql-editor');
    if (ed && ed.textContent.trim()) return;
    verified = key;
    apply(want);
  }, 500);
  H.state = function () { return { stored: load(), label: label(), verified: verified, busy: busy }; };
})();
