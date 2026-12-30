// ------------------------------------------------------------------ les cinq modèles
// vue : l'appareil photo de La Mecque (distance, hauteur, focale, Kaaba tournée) ; toit, avant, mer : où finit la Kaaba, où la place se perd dans la brume, où commence la mer
const MODELES = [
  { images: ["baleine"], surprises: ["baleine", "maman", "voilier", "etoiles", "colombes", "maman"], grand: /*GRAND1*/null, blanc: [1, 0.94, 0.84], n: 1, nom: "Nuit d'or", sous: 'La baleine et son petit', quand: 'le soir', heures: [17, 20],
    vue: { D: 95, H: 21, F: 1.12, rot: -33 }, plaque: [1.30, 0.66, 0.075], toit: 0.083, avant: [0.315, 0.385], sol: [0.150, 0.185], mer: 0.352,
    O: [1, 0.72, 0.32], T: [0.16, 0.86, 0.84], V: [0.08, 0.72, 0.44], BC: [1, 0.74, 0.42], BL: [0.100, 0.245, 0.250], rayons: 1, voiles: 1,
    froid: [0.62, 0.78, 0.84], chaud: [1.16, 1, 0.80], loin: [0.62, 0.52, 0.38], kiosque: 1, teinteK: [1, 1, 1], or: [1, 0.76, 0.40], email: [0.010, 0.150, 0.165], animal: 'baleine' },
  { images: ["dauphin", "lune"], surprises: ["dauphins", "voilier", "etoiles", "dauphins", "lanternes"], grand: /*GRAND2*/null, blanc: [0.86, 0.93, 1], n: 2, nom: 'Pleine lune', sous: 'La lune et les dauphins', quand: 'la nuit', heures: [20, 5],
    vue: { D: 88, H: 17.5, F: 1.12, rot: -13 }, plaque: [1.30, 0.68, 0.055], toit: 0.0455, avant: [0.300, 0.365], sol: [0.130, 0.160], mer: 0.330,
    O: [0.80, 0.88, 1], T: [0.20, 0.62, 0.95], V: [0.20, 0.78, 0.78], BC: [0.62, 0.74, 0.92], BL: [0.075, 0.140, 0.235], rayons: 0.35, voiles: 0.8,
    froid: [0.58, 0.74, 0.98], chaud: [0.98, 1, 1.06], loin: [0.24, 0.32, 0.44], kiosque: 1, teinteK: [0.62, 0.74, 0.98], or: [0.94, 0.84, 0.62], email: [0.016, 0.060, 0.190], animal: 'dauphins' },
  { images: ["tortue", "baleine"], surprises: ["colombes", "tortues", "maman", "voilier", "colombes"], grand: /*GRAND3*/null, blanc: [1.04, 0.94, 0.92], n: 3, nom: 'Aube de Fajr', sous: 'Les colombes et les tortues', quand: 'le matin', heures: [5, 9],
    vue: { D: 100, H: 33, F: 1.12, rot: -41 }, plaque: [1.30, 0.74, 0.235], toit: 0.206, avant: [0.500, 0.565], sol: [0.270, 0.300], mer: 0.540,
    O: [1, 0.66, 0.44], T: [0.42, 0.74, 0.86], V: [0.86, 0.56, 0.66], BC: [1, 0.74, 0.60], BL: [0.420, 0.320, 0.400], rayons: 0.75, voiles: 0.5,
    froid: [0.80, 0.78, 0.98], chaud: [1.14, 0.98, 0.92], loin: [0.70, 0.52, 0.50], kiosque: 0, teinteK: [1.05, 0.90, 0.92], or: [1, 0.74, 0.50], email: [0.150, 0.060, 0.130], animal: 'tortues' },
  { images: ["raie", "dauphin", "palmier"], surprises: ["raies", "colombes", "dauphins", "voilier"], cadre: [{ image: 'palmier', x: 0.095, y: 0.092, w: 0.243, h: 0.373, bouge: 1, bas: 0.83 }], grand: /*GRAND4*/null, blanc: [1.04, 1.05, 1.02], n: 4, nom: 'Jardin turquoise', sous: 'Les palmiers et les raies', quand: 'la journée', heures: [9, 17],
    vue: { D: 94, H: 24, F: 1.12, rot: 55 }, plaque: [1.30, 0.68, 0.115], toit: 0.1197, avant: [0.338, 0.390], sol: [0.190, 0.225], mer: 0.410,
    O: [1, 0.88, 0.52], T: [0.16, 0.92, 0.88], V: [0.24, 0.90, 0.60], BC: [0.92, 0.98, 0.84], BL: [0.300, 0.620, 0.600], rayons: 0.7, voiles: 0.6,
    froid: [0.78, 0.98, 0.98], chaud: [1.12, 1.06, 0.92], loin: [0.52, 0.66, 0.58], kiosque: -1, teinteK: [1, 1, 1], or: [1, 0.84, 0.46], email: [0.008, 0.200, 0.200], animal: 'raies' },
  { images: ["raie", "baleine"], surprises: ["lanternes", "etoiles", "raies", "lanternes", "maman"], grand: /*GRAND5*/null, blanc: [0.92, 1, 0.92], n: 5, nom: 'Nuit du Destin', sous: 'Les lanternes et la lumière', quand: 'quand tu veux', heures: null,
    vue: { D: 86, H: 50, F: 0.80, rot: -33 }, plaque: [1.30, 0.80, 0.385], toit: 0.314, avant: [0.650, 0.715], sol: [0.390, 0.430], mer: 0.690,
    O: [1, 0.86, 0.50], T: [0.12, 0.86, 0.58], V: [0.10, 0.78, 0.42], BC: [0.70, 0.90, 0.62], BL: [0.045, 0.190, 0.140], rayons: 0.45, voiles: 0.9,
    froid: [0.60, 0.90, 0.78], chaud: [1.02, 1.06, 0.92], loin: [0.24, 0.38, 0.30], kiosque: -1, teinteK: [1, 1, 1], or: [1, 0.82, 0.44], email: [0.006, 0.140, 0.085], animal: 'lanternes' },
];
for (const M of MODELES) {                          // le Maqam Ibrahim, tourné avec la Kaaba
  const a = M.vue.rot = M.vue.rot * Math.PI / 180, x = -12.86 / 2 + 5.2, y = -11.03 / 2 - 12.2;
  Object.assign(M.vue, { kx: 12.86, ky: 11.03, hijr: { dx: 8.33, r: 8.45, kx: 0.93, ky: 0.66 }, maqam: [x * Math.cos(a) - y * Math.sin(a), x * Math.sin(a) + y * Math.cos(a)] });
}
const vec = v => 'vec3(' + v.map(x => x.toFixed(4)).join(', ') + ')', vec2 = v => 'vec2(' + v.map(x => x.toFixed(4)).join(', ') + ')';
const entete = m => Object.entries({ MODELE: m.n, O: vec(m.O), T: vec(m.T), V: vec(m.V), BC: vec(m.BC), BL: vec(m.BL), PLAQUE: vec(m.plaque), TOIT: m.toit.toFixed(4), AVANT: vec2(m.avant), SOLH: vec2(m.sol), RAYONS: m.rayons.toFixed(3), VOILES: m.voiles.toFixed(3),
  FROID: vec(m.froid), CHAUD: vec(m.chaud), LOIN: vec(m.loin), KIOSQUE: vec(m.teinteK), ORT: vec(m.or) }).map(([k, v]) => '#define ' + k + ' ' + v).join('\n') + '\n';
// le modèle qui va avec l'heure : l'aube le matin, le jardin dans la journée, l'or au couchant, la lune la nuit
const selonHeure = h => MODELES.findIndex(m => m.heures && (m.heures[0] < m.heures[1] ? h >= m.heures[0] && h < m.heures[1] : h >= m.heures[0] || h < m.heures[1]));
