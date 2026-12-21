// Page officielle d'une chaîne : on fait juste démarrer son propre lecteur, avec le son (dans chaque cadre de la page).
(function () {
  if (window.__lecteurAuto) return; window.__lecteurAuto = true;
  setInterval(function () {
    try {
      var vs = document.querySelectorAll('video');
      for (var i = 0; i < vs.length; i++) {
        var v = vs[i];
        if (v.muted) v.muted = false;
        v.volume = 1;
        if (v.paused) v.play().catch(function () {});
      }
      if (vs.length === 0 || (vs[0] && vs[0].paused)) {
        var b = document.querySelector('.vjs-big-play-button, .jw-icon-display, .plyr__control--overlaid, .fp-play, '
          + '.ytp-large-play-button, button[aria-label*="Play"], button[aria-label*="Lire"], button[title*="Play"], [class*="play-button"], [class*="playButton"]');
        if (b) b.click();
      }
    } catch (e) {}
  }, 1000);
})();
