// ------------------------------------------------------------------ les ardoises d'or et, à leur dos, les 99 noms d'Allah
// Règles : un Nom est toujours droit, entier et à l'endroit ; une ardoise ne tombe jamais et ne touche jamais l'eau.
const PETITE = 0.0285, GRILLE = 0.0759, POINTE = 1.27;            // demi-taille chez elle ; l'écart entre deux ardoises ; jusqu'où vont les pointes de l'étoile
const PAIRES = [20, 22, 24, 58, 60, 70, 72, 74, 80, 88, 90];                    // les Noms qui se disent ensemble : en grand, jamais l'un sans l'autre
const COEUR = [0, 92, 5, 47, 1, 30, 42, 93, 2, 38], PAR_NOM = 4.6;               // au centre de l'arche et de la rosace ; les secondes de chaque Nom du chapelet
const arc = (a, b, c, k) => { const v = 1 - k; return v * v * a + 2 * v * k * c + k * k * b; };
class Ardoises {
  constructor() {
    this.L = []; this.t = 0; this.acte = null; this.repos = 6; this.tour = 0; this.nom = 0; this.suite = 1; this.coeur = 0; this.efface = 0; this.tait = 0; this.grands = []; this.texte = null; this.file = []; this.table = new Float32Array(99 * 6 * 10);
    // chez elles : une mosaïque dans chaque coin, qui se défait en s'éloignant
    const P = [];
    for (let l = 0; l < 6; l++) for (let c = 0; c < 6; c++) { const d = Math.hypot((c + 0.3), (l + 0.3) * 0.86) + 1.5 * hasard(); if (d < 4.6) P.push([c, l, d]); }
    for (const s of [0, 1]) for (const [c, l, d] of P) {
      const ec = doux(1.8, 4.2, d), x = (c + 0.5) * GRILLE - 0.0222, y = (l + 0.5) * GRILLE - 0.0167;
      this.L.push({ s, hx: s ? 1 - x : x, hy: y, d, ec, h: hasard(), h2: hasard(), x: 0, y: 0, z: 1, rx: 0, ry: 0, rz: 0, pres: 1, nom: 0, luit: 0 });
    }
    this.chez = this.L.length;                      // les autres (jusqu'à 99) sortent de la galaxie pour le grand tableau
    while (this.L.length < 99) this.L.push({ s: 2, hx: 0.504 + 0.03 * (hasard() - 0.5), hy: 0.118, d: 9, ec: 0, h: hasard(), h2: hasard(), x: 0, y: 0, z: 1, rx: 0, ry: 0, rz: 0, pres: 0, nom: 0, luit: 0 });
    this.L.forEach((a, i) => { a.nom = (i * 7 + 1) % 99; });
  }
  prochain() { const n = this.suite; this.suite = (this.suite + 1) % 99; return n; }             // pour les tableaux
  grand() { const n = this.nom; this.nom = (this.nom + 1) % 99; return n; }                      // en grand : un par un, dans l'ordre
  central() { return COEUR[this.coeur++ % COEUR.length]; }
  // ---- les tableaux : où va chaque ardoise. haut : la place libre au-dessus du halo (en largeurs d'écran)
  static SUITE = ['nom', 'vague', 'nom', 'tableau', 'nom', 'chapelet', 'nom', 'arche', 'nom', 'rosace', 'nom', 'mur'];
  jouer(genre, haut, choix) {
    if (this.acte) return false;
    const A = this.acte = { genre, t: 0, haut, P: [], aller: 1.9, ecart: 0.055, garde: 9, retour: 1.9, grands: [] }, prendre = n => this.L.slice(0, this.chez).sort((a, b) => b.d + b.h * 0.6 - a.d - a.h * 0.6).concat(this.L.slice(this.chez)).slice(0, n);
    const poser = (a, x, y, z, o = {}) => A.P.push(Object.assign({ a, x, y, z: z / PETITE, k: A.P.length, sens: hasard() < 0.5 ? 1 : -1 }, o));
    if (genre === 'vague') { A.garde = 7; A.aller = 0; A.ecart = 0; for (const a of this.L.slice(0, this.chez)) { a.nom = this.prochain(); poser(a, a.hx, a.hy, PETITE, { delai: (a.hx > 0.5 ? 1 - a.hx : a.hx) * 3.2 + a.hy * 3.0 + (a.s ? 0.5 : 0) }); } }
    if (genre === 'nom') {                          // un Nom en grand, ou les deux Noms d'une paire
      const S = prendre(8).sort(() => hasard() - 0.5), n = this.grand(), a = choix || S.pop(); A.aller = 2.6; a.nom = n; A.grands = [a];
      if (PAIRES.includes(n)) { const b = S.find(q => q !== a && (q.hx > 0.5) !== (a.hx > 0.5)) || S.find(q => q !== a), z = Math.min(0.108, haut * 0.225), y = z * POINTE + 0.007; b.nom = this.grand(); A.grands.push(b); A.garde = 11; poser(a, 0.745, y, z); poser(b, 0.255, y, z, { delai: 0.4 }); }      // de droite à gauche, comme l'arabe
      else { const z = Math.min(0.135, haut * 0.278); A.garde = 8.5; poser(a, 0.5, z * POINTE + 0.007, z); }
    }
    if (genre === 'tableau') { const col = 5, lig = haut > 0.42 ? 3 : 2, c = Math.min(0.96 / col, (haut - 0.02) / lig), S = prendre(col * lig); A.garde = 11; A.ecart = 0.13; S.forEach((a, i) => { a.nom = this.prochain(); poser(a, 0.5 + ((col - 1) / 2 - i % col) * c, 0.012 + c * (Math.floor(i / col) + 0.5) + (haut - 0.02 - c * lig) / 2, c * 0.41); }); }
    if (genre === 'chapelet' || genre === 'tous') { // trente-trois ardoises tournent autour du halo ; celle du haut s'écrit en grand
      const S = prendre(33); A.total = genre === 'tous' ? 99 : 11; A.debut = genre === 'tous' ? 0 : this.suite; if (genre !== 'tous') this.suite = (this.suite + 11) % 99;
      A.ecart = 0.05; A.tourne = true; A.t0 = 32 * 0.05 + 1.9 + 0.9; A.garde = (A.total - 0.62) * PAR_NOM + 0.8; S.forEach((a, i) => { a.nom = (A.debut + (i > 16 ? i - 33 : i) + 99) % 99; poser(a, 0, 0, 0.0305, { i }); });
    }
    if (genre === 'arche') {                        // une arche de mosquée, un Nom au centre : les ardoises montent à pas égaux le long de l'arc
      const N = 19, H = haut * 0.93, w = 0.31, C = [[0.5 + w, H * 0.985]], D = [0], place = u => { const q = Math.abs(u); return [0.5 + Math.sign(u) * w * (q > 0.60 ? 1 : Math.sin(q / 0.60 * Math.PI / 2) ** 0.94), H * (q > 0.60 ? 0.52 + (q - 0.60) / 0.40 * 0.465 : 0.52 - 0.44 * (1 - q / 0.60) ** 0.74) + 0.006]; };
      for (let i = 1; i <= 400; i++) { C.push(place(1 - i / 200)); D.push(D[i - 1] + Math.hypot(C[i][0] - C[i - 1][0], C[i][1] - C[i - 1][1])); }
      const S = prendre(N + 1), g = S.shift(), pas = D[400] / (N - 1), z = Math.min(0.031, pas / 2 / POINTE); A.garde = 11; A.ecart = 0.07; g.nom = this.central(); A.grands = [g]; poser(g, 0.5, haut * 0.475, Math.min(0.098, haut * 0.205), { delai: 1.6 });
      S.forEach((a, i) => { let j = 0; while (j < 400 && D[j] < pas * i - 1e-6) j++; a.nom = this.prochain(); poser(a, C[j][0], C[j][1], z); });
    }
    if (genre === 'rosace') {                       // une couronne ovale qui tourne doucement autour d'un Nom
      const S = prendre(25), g = S.shift(), D = A.ovale = [0], l = haut * 0.418; A.garde = 14; A.ecart = 0.05; A.b = l; g.nom = this.central(); A.grands = [g]; A.muet = haut < 0.42; poser(g, 0.5, haut * (A.muet ? 0.52 : 0.39), A.muet ? haut * 0.20 : 0.080, { delai: 1.2 });
      for (let i = 1; i <= 240; i++) { const q = TAU * (i - 0.5) / 240; D.push(D[i - 1] + Math.hypot(0.405 * Math.sin(q), l * Math.cos(q)) * TAU / 240); }
      S.forEach((a, i) => { a.nom = this.prochain(); poser(a, 0, 0, 0.0300, { an: i / 24 }); });
    }
    if (genre === 'mur') { const taille = q => Math.min(0.985 / q, (haut - 0.01) / Math.ceil(99 / q)); let col = 11; for (let q = 12; q < 26; q++) if (taille(q) > taille(col) + 1e-6) col = q; const lig = Math.ceil(99 / col), c = taille(col); A.garde = 16; A.ecart = 0.028; A.aller = 2.2; this.L.forEach((a, i) => { a.nom = i; const l = Math.floor(i / col), n = l === lig - 1 ? 99 - l * col : col; poser(a, 0.5 + ((n - 1) / 2 - i % col) * c, 0.006 + c * (l + 0.5) + (haut - 0.01 - c * lig) / 2, c * 0.405); }); }
    A.fin = A.P.reduce((f, p) => Math.max(f, (p.delai === undefined ? p.delai = p.k * A.ecart : p.delai) + A.aller), 0) + 0.9 + A.garde;
    return true;
  }
  finir() { const A = this.acte; if (A) A.fin = Math.min(A.fin, Math.max(A.t, 0.1)); }                                      // elles rentrent chez elles, en douceur
  toucher(x, y, haut) { if (this.acte) return false; let b = null, d = 0.048; for (const a of this.L) if (a.pres > 0.5) { const q = Math.hypot(a.x - x, a.y - y); if (q < d) { d = q; b = a; } } return !!b && this.jouer('nom', haut, b); }
  // tous les Noms : le grand tableau des 99, puis chacun en grand, l'un après l'autre
  reciter() { this.finir(); this.file = ['mur', 'tous']; this.repos = Math.min(this.repos, 0.1); }
  recite() { return this.file.length > 0 || !!this.acte && this.acte.genre === 'tous'; }
  assez() { this.file = []; this.finir(); }
  avancer(dt, haut, libre) {
    this.t += dt; const t = this.t;
    if (!this.acte && (libre || this.file.length) && (this.repos -= dt) <= 0) this.jouer(this.file.length ? this.file.shift() : Ardoises.SUITE[this.tour++ % Ardoises.SUITE.length], haut);
    // chez elles : elles respirent, et de temps en temps une vague les fait tourner sur elles-mêmes
    for (const a of this.L) {
      const e = a.ec, f = ((t * 0.045 - a.d * 0.055 + a.h * 0.06 + a.s * 0.41) % 1 + 1) % 1, tour = (0.5 * doux(0, 0.10, f) + 0.5 * doux(0.20, 0.30, f)) * TAU;
      a.x = a.hx + e * 0.0076 * Math.sin(t * 0.5 + a.h * 40); a.y = a.hy + e * 0.0076 * Math.cos(t * 0.43 + a.h2 * 23); a.z = 1 - 0.18 * e * a.h2; a.rz = e * (0.5 * Math.sin(t * 0.21 + a.h * 19) + 0.7 * (a.h2 - 0.5)) * (1 - doux(0.02, 0.22, tour / TAU) * (1 - doux(0.78, 0.98, tour / TAU)));
      a.ry = a.h2 < 0.5 ? tour : 0; a.rx = a.h2 < 0.5 ? 0 : tour; a.luit = 0; a.pres = a.s === 2 ? 0 : 1; a.ordre = 0;
    }
    this.grands = []; this.texte = null; const A = this.acte; this.tait += ((A && A.tourne && A.t > 1 && A.t < A.fin + 0.5 ? 1 : 0) - this.tait) * (1 - Math.exp(-dt * 1.3)); if (!A) return;
    A.t += dt; const part = A.fin;                  // l'heure du retour
    const loin = (A.genre === 'vague' ? 0 : 0.72) * doux(0.2, 2.2, A.t) * (1 - doux(0, 2, A.t - part)); for (const a of this.L) if (a.s < 2) a.pres = 1 - loin;
    let vives = 0, s = 0, tete = 0; if (A.tourne) { const x = Math.min(A.t, part + 0.2) - A.t0; s = x <= 0 ? 0 : (x - 0.8 * (1 - Math.exp(-x / 0.8))) / PAR_NOM; }
    for (const p of A.P) {
      const a = p.a, x = A.t - p.delai, re = doux(0, 1, (A.t - part - 1.0 - p.k * A.ecart * 0.45) / A.retour), k = (A.aller ? doux(0, 1, x / A.aller) : 1) * (1 - re);
      let X = p.x, Y = p.y, Z = p.z, cache = 0;
      if (A.tourne) {
        const j = p.i + 33 * Math.round((s - p.i) / 33), an = TAU * (p.i - s) / 33, top = Math.max(0, Math.cos(an)) ** 90;
        X = 0.5 + 0.465 * Math.sin(an); Y = this.centre - 0.465 * Math.cos(an); Z *= 1 + 0.18 * top; p.top = top; cache = doux(15.5, 16.3, Math.abs(s - j)); a.nom = ((A.debut + j) % 99 + 99) % 99;      // tout en bas, elle se retourne et prend un autre Nom
      }
      if (A.ovale && p.an !== undefined) {           // à pas égaux sur l'ovale
        const O = A.ovale, l = ((p.an + 0.0105 * A.t) % 1) * O[240]; let i = 0, j = 240; while (j - i > 1) { const m = (i + j) >> 1; if (O[m] <= l) i = m; else j = m; }
        const an = TAU * (i + (l - O[i]) / (O[i + 1] - O[i])) / 240; X = 0.5 + 0.405 * Math.cos(an); Y = A.haut * 0.5 + 0.006 + A.b * Math.sin(an);
      }
      // l'aller : une grande courbe ; une ardoise part toujours de face
      const cx = (a.hx + X) / 2 + (a.hx < 0.5 ? 0.10 : -0.10) * p.sens, cy = Math.min(a.hy, Y) - 0.02 + 0.10 * (p.k % 3) / 3, flot = k >= 1 && !A.tourne ? 1 : 0;
      if (A.genre !== 'vague') { a.x = arc(a.x, X, cx, k) + flot * 0.0016 * Math.sin(t * 0.9 + p.k * 1.7); a.y = arc(a.y, Y, cy, k) + flot * 0.0022 * Math.sin(t * 1.1 + p.k); a.z = entre(a.z, Z, k) * (1 + 0.10 * Math.sin(Math.PI * k)); }
      a.pres = a.s === 2 ? doux(0.02, 0.35, k) : 1;
      // le retournement : le Nom paraît, puis l'étoile revient avant le départ
      const ouvre = doux(0, 1.15, x - A.aller - 0.15), ferme = doux(0, 1.0, A.t - part + 0.15 - p.k * A.ecart * 0.25), o = ouvre * (1 - ferme) * (1 - cache);
      const pose = A.genre === 'vague' ? doux(-0.8, 0, x) * (1 - doux(0.6, 1.6, A.t - part)) : doux(0, 0.22, k), plus = v => { const w = ((v % TAU) + TAU) % TAU; return w > Math.PI ? w - TAU : w; };
      a.rx = plus(a.rx) * (1 - pose); a.ry = plus(a.ry) * (1 - pose) + (A.genre === 'vague' ? 0 : p.sens * TAU * Math.max(0, (k - 0.22) / 0.78)) + Math.PI * o * p.sens; a.rz *= 1 - pose;
      const central = A.grands.includes(a); if (k >= 1 || A.genre === 'vague') a.ry += 0.10 * Math.sin(t * 0.8 + p.k * 0.9) * o * (central ? 0.6 : 1);
      a.luit = o * (central ? 1 : A.tourne ? 0.25 + 0.75 * p.top : 0.35 + 0.35 * Math.max(0, Math.sin(t * 0.9 - p.k * 0.45)) ** 6); a.ordre = 1 + a.z * k;
      if (central) this.grands.push({ x: a.x, y: a.y, z: a.z * PETITE, o, nom: a.nom });
      if (A.tourne && p.top > 0.6) tete = Math.max(tete, o);
      if (re < 1) vives++;
    }
    // ce qui s'écrit : la prononciation et le sens
    const [G, G2] = this.grands;
    if (G && !A.muet) this.texte = G2 ? { nom: G.nom, nom2: G2.nom, o: doux(0.55, 1, Math.min(G.o, G2.o)), y: G.y + G.z * POINTE + 0.083, w: 0.48 } : { nom: G.nom, o: doux(0.55, 1, G.o), y: G.y + G.z * POINTE + (A.genre === 'nom' ? 0.070 : 0.053), w: A.genre === 'nom' ? 0.35 : 0.27 };
    if (this.texte) this.texte.court = A.haut < 0.40;
    if (A.tourne && A.t > A.t0 - 0.9) {             // le chapelet : le Nom du haut s'écrit en grand au milieu du ciel
      const j = Math.round(s), h = Math.min(0.165, A.haut * 0.36); this.texte = { nom: (A.debut + j) % 99, o: doux(0.5, 0.37, Math.abs(s - j)) * doux(0.6, 1, tete), y: A.haut * 0.56, w: 0.33, h, seul: true, court: A.haut < 0.40 };
    }
    if (A.t > part + 1.0 + (A.P.length - 1) * A.ecart * 0.45 + A.retour + 0.1 || !vives) { this.acte = null; this.repos = this.file.length ? 0.5 : A.genre === 'nom' ? 3.5 : 6; }
  }
  // chaque ardoise en relief : six sommets de dix nombres
  points() {
    const T = this.table; let n = 0; const V = [[-1, -1], [1, -1], [-1, 1], [-1, 1], [1, -1], [1, 1]].map(v => v.map(x => x * POINTE));
    for (const a of [...this.L].sort((p, q) => p.ordre - q.ordre)) {
      const pres = a.pres * (1 - 0.86 * this.efface); if (pres <= 0.003) continue;                       // pendant « Maman je t'aime », elles s'effacent presque
      const cx = Math.cos(a.rx), sx = Math.sin(a.rx), cy = Math.cos(a.ry), sy = Math.sin(a.ry), cz = Math.cos(a.rz), sz = Math.sin(a.rz), T2 = a.z * PETITE;
      const nz = cx * cy, dos = nz < 0 ? 1 : 0, retX = cy < 0 ? -1 : 1, retY = cx < 0 ? -1 : 1, mince = Math.max(Math.abs(nz), 0.05) / Math.max(Math.abs(nz), 1e-3);
      for (const [u, v] of V) {
        const X = u * cy * (Math.abs(cy) < 0.05 ? mince : 1), Z = -u * sy, Y2 = v * cx * (Math.abs(cx) < 0.05 ? mince : 1) - Z * sx, Z2 = v * sx + Z * cx, p = 1 / (1 - Z2 * T2 * 1.1), x = (X * cz - Y2 * sz) * p, y = (X * sz + Y2 * cz) * p;
        T.set([a.x + x * T2, a.y + y * T2, u * retX, v * retY, dos, a.nom, Math.sin(a.ry * 0.5 + a.rx * 0.5) + 0.35 * Math.sin(this.t * 0.4 + a.h * 9) - 0.3 * (a.x - 0.5), pres, T2, a.luit], n * 10); n++;
      }
    }
    return n;
  }
}
