// ------------------------------------------------------------------ le dessin, par la carte graphique
const toile = document.getElementById('toile');
const gl = toile.getContext('webgl', { alpha: false, antialias: false, depth: false, stencil: false, powerPreference: 'high-performance', preserveDrawingBuffer: ESSAI });
const source = id => document.getElementById(id).textContent.replace(/\/\/[^\n]*/g, '').replace(/[^\x00-\x7F]/g, '').trim();

function programme(v, f, attributs, noms, tete = '') {
  const p = gl.createProgram();
  for (const [genre, id] of [[gl.VERTEX_SHADER, v], [gl.FRAGMENT_SHADER, f]]) {
    const s = gl.createShader(genre); gl.shaderSource(s, tete + source(id)); gl.compileShader(s);
    if (!gl.getShaderParameter(s, gl.COMPILE_STATUS) && !gl.isContextLost()) throw new Error(id + ' : ' + gl.getShaderInfoLog(s));
    gl.attachShader(p, s);
  }
  attributs.forEach((a, i) => gl.bindAttribLocation(p, i, a));
  gl.linkProgram(p);
  if (!gl.getProgramParameter(p, gl.LINK_STATUS) && !gl.isContextLost()) throw new Error(v + ' ' + f + ' : ' + gl.getProgramInfoLog(p));
  const u = {}; for (const n of noms.split(' ')) u[n] = gl.getUniformLocation(p, n);
  return { p, u };
}

class Peintre {
  constructor(images) {
    const P = this.P = {}, pr = (n, v, f, a, u) => { P[n] = programme(v, f, a, u); };
    pr('pose', 'logo.vert', 'pose.frag', ['p'], 'r decor');
    pr('ciel', 'ciel.vert', 'ciel.frag', ['s'], 'r incl t m vue mot tait');
    pr('message', 'message.vert', 'ciel.frag', ['c', 's'], 'r incl t tm vue');
    pr('lueur', 'lueur.vert', 'lueur.frag', ['p'], 'r incl tm vue mots');
    pr('ruban', 'ruban.vert', 'ruban.frag', ['q', 'g'], 'r');
    pr('poudre', 'poudre.vert', 'poudre.frag', ['q', 'g'], 'r');
    pr('logo', 'logo.vert', 'logo.frag', ['p'], 'r t rot hp a l p f ond m anneau centre relief zones nom onde hist');
    pr('grains', 'points.vert', 'points.frag', ['s'], 'r t fl a l p');
    pr('halo', 'halo.vert', 'halo.frag', ['q', 'g'], 'r t rot a l p m v0 v1 v2');
    pr('appel', 'carre.vert', 'appel.frag', ['p'], 'r place angle t ad jour');
    pr('apparition', 'carre.vert', 'apparition.frag', ['p'], 'r place angle t vie genre fin');
    pr('poisson', 'carre.vert', 'poisson.frag', ['p'], 'r place angle t nage force teinte sens vagues poisson');
    pr('nageur', 'carre.vert', 'nageur.frag', ['p'], 'r place angle t nage force genre sens vagues dessin');
    pr('baleine', 'baleine.vert', 'baleine.frag', ['q', 'g'], 'r t eau force m ombre miroir sens dore ciel baleine relief vagues');
    pr('gouttes', 'gouttes.vert', 'gouttes.frag', ['q', 'g'], 'r');
    pr('poussiere', 'poussiere.vert', 'poussiere.frag', ['s'], 'r incl lieu t m vue');
    pr('ardoise', 'ardoise.vert', 'ardoise.frag', ['q', 'g', 'h'], 'r t m cor email noms');
    pr('lueurnom', 'carre.vert', 'lueur_nom.frag', ['p'], 'r place angle t force cor');
    pr('nom', 'carre.vert', 'nom.frag', ['p'], 'r place angle cor cel force taille noms');
    pr('texte', 'carre.vert', 'texte.frag', ['p'], 'r place angle force texte');
    pr('image', 'carre.vert', 'image.frag', ['p'], 'r place angle t force bouge fond bas dessin vagues');
    pr('lanterne', 'carre.vert', 'lanterne.frag', ['p'], 'r place angle t force h dessin');
    pr('colombe', 'colombe.vert', 'colombe.frag', ['q', 'g'], 'r teinte dessin');

    const T = this.T = {};
    for (const [n, im] of Object.entries(images)) T[n] = this.texture(im, n === 'vagues', n === 'noms' ? gl.LUMINANCE : gl.RGBA);
    T.hist = this.texture(null); gl.texImage2D(gl.TEXTURE_2D, 0, gl.LUMINANCE, 64, 1, 0, gl.LUMINANCE, gl.UNSIGNED_BYTE, new Uint8Array(64));
    T.toile = this.texture(null); this.cadre = gl.createFramebuffer(); this.dl = this.dh = 0; this.decorA = -1;

    this.triangle = this.tampon([-1, -1, 3, -1, -1, 3]); this.carre = this.tampon([0, 0, 1, 0, 0, 1, 1, 1]);
    const au = n => Float32Array.from({ length: n * 4 }, hasard), et = au(1100); et[0] = -1;
    this.grains = this.tampon(au(650)); this.etoiles = this.tampon(et); this.poussiere = this.tampon(au(300));
    this.lettres = this.tampon(MESSAGE); this.nbLettres = MESSAGE.length / 4; this.hasards = this.tampon(au(this.nbLettres));
    this.vif = gl.createBuffer(); this.points = new Float32Array(7000 * 6); this.reflets = new Float32Array(8);
    this.halo(); this.page = document.createElement('canvas'); this.page.width = 1024; this.page.height = 256; T.texte = this.texture(this.page); this.ecrit = '';
    gl.enableVertexAttribArray(0); gl.pixelStorei(gl.UNPACK_ALIGNMENT, 1);
    if (gl.getError() !== gl.NO_ERROR) throw new Error('préparation');
  }
  // un modèle : ses images et ses dessins à lui
  installer(m, images) {
    this.m = m; const T = this.T, P = this.P, tete = entete(m), pr = (n, v, f, a, u) => { if (P[n]) gl.deleteProgram(P[n].p); P[n] = programme(v, f, a, u, tete); };
    for (const k of this.siennes || []) gl.deleteTexture(T[k]);
    this.siennes = Object.keys(images); for (const k of this.siennes) T[k] = this.texture(images[k]);
    pr('decor', 'logo.vert', 'decor.frag', ['p'], 'r t a l p m ond incl c1 c2 aube jour or_ mot lieu bal bald balf fond details vagues mecque lampes lune');
    pr('pelerin', 'pelerin.vert', 'pelerin.frag', ['q', 'g'], 'r incl lieu m jour foule priere lampes');
    pr('kiosque', 'kiosque.vert', 'kiosque.frag', ['p'], 'r incl lieu t m jour cote kiosque vagues');
    pr('balcon', 'muezzin.vert', 'balcon.frag', ['p'], 'r incl place t m jour la bas balcon vagues');
    pr('muezzin', 'muezzin.vert', 'muezzin.frag', ['p'], 'r incl place t m jour la tete homme');
    this.decorA = -1;
  }
  // la prononciation et le sens d'un Nom (ou des deux Noms d'une paire), écrits une fois dans une image
  ecrire(n, n2, court) {
    const cle = n + '/' + n2 + court; if (this.ecrit === cle) return; this.ecrit = cle; const c = this.page.getContext('2d'); c.clearRect(0, 0, 1024, 256); c.textAlign = 'center'; c.textBaseline = 'middle';
    const ligne = (s, x, y, t, col, g, max) => { const po = q => { c.font = g + ' ' + q + 'px "Reem Kufi Nour", "Reem Kufi", system-ui, sans-serif'; }; if ('wordSpacing' in c) c.wordSpacing = Math.round(t * 0.10) + 'px'; po(t); const w = c.measureText(s).width; if (w > max) po(Math.floor(t * max / w)); c.shadowColor = 'rgba(0,10,16,.95)'; c.shadowBlur = 16; c.fillStyle = col; c.fillText(s, x, y); c.fillText(s, x, y); };
    if (n2 === undefined) { const [dit, sens] = NOMS[n]; ligne(dit, 512, 62, 92, '#ffd98f', 500, 980); if (sens !== dit) ligne(sens, 512, 152, 62, '#fff4dc', 400, 980); if (!court) ligne((n + 1) + ' / 99', 512, sens !== dit ? 222 : 150, 40, '#e8c98a', 400, 980); }
    else [[n, 773], [n2, 251]].forEach(([k, x]) => { const [dit, sens] = NOMS[k]; ligne(dit, x, 66, 66, '#ffd98f', 500, 490); ligne(sens, x, 132, 44, '#fff4dc', 400, 490); ligne((k + 1) + ' / 99', x, 186, 32, '#e8c98a', 400, 490); });
    c.shadowBlur = 0; gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D, this.T.texte); gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, true); gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, this.page);
  }
  texture(im, repete, forme = gl.RGBA) {
    const x = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D, x);
    const b = repete ? gl.REPEAT : gl.CLAMP_TO_EDGE;
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, b); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, b);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, repete ? gl.LINEAR_MIPMAP_LINEAR : gl.LINEAR);
    if (im) {
      gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, true); gl.pixelStorei(gl.UNPACK_COLORSPACE_CONVERSION_WEBGL, gl.NONE);
      gl.texImage2D(gl.TEXTURE_2D, 0, forme, forme, gl.UNSIGNED_BYTE, im);
      if (repete) gl.generateMipmap(gl.TEXTURE_2D);
    }
    return x;
  }
  tampon(f) { const b = gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER, b); gl.bufferData(gl.ARRAY_BUFFER, f instanceof Float32Array ? f : new Float32Array(f), gl.STATIC_DRAW); return b; }
  // les rubans du halo : dix familles de fils, leurs voiles, et les petites comètes du dedans
  halo() {
    const v = [], pas = 168, bande = (f, fil, genre, n) => {
      for (let i = 0; i <= n; i++) for (const c of [-1, 1]) { const s = [i / n, c, f, fil, genre]; if (i === 0 && c < 0 && v.length) { v.push(...v.slice(-5), ...s); } v.push(...s); }
    };
    for (let f = 0; f < 9; f++) bande(f, 0.5, 1, pas);
    for (let f = 0; f < 9; f++) for (let j = 0; j < 6; j++) bande(f, j / 5, 0, pas);
    for (let f = 0; f < 4; f++) bande(f, 0, 2, 40);
    this.rubans = this.tampon(v); this.nbRubans = v.length / 5;
  }
  lier(noms) { noms.forEach((n, i) => { gl.activeTexture(gl.TEXTURE0 + i); gl.bindTexture(gl.TEXTURE_2D, this.T[n]); }); }
  avec(n, valeurs, textures = []) {                   // un programme, ses réglages et ses images
    const { p, u } = this.P[n]; gl.useProgram(p); this.lier(textures.map(x => x[1])); textures.forEach((x, i) => gl.uniform1i(u[x[0]], i));
    for (const [k, x] of Object.entries(valeurs)) { if (typeof x === 'number') gl.uniform1f(u[k], x); else gl['uniform' + x.length + 'fv'](u[k], x); }
    return u;
  }
  plein() { gl.bindBuffer(gl.ARRAY_BUFFER, this.triangle); gl.vertexAttribPointer(0, 2, gl.FLOAT, false, 0, 0); gl.drawArrays(gl.TRIANGLES, 0, 3); }
  carreau() { gl.bindBuffer(gl.ARRAY_BUFFER, this.carre); gl.vertexAttribPointer(0, 2, gl.FLOAT, false, 0, 0); gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4); }
  semis(b, n) { gl.bindBuffer(gl.ARRAY_BUFFER, b); gl.vertexAttribPointer(0, 4, gl.FLOAT, false, 0, 0); gl.drawArrays(gl.POINTS, 0, n); }
  mouvant(donnees, n, champs, genre) {               // des points qui changent à chaque image : 4 champs, puis le reste
    gl.bindBuffer(gl.ARRAY_BUFFER, this.vif); gl.bufferData(gl.ARRAY_BUFFER, donnees.subarray(0, n * champs), gl.STREAM_DRAW);
    gl.vertexAttribPointer(0, 4, gl.FLOAT, false, champs * 4, 0); gl.enableVertexAttribArray(1); gl.vertexAttribPointer(1, champs - 4, gl.FLOAT, false, champs * 4, 16);
    gl.drawArrays(genre, 0, n); gl.disableVertexAttribArray(1);
  }
  lumiere() { gl.blendFuncSeparate(gl.ONE, gl.ONE, gl.ZERO, gl.ONE); }
  couvrir() { gl.blendFuncSeparate(gl.ONE, gl.ONE_MINUS_SRC_ALPHA, gl.ZERO, gl.ONE); }

  image(M) {                                         // M : tout ce qui vit
    const { etat: s, scene: c, L, modele: m } = M, l = toile.width, h = toile.height, r = [l, h], incl = [c.inclX, c.inclY], vue = c.etoiles(), E = M.eau.cercles, E1 = E[1 - M.eau.tour], E2 = E[M.eau.tour];
    const lieu = [L.yk, L.ks, L.hy, M.muezzin.la], voix = { a: s.voix, l: s.ecoute, p: s.parole, m: s.moyenne };
    // 1. le ciel, La Mecque et la mer : dans une image à part, 30 fois par seconde suffisent
    const k = l > 1080 ? 1080 / l : 0.85, dl = Math.round(l * k), dh = Math.round(h * k);
    if (dl !== this.dl || dh !== this.dh) {
      this.dl = dl; this.dh = dh; this.decorA = -1; gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D, this.T.toile);
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, dl, dh, 0, gl.RGBA, gl.UNSIGNED_BYTE, null);
      gl.bindFramebuffer(gl.FRAMEBUFFER, this.cadre); gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, this.T.toile, 0);
    }
    if (this.decorA < 0 || c.t - this.decorA > 0.028 || c.aube() < 1) {
      this.decorA = c.t; c.reflets(this.reflets, L.e);
      gl.bindFramebuffer(gl.FRAMEBUFFER, this.cadre); gl.viewport(0, 0, dl, dh); gl.disable(gl.BLEND);
      this.avec('decor', { r: [dl, dh], t: c.t, ...voix, ond: s.syllabes, incl, c1: this.reflets.subarray(0, 4), c2: this.reflets.subarray(4, 8), aube: c.aube(), jour: c.jour, or_: c.pluie(), mot: c.mot(),
        lieu, bal: [E1.x, E2.x, E1.age, E2.age], bald: [E1.d, E2.d], balf: [E1.f, E2.f] }, [['fond', 'fond'], ['details', 'details'], ['vagues', 'vagues'], ['mecque', 'mecque'], ['lampes', 'lampes']].concat(m.n === 2 ? [['lune', 'lune']] : []));
      this.plein();
    }
    gl.bindFramebuffer(gl.FRAMEBUFFER, null); gl.viewport(0, 0, l, h); gl.disable(gl.BLEND);
    this.avec('pose', { r }, [['decor', 'toile']]); this.plein();
    gl.enable(gl.BLEND);
    // 2. le ciel : étoiles, apparitions, mots, comètes qui passent derrière Nour
    this.lumiere();
    if (vue > 0) {
      this.avec('ciel', { r, incl, t: c.t, m: s.moyenne, vue, mot: c.mot(), tait: M.ardoises.tait }); this.semis(this.etoiles, 1100);
      const haut = 0.45 * L.e - 0.47;
      for (const a of M.apparitions.liste) {
        const y = a.y < 0.8 ? a.y * haut + 0.015 : a.y * haut + 0.05, dr = 0.010 * Math.sin(c.t * 0.13 + a.h * 9);
        this.avec('apparition', { r, place: [a.x + dr + c.inclX * 0.02, y + dr * 0.6 + c.inclY * 0.01, a.c, a.c], angle: a.genre < 1 ? -0.35 : 0, t: c.t, vie: a.vie, genre: a.genre, fin: 1.1 / (a.c * l) }); this.carreau();
      }
      if (c.message >= 0) { this.avec('lueur', { r, incl, tm: c.message, vue }, [['mots', 'mots']]); this.carreau(); }
      this.cometes(c, false, L.e);
    }
    // 3. le tawaf (ou la prière), le balcon du fond, les colombes
    const jour = c.aube() < 1 ? doux(0.55, 1, c.aube()) : 1;
    if (jour > 0) {
      this.couvrir();
      let n = M.tawaf.points(L, incl);
      this.avec('pelerin', { r, incl, lieu, m: s.moyenne, jour }, [['foule', 'foule'], ['priere', 'priere'], ['lampes', 'lampes']]); this.mouvant(M.tawaf.table, n, 8, gl.POINTS);
      if (m.kiosque >= 0) { this.avec('kiosque', { r, incl, lieu, t: c.t, m: s.moyenne, jour, cote: m.kiosque }, [['kiosque', 'kiosque'], ['vagues', 'vagues']]); this.carreau(); }
      n = M.colombes.points(L); if (n) { this.avec('colombe', { r, teinte: m.blanc }, [['dessin', 'colombe']]); this.mouvant(M.colombes.table, n, 6, gl.TRIANGLES); }
      // 4. la mer : le voilier, les poissons de lumière, ceux qui passent, ceux qui sautent, l'eau
      if (M.voilier.t < 60) { const k = M.voilier.t / 60, x = M.voilier.s > 0 ? -0.12 + 1.24 * k : 1.12 - 1.24 * k, y = L.hy * L.e + L.mer * 0.135 + 0.0016 * Math.sin(c.t * 1.1), w = 0.060 * L.ks; this.avec('image', { r, place: [x, y - w * 0.80, w * M.voilier.s, w], angle: 0.03 * Math.sin(c.t * 0.9), t: c.t, force: jour, bouge: 0, fond: m.BL, bas: 2 }, [['dessin', 'voilier'], ['vagues', 'vagues']]); this.carreau(); }
      for (const f of M.poissons.grands) {
        const pr = 0.40 + 0.75 * f.y, t2 = 0.062 * pr * f.taille, y = L.hy * L.e + L.mer * f.y, force = doux(0.06, 0.24, f.y) * doux(1.06, 0.9, f.y) * doux(-0.16, 0.02, f.x) * doux(1.16, 0.98, f.x) * (0.80 + 0.35 * s.moyenne) * jour;
        if (force < 0.01) continue;
        this.avec('poisson', { r, place: [f.x, y, t2 * 1.25, t2 * 0.50], angle: f.a * 0.6, t: c.t, nage: f.nage, force, teinte: f.teinte, sens: f.s }, [['vagues', 'vagues'], ['poisson', 'poisson']]); this.carreau();
      }
      for (const f of M.nageurs.liste) {
        const pr = 0.55 + 0.60 * f.y, w = f.taille * pr, y = L.hy * L.e + L.mer * f.y; if (f.x < -0.35 || f.x > 1.35) continue;
        this.avec('nageur', { r, place: [f.x, y, w, w * 0.70], angle: f.a, t: c.t, nage: f.nage, force: jour * doux(-0.30, -0.02, f.x) * doux(1.30, 1.02, f.x), genre: M.nageurs.genre === 'raie' ? 1 : 0, sens: f.s }, [['vagues', 'vagues'], ['dessin', M.nageurs.genre]]); this.carreau();
      }
      this.lumiere();
      let q = M.poissons.lueurs(this.points, 0, L, c.t); this.avec('gouttes', { r }); this.mouvant(this.points, q / 6, 6, gl.POINTS);
      for (const b of M.sauteurs) if (b.vivante && b.M) this.sauteur(M, b, r, c.t, jour);
      q = 0;
      for (const g of M.eau.gouttes) {
        const f = g.force * Math.min(1, g.age * 12) * Math.min(1, (g.vie - g.age) * 2.2) * jour;
        if (g.genre === 1) { this.points.set([g.x, g.y, g.taille * (1 + g.age * 1.3), f, 1, g.teinte], q); q += 6; }
        else if (g.genre === 2) { this.points.set([g.x, g.y, g.taille * 1.7, f * (0.55 + 0.45 * Math.sin(g.age * 21 + g.teinte * 50)), 2, g.teinte], q); q += 6; }
        else for (let k = 0; k < 4; k++) { this.points.set([g.x - g.vx * 0.013 * k, g.y - g.vy * 0.013 * k, g.taille * (1.25 - 0.22 * k), f * (0.95 - 0.21 * k), 0, g.teinte], q); q += 6; }      // elle file : une petite traînée
      }
      if (q) { this.lumiere(); this.avec('gouttes', { r }); this.mouvant(this.points, q / 6, 6, gl.POINTS); }
      // 4 bis. au premier plan : le muezzin sur son balcon
      this.couvrir();
      for (const o of m.cadre || []) { const w = o.w * L.ks, X = o.x < 0.5 ? o.x * L.ks : 1 - (1 - o.x) * L.ks; this.avec('image', { r, place: [X, L.yk + o.y * L.ks, w * (o.miroir ? -1 : 1), o.h * L.ks], angle: 0, t: c.t, force: jour, bouge: o.bouge || 0, fond: m.BL, bas: o.bas || 2 }, [['dessin', o.image], ['vagues', 'vagues']]); this.carreau(); }
      this.avec('balcon', { r, incl, place: L.balcon, t: c.t, m: s.moyenne, jour, la: M.muezzin.la, bas: L.brume }, [['balcon', 'balcon'], ['vagues', 'vagues']]); this.carreau();
      if (M.muezzin.la > 0) {
        this.avec('muezzin', { r, incl, place: L.homme, t: c.t, m: s.moyenne, jour, la: M.muezzin.la, tete: M.muezzin.tete }, [['homme', 'homme']]); this.carreau();
        this.lumiere(); this.avec('appel', { r, place: [L.homme[0] + L.homme[2] / 2, L.homme[1] + L.homme[3] * 0.18, 0.42, 0.42], angle: 0, t: c.t, ad: M.muezzin.la * (M.muezzin.present ? 1 : 0.4), jour }); this.carreau();
      }
      this.couvrir();
      for (const f of M.lanternes.liste) { const w = 0.030 + 0.050 * f.p * f.p; this.avec('lanterne', { r, place: [f.x, f.y, w, w * 1.5], angle: 0.10 * Math.sin(f.age * 0.9 + f.h * 9), t: c.t + f.h * 50, force: jour * doux(0, 3, f.age) * doux(-0.12, 0.10, f.y) * (1 - 0.86 * doux(0.50, 0.42, Math.hypot(f.x - 0.5, f.y - 0.45 * L.e))), h: f.h }, [['dessin', 'lanterne']]); this.carreau(); }
    }
    // 5. le logo : exactement celui de l'appli
    this.couvrir();
    gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D, this.T.hist); gl.texSubImage2D(gl.TEXTURE_2D, 0, 0, 0, 64, 1, gl.LUMINANCE, gl.UNSIGNED_BYTE, s.histoire);
    this.avec('logo', { r, t: s.t, rot: s.angle, hp: s.phase, ...voix, f: s.fusion, ond: s.syllabes }, ['anneau', 'centre', 'relief', 'zones', 'nom', 'onde', 'hist'].map(n => [n, n])); this.plein();
    gl.blendFuncSeparate(gl.ONE, gl.ONE_MINUS_SRC_COLOR, gl.ZERO, gl.ONE);      // les rubans s'ajoutent sans jamais brûler
    const H = Array.from({ length: 12 }, (_, i) => s.histoire[Math.min(63, Math.round(i * 4.2))] / 255);
    this.avec('halo', { r, t: s.t, rot: s.angle, ...voix, v0: H.slice(0, 4), v1: H.slice(4, 8), v2: H.slice(8, 12) });
    gl.bindBuffer(gl.ARRAY_BUFFER, this.rubans); gl.vertexAttribPointer(0, 4, gl.FLOAT, false, 20, 0); gl.enableVertexAttribArray(1); gl.vertexAttribPointer(1, 1, gl.FLOAT, false, 20, 16);
    gl.drawArrays(gl.TRIANGLE_STRIP, 0, this.nbRubans); gl.disableVertexAttribArray(1);
    this.lumiere();
    this.avec('grains', { r, t: s.t, fl: s.courant, a: s.voix, l: s.ecoute, p: s.parole }); this.semis(this.grains, 650);
    // 5 bis. les ardoises et les 99 Noms
    if (vue > 0) {
      const A = M.ardoises, or1 = m.or;
      for (const G of A.grands) if (G.o > 0) { this.avec('lueurnom', { r, place: [G.x, G.y, G.z * 2.5, G.z * 2.5], angle: 0, t: c.t, force: G.o * vue, cor: or1 }); this.carreau(); }
      const n = A.points(); this.couvrir(); this.avec('ardoise', { r, t: c.t, m: s.moyenne, cor: or1, email: m.email }, [['noms', 'noms']]);
      gl.bindBuffer(gl.ARRAY_BUFFER, this.vif); gl.bufferData(gl.ARRAY_BUFFER, A.table.subarray(0, n * 10), gl.STREAM_DRAW);
      gl.vertexAttribPointer(0, 4, gl.FLOAT, false, 40, 0); gl.enableVertexAttribArray(1); gl.vertexAttribPointer(1, 4, gl.FLOAT, false, 40, 16); gl.enableVertexAttribArray(2); gl.vertexAttribPointer(2, 2, gl.FLOAT, false, 40, 32);
      gl.drawArrays(gl.TRIANGLES, 0, n); gl.disableVertexAttribArray(1); gl.disableVertexAttribArray(2);
      const T = A.texte;                              // sous le grand Nom, ou au milieu du ciel pour le chapelet
      if (T && T.o > 0.01) {
        this.ecrire(T.nom, T.nom2, T.court); if (T.seul) { this.avec('nom', { r, place: [0.5, T.y - T.h * 0.62, T.h * 0.80, T.h * 0.80], angle: 0, cor: or1, cel: [T.nom % 10, Math.floor(T.nom / 10)], force: T.o * vue, taille: T.h * 1.6 * l }, [['noms', 'noms']]); this.carreau(); }
        this.avec('texte', { r, place: [0.5, T.y + (T.seul ? T.h * 0.42 : 0), T.w, T.w * 0.25], angle: 0, force: T.o * vue }, [['texte', 'texte']]); this.carreau();
      }
      this.lumiere();
    }
    // 6. devant tout : poussière d'or, message, comètes qui tournent autour de Nour
    if (vue > 0) {
      this.avec('poussiere', { r, incl, lieu, t: c.t, m: s.moyenne, vue }); this.semis(this.poussiere, 300);
      this.avec('message', { r, incl, t: c.t, tm: c.message >= 0 ? c.message : -9, vue });
      gl.enableVertexAttribArray(1); gl.bindBuffer(gl.ARRAY_BUFFER, this.hasards); gl.vertexAttribPointer(1, 4, gl.FLOAT, false, 0, 0); this.semis(this.lettres, this.nbLettres); gl.disableVertexAttribArray(1);
      this.cometes(c, true, L.e);
    }
  }
  cometes(c, devant, e) {
    let n = c.ruban(this.points, devant, e); if (!n) return;
    this.avec('ruban', {}); this.mouvant(this.points, n, 5, gl.TRIANGLE_STRIP);
    n = c.poudre(this.points, devant, e); this.avec('poudre', { r: [toile.width, toile.height] }); this.mouvant(this.points, n, 5, gl.POINTS);
  }
  sauteur(M, b, r, t, jour) {
    const { lon, surf } = b.M, v = this.points, s = b.sens, force = doux(-0.62, -0.30, b.tau) * doux(1.72, 1.35, b.tau) * jour, F = b.aile || { q: 0.300, z: -0.062, l: 0.36, w: 0.062, c: 0.232, r: 0.085 };
    const bande = (retourne) => {
      let n = 0;
      for (const [x, y, dx, dy, q] of b.dos) for (const z of [-0.165, 0.165]) {
        // travers : le dos est toujours en haut
        const nx = -dy * s, ny = dx * s, X = x + nx * z * lon, Y = y - ny * z * lon;
        v.set([X, retourne ? 2 * surf - Y : Y, (1.18 - q) / 1.20, (0.165 - z) / 0.48, dx, retourne ? -dy : dy], n); n += 6;
      }
      return n / 6;
    };
    const nageoire = (q0, z0, an, ech) => {                       // elle s'ouvre et bat, attachée au flanc
      const i = Math.round((q0 + 0.02) / 1.20 * DOS), [x, y, dx, dy] = b.dos[i], nx = -dy * s, ny = dx * s, X = x + nx * z0 * lon, Y = -(y - ny * z0 * lon);
      const c = Math.cos(an), k = Math.sin(an), fx = -c * dx - k * nx, fy = -c * dy - k * ny, wx = k * dx - c * nx, wy = k * dy - c * ny;
      let n = 0;
      for (const u of [0, 0.25, 0.5, 0.75, 1]) for (const w of [-1, 1]) {
        const lg = (u * F.l - 0.015) * lon * ech, la = w * F.w * lon * ech, pl = -0.05 * u * u * lon;                 // elle plie un peu
        v.set([X + fx * lg + wx * (la + pl), -(Y + fy * lg + wy * (la + pl)), (1.18 - F.r - u * F.l) / 1.20, (0.165 + F.c - w * F.w) / 0.48, -fx, -fy], n); n += 6;
      }
      return n / 6;
    };
    const base = { r, t, eau: surf, m: M.etat.moyenne, sens: s, dore: M.modele.O, ciel: M.modele.T }, im = [['baleine', b.image], ['relief', 'relief_' + b.image], ['vagues', 'vagues']];
    const bat = 0.5 + 0.5 * Math.sin(b.tau * 5.2 - 0.6);
    this.couvrir();
    let n = bande(true); this.avec('baleine', { ...base, force, ombre: 0, miroir: 1 }, im); this.mouvant(v, n, 6, gl.TRIANGLE_STRIP);
    n = nageoire(F.q, F.z + 0.032, 0.75 + 0.75 * bat, 0.92); this.avec('baleine', { ...base, sens: -s, force, ombre: 1, miroir: 0 }, im); this.mouvant(v, n, 6, gl.TRIANGLE_STRIP);
    n = bande(false); this.avec('baleine', { ...base, force, ombre: 0, miroir: 0 }, im); this.mouvant(v, n, 6, gl.TRIANGLE_STRIP);
    n = nageoire(F.q, F.z, 0.55 + 0.95 * bat, 1.0); this.avec('baleine', { ...base, sens: -s, force, ombre: 0, miroir: 0 }, im); this.mouvant(v, n, 6, gl.TRIANGLE_STRIP);
  }
}
