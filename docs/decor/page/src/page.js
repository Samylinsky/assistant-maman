// ------------------------------------------------------------------ la voix : jamais de son sans toucher le bouton
const FORCE = '00000000122340617899999896938780807344999999979988606587808793858770535959566359727478737670757180755959606268808280715420162324173529213988926887858684878788796155434044404842524645454159587471867139423232252215110929434232583471524351412325232625211813100908060606050500000000000000000000000000000000000000000000000000000000000528393261727689929070605355566055514852514947454099999999967143334555707276805526162323232428212827213526182546505961586666545355525750473222211932566465606557604726242118160908060605063242314738422814111110070605093921141516151412100807080700000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000002943507067949171797758665041312928333737303936393538242721181532302230101015141107060504000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000030203619172687937189949389838183886865535956578398997865556058576460554037434143354037443732445043313024182311195547614132364040434739404040404039383835333438332823191813150605000000000000000000000000000000000000000000000000000000000000000000000000000000';      // la force de cette voix, cent fois par seconde : le halo bouge même si le son est coupé
const Voix = {
  force: Float32Array.from(FORCE.match(/../g), x => x / 99), son: null, horloge: 0, ctx: null, source: null, debut: 0, joue: false,
  async preparer() {
    if (this.son) return;
    this.ctx = new (window.AudioContext || window.webkitAudioContext)();
    const o = await (await fetch('voix.mp3')).arrayBuffer();
    this.son = await new Promise((ok, non) => this.ctx.decodeAudioData(o, ok, non));
    // la force de la voix, cent fois par seconde, comme dans l'appli
    const d = this.son.getChannelData(0), c = Math.round(this.son.sampleRate / 100), n = Math.floor(d.length / c), f = new Float32Array(n); let crete = 2500;
    for (let i = 0; i < n; i++) { let s = 0; for (let j = 0; j < c; j++) { const v = d[i * c + j] * 32768; s += v * v; } const q = Math.sqrt(s / c); if (q > 90) crete = Math.max(2500, q, crete * 0.9985); f[i] = q < 90 ? 0 : Math.min(1, Math.pow(q / crete, 0.65)); }
    this.force = f;
  },
  muette() { this.arreter(); this.horloge = performance.now(); this.joue = true; },
  async jouer() {
    this.horloge = 0; await this.preparer(); await this.ctx.resume(); this.arreter();
    const s = this.source = this.ctx.createBufferSource(); s.buffer = this.son; s.connect(this.ctx.destination);
    s.onended = () => { if (this.source === s) { this.joue = false; boutonVoix(); } };
    this.debut = this.ctx.currentTime + 0.05; s.start(this.debut); this.joue = true;
  },
  arreter() { if (this.source) { try { this.source.stop(); } catch (e) { /* déjà finie */ } } this.source = null; this.joue = false; },
  niveau() {
    if (!this.joue) return 0;
    if (this.horloge) { const i = Math.floor((performance.now() - this.horloge) / 10); if (i >= this.force.length) { this.joue = false; boutonVoix(); } return this.force[i] || 0; }
    const t = this.ctx.currentTime - this.debut - (this.ctx.outputLatency || 0); return t < 0 ? 0 : this.force[Math.floor(t * 100)] || 0;
  }
};

// ------------------------------------------------------------------ le monde et ses images
const COMMUNS = { anneau: 'anneau.jpg', centre: 'centre.jpg', relief: 'relief.png', zones: 'zones.png', nom: 'nom.png', onde: 'onde.jpg', details: 'details.png', vagues: 'vagues.png', mots: 'mots.png', noms: 'noms.webp', poisson: 'poisson.png', voilier: 'voilier.webp', kiosque: 'kiosque.webp', lanterne: 'lanterne.webp', colombe: 'colombe.webp' };
const LEURS = { baleine: ['baleine', 'relief_baleine'], dauphin: ['dauphin', 'relief_dauphin'], tortue: ['tortue'], raie: ['raie'], lune: ['lune'], palmier: ['palmier'] };
const fichiers = m => { const f = { fond: `fond${m.n}.jpg`, mecque: `mecque${m.n}.webp`, lampes: `lampes${m.n}.png`, foule: `foule${m.n}.webp`, priere: `priere${m.n}.webp`, balcon: `balcon${m.n}.webp`, homme: `homme${m.n}.webp` }; for (const k of m.images) for (const n of LEURS[k]) f[n] = n + '.webp'; return f; };
const M = { message: false, etat: new LogoEtat(), scene: new LogoScene(), apparitions: new Apparitions(), ardoises: new Ardoises(), poissons: new Poissons(), voilier: new Voilier(), modele: null, L: null, niveau: null };
let peintre = null, finesse = 1080, marche = false, avant = 0, choisi = 0, forme = 2.1;
const PLONGEONS = { baleine: { image: 'baleine' }, petit: { image: 'baleine', ech: 0.46, dx: -0.10, prof: 0.80, duree: 2.1, eau: 0.5, haut: 0.36 }, dauphin: { image: 'dauphin', lon: 0.42, min: 0.12, max: 0.185, haut: 0.36, prof: 0.62, duree: 1.75, large: 2.0, eau: 0.42, aile: { q: 0.330, z: -0.030, l: 0.175, w: 0.050, c: 0.232, r: 0.085 } } };
function habiter(m) {                                // tout ce qui vit dans ce modèle
  M.modele = m; M.tawaf = new Tawaf(m); M.eau = new Eau(); M.muezzin = new Muezzin(); M.colombes = new Colombes(); M.lanternes = new Lanternes(); M.nageurs = new Nageur(m.images.includes('raie') ? 'raie' : 'tortue'); M.directeur = new Directeur(m);
  M.sauteurs = m.images.includes('dauphin') ? [0, 1, 2].map(i => new Sauteur({ ...PLONGEONS.dauphin, dx: [0.10, -0.06, 0.02][i], prof: [0.58, 0.74, 0.66][i], ech: [1, 0.92, 0.80][i] })) : m.images.includes('baleine') ? [new Sauteur(PLONGEONS.baleine), new Sauteur(PLONGEONS.petit)] : [];
  if (m.n === 5) M.lanternes.lancer();
}

function avancer(dt) {
  const { etat, scene, L, tawaf, ardoises: A } = M, prie = () => tawaf.mode === 'rangs' || tawaf.mode === 'priere';
  etat.avancer(dt, M.niveau === null ? Voix.niveau() : M.niveau, false);
  if (A.acte) scene.attenteMessage = Math.max(scene.attenteMessage, 4); else if (M.message && scene.aube() >= 1) { M.message = false; scene.message = 0; }
  scene.avancer(dt, etat.repos, L.e);
  tawaf.avancer(dt); M.poissons.avancer(dt, scene.t); M.muezzin.avancer(dt, tawaf); M.nageurs.avancer(dt, scene.t); M.colombes.avancer(dt); M.lanternes.avancer(dt, L); M.voilier.avancer(dt);
  const silence = etat.repos > 2 && scene.aube() >= 1; A.centre = 0.45 * L.e; A.efface += ((scene.message > 0.5 && scene.message < MESSAGE_S - 2 ? 1 : 0) - A.efface) * (1 - Math.exp(-dt * 1.6)); A.avancer(dt, L.haut, silence && scene.message < 0 && !M.message);
  M.apparitions.avancer(dt, scene.message >= 0 || !!A.acte || scene.aube() < 1);
  for (const s of M.sauteurs) s.avancer(dt, L, M.eau); M.eau.avancer(dt); M.directeur.avancer(dt, M, silence);
}
function mesurer() {
  const b = $('scene').getBoundingClientRect(), l = Math.max(2, Math.round(Math.min(b.width * (window.devicePixelRatio || 1), finesse))), h = Math.max(2, Math.round(l * b.height / Math.max(1, b.width)));
  if (toile.width !== l || toile.height !== h) { toile.width = l; toile.height = h; }
  forme = h / l; M.L = lieux(forme, M.modele);
}

// ------------------------------------------------------------------ chaque image ; si le téléphone peine, le dessin s'allège tout seul
let vitesse = '', compte = 0, depuis = 0, moyenne = 0, lents = 0, essaye = null, regle = false, vues = 0;
function boucle(ms) {
  if (!marche) return;
  requestAnimationFrame(boucle);
  const dt = Math.min(0.1, (ms - avant) / 1000 || 0.016); avant = ms;
  mesurer(); avancer(dt); peintre.image(M); boutonNoms();
  compte++; if (!depuis) { depuis = ms; compte = 0; }
  if (ms - depuis > 1500) {
    moyenne = Math.round(compte * 1000 / (ms - depuis)); compte = 0; depuis = ms;
    if (essaye) {                                    // le dessin vient d'être allégé : si ça n'a rien changé, on remet la belle image
      if (++lents >= 2) { if (moyenne < essaye.images * 1.12) { finesse = essaye.finesse; regle = true; } essaye = null; lents = 0; }
    } else if (!regle) {
      lents = moyenne < 44 ? lents + 1 : 0;
      if (lents >= 2 && finesse > 560) { essaye = { images: moyenne, finesse }; finesse = Math.max(540, Math.round(finesse * 0.80)); lents = 0; }
    }
    if (++vues > 6) { vitesse = moyenne + ' images/s'; ligne(); }
  }
}

// ------------------------------------------------------------------ les boutons : ils s'effacent, un toucher les ramène
let cacher = 0;
const montrer = (s = 7) => { $('commandes').classList.remove('cache'); clearTimeout(cacher); cacher = setTimeout(cacherTout, s * 1000); };
const cacherTout = () => { $('commandes').classList.add('cache'); setTimeout(() => { $('aide').hidden = true; }, 600); };
const boutonVoix = () => { $('b-voix').lastElementChild.textContent = Voix.joue ? 'Arrêter' : 'Voix'; $('b-voix').classList.toggle('oui', Voix.joue); };
$('b-voix').onclick = async () => { montrer(); if (Voix.joue) { Voix.arreter(); boutonVoix(); return; } try { await Voix.jouer(); } catch (e) { Voix.muette(); } boutonVoix(); };
let taire = 0; const dire = (s, d = 3.8) => { $('dire').textContent = s; $('dire').classList.add('la'); clearTimeout(taire); taire = setTimeout(() => $('dire').classList.remove('la'), d * 1000); };
// « Surprise » : la prochaine chose à voir, tout de suite ; un petit mot dit où regarder
const REGARDE = { baleine: 'Regarde la mer : la baleine', maman: 'Regarde la mer : la baleine et son petit', dauphins: 'Regarde la mer : les dauphins', tortues: 'Regarde la mer : les tortues', raies: 'Regarde la mer : les raies', colombes: 'Regarde autour de la Kaaba : les colombes', lanternes: 'Regarde : les lanternes montent', voilier: "Regarde au loin, sur l'eau : une barque", etoiles: "Regarde le ciel : une pluie d'étoiles" };
let coup = 0;
$('b-surprise').onclick = () => {
  cacherTout(); const A = M.ardoises, c = coup++;
  if (c % 2 === 0 && !A.acte && M.scene.message < 0) { A.jouer(['tableau', 'chapelet', 'arche', 'rosace', 'mur', 'vague'][(c / 2) % 6], M.L.haut); dire('Regarde en haut : les ardoises'); return; }
  for (let i = 0; i < 8; i++) { const n = M.directeur.tirer(); if (M.directeur.lancer(n, M)) { M.directeur.mer = Math.max(M.directeur.mer, 14); dire(REGARDE[n]); return; } }
};
// « 99 Noms » : le grand tableau, puis les 99 Noms en grand, un par un ; un autre toucher arrête
const boutonNoms = () => { const r = M.ardoises.recite(); if (r === boutonNoms.r) return; boutonNoms.r = r; $('b-noms').lastElementChild.textContent = r ? 'Arrêter' : '99 Noms'; $('b-noms').classList.toggle('oui', r); };
$('b-noms').onclick = () => { montrer(4); if (M.ardoises.recite()) M.ardoises.assez(); else M.ardoises.reciter(); boutonNoms(); };
$('b-muezzin').onclick = () => {
  cacherTout(); const z = M.muezzin;
  if (z.present) dire("Il est là, il lance l'appel"); else if (M.tawaf.mode === 'tawaf') { z.appels = 0; z.venir(); dire("Le muezzin vient, puis tous prient"); } else { z.attente = 1; dire('Ils prient. Il revient juste après'); }
};
$('b-message').onclick = () => { cacherTout(); if (M.scene.message >= 0) return; M.message = true; M.ardoises.assez(); dire('Regarde le ciel…'); };            // les ardoises rentrent chez elles, puis les étoiles écrivent
$('b-avant').onclick = () => { main = true; changer(choisi - 1); }; $('b-apres').onclick = () => { main = true; changer(choisi + 1); };
let touche = null;
toile.addEventListener('pointerdown', e => { touche = { x: e.clientX, y: e.clientY, bouge: false, t: performance.now() }; });
toile.addEventListener('pointermove', e => {          // glisser le doigt : les plans se décalent, comme quand le téléphone penche
  if (!touche) return; const b = toile.getBoundingClientRect(), dx = (e.clientX - touche.x) / b.width, dy = (e.clientY - touche.y) / b.height;
  if (Math.hypot(dx, dy) > 0.03) touche.bouge = true; M.scene.visX = borne(dx * 2.4, -1, 1); M.scene.visY = borne(dy * 2.4, -1, 1);
});
const lacher = () => {
  const vite = touche && touche.bouge && Math.abs(M.scene.visX) > 0.55 && performance.now() - touche.t < 850;
  if (vite) { main = true; changer(choisi + (M.scene.visX < 0 ? 1 : -1)); }                      // un coup de doigt sur le côté : modèle suivant
  else if (touche && !touche.bouge) {
    const b = toile.getBoundingClientRect(), x = (touche.x - b.left) / b.width, y = (touche.y - b.top) / b.width;
    if (marche && y < M.L.haut && M.scene.message < 0 && M.ardoises.toucher(x, y, M.L.haut)) { /* une ardoise touchée vient montrer son Nom */ }
    else if ($('commandes').classList.contains('cache')) montrer(); else cacherTout(); }
  touche = null; M.scene.visX = M.scene.visY = 0;
};
toile.addEventListener('pointerup', lacher); toile.addEventListener('pointercancel', lacher);

// ------------------------------------------------------------------ le départ
const GARDE = new Map();                             // les images déjà reçues
const image = f => { if (!GARDE.has(f)) GARDE.set(f, new Promise((ok, non) => { const i = new Image(); i.onload = () => ok(i); i.onerror = () => { GARDE.delete(f); non(new Error(f)); }; i.src = f; })); return GARDE.get(f); };
async function charger(liste, avance) { const noms = Object.keys(liste); let n = 0; const l = await Promise.all(noms.map(async k => { const i = await image(liste[k]); avance && avance(++n / noms.length); return i; })); return Object.fromEntries(noms.map((k, i) => [k, l[i]])); }
const attente = k => { $('attente').textContent = 'La lumière se lève… ' + Math.round(k * 100) + ' %'; };
const echec = e => { marche = false; $('voile').classList.remove('la'); $('lever').classList.remove('fini'); $('attente').textContent = "Le dessin animé n'a pas pu démarrer sur cet appareil (" + String(e.message).slice(0, 120) + ').'; };
const ligne = () => { $('num').textContent = (choisi + 1) + ' / ' + MODELES.length + ' · ' + MODELES[choisi].quand + (vitesse ? ' · ' + vitesse : ''); };
const titre = () => { const m = MODELES[choisi]; $('titre').textContent = m.nom; $('sous').textContent = m.sous; ligne(); };
let enRoute = false, main = false;                   // main : la personne a choisi elle-même
setInterval(() => { const h = selonHeure(new Date().getHours()); if (marche && !main && h >= 0 && h !== choisi && !Voix.joue && !M.ardoises.recite() && $('commandes').classList.contains('cache')) changer(h, true); }, 20000);      // sinon le décor suit l'heure
async function changer(i, auto) {                          // un fondu doux, puis l'autre monde se lève
  i = (i + MODELES.length) % MODELES.length; if (enRoute || i === choisi && M.modele) return; enRoute = true; const m = MODELES[i]; if (auto) dire(m.nom, 5); else montrer(9);
  try {
    $('voile').classList.add('la'); const pret = charger(fichiers(m)); await new Promise(ok => setTimeout(ok, 620)); const im = await pret;
    choisi = i; titre(); habiter(m); mesurer(); peintre.installer(m, im); M.scene.lever = 0; M.scene.jour = 0.2; M.scene.message = -1; M.message = false; M.apparitions.liste = []; M.ardoises.acte = null; M.ardoises.file = []; M.ardoises.repos = 5; boutonNoms();
    peintre.image(M); $('voile').classList.remove('la'); for (const d of [1, -1]) charger(fichiers(MODELES[(i + d + MODELES.length) % MODELES.length])).catch(() => {});
  } catch (e) { $('voile').classList.remove('la'); $('sous').textContent = "Pas chargé. Touche encore."; }
  enRoute = false;
}
function commencer() { $('lever').classList.add('fini'); marche = true; avant = performance.now(); requestAnimationFrame(boucle); setTimeout(() => montrer(11), 2500); }
(async () => {
  try {
    if (!gl) throw new Error('pas de carte graphique');
    const h = Number((location.hash.match(/modele-(\d)/) || [])[1]); main = !!h; choisi = h ? h - 1 : Math.max(0, selonHeure(new Date().getHours()));      // au départ : le modèle qui va avec l'heure
    const m = MODELES[choisi]; if (document.fonts && document.fonts.load) for (const g of [400, 500]) document.fonts.load(g + ' 60px "Reem Kufi Nour"').catch(() => {});
    const C = Object.keys(COMMUNS).length, S = Object.keys(fichiers(m)).length; let a = 0, b = 0; const maj = () => attente((a * C + b * S) / (C + S));
    const [com, siens] = await Promise.all([charger(COMMUNS, k => { a = k; maj(); }), charger(fichiers(m), k => { b = k; maj(); })]);
    titre(); habiter(m); mesurer(); peintre = new Peintre(com); peintre.installer(m, siens);
    if (ESSAI) { $('lever').hidden = true; window.nour = { M, Voix, peintre, avancer, mesurer, MODELES, NOMS, Ardoises, regler: f => { finesse = f; }, dessiner: () => { mesurer(); peintre.decorA = -1; peintre.image(M); } }; return; }
    if (matchMedia('(prefers-reduced-motion:reduce)').matches) {      // la personne a demandé moins de mouvement : une image, et c'est elle qui lance
      M.scene.lever = LEVER_S; avancer(0.02); peintre.image(M); $('lever').classList.add('fini'); $('commandes').classList.remove('cache'); $('aide').textContent = "Touche l'image pour lancer l'animation.";
      toile.addEventListener('pointerup', () => { if (!marche) { $('aide').textContent = 'Touche une ardoise dorée : elle montre son Nom.'; commencer(); } }, { once: true }); return;
    }
    commencer(); for (const d of [1, -1]) charger(fichiers(MODELES[(choisi + d + MODELES.length) % MODELES.length])).catch(() => {});
  } catch (e) { echec(e); }
})();
toile.addEventListener('webglcontextlost', e => { e.preventDefault(); marche = false; });
toile.addEventListener('webglcontextrestored', async () => { try { peintre = new Peintre(await charger(COMMUNS)); peintre.installer(M.modele, await charger(fichiers(M.modele))); marche = true; avant = performance.now(); requestAnimationFrame(boucle); } catch (e) { echec(e); } });
