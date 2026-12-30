// ------------------------------------------------------------------ ce qui se passe : calculs seuls, aucun dessin
const TAU = Math.PI * 2, borne = (x, a = 0, b = 1) => Math.max(a, Math.min(b, x));
const doux = (a, b, x) => { const k = borne((x - a) / (b - a)); return k * k * (3 - 2 * k); };
const entre = (a, b, k) => a + (b - a) * k;
let graine = 11;                                   // un hasard qu'on peut rejouer
const hasard = () => { graine = (graine * 1664525 + 1013904223) >>> 0; return graine / 4294967296; };

// Le logo : repos, écoute, parole (le même calcul que dans l'appli)
class LogoEtat {
  t = 0; angle = 0; phase = 0; courant = 0; voix = 0; moyenne = 0; ecoute = 0; parole = 0; fusion = 0;
  syllabes = new Float32Array([9, 9, 9, 9]); histoire = new Uint8Array(64); depuisVoix = 9; reste = 0; repos = 0;
  parle() { return this.depuisVoix < 2; }
  vif() { return this.parle() || this.parole > 0 || this.fusion > 0 || this.ecoute > 0.05; }
  avancer(dt, niveau, attentif) {
    const d = borne(dt, 0, 0.5), pas = Math.max(1, Math.ceil(d / 0.034));
    for (let i = 0; i < pas; i++) this.unPas(d / pas, niveau, attentif);
  }
  unPas(dt, niveau, attentif) {
    const part = x => 1 - Math.pow(1 - x, dt * 60), vers = (x, haut, m, d) => haut ? Math.min(1, x + m) : Math.max(0, x - d);
    this.depuisVoix = niveau > 0.12 ? 0 : Math.min(9, this.depuisVoix + dt);
    const parle = this.parle();
    this.t += dt; this.repos = this.vif() ? 0 : this.repos + dt;
    this.voix += (niveau - this.voix) * part(niveau > this.voix ? 0.42 : 0.16); if (this.voix < 0.0005) this.voix = 0;
    this.moyenne += (niveau - this.moyenne) * part(0.045); if (this.moyenne < 0.0005) this.moyenne = 0;
    const s = this.syllabes;
    for (let i = 0; i < 4; i++) s[i] = Math.min(9, s[i] + dt);
    if (niveau > this.moyenne * 1.3 + 0.1 && s[0] > 0.13) { s[3] = s[2]; s[2] = s[1]; s[1] = s[0]; s[0] = 0; }
    this.ecoute += ((attentif && !parle ? 1 : 0) - this.ecoute) * part(0.07); if (this.ecoute < 0.0005) this.ecoute = 0;
    this.parole = vers(this.parole, parle, dt / 0.55, dt / 1.1);
    this.fusion = vers(this.fusion, parle, dt / 0.9, dt / 1.2);
    this.angle += dt * (0.1 + 0.08 * this.ecoute + 0.22 * this.parole + 0.35 * this.voix);
    this.phase += dt * (1.1 + 1.2 * this.ecoute + 3 * this.voix);
    this.courant += dt * (0.05 + 0.08 * this.ecoute + 0.22 * this.parole + 0.4 * this.voix);
    if (this.phase > 20 * Math.PI) this.phase -= 20 * Math.PI;
    if (this.courant > 16 * Math.PI) this.courant -= 16 * Math.PI;
    if (this.parole === 0 && this.fusion === 0 && this.angle > 200 * Math.PI) this.angle -= 200 * Math.PI;
    this.reste += dt;
    while (this.reste > 0.02) { this.reste -= 0.02; this.histoire.copyWithin(1, 0, 63); this.histoire[0] = Math.round(this.voix * 255); }
  }
}

// Les comètes, le lever de la lumière et le message caché (le même calcul que dans l'appli)
const CENTRE = 0.45, RAYON = 0.475, LEVER_S = 2.7, MESSAGE_S = 17, ENTRE_S = 100, PAS = 44, POUSSIERES = 90, COMETES = 4;
class Comete {
  constructor(o) { Object.assign(this, { age: 0, tour: false }, o); }
  place(u, e) {
    if (!this.tour) { const v = 1 - u; return [v * v * this.x0 + 2 * v * u * this.x1 + u * u * this.x2, (v * v * this.y0 + 2 * v * u * this.y1 + u * u * this.y2) * e]; }
    const x = u * (this.avant + RAYON * this.arc + this.apres); let an, k = 0;
    if (x < this.avant) { an = this.debut; k = x - this.avant; }
    else if (x < this.avant + RAYON * this.arc) an = this.debut + this.sens * (x - this.avant) / RAYON;
    else { an = this.debut + this.sens * this.arc; k = x - this.avant - RAYON * this.arc; }
    const c = Math.cos(an), s = Math.sin(an);
    return [0.5 + RAYON * c - this.sens * s * k, CENTRE * e + RAYON * s + this.sens * c * k];
  }
  queue(e) {
    if (this.tour) return 0.52 * this.taille / (this.avant + RAYON * this.arc + this.apres);
    let [x, y] = this.place(0, e), l = 0;
    for (let i = 1; i <= 12; i++) { const [a, b] = this.place(i / 12, e); l += Math.hypot(a - x, b - y); x = a; y = b; }
    return 0.46 * this.taille / l;
  }
}
const traversee = (duree, x0, y0, x1, y1, x2, y2, teinte, taille) => new Comete({ duree, x0, y0, x1, y1, x2, y2, teinte, taille });
const tourner = (sens, tours, teinte, taille) => {
  const c = new Comete({ tour: true, sens, teinte, taille, avant: 0.75, apres: 1.5, arc: Math.PI * 1.18 + 0.22 + TAU * tours, debut: sens < 0 ? Math.PI * 1.18 : -Math.PI * 0.18 });
  c.duree = (c.avant + RAYON * c.arc + c.apres) / 1.28; return c;
};
class LogoScene {
  t = 3; jour = 1; inclX = 0; inclY = 0; message = -1; cometes = [null, null, null, null, null, null, null, null]; pluieEtoiles = 0; filante = 0; lever = 0; attenteMessage = 48; attenteComete = 1.2;
  grains = Float32Array.from({ length: POUSSIERES * 4 }, hasard); visX = 0; visY = 0;
  aube() { const x = Math.min(1, this.lever / LEVER_S); return x >= 1 ? 1 : Math.min(1, x * (1.6 - 0.6 * x)); }
  avancer(dt, repos, e) {
    this.t += dt; this.lever = Math.min(LEVER_S, this.lever + dt); this.jour = Math.min(1, this.jour + dt / 2.6);
    this.inclX += (this.visX - this.inclX) * (1 - Math.exp(-dt / 0.5)); this.inclY += (this.visY - this.inclY) * (1 - Math.exp(-dt / 0.5));
    this.cometes.forEach((c, i) => { if (c && (c.age += dt / c.duree) > 1 + c.queue(e)) this.cometes[i] = null; });
    if (this.aube() < 0.75) return;
    if (this.message >= 0) {
      const avant = this.message; this.message += dt;
      if (avant < 6 && this.message >= 6) this.lancer(traversee(1.7, -0.12, 0.238, 0.5, 0.226, 1.2, 0.212, 0, 0.9));
      if (avant < 7.7 && this.message >= 7.7) this.lancer(tourner(hasard() < 0.5 ? 1 : -1, 0, 0, 1.05));
      if (this.message > MESSAGE_S) { this.message = -1; this.attenteMessage = ENTRE_S; this.attenteComete = 3; }
      return;
    }
    if (repos > 1) this.attenteMessage -= dt;
    if (this.attenteMessage <= 0 && repos > 3) { this.message = 0; return; }
    if (this.pluieEtoiles > 0) {                     // une pluie d'étoiles filantes : fines, toutes dans le même sens, derrière Nour
      this.pluieEtoiles -= dt;
      if ((this.filante -= dt) <= 0) { this.filante = 0.30 + 0.55 * hasard(); const x = 0.20 + 1.05 * hasard(), y = -0.02 + 0.11 * hasard(), l = 0.45 + 0.35 * hasard(); this.lancer(traversee(1.1 + 0.5 * hasard(), x, y, x - l * 0.5, y + l * 0.10, x - l, y + l * 0.23, hasard() < 0.7 ? 0 : 1, 0.34 + 0.22 * hasard())); }
      return;
    }
    this.attenteComete -= dt;
    if (this.attenteComete > 0) return;
    this.attenteComete = 4 + hasard() * 5; this.lancer(this.auHasard());
  }
  lancer(c) { const i = this.cometes.indexOf(null); if (i >= 0) this.cometes[i] = c; }
  auHasard() {
    const teinte = hasard() < 0.5 ? 0 : 1, taille = 0.75 + 0.35 * hasard(), k = hasard(), g = hasard() < 0.5;
    if (k < 0.34) return tourner(g ? 1 : -1, k < 0.08 ? 1 : 0, teinte, taille);
    const y0 = 0.03 + 0.20 * hasard(), y2 = 0.05 + 0.22 * hasard(), y1 = Math.min(y0, y2) - 0.02 - 0.08 * hasard();
    return traversee(2.0 + 0.9 * hasard(), g ? -0.12 : 1.12, y0, 0.35 + 0.3 * hasard(), y1, g ? 1.15 : -0.15, y2, teinte, taille);
  }
  mot() { return this.message < 0 ? 0 : borne((this.message - 1.5) / 2.5) * (1 - borne((this.message - 11.5) / 2.2)); }
  pluie() { return this.message < 0 ? 0 : borne((this.message - 12.6) / 0.9) * (1 - borne((this.message - 14.2) / 2.6)); }
  etoiles() { return borne((this.aube() - 0.35) / 0.5) * this.jour; }
  ruban(r, devant, e) {
    let n = 0; const point = (...v) => { r.set(v, n * 5); n++; };
    for (const c of this.cometes) {
      if (!c || c.tour !== devant) continue;
      const q = c.queue(e), f = Math.min(1, c.age * 6), lar = 0.0105 * c.taille, P = [];
      for (let i = 0; i <= PAS; i++) P.push(c.place(Math.max(-0.2, c.age - q * i / PAS), e));
      for (let i = 0; i <= PAS; i++) {
        const a = P[Math.max(0, i - 1)], b = P[Math.min(PAS, i + 1)], tx = a[0] - b[0], ty = a[1] - b[1], l = Math.hypot(tx, ty) || 1;
        const reste = 1 - i / PAS, w = lar * Math.pow(reste, 0.8) * (0.35 + 0.65 * Math.min(1, i / 2)), force = Math.pow(reste, 1.15) * f;
        for (const z of [-1, 1]) {
          const x = P[i][0] - ty / l * w * z, y = (P[i][1] + tx / l * w * z) / e;
          if (i === 0 && z === -1 && n > 0) { r.copyWithin(n * 5, (n - 1) * 5, n * 5); n++; point(x, y, z, force, c.teinte); }
          point(x, y, z, force, c.teinte);
        }
      }
    }
    return n;
  }
  poudre(r, devant, e) {
    let n = 0; const g = this.grains, point = (...v) => { r.set(v, n * 5); n++; };
    for (const c of this.cometes) {
      if (!c || c.tour !== devant) continue;
      const q = c.queue(e), f = Math.min(1, c.age * 6);
      for (let i = 0; i < POUSSIERES; i++) {
        const g3 = g[4 * i + 3], la = Math.pow(g[4 * i], 1.4) * 1.5, v = c.age - q * la, ec = 0.05 * la * c.taille;
        if (v < -0.1) continue;
        const [x, y] = c.place(v, e);
        point(x + (g[4 * i + 1] - 0.5) * ec, (y + (g[4 * i + 2] - 0.5) * ec + 0.014 * la * la) / e, 3 + 4 * g3, Math.max(0, 1 - la / 1.5) * (0.35 + 0.65 * Math.abs(Math.sin(this.t * 9 + g3 * 40))) * f * 0.8, c.teinte);
      }
      if (c.age <= 1) { const [x, y] = c.place(c.age, e); point(x, y / e, 150 * c.taille, 0.9 * f, 2 + c.teinte * 0.999); }
    }
    return n;
  }
  reflets(r, e) {
    r.fill(0);
    for (const c of this.cometes) {
      if (!c) continue;
      const f = c.taille * Math.min(1, c.age * 6) * borne((1.1 - c.age) * 5), k = f > r[2] ? 0 : f > r[6] ? 4 : -1;
      if (k < 0) continue;
      if (k === 0) r.copyWithin(4, 0, 4);
      const [x, y] = c.place(c.age, e); r.set([x, y / e, f, c.teinte], k);
    }
  }
}

// Où se place chaque chose, selon le modèle et la forme de l'écran (en largeurs d'écran, du haut vers le bas)
function lieux(e, m) {
  const bas = 0.45 * e + 0.461, ks = entre(0.80, 1, doux(1.75, 2.12, e)), yk = bas + 0.030 - m.toit * ks, hy = (yk + m.mer * ks) / e, g = m.grand;
  const L = { e, bas, ks, yk, hy, mer: (1 - hy) * e, haut: 0.45 * e - 0.475 };
  // le balcon et l'homme, accrochés au bord de l'écran
  const pose = ([x, y, l, h]) => { const w = l * ks, X = g.cote ? 1 - (1 - x) * ks : x * ks; return [X, yk + y * ks, w, h * ks]; };
  L.balcon = pose(g.balcon); L.homme = pose(g.homme); L.brume = Math.min((m.mer - 0.045 - g.balcon[1]) / g.balcon[3], 0.77);
  return L;
}

// Le tawaf : tous tournent autour de la Kaaba, la Kaaba à leur gauche, en passant toujours à l'extérieur du Hijr
class Tawaf {
  constructor(modele) {
    const VUE = this.V = modele.vue; this.m = modele; this.mode = 'tawaf'; this.t = 0;
    const { rot, kx, ky, hijr: h, maqam } = VUE, c = Math.cos(rot), s = Math.sin(rot), tourne = (x, y) => [x * c - y * s, x * s + y * c], P = [];
    for (const [i, j] of [[-1, -1], [1, -1], [1, 1], [-1, 1]]) P.push(tourne(i * (kx / 2 + 0.6), j * (ky / 2 + 0.6)));
    for (let i = 0; i <= 24; i++) { const a = -Math.PI / 2 + Math.PI * i / 24; P.push(tourne(h.dx + h.r * h.kx * Math.cos(a), h.r * h.ky * Math.sin(a))); }
    this.C = tourne(4.4, 0);
    // la distance du bord, dans chaque direction, adoucie
    const N = this.N = 180, D = new Float32Array(N), env = enveloppe(P);
    for (let i = 0; i < N; i++) D[i] = rayon(env, this.C, TAU * i / N);
    this.bord = new Float32Array(N); let moy = 0;
    for (let i = 0; i < N; i++) { let m = 0, q = 0; for (let j = -9; j <= 9; j++) { const w = 1 - Math.abs(j) / 10; m += w * Math.max(D[(i + j + N) % N], D[i]); q += w; } this.bord[i] = Math.max(m / q, D[i]); moy += this.bord[i] / N; }
    this.moy = moy;
    const mx = maqam[0] - this.C[0], my = maqam[1] - this.C[1]; this.mR = Math.hypot(mx, my); this.mA = Math.atan2(my, mx);
    // les files : serrées près de la Kaaba, plus libres au bord
    this.gens = []; let o = 0.75, k = 0;
    while (o < 27) {
      const R = moy + o, esp = entre(1.02, 3.6, Math.pow(borne(o / 27), 0.9)), n = Math.round(TAU * R / esp), v = entre(0.98, 1.42, borne(o / 20)) * 1.12;
      for (let i = 0; i < n; i++) {
        if (hasard() < 0.10 + 0.16 * o / 27) continue;
        const u = hasard(), tenue = u < 0.36 ? 0 : u < 0.60 ? 1 : u < 0.86 ? 2 : 3;
        this.gens.push({ a: TAU * (i + 0.55 * (hasard() - 0.5)) / n, o: o + 0.34 * (hasard() - 0.5), v, tenue, pas: hasard(), h: hasard(), x: 0, y: 0, p: 0, dir: 0 });
      }
      o += entre(0.95, 1.65, borne(o / 22)); k++;
    }
    this.table = new Float32Array(this.gens.length * 8); this.places();
  }
  // la prière en commun : des rangées en cercle autour de la Kaaba ; les hommes devant, les femmes derrière
  places() {
    const H = this.gens.filter(g => g.tenue < 2), F = this.gens.filter(g => g.tenue >= 2); let k = 0, o = 2.6;
    for (const G of [H, F]) {                        // des rangs pleins : personne ne reste seul sur un rang à moitié vide
      G.sort((p, q) => p.o - q.o); const C = []; let som = 0;
      for (let j = 0; som < G.length; j++) { const c = Math.floor(TAU * (this.moy + o + 1.42 * j) / 0.86); C.push(c); som += c; }
      let i = 0, reste = G.length, cap = som;
      for (const c of C) {
        const n = Math.min(c, Math.round(reste * c / cap)), R2 = G.slice(i, i + n).sort((p, q) => p.a - q.a); cap -= c; reste -= n;
        R2.forEach((g, j) => { g.pa = TAU * (j + 0.5) / n; g.po = o; }); i += n; o += 1.42; k++;
      }
      o += 1.6;                                      // un espace entre les hommes et les femmes
    }
    this.rang = k;
  }
  prier() {
    if (this.mode !== 'tawaf') return false;
    this.mode = 'rangs'; this.t = 0;
    // chacun rejoint la place la plus proche dans sa rangée
    const par = new Map(); for (const g of this.gens) { const c = Math.round(g.po * 100); (par.get(c) || par.set(c, []).get(c)).push(g); }
    for (const G of par.values()) { const P = G.map(g => g.pa).sort((p, q) => p - q); G.sort((p, q) => p.a - q.a); let dec = 0, mieux = 1e9; for (let d = 0; d < G.length; d += Math.max(1, Math.floor(G.length / 24))) { let s = 0; for (let i = 0; i < G.length; i += 3) s += Math.abs(ecart(P[(i + d) % P.length] - G[i].a)); if (s < mieux) { mieux = s; dec = d; } } G.forEach((g, i) => { g.pa = P[(i + dec) % P.length]; }); }
    for (const g of this.gens) { g.a0 = g.a; g.o0 = g.o; g.da = ecart(g.pa - g.a); g.ret = 0.15 + 0.55 * g.h; }
    return true;
  }

  loin(a, o) {
    const x = ((a / TAU) % 1 + 1) % 1 * this.N, i = Math.floor(x), f = x - i, b = this.bord[i % this.N] * (1 - f) + this.bord[(i + 1) % this.N] * f;
    let R = entre(b, this.moy, doux(1, 20, o)) + o;
    // le Maqam Ibrahim : on passe à côté
    const da = Math.atan2(Math.sin(a - this.mA), Math.cos(a - this.mA)) * R, dR = R - this.mR;
    if (Math.abs(dR) < 2.4 && Math.abs(da) < 9) R += (dR >= 0 ? 1 : -1) * (2.4 - Math.abs(dR)) * 0.85 * Math.exp(-(da * da) / 14);
    return R;
  }
  // la suite des gestes : [geste, durée]. Deux unités de prière, puis on se relève.
  static GESTES = (() => { const u = [[2, 0.5], [3, 4.6], [2, 0.5], [7, 2.4], [4, 0.6], [5, 4.6], [6, 2.6], [5, 4.4]]; return [[7, 1.5], [1, 1.8], [0, 9], ...u, [4, 0.6], [0, 7], ...u, [6, 8], [4, 0.7], [7, 2]]; })();
  static DUREE = Tawaf.GESTES.reduce((s, g) => s + g[1], 0);
  geste(t) { if (t < 0) return 7; for (const [g, d] of Tawaf.GESTES) { if (t < d) return g; t -= d; } return 7; }
  avancer(dt) {
    const { D } = this.V, T = 12, G = this.gens; this.t += dt;
    if (this.mode === 'rangs' && this.t > T + 2.5) { this.mode = 'priere'; this.t = 0; }
    if (this.mode === 'priere' && this.t > Tawaf.DUREE + 1.2) { this.mode = 'retour'; this.t = 0; }
    if (this.mode === 'retour' && this.t > T + 1) this.mode = 'tawaf';
    for (const g of G) {
      const ox = g.x, oy = g.y; let a = g.a, o = g.o, v = g.v;
      if (this.mode === 'rangs') { const k = doux(0, 1, (this.t - g.h * 1.6) / T); a = g.a0 + g.da * k; o = entre(g.o0, g.po, k); }
      else if (this.mode === 'priere') { a = g.pa; o = g.po; }
      else {
        const k = this.mode === 'retour' ? doux(0, 1, (this.t - g.h * 1.6) / T) : 1; o = entre(g.po, g.o, k); if (this.mode === 'retour' && this.t <= dt + 1e-6) g.a = g.pa;
        g.a += v * k * dt / this.loin(g.a, o); if (g.a > TAU) g.a -= TAU; a = g.a;
      }
      const R = this.loin(a, o); g.x = this.C[0] + R * Math.cos(a); g.y = this.C[1] + R * Math.sin(a); g.p = g.y + D;
      if (this.mode === 'tawaf') { const R2 = this.loin(a + 0.04, o); g.dir = Math.atan2(this.C[1] + R2 * Math.sin(a + 0.04) - g.y, this.C[0] + R2 * Math.cos(a + 0.04) - g.x); g.pas += v * dt / 1.34; g.pose = -1; }
      else {
        const dx = g.x - ox, dy = g.y - oy, d = Math.hypot(dx, dy), vit = d / Math.max(dt, 1e-4), vers = Math.atan2(-g.y, -g.x), marche = this.mode !== 'priere' && vit > 0.22;
        const but = marche ? Math.atan2(dy, dx) : vers; g.dir += ecart(but - g.dir) * (1 - Math.exp(-dt * 5)); g.pas += Math.min(d, 0.2) / 1.34; g.pose = marche ? -1 : this.mode === 'priere' ? this.geste(this.t - g.ret) : 7;
      }
    }
    // du plus loin au plus près (presque déjà rangés : quelques échanges suffisent)
    for (let i = 1; i < G.length; i++) { const g = G[i]; let j = i - 1; while (j >= 0 && G[j].p < g.p) { G[j + 1] = G[j]; j--; } G[j + 1] = g; }
  }
  points(L, incl) {
    const { F, H, D } = this.V, av = this.m.avant, r = this.table, pen = 0.707 * Math.cos(Math.atan2(H, D)); let n = 0;
    for (const g of this.gens) {
      const ech = L.ks * F / g.p, X = 0.5 + ech * g.x - incl[0] * 0.006, yy = F * H / g.p;
      if (X < -0.03 || X > 1.03 || yy > av[1] - 0.013) continue;
      const Y = L.yk + ech * H - incl[1] * 0.0015, vu = g.dir + Math.atan2(g.x, g.p), d = ((Math.round(vu / (TAU / 8)) % 8) + 8) % 8, pri = g.pose >= 0, f = pri ? g.pose : Math.floor((g.pas % 1) * 8) % 8;
      // l'ombre de la Kaaba s'allonge vers nous ; autour, la lumière
      const dansOmbre = doux(9.2, 6.6, Math.abs(g.x - 0.6)) * doux(-4, -8, g.y) * doux(-46, -30, g.y) * (this.m.n === 1 ? 1 : 0.35);
      const lum = borne(0.62 - 0.42 * dansOmbre + 0.24 * Math.exp(-Math.pow((g.x + 11) / 6, 2)) + 0.16 * (g.h - 0.5) - 0.18 * doux(24, 44, Math.abs(g.x)));
      r[n] = X; r[n + 1] = (Y - pen * ech) / L.e; r[n + 2] = 2.44 * ech; r[n + 3] = (g.p - 50) / 100;
      r[n + 4] = f + 8 * (g.tenue % 2); r[n + 5] = d + 8 * (g.tenue >> 1) + (pri ? 16 : 0); r[n + 6] = lum; r[n + 7] = 1 - doux(av[0] + 0.010, av[1] - 0.013, yy);
      n += 8;
    }
    return n / 8;
  }
}
const ecart = a => Math.atan2(Math.sin(a), Math.cos(a));
function enveloppe(P) {
  P = [...P].sort((a, b) => a[0] - b[0] || a[1] - b[1]); const cr = (o, a, b) => (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0]);
  const moitie = Q => { const h = []; for (const p of Q) { while (h.length > 1 && cr(h[h.length - 2], h[h.length - 1], p) <= 0) h.pop(); h.push(p); } h.pop(); return h; };
  return moitie(P).concat(moitie([...P].reverse()));
}
function rayon(E, C, a) {
  const dx = Math.cos(a), dy = Math.sin(a); let m = 0;
  E.forEach((p, i) => { const q = E[(i + 1) % E.length], ex = q[0] - p[0], ey = q[1] - p[1], de = dx * ey - dy * ex; if (Math.abs(de) < 1e-9) return; const wx = p[0] - C[0], wy = p[1] - C[1], k = (wx * ey - wy * ex) / de, u = (wx * dy - wy * dx) / de; if (k > 0 && u >= 0 && u <= 1) m = Math.max(m, k); });
  return m;
}

// Les apparitions dans le ciel : croissant, étoile, rosace, chacune à son tour
class Apparitions {
  liste = []; attente = 3.5; tour = 0;
  avancer(dt, silence) {
    this.liste = this.liste.filter(a => (a.vie += dt / a.duree) < 1);
    if (silence) { for (const a of this.liste) if (a.vie > 0.25) a.vie += dt * 0.22; return; }
    if ((this.attente -= dt) > 0) return;
    const P = [[0.150, 0.92, 0.084], [0.850, 0.93, 0.078], [0.330, 0.40, 0.066], [0.655, 0.50, 0.062], [0.710, 0.84, 0.060], [0.290, 0.83, 0.058], [0.500, 0.74, 0.060]], i = this.tour * 3 % P.length;
    this.liste.push({ x: P[i][0], y: P[i][1], c: P[i][2], genre: [0, 1, 2, 0, 2, 1][this.tour % 6], vie: 0, duree: 12 + 3 * hasard(), h: hasard() });
    this.tour++; this.attente = 5.5 + 2.5 * hasard();
  }
}

// Le muezzin : il paraît, lance l'appel (sans aucun son), tourne la tête à droite puis à gauche, et s'efface. Après l'appel, tous prient.
class Muezzin {
  attente = 3; t = 0; la = 0; tete = 3.5; present = false; appels = 0; static APPEL = 40;
  venir() { if (this.present) return false; this.present = true; this.t = 0; return true; }
  avancer(dt, tawaf) {
    if (!this.present) { if (tawaf.mode === 'tawaf' && (this.attente -= dt) <= 0) { this.attente = 14; this.venir(); } }
    else {
      this.t += dt;
      if (this.t - dt < Muezzin.APPEL - 6 && this.t >= Muezzin.APPEL - 6 && this.appels++ % 2 === 0) tawaf.prier();      // un appel sur deux, on voit toute la prière
      if (this.t > Muezzin.APPEL && tawaf.mode !== 'rangs') this.present = false;
    }
    this.la = borne(this.la + (this.present ? dt / 3.2 : -dt / 4));
    const x = this.t, d = doux(15, 17, x) * (1 - doux(21, 23, x)), g = doux(24, 26, x) * (1 - doux(30, 32, x));
    this.tete = 3.5 - 3.4 * d + 3.4 * g;                                       // « hayya 'ala s-salâh » à droite, « hayya 'ala l-falâh » à gauche
  }
}
