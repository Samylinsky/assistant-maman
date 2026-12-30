// ------------------------------------------------------------------ les animaux et les surprises
const DOS = 30, GOUTTES = 1500;
// L'eau que tous partagent : les gouttes, et les deux derniers cercles sur la mer
class Eau {
  gouttes = []; cercles = [{ x: 0.5, d: 0.6, age: 99, f: 0 }, { x: 0.5, d: 0.6, age: 99, f: 0 }]; tour = 0;
  cercle(x, d, f) { this.cercles[this.tour = 1 - this.tour] = { x, d, age: 0, f }; }
  goutte(x, y, vx, vy, vie, taille, force, genre, surf, g) { if (this.gouttes.length < GOUTTES) this.gouttes.push({ x, y, vx, vy, vie, taille, force, genre, surf, g, age: 0, teinte: hasard() < 0.30 ? 0.5 + 0.5 * hasard() : 0.15 * hasard(), fond: 0.004 + 0.022 * hasard() }); }
  gerbe(x, surf, v0, g, n, f, ech = 1) {              // une couronne d'eau : des gouttes fines, de la brume, quelques étincelles
    for (let i = 0; i < n; i++) {
      const c = hasard() < 0.5 ? -1 : 1, a = c * (0.12 + 0.75 * Math.pow(hasard(), 1.4)), v = v0 * f * (0.25 + 1.05 * Math.pow(hasard(), 0.8)) * (1 - 0.35 * Math.abs(a)), u = hasard(), genre = u < 0.20 ? 1 : u < 0.27 ? 2 : 0;
      this.goutte(x + (c * (0.012 + 0.030 * hasard()) + (hasard() - 0.5) * 0.03) * (0.4 + f) * ech, surf + 0.008 * hasard(), Math.sin(a) * v * 0.80, -Math.cos(a) * v * (genre === 1 ? 0.75 : 1), 0.8 + 1.2 * hasard(),
        (genre === 1 ? 0.022 + 0.050 * hasard() * f : genre === 2 ? 0.008 + 0.008 * hasard() : 0.0022 + 0.0044 * hasard() * hasard()) * (0.5 + 0.5 * ech), genre === 1 ? 0.085 : genre === 2 ? 0.8 : 0.34 + 0.32 * hasard(), genre, surf, g);
    }
  }
  avancer(dt) {
    for (const c of this.cercles) c.age += dt; let n = 0;
    for (const g of this.gouttes) {
      g.age += dt; g.vy += g.g * dt * (g.genre === 1 ? 0.35 : 1); const fr = Math.exp(-dt * (g.genre === 1 ? 1.6 : 0.35)); g.vx *= fr; g.vy *= fr; g.x += g.vx * dt; g.y += g.vy * dt;
      if (g.age < g.vie && !(g.vy > 0 && g.y > g.surf + g.fond)) this.gouttes[n++] = g;
    }
    this.gouttes.length = n;
  }
}
// Une baleine ou un dauphin : il approche sous l'eau, s'élève, se courbe au-dessus de la mer et replonge
class Sauteur {
  tau = 9; sens = 1; vivante = false; dos = []; nez = 1;
  constructor(o) { Object.assign(this, { lon: 0.90, max: 0.40, min: 0.24, haut: 0.45, prof: 0.67, duree: 3.1, large: 1.36, ech: 1, dx: 0, eau: 1, raideur: 0.42, image: 'baleine' }, o); }
  lancer(sens, retard = 0) { if (this.vivante) return false; this.sens = sens; this.tau = -0.62 - retard; this.vivante = true; this.nez = 1; return true; }
  mesures(L) {
    const lon = borne(this.lon * L.mer, this.min, this.max) * this.ech, haut = borne(this.haut * L.mer, 0.25 * lon, 0.56 * lon / Math.min(1, this.ech + 0.25)), surf = L.hy * L.e + this.prof * L.mer, D = this.large * lon;
    return { lon, haut, surf, D, x0: 0.5 + this.dx * this.sens - this.sens * D * 0.5 + this.sens * 0.02 };
  }
  corps(L) {                                        // la ligne du dos, de la tête (0) à la queue (1.18)
    const M = this.mesures(L), { lon, haut, surf, D, x0 } = M, u = this.tau, s = this.sens;
    const cx = x0 + s * D * u, cy = surf - 4 * haut * u * (1 - u), pente = 4 * haut * (1 - 2 * u) / D;
    const th = Math.atan(pente) * 0.92, k = Math.min(0.40 * 8 * haut / (D * D) / Math.pow(1 + pente * pente, 1.5) * lon + 0.18, 0.95);
    const P = [], n = DOS, bat = 0.16 * Math.sin(u * 9 + 0.6), ang = q => th + k * (q - 0.42) * (q < 0.42 ? 0.55 : 1) + bat * doux(0.5, 1.1, q) * (q - 0.4), mi = Math.round((0.42 + 0.02) / 1.20 * n), pas = 1.20 / n; P[mi] = [cx, cy];
    for (let i = mi - 1; i >= 0; i--) { const a = ang(-0.02 + pas * (i + 0.5)); P[i] = [P[i + 1][0] + s * Math.cos(a) * pas * lon, P[i + 1][1] - Math.sin(a) * pas * lon]; }
    for (let i = mi + 1; i <= n; i++) { const a = ang(-0.02 + pas * (i - 0.5)); P[i] = [P[i - 1][0] - s * Math.cos(a) * pas * lon, P[i - 1][1] + Math.sin(a) * pas * lon]; }
    this.dos = P.map((p, i) => { const a = ang(-0.02 + pas * i); return [p[0], p[1], s * Math.cos(a), Math.sin(a), -0.02 + pas * i]; });      // place, direction vers la tête (y vers le haut)
    return M;
  }
  avancer(dt, L, eau) {
    if (!this.vivante) return;
    this.tau += dt / this.duree * (this.tau < 0 ? 0.85 : 1); const M = this.M = this.corps(L), T = this.duree, G = 8 * M.haut / (T * T) * 1.25, v0 = Math.sqrt(2 * G * M.haut), e = this.eau;
    const nez = this.dos[0], avant = this.nez; this.nez = nez[1] - M.surf; if (this.tau < -0.62) return;
    if (avant > 0 && this.nez <= 0) { eau.cercle(nez[0], this.prof, 0.5 * e); eau.gerbe(nez[0], M.surf, v0, G, 120 * e, 0.50, e); }
    if (avant < 0 && this.nez >= 0) { eau.cercle(nez[0] + this.sens * 0.02, this.prof, 0.9 * e); eau.gerbe(nez[0] + this.sens * 0.02, M.surf, v0, G, 420 * e, 1.18, e); }
    // là où le corps traverse la surface, l'eau jaillit ; en l'air, elle ruisselle du ventre
    for (let i = 1; i < this.dos.length; i++) {
      const a = this.dos[i - 1], b = this.dos[i], ta = a[1] - M.surf, tb = b[1] - M.surf, ep = Math.sin(Math.PI * borne(a[4] * 0.9 + 0.08));
      if (ta * tb < 0) { const x = entre(a[0], b[0], ta / (ta - tb)), n = Math.round(dt * 60 * ep * e * (this.tau > 0.5 ? 11 : 7) + hasard() * 0.6); eau.gerbe(x, M.surf, v0, G, n, this.tau > 0.5 ? 0.95 * ep + 0.1 : 0.42 * ep + 0.1, e); }
      else if (ta < 0 && hasard() < dt * 60 * 0.42 * ep * e) {
        const vit = M.D / T * this.sens, vy = 4 * M.haut * (1 - 2 * this.tau) / T, w = 0.05 + 0.07 * ep;
        eau.goutte(a[0] + (hasard() - 0.5) * 0.02 * e + a[3] * this.sens * w * M.lon, a[1] + Math.abs(a[2]) * w * M.lon, vit * (0.55 + 0.3 * hasard()) + (hasard() - 0.5) * 0.02, -vy * 0.55 + hasard() * 0.02, 0.8 + hasard(), (0.0028 + 0.0036 * hasard()) * (0.5 + 0.5 * e), 0.42, hasard() < 0.10 ? 2 : 0, M.surf, G);
      }
    }
    if (this.tau > 1.75) this.vivante = false;
  }
}
// Les poissons de lumière et les petits bancs
class Poissons {
  constructor() { this.grands = Array.from({ length: 7 }, (_, i) => this.naitre({}, i / 7, i)); this.bancs = [0, 1, 2].map(i => ({ x: 0.2 + 0.3 * i, d: 0.45 + 0.2 * i, s: i % 2 ? 1 : -1, v: 0.030 + 0.008 * i, h: hasard(), petits: Array.from({ length: 11 }, () => [hasard() - 0.5, hasard() - 0.5, hasard()]) })); }
  naitre(f, x, i) { const s = hasard() < 0.5 ? 1 : -1; return Object.assign(f, { x: x === undefined ? (s > 0 ? -0.18 : 1.18) : x, d: 0.20 + 0.70 * ((i * 0.618 + 0.13 + 0.2 * hasard()) % 1), s, v: 0.026 + 0.030 * hasard(), teinte: [0, 1, 0, 2, 1, 0, 2][i % 7], nage: hasard() * 6, h: hasard(), taille: 0.95 + 0.45 * hasard(), i, y: 0, a: 0 }); }
  avancer(dt, t) {
    for (const f of this.grands) {
      const elan = 0.75 + 0.45 * Math.sin(t * (0.25 + 0.2 * f.h) + f.h * 30), p = 0.45 + 0.75 * f.d;
      f.x += f.s * f.v * elan * p * dt; f.nage += dt * (3.2 + 4.6 * elan); f.a = 0.20 * Math.cos(t * (0.21 + 0.13 * f.h) + f.h * 9) * f.s;
      f.y = f.d + 0.05 * Math.sin(t * (0.21 + 0.13 * f.h) + f.h * 9);
      if (f.x < -0.22 || f.x > 1.22) this.naitre(f, undefined, f.i);
    }
    for (const b of this.bancs) { b.x += b.s * b.v * dt; if (b.x < -0.2) b.x = 1.2; if (b.x > 1.2) b.x = -0.2; }
  }
  lueurs(r, n, L, t) {                               // les petits bancs : une tête, un corps qui ondule
    for (const b of this.bancs) for (const [px, py, h] of b.petits) {
      const d = borne(b.d + 0.035 * Math.sin(t * 0.3 + b.h * 7) + py * 0.13, 0.08, 0.97), pr = 0.35 + 0.75 * d, x = b.x + px * 0.17 * pr + 0.012 * Math.sin(t * 0.8 + h * 20);
      for (let k = 0; k < 4; k++) {
        const y = L.hy * L.e + L.mer * d + 0.0022 * pr * Math.sin(t * 9 + h * 30 - k * 0.9) * (0.3 + k * 0.4);
        r[n++] = x - b.s * k * 0.0052 * pr; r[n++] = y; r[n++] = (0.0125 - k * 0.0022) * pr; r[n++] = (0.34 - 0.06 * k) * (0.6 + 0.4 * Math.sin(t * 1.7 + h * 40)); r[n++] = 0; r[n++] = h < 0.3 ? 0.9 : 0;
      }
    }
    return n;
  }
}

// Les nageurs vus d'en haut : tortues et raies. Ils traversent lentement, tout près de nous.
class Nageur {
  constructor(genre) { this.genre = genre; this.liste = []; }
  lancer() {
    const s = hasard() < 0.5 ? 1 : -1, n = this.genre === 'raie' ? 2 : 3; if (this.liste.length) return false;
    for (let i = 0; i < n; i++) { const petit = this.genre === 'tortue' && i > 0; this.liste.push({ s, x: (s > 0 ? -0.30 : 1.30) - s * i * (this.genre === 'raie' ? 0.30 : 0.23), d: (this.genre === 'raie' ? [0.52, 0.80] : [0.66, 0.40, 0.86])[i], v: this.genre === 'raie' ? 0.085 : 0.060, nage: i * 1.7, h: hasard(), taille: (this.genre === 'raie' ? 0.150 : 0.115) * (petit ? 0.48 : 1) }); }
    return true;
  }
  avancer(dt, t) { for (const f of this.liste) { f.x += f.s * f.v * (0.85 + 0.25 * Math.sin(f.nage)) * dt; f.nage += dt * (this.genre === 'raie' ? 1.5 : 1.9); f.a = 0.14 * Math.cos(t * 0.25 + f.h * 9) * f.s; f.y = f.d + 0.04 * Math.sin(t * 0.25 + f.h * 9); } this.liste = this.liste.filter(f => f.x > -0.95 && f.x < 1.95); }
}
// Les colombes : un vol qui tourne autour de La Mecque ; elles battent des ailes, puis elles planent
class Colombes {
  constructor() { this.t = 99; this.o = []; this.table = new Float32Array(24 * 6 * 6); }
  lancer() { if (this.t < 27) return false; this.t = 0; this.sens = hasard() < 0.5 ? 1 : -1; this.o = Array.from({ length: 15 }, (_, i) => ({ r: hasard(), k: -0.060 * i - 0.10 * hasard(), y: hasard(), f: 10.5 + 4 * hasard(), p: hasard() * 6, ph: hasard() * TAU, e: 0.80 + 0.40 * hasard() })); return true; }
  avancer(dt) { if ((this.t += dt) < 27) for (const o of this.o) { const f = (o.ph / TAU * 8) % 8; if (!(Math.sin(this.t * 0.8 + o.p) < -0.30 && f >= 2.7 && f < 3.4)) o.ph += dt * o.f; } }
  points(L) {
    if (this.t > 27) return 0; let n = 0; const T = this.table, V = [];
    for (const o of this.o) {
      const b = this.sens * (this.t * 0.30 + o.k * 1.5) - 1.9 + (this.sens < 0 ? 5.4 : 0), pr = 1 + 0.42 * Math.sin(b), x = 0.5 + (0.40 + 0.09 * o.r) * Math.cos(b), y = L.yk + L.ks * (0.092 + 0.115 * Math.sin(b) - 0.09 * o.y - 0.035 * Math.sin(this.t * 0.5 + o.r * 6)) - 0.055;
      const f = doux(0, 2.5, this.t + o.k * 2) * (1 - doux(23, 26.5, this.t)); if (f > 0.01) V.push([pr, x, y, b, f, o]);
    }
    for (const [pr, x, y, b, f, o] of V.sort((p, q) => p[0] - q[0])) {
      const cote = -Math.sin(b) * this.sens, vers = Math.cos(b) * this.sens, rg = 2 + Math.round(Math.atan2(vers, Math.abs(cote)) / (TAU / 8)), im = Math.floor((o.ph / TAU * 8) % 8), s = 0.0310 * o.e * pr * L.ks, lu = 0.80 + 0.14 * pr;
      for (const [u, v] of [[0, 0], [1, 0], [0, 1], [0, 1], [1, 0], [1, 1]]) { T.set([x + (u * 2 - 1) * s * (cote < 0 ? -1 : 1), y + (v * 2 - 1) * s, (im + 0.01 + 0.98 * u) / 8, (rg + 0.01 + 0.98 * v) / 5, lu, f * (0.70 + 0.30 * doux(0.6, 1.0, pr))], n * 6); n++; }
    }
    return n;
  }
}
// Les lanternes : elles s'élèvent de la mer jusqu'aux étoiles, de chaque côté, jamais devant la Kaaba ni devant le muezzin
class Lanternes {
  liste = []; reste = 0; attente = 0;
  lancer() { if (this.reste > 0) return false; this.reste = 20; return true; }
  avancer(dt, L) {
    if (this.reste > 0 && (this.attente -= dt) <= 0) { const p = hasard(); this.attente = 0.9 + 0.7 * hasard(); this.reste--; let x = 0; do x = 0.04 + 0.92 * hasard(); while (x > 0.35 && x < 0.66 || x > L.homme[0] - 0.035 && x < L.homme[0] + L.homme[2] + 0.035); this.liste.push({ x, y: L.hy * L.e + L.mer * (0.25 + 0.6 * p), p, h: hasard(), age: 0, v: 0.045 + 0.030 * p }); }
    for (const l of this.liste) { l.age += dt; l.y -= l.v * dt * doux(0, 5, l.age); l.x += 0.010 * Math.sin(l.age * 0.5 + l.h * 20) * dt; }
    this.liste = this.liste.filter(l => l.y > -0.15);
  }
}
// Le voilier : une petite barque à lanterne passe à l'horizon de la mer
class Voilier { t = 99; lancer() { if (this.t < 60) return false; this.t = 0; this.s = hasard() < 0.5 ? 1 : -1; return true; } avancer(dt) { this.t += dt; } }

// ------------------------------------------------------------------ le chef d'orchestre : jamais deux grandes surprises au même endroit, jamais pendant que Nour parle
const SAUTS = ['baleine', 'maman', 'dauphins', 'etoiles'];
class Directeur {
  constructor(m) { this.m = m; this.mer = 11; this.air = 30; this.tour = 0; this.nb = 0; this.sac = []; }
  // un sac de surprises : on les tire toutes avant de recommencer
  tirer() { if (!this.sac.length) { this.sac = [...this.m.surprises].sort(() => hasard() - 0.5); } return this.sac.pop(); }
  avancer(dt, M, silence) {
    const calme = M.tawaf.mode === 'rangs' || M.tawaf.mode === 'priere';
    if (!silence || M.scene.message >= 0 || (this.mer -= dt) > 0) return;
    this.mer = 22 + 14 * hasard(); let n = this.tirer();
    if (calme && SAUTS.includes(n)) { this.sac.push(n); n = this.m.surprises.find(x => !SAUTS.includes(x)); this.mer += 10; }      // pendant la prière, rien ne saute : seulement ce qui passe doucement
    this.lancer(n, M);
  }
  lancer(n, M) {
    const s = hasard() < 0.5 ? 1 : -1, S = M.sauteurs;
    switch (n) {
      case 'baleine': return S[0].lancer(s);
      case 'maman': return S[0].lancer(s) && S[1].lancer(s, 0.16);
      case 'dauphins': if (S.some(d => d.vivante)) return false; S.forEach((d, i) => d.lancer(s, [0, 0.42, 0.95][i])); return true;
      case 'tortues': case 'raies': return M.nageurs.lancer();
      case 'colombes': return M.colombes.lancer();
      case 'lanternes': return M.lanternes.lancer();
      case 'voilier': return M.voilier.lancer();
      case 'etoiles': M.scene.pluieEtoiles = 9; return true;
    }
    return false;
  }
}
