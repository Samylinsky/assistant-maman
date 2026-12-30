// Longue vérification des cinq modèles, sans dessin : personne dans la Kaaba ni le Hijr, le bon sens, pas de nombre cassé, rien pendant la voix
const fs = require('fs'), h = fs.readFileSync('/home/claude/ap/page/out/index.html', 'utf8'), src = h.slice(h.lastIndexOf('<script>') + 8, h.lastIndexOf('</script>'));
const debut = src.indexOf('const TAU'), fin = src.indexOf('// ------------------------------------------------------------------ le dessin, par la carte graphique');
const page = src.slice(src.indexOf('const PLONGEONS'), src.indexOf('function mesurer()'));
const code = "'use strict'; const M = { etat: new LogoEtat(), scene: new LogoScene(), apparitions: new Apparitions(), ardoises: new Ardoises(), poissons: new Poissons(), voilier: new Voilier(), modele: null, L: null, niveau: null }; const Voix = { niveau: () => 0 };";
const f = new Function('sortie', src.slice(debut, fin) + '\n' + code + '\n' + page + '\nsortie({ MODELES, M, habiter, avancer, lieux, Tawaf, Ardoises, Sauteur, TAU, ecart });');
f(({ MODELES, M, habiter, avancer, lieux, Tawaf, TAU, ecart }) => {
  const minutes = Number(process.argv[2] || 6), dt = 1 / 30;
  for (const e of [2.144, 1.852, 1.62]) for (const m of MODELES) {
    if (!m.grand) { console.log(m.nom, 'pas de grand'); continue; }
    habiter(m); M.L = lieux(e, m); M.ardoises.acte = null; M.scene.lever = 0; const V = m.vue, c = Math.cos(-V.rot), s = Math.sin(-V.rot);
    const R = { positions: 0, kaaba: 0, hijr: 0, maqam: 0, sens: 0, casse: 0, hors: 0, voix: 0 }, S = {}, A = {}, modes = {}; let av = new Map(), pires = 0, total = 0, noms = new Set(), prec = null, basArd = 0, incl = 0;
    const lancer = M.directeur.lancer.bind(M.directeur); M.directeur.lancer = (n, x) => { const r = lancer(n, x); if (r) { S[n] = (S[n] || 0) + 1; if (M.niveau > 0 || M.etat.repos <= 2) R.voix++; if (x.tawaf.mode === 'rangs' || x.tawaf.mode === 'priere') R.priere = (R.priere || 0) + 1; } return r; };
    const jouer = M.ardoises.jouer.bind(M.ardoises); M.ardoises.jouer = (g, h, k) => { const r = jouer(g, h, k); if (r) A[g] = (A[g] || 0) + 1; return r; };
    for (let i = 0; i < minutes * 60 / dt; i++) {
      const t = i * dt; M.niveau = (t % 55) > 46 ? Math.max(0, 0.5 + 0.5 * Math.sin(t * 7)) : 0; const o = performance.now(); avancer(dt); pires = Math.max(pires, performance.now() - o); total += performance.now() - o; modes[M.tawaf.mode] = (modes[M.tawaf.mode] || 0) + dt;
      if (i % 5 === 0) for (const g of M.tawaf.gens) {
        R.positions++; const x = g.x * c - g.y * s, y = g.x * s + g.y * c; if (!isFinite(x + y + g.dir)) R.casse++;
        if (Math.abs(x) < V.kx / 2 + 0.15 && Math.abs(y) < V.ky / 2 + 0.15) R.kaaba++;
        const h = V.hijr; if (x > V.kx / 2 && x < h.dx + h.r * h.kx && Math.hypot((x - h.dx) / h.kx, y / h.ky) < h.r * 0.99 && x >= h.dx || x > V.kx / 2 && x < h.dx && Math.abs(y) < h.r * h.ky * 0.99) R.hijr++;
        if (Math.hypot(g.x - V.maqam[0], g.y - V.maqam[1]) < 1.0) R.maqam++;
        if (M.tawaf.mode === 'tawaf') { const p = av.get(g); if (p && p[2] === 'tawaf') { const da = ecart(Math.atan2(g.y - M.tawaf.C[1], g.x - M.tawaf.C[0]) - Math.atan2(p[1] - M.tawaf.C[1], p[0] - M.tawaf.C[0])); if (da < -1e-4) R.sens++; } }
        av.set(g, [g.x, g.y, M.tawaf.mode]);
      }
      const n = M.tawaf.points(M.L, [0, 0]); for (let k = 0; k < n * 8; k += 41) if (!isFinite(M.tawaf.table[k])) R.casse++;
      const T = M.ardoises.points(); for (let k = 0; k < T * 10; k += 10) { const y = M.ardoises.table[k + 1]; if (!isFinite(y + M.ardoises.table[k])) R.casse++; basArd = Math.max(basArd, y); if (y > M.L.hy * e) R.eau = (R.eau || 0) + 1; }
      // un Nom visible (dos) doit être droit : le bord du haut plus haut que le bord du bas, la gauche à gauche
      for (let k = 0; k < T; k += 6) { const Q = M.ardoises.table, b = k * 10; if (Q[b + 4] > 0.5 && Q[b + 7] > 0.05) { const gx = (Q[b] + Q[b + 20]) / 2, gy = (Q[b + 1] + Q[b + 21]) / 2, dx = (Q[b + 10] + Q[b + 50]) / 2 - gx, dy = (Q[b + 11] + Q[b + 51]) / 2 - gy, du = Math.sign(Q[b + 12] - Q[b + 2]), hy2 = (Q[b + 21] - Q[b + 1]) * Math.sign(Q[b + 23] - Q[b + 3]), ouv = Math.hypot(dx, dy) / (2 * 1.27 * Q[b + 8]); if (hy2 < 0 || dx * du < -1e-6) R.envers = (R.envers || 0) + 1; if (ouv > 0.25) incl = Math.max(incl, Math.abs(Math.atan2(dy * du, dx * du))); noms.add(Q[b + 5]); } }
      for (const p of M.sauteurs) if (p.vivante && p.M && !isFinite(p.M.surf + p.dos[0][0])) R.casse++;
      const q = M.colombes.points(M.L); if (q && !isFinite(M.colombes.table[0])) R.casse++;
    }
    console.log(e, m.nom, JSON.stringify(R), 'surprises', JSON.stringify(S), 'ardoises', JSON.stringify(A), 'noms vus', noms.size, 'inclinaison max', (incl * 180 / Math.PI).toFixed(1) + '°', 'bas', basArd.toFixed(2), '<', (M.L.hy * e).toFixed(2), 'calcul moyen', (total / (minutes * 60 / dt)).toFixed(2) + 'ms', 'pire', pires.toFixed(1) + 'ms', JSON.stringify(Object.fromEntries(Object.entries(modes).map(([k, v]) => [k, Math.round(v)]))));
  }
});
