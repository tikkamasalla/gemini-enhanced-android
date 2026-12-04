// Clipboard: send Gemini's clipboard writes straight to the native
// ClipboardManager (GeminiClip bridge). Installed once per page.
(function () {
  if (window.__geClip || !window.GeminiClip) return;
  window.__geClip = 1;
  var B = window.GeminiClip, cb = navigator.clipboard;
  if (!cb) return;
  function def(n, f) {
    try { Object.defineProperty(cb, n, { value: f, configurable: true, writable: true }); } catch (e) { cb[n] = f; }
  }
  function blobText(b) { return b && b.text ? b.text() : Promise.resolve(String(b == null ? '' : b)); }
  var ow = cb.writeText && cb.writeText.bind(cb), owr = cb.write && cb.write.bind(cb);
  def('writeText', function (t) {
    try { if (B.setText(String(t == null ? '' : t))) return Promise.resolve(); } catch (e) {}
    return ow ? ow(t) : Promise.reject(new DOMException('Write permission denied.', 'NotAllowedError'));
  });
  def('write', function (items) {
    var it = items && items[0], ty = (it && it.types) || [];
    var p = ty.indexOf('text/plain') >= 0, h = ty.indexOf('text/html') >= 0;
    if (!p && !h) return owr ? owr(items) : Promise.reject(new DOMException('Write permission denied.', 'NotAllowedError'));
    return Promise.all([p ? it.getType('text/plain').then(blobText) : '', h ? it.getType('text/html').then(blobText) : ''])
      .then(function (r) { if (!B.setHtml(r[0], r[1])) throw 0; })
      .catch(function () { return owr ? owr(items) : Promise.reject(new DOMException('Write permission denied.', 'NotAllowedError')); });
  });
})();
