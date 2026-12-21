// Comme Brave : on enlève les pubs de YouTube dans notre lecteur caché, et on fait jouer le direct avec le son.
(function () {
  if (window.__sansPub) return; window.__sansPub = true;
  function nettoie(o) {
    try {
      if (o && typeof o === 'object') {
        delete o.adPlacements; delete o.playerAds; delete o.adSlots; delete o.adBreakHeartbeatParams;
        if (o.playerResponse) nettoie(o.playerResponse);
        if (o.response && o.response.playerResponse) nettoie(o.response.playerResponse);
      }
    } catch (e) {}
    return o;
  }
  var jp = JSON.parse;
  JSON.parse = function () { return nettoie(jp.apply(this, arguments)); };
  try {
    var rj = Response.prototype.json;
    Response.prototype.json = function () { return rj.apply(this, arguments).then(nettoie); };
  } catch (e) {}
  try {
    var v0;
    Object.defineProperty(window, 'ytInitialPlayerResponse', {
      configurable: true, get: function () { return v0; }, set: function (v) { v0 = nettoie(v); }
    });
  } catch (e) {}
  setInterval(function () {
    try {
      // page « Avant de continuer » (cookies) : tout refuser
      var bs = document.querySelectorAll('button, [role=button]');
      for (var i = 0; i < bs.length; i++) {
        var t = ((bs[i].innerText || '') + ' ' + (bs[i].getAttribute('aria-label') || '')).toLowerCase();
        if (t.indexOf('tout refuser') >= 0 || t.indexOf('reject all') >= 0) { bs[i].click(); break; }
      }
      var s = document.querySelector('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button');
      if (s) s.click();
      var v = document.querySelector('video');
      if (v) {
        if (document.querySelector('.ad-showing') && isFinite(v.duration)) v.currentTime = v.duration;
        if (v.muted) v.muted = false;
        v.volume = 1;
        if (v.paused) v.play().catch(function () {});
      } else {
        var p = document.querySelector('.ytp-large-play-button, .ytm-player-play-button, button[aria-label*="Lire"], button[aria-label*="Play"]');
        if (p) p.click();
      }
    } catch (e) {}
  }, 800);
})();
