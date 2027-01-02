// Décor vivant : ciel, Voie lactée, plaques dorées, La Mecque dans sa brume de lumière, et plus bas la mer imaginaire.
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform vec2 r;                 // taille de l'image
uniform float t, a, l, p, m;    // temps ; voix, écoute, parole, voix moyenne (comme le logo)
uniform vec4 ond;               // âge des 4 dernières syllabes
uniform vec2 incl;              // le téléphone penche : les plans glissent
uniform vec4 c1, c2;            // comètes : place, force, teinte
uniform float aube, jour, or_, mot;  // lever du décor, éveil, poussière d'or qui tombe, message : le ciel se tait un peu
uniform vec4 lieu;              // La Mecque : hauteur du regard et échelle (en largeurs d'écran) ; début de la mer (part de la hauteur) ; appel à la prière (0 à 1)
uniform vec4 bal;               // les deux derniers cercles sur l'eau : place (0 à 1), âge (secondes)
uniform vec2 bald, balf;        // la place de chaque cercle dans la mer (0 : l'horizon, 1 : le bas), et sa force
uniform sampler2D fond, details, vagues, mecque, lampes;
#if MODELE == 2
uniform sampler2D lune;
#endif

const float HP = 0.7188;                                // l'horizon dans l'image peinte
// O, T, V : l'or, le turquoise et l'émeraude du modèle ; BC, BL : la brume au centre et sur les côtés ; PLAQUE : largeur, hauteur et milieu de l'image de La Mecque

float hasard(vec2 q) { vec3 k = fract(vec3(q.xyx) * 0.1031); k += dot(k, k.yzx + 33.33); return fract((k.x + k.y) * k.z); }
float q2(float x) { return x * x; }      // un carré : pow() d'un nombre négatif n'existe pas sur toutes les cartes graphiques
float lum(vec3 c) { return dot(c, vec3(0.3, 0.55, 0.15)); }
float ss(float a, float b, float x) { float k = clamp((x - a) / (b - a), 0.0, 1.0); return k * k * (3.0 - 2.0 * k); }

// ce que chaque ciel a de particulier
vec3 astres(vec3 c, vec2 s, float e) {
  vec2 w = vec2(s.x, s.y * e);
#if MODELE == 2
  // la pleine lune, son halo, et des nuages fins qui passent devant elle
  vec2 L = vec2(0.116, lieu.x - 0.118 * lieu.y) + incl * 0.004, q = (w - L) / (0.128 * lieu.y); float d = length(q);
  float n = texture2D(vagues, vec2(w.x * 0.9 - t * 0.0060, w.y * 2.3 + t * 0.0010)).b * 0.6 + texture2D(vagues, vec2(w.x * 2.1 - t * 0.0105, w.y * 4.6)).b * 0.45, nu = ss(0.50, 0.80, n);
  c += vec3(0.50, 0.68, 0.95) * (exp(-max(d - 1.0, 0.0) * 1.35) * 0.40 + exp(-max(d - 1.0, 0.0) * 0.42) * 0.17) * (0.92 + 0.08 * sin(t * 0.5) + 0.35 * m);
  if (d < 1.04) { vec3 K = texture2D(lune, q * 0.5 / 1.04 + 0.5).rgb; c = mix(c, (K * 1.30 + vec3(0.02, 0.03, 0.05)) * (1.0 - 0.34 * nu), ss(1.0, 0.975, d)); }
  c += vec3(0.42, 0.52, 0.68) * nu * exp(-max(d - 0.6, 0.0) * 1.1) * 0.32;
#endif
#if MODELE == 3
  // le soleil va se lever derrière la mosquée : la lumière respire, des rayons roses balaient doucement le ciel
  vec2 q = w - vec2(0.90, lieu.x + 0.03 * lieu.y); float d = length(q), an = atan(q.x, -q.y);
  float ra = (0.5 + 0.5 * sin(an * 9.0 - t * 0.10)) * (0.55 + 0.45 * sin(an * 21.0 + t * 0.16));
  c += vec3(1.0, 0.60, 0.36) * (exp(-d * 5.5) * 0.55 + ra * exp(-d * 2.2) * 0.20) * (0.88 + 0.12 * sin(t * 0.4) + 0.4 * m);
#endif
#if MODELE == 4
  vec2 q = w - vec2(0.10, 0.30 * e); float d = length(q), an = atan(q.x, -q.y);
  c += vec3(1.0, 0.92, 0.62) * (0.5 + 0.5 * sin(an * 13.0 + t * 0.09)) * (0.55 + 0.45 * sin(an * 29.0 - t * 0.13)) * exp(-d * 1.7) * 0.15 * ss(0.05, 0.30, d);
#endif
#if MODELE == 5
  // des rideaux de lumière émeraude, qui ondulent
  float a5 = 0.0; vec3 k5 = vec3(0.0);
  for (int i = 0; i < 3; i++) {
    float f = float(i), cx = texture2D(vagues, vec2(w.x * 0.30 + f * 0.37 + t * 0.0045, t * 0.0050 + f * 0.21)).b, ry = texture2D(vagues, vec2(w.x * 1.7 + cx * 0.9 + t * (0.010 - 0.006 * f), 0.13 + f * 0.31 + w.y * 0.05)).b;
    float hb = 0.20 + 0.15 * f + 0.34 * (cx - 0.5), y = hb - w.y, I = ss(-0.030, 0.012, y) * exp(-max(y, 0.0) / (0.050 + 0.20 * ry * ry)) * (0.30 + 1.0 * ry);
    k5 += mix(vec3(0.10, 0.95, 0.52), vec3(0.16, 0.72, 0.86), clamp(y * 4.0 + 0.25 * f, 0.0, 1.0)) * I * (0.34 - 0.06 * f);
  }
  c += k5 * (0.80 + 0.6 * m) * (1.0 - 0.5 * mot);
#endif
  return c;
}

vec3 ciel(vec2 s) {
  float e = r.y / r.x, hy = lieu.z, tr = 1.0 - ss(0.40, 0.62, s.y);
  // la galaxie coule très lentement : deux images d'elle-même glissent le long de son axe et se remplacent sans fin
  vec2 u = vec2(0.5 + (s.x - 0.5) * 0.965, s.y * HP / hy) + incl * vec2(0.010, 0.0035) * smoothstep(hy, hy - 0.12, s.y);
  vec3 z = texture2D(details, u).rgb;
  float k0 = fract(t * 0.016), k1 = fract(t * 0.016 + 0.5), nu = z.b, ta = abs(k0 * 2.0 - 1.0);
  vec2 dir = vec2(s.x < 0.5 ? -1.0 : 1.0, -0.16) * 0.055 * nu;
  float bande = smoothstep(0.30, 0.20, s.y);
  vec2 tb = texture2D(vagues, vec2(s.x * 0.55 + t * 0.004, s.y * 0.62 - t * 0.003)).rg - 0.5;
  dir += (vec2(0.030, -0.014) + tb * 0.05) * bande;
  vec3 c = mix(texture2D(fond, u - dir * (k0 - 0.5)).rgb, texture2D(fond, u - dir * (k1 - 0.5)).rgb, ta);
  // la Voie lactée : ses étoiles scintillent, une lueur la remonte
  float g = z.g * ss(0.10, 0.34, lum(c)), h = hasard(floor(u * vec2(150.0, 325.0))), le = u.x * 0.9 - u.y * 2.2;
  c += c / max(lum(c), 0.10) * g * (1.35 * q2(0.5 + 0.5 * sin(t * (1.2 + 3.0 * h) + h * 50.0)) - 0.45);
  c *= 1.0 + bande * (0.24 * sin(le * 9.0 - t * 0.55) + 0.18 * sin(le * 21.0 + t * 0.38) - 0.08 + 0.35 * m);
  // voiles de lumière turquoise, émeraude et or qui se plient dans le ciel
  float n1 = texture2D(vagues, vec2(s.x * 0.31 - t * 0.0050, s.y * 0.42 + t * 0.0031)).b, n2 = texture2D(vagues, vec2(s.x * 0.52 + n1 * 0.22 + t * 0.0043, s.y * 0.70 - t * 0.0060)).b;
  float ne = ss(0.42, 0.80, n1 * 0.55 + n2 * 0.55) * tr;
  c += (mix(T * 0.110, V * 0.110, ss(0.35, 0.65, n1)) + O * 0.070 * ss(0.55, 0.75, n2) * bande) * ne * VOILES * (0.75 + 0.55 * m);
  // rayons de lumière derrière la Kaaba, brume dorée
  vec2 q = vec2(s.x - 0.5, s.y * e - (lieu.x + (TOIT - 0.008) * lieu.y));
  float d = length(q), an = atan(q.x, -q.y);
  float ra = (0.5 + 0.5 * sin(an * 11.0 + t * 0.13 + 1.7 * sin(an * 4.0 - t * 0.09))) * (0.5 + 0.5 * sin(an * 23.0 - t * 0.21 + 2.0));
  c += O * vec3(1.0, 0.86, 0.72) * (ra * exp(-d * 3.0) * 0.62 * smoothstep(0.03, 0.22, d) + exp(-d * 6.0) * 0.30) * RAYONS * (0.78 + 0.16 * sin(t * 0.7) + 0.9 * m);
  c = astres(c, s, e);
  c += O * vec3(1.0, 0.86, 0.70) * z.r * (0.5 + 0.5 * sin(t * 1.9 + s.x * 900.0)) * 0.8;
  return c * (1.0 - mot * 0.45 * smoothstep(0.34, 0.24, s.y));
}

// La Mecque : l'image en relief, avec ses lampes et ses ors qui vivent
vec3 kaaba(vec3 c, vec2 s) {
  float e = r.y / r.x;
  vec2 q = (vec2(s.x - 0.5, s.y * e - lieu.x) + incl * vec2(0.006, 0.0015)) / lieu.y;
  vec2 u = vec2(q.x / PLAQUE.x + 0.5, (q.y - PLAQUE.z) / PLAQUE.y + 0.5);
  if (u.y < 0.0 || u.y > 1.0 || u.x < 0.0 || u.x > 1.0) return c;
  vec4 M = texture2D(mecque, u);
  vec3 L = texture2D(lampes, u).rgb;
  float vie = 0.80 + 0.42 * texture2D(vagues, q * vec2(0.9, 0.7) + vec2(0.021, 0.013) * t).b;
  vec3 k = M.rgb / max(M.a, 0.004) * (1.0 + 0.16 * m);
  k *= mix(1.0, vie * (1.0 + 0.55 * m), L.b);
  // une lueur glisse sur les broderies d'or
  float passe = exp(-q2((q.x * 0.9 + q.y * 0.5 - mod(t * 0.045, 1.4) + 0.55) / 0.030));
  float grain = ss(0.60, 0.86, texture2D(vagues, q * 9.0 + vec2(0.05, 0.03) * t).b * 0.6 + texture2D(vagues, q * 17.0 - vec2(0.04, 0.06) * t).b * 0.5);
  k += O * L.g * (0.34 * passe + 0.16 * grain + 0.20 * m + 0.02);
  // le marbre brille : la lumière du couchant y coule doucement
  float sol = ss(SOLH.x, SOLH.y, q.y) * (1.0 - L.b) * (1.0 - L.g), ond1 = texture2D(vagues, vec2(q.x * 1.4, q.y * 5.0) + vec2(0.006, -0.012) * t).b;
  k *= 1.0 + sol * 0.30 * (ond1 - 0.5) * (0.6 + 0.4 * sin(t * 0.4));
  float al = M.a * (1.0 - ss(AVANT.x, AVANT.y, q.y + 0.020 * (ond1 - 0.5)));
  return mix(c, k, al);
}

float houle(vec2 w, float z) {
  float f = 1.0 / (1.0 + 0.34 * max(0.0, z * z - 1.0));
  return (0.52 * sin(w.y * 9.0 + t * 0.95 + 1.2 * sin(w.x * 1.7 + t * 0.21)) + 0.30 * sin(w.y * 15.5 + w.x * 3.1 + t * 1.45) + 0.24 * sin(w.y * 13.0 - w.x * 4.3 + t * 1.22 + 2.0)) * f;
}
vec2 pente(vec2 w) {
  vec2 n = texture2D(vagues, w * vec2(0.55, 0.42) + vec2(0.010, 0.060) * t).rg - 0.5;
  n += (texture2D(vagues, w * vec2(1.25, 0.95) + vec2(-0.035, 0.105) * t).rg - 0.5) * 0.8;
  n += (texture2D(vagues, w * vec2(2.9, 2.3) + vec2(0.080, 0.170) * t).rg - 0.5) * 0.55;
  return n;
}
// un cercle qui s'élargit là où la baleine a touché l'eau : x : force de la pente, y : écume
vec2 remous(vec2 s, float d, float x, float age, float place) {
  if (age > 7.0 || age < 0.0) return vec2(0.0);
  vec2 q = vec2(s.x - x, (d - place) * (0.30 + 0.22 * d)); float D = length(q), R = 0.030 + 0.075 * age, k = (D - R) / (0.012 + 0.016 * age);
  float br = texture2D(vagues, vec2(s.x * 4.6, d * 8.5) + vec2(0.02, 0.06) * t).b * 0.52 + texture2D(vagues, vec2(s.x * 10.0, d * 19.0) + vec2(-0.05, 0.11) * t).b * 0.52, fin = 1.0 - age / 7.0;
  float ec = ss(0.44 + 0.22 * age / 7.0, 0.74, br + 0.26 * exp(-D * D / (R * R * 0.35)) * fin) * exp(-D * D / (R * R * 0.80)) * fin;
  return vec2(sin(k * 2.2) * exp(-k * k * 0.35) * fin * min(age * 3.0, 1.0), ec * min(age * 4.0, 1.0));
}

vec3 mer(vec2 s) {
  float e = r.y / r.x, hy = lieu.z, d0 = (s.y - hy) / (1.0 - hy), z = 1.0 / (d0 + 0.055), A = smoothstep(0.0, 0.16, d0);
  // la houle : les vagues roulent vers nous et soulèvent vraiment la surface
  vec2 w = vec2((s.x - 0.5) * z * 0.62 + incl.x * 0.02, z * 0.95);
  float H = houle(w, z), d = d0 + H * 0.060 * (d0 + 0.055) * A;
  z = 1.0 / (max(d, 0.0) + 0.055); w = vec2((s.x - 0.5) * z * 0.62 + incl.x * 0.02, z * 0.95);
  H = houle(w, z); float Hb = houle(w + vec2(0.0, 0.035), z), pH = (Hb - H) * 9.0;
  float pr = 0.25 + 0.75 * d0; vec2 n = pente(w) * A;
  // la voix : des cercles de lumière avancent sur l'eau
  vec2 q = vec2((s.x - 0.5) * 1.15, (d - 0.10) * (0.42 + 0.35 * d));
  float dv = length(q); vec4 ev = (vec4(dv) - ond * 0.42 - 0.02) / (0.020 + 0.05 * dv);
  float cercles = dot(exp(-ev * ev), max(vec4(0.0), 1.0 - ond / 1.35)) * (0.35 + 0.65 * p);
  n += normalize(q + 0.0001) * cercles * 0.35;
  vec2 b1 = remous(s, d, bal.x, bal.z, bald.x) * balf.x, b2 = remous(s, d, bal.y, bal.w, bald.y) * balf.y;
  n.y += (b1.x + b2.x) * 0.55;
  float dy = (s.y - hy) / (1.0 - hy);
  vec2 u = vec2(0.5 + (s.x - 0.5) * 0.965, HP + (dy + (d - d0) * 1.6) * (1.0 - HP));
  u += vec2(n.x * 0.090, n.y * 0.052 + pH * 0.012) * pr + incl * vec2(0.010, 0.0);
  u.y = clamp(u.y, HP + 0.0015, 0.998);
  vec3 c = texture2D(fond, u).rgb;
  c *= 0.90 + 1.15 * clamp(n.y * 1.6 + 0.10, -0.42, 0.9) * A;
  c *= 1.0 + clamp(pH, -1.0, 1.0) * 0.30 * A;                       // le devant des vagues est plus sombre, le dos accroche le ciel
  // la lumière traverse la crête des vagues
  float cr = ss(0.30, 0.95, H * (1.0 + 0.10 * z * z)) * A * pr;
  c += (T * vec3(0.06, 0.157, 0.150) + O * 0.10 * exp(-q2((s.x - 0.5) * 3.2))) * cr * (0.55 + 0.9 * clamp(n.y + 0.3, 0.0, 1.0));
  // sous l'eau : un filet de lumière turquoise danse
  float f1 = texture2D(vagues, w * vec2(0.80, 0.62) + vec2(0.020, 0.035) * t + n * 0.05).b, f2 = texture2D(vagues, w * vec2(0.74, 0.70) + vec2(-0.026, 0.022) * t + 0.37).b;
  float cau = pow(max(0.0, 1.0 - abs(f1 - f2) * 5.0), 4.0) * ss(0.10, 0.55, d);
  c += mix(T, V, ss(0.3, 0.7, f1)) * cau * (0.050 + 0.10 * m);
  // éclats : le haut des vagues accroche la lumière
  float ecl = texture2D(vagues, w * vec2(3.7, 3.1) + vec2(-0.11, 0.23) * t).b * texture2D(vagues, w * vec2(2.3, 1.7) + vec2(0.09, 0.14) * t).b;
  ecl = smoothstep(0.40, 0.62, ecl + 0.05 * H) * A;
  float L = lum(c);
  c += (c / max(L, 0.12)) * ecl * (0.05 + 1.65 * L);
  // l'anneau du logo se reflète, ses couleurs tournent
  vec2 y = vec2((s.x - 0.5 + n.x * 0.10 * pr) * 1290.0, (2.0 * hy - s.y - 0.45 + n.y * 0.09) * 1290.0 * e);
  float da = abs(length(y * vec2(1.0, 0.62)) - 548.0), ga = atan(y.y, y.x);
  vec3 ca = mix(T, O, smoothstep(-0.25, 0.25, sin(ga * 2.0 + t * 0.35)));
  c += ca * exp(-da / 46.0) * (0.06 + 0.10 * l + 0.55 * m + 0.05 * sin(t * 1.3)) * (0.35 + 1.6 * clamp(n.y + 0.35, 0.0, 1.0)) * A;
  c += mix(T, O, 0.5 + 0.5 * sin(dv * 18.0 - t * 2.0)) * cercles * (0.10 + 0.4 * clamp(n.y + 0.4, 0.0, 1.0)) * A;
  // les comètes laissent une traînée sur l'eau
  vec2 x = (vec2(s.x) + n.x * 0.09 * pr - vec2(c1.x, c2.x)) / (0.012 + 0.05 * d);
  vec2 fc = exp(-x * x) * vec2(c1.z, c2.z) * (0.25 + 1.6 * clamp(n.y + 0.30, 0.0, 1.0)) * A * (1.0 - 0.6 * d);
  c += mix(O, T, c1.w) * fc.x * 0.42 + mix(O, T, c2.w) * fc.y * 0.42;
  c += O * or_ * (0.05 + 0.5 * ecl + 0.22 * clamp(n.y + 0.2, 0.0, 1.0)) * A * exp(-q2((s.x - 0.5) * 2.4));
  // brume sur l'horizon
  float br = texture2D(vagues, vec2(s.x * 0.55 + t * 0.006, 0.31 + d * 0.3)).b;
  c = mix(c, texture2D(fond, vec2(u.x, HP + 0.010)).rgb * 1.05, exp(-d * 26.0) * (0.35 + 0.65 * br));
  // la mer est transparente : le ciel se voit à travers, il ne reste qu'un léger mouvement d'eau
  vec3 derriere = texture2D(fond, vec2(0.5 + (s.x - 0.5) * 0.965 + n.x * 0.016, 0.10 + 0.34 * d0 + n.y * 0.008)).rgb;
  c = derriere * (1.0 + 0.10 * clamp(n.y * 1.6, -0.5, 0.8) * A) + min(c, vec3(0.45)) * 0.05 * A;
  // l'écume de la baleine
  c = mix(c, mix(vec3(0.62, 0.86, 0.86), O, 0.12) * (0.65 + 0.5 * clamp(n.y + 0.4, 0.0, 1.0)), clamp(b1.y + b2.y, 0.0, 0.9));
  return c;
}

void main() {
  vec2 s = vec2(gl_FragCoord.x, r.y - gl_FragCoord.y) / r;
  float e = r.y / r.x, hy = lieu.z;
  vec3 c = s.y < hy ? kaaba(ciel(s), s) : mer(s);
  // entre La Mecque et la mer : un voile de brume dorée. Les deux mondes ne se touchent pas.
  float yb = s.y * e - (hy * e - 0.004), bo = yb / (0.052 * lieu.y);
  if (abs(bo) < 3.2) {
    float b1 = texture2D(vagues, vec2(s.x * 0.62 + t * 0.0085, s.y * e * 1.5 - t * 0.004)).b, b2 = texture2D(vagues, vec2(s.x * 1.15 - t * 0.0120, s.y * e * 2.6 + b1 * 0.25 + t * 0.003)).b;
    float br = b1 * 0.6 + b2 * 0.55, ce = exp(-q2((s.x - 0.5) * 2.1));
    float k = exp(-bo * bo * (bo < 0.0 ? 0.62 : 1.10)) * ss(0.12, 0.62, br + 0.30 * exp(-bo * bo * 1.6)) * 0.94, plein = exp(-bo * bo * 9.0);
    k = max(k, plein);
    vec3 cb = mix(BL, BC, ce * (0.70 + 0.25 * br)) * (0.58 + 0.60 * br + 0.35 * m);
    c = mix(c, cb, k * mix(mix(0.92, 0.74, ce), 0.985, plein)) + O * ce * k * 0.06;
  }
#if MODELE == 4
  // des cascades tombent de la terrasse dans la mer : des fils d'eau fins et droits, une brume légère en bas
  if (yb > -0.070 * lieu.y && yb < 0.050) {
    float y4 = (yb + 0.058 * lieu.y) / (0.074 * lieu.y), co = texture2D(vagues, vec2(s.x * 0.85, 0.21)).b * 0.6 + texture2D(vagues, vec2(s.x * 2.7, 0.63)).b * 0.45, la = ss(0.42, 0.56, co);
    float fl = texture2D(vagues, vec2(s.x * 15.0, y4 * 0.060 - t * 0.070)).b * 0.5 + texture2D(vagues, vec2(s.x * 38.0, y4 * 0.090 - t * 0.120)).b * 0.5, br4 = texture2D(vagues, vec2(s.x * 2.3 + t * 0.012, y4 * 0.35 - t * 0.020)).b;
    float al = la * ss(0.0, 0.05, y4) * ss(1.12, 0.86, y4) * (0.30 + 0.70 * ss(0.34, 0.66, fl)) * (0.72 + 0.28 * y4), ec = la * exp(-q2((y4 - 1.02) / 0.20)) * (0.35 + 0.75 * br4), levre4 = la * exp(-q2((y4 - 0.035) / 0.030));
    c = mix(c, mix(vec3(0.42, 0.90, 0.88), vec3(0.94, 1.0, 0.98), ss(0.40, 0.70, fl)) * (0.80 + 0.25 * fl) + O * 0.05, clamp(al * 0.86 + ec * 0.62, 0.0, 0.94)) + vec3(0.9, 1.0, 0.95) * levre4 * 0.16;
  }
#endif
#if MODELE == 5
  // une lumière très douce descend sur la Kaaba, avec des étincelles qui tombent lentement
  { float yh = s.y * e, xb = (s.x - 0.5) / (0.085 + 0.10 * yh / e), f1 = exp(-xb * xb) * ss(lieu.x + 0.60 * lieu.y, lieu.x + 0.30 * lieu.y, yh);
    float st = texture2D(vagues, vec2(s.x * 3.1, yh * 0.16 - t * 0.012)).b * 0.6 + texture2D(vagues, vec2(s.x * 7.7, yh * 0.30 - t * 0.021)).b * 0.45;
    c += mix(vec3(0.60, 1.0, 0.76), vec3(1.0, 0.92, 0.66), ss(0.3, 0.75, st)) * f1 * (0.050 + 0.17 * ss(0.38, 0.80, st)) * (0.85 + 0.15 * sin(t * 0.35) + 0.8 * m); }
#endif
  if (s.y < 0.20) { float y = s.y * r.y / r.x * 1080.0; c *= 1.0 - 0.30 * smoothstep(420.0, 60.0, y + abs(s.x < 0.5 ? s.x : 1.0 - s.x) * 1080.0); }
  // le lever : une onde de lumière part du logo et allume le ciel, puis la mer
  if (aube < 1.0) {
    vec2 q = (s - vec2(0.5, 0.45)) * vec2(1.0, r.y / r.x); float d = length(q), f = 0.40 + 0.95 * aube + 0.45 * aube * aube, x = d - f, g = atan(q.y, q.x);
    x += 0.0030 * sin(g * 9.0 + t * 3.0) + 0.0022 * sin(g * 23.0 - t * 5.0);
    float fin = 1.0 - aube, dehors = max(x, 0.0), dans = max(-x, 0.0);
    c *= smoothstep(0.015, -0.30, x) * (1.0 + 1.6 * fin * exp(-dans / 0.10));
    c += (vec3(1.0, 0.95, 0.84) * exp(-x * x / 0.00016) * 1.1 + O * (exp(-dehors / 0.030) * step(0.0, x) + exp(-dans / 0.11) * step(x, 0.0)) * 0.42 + T * exp(-abs(x + 0.075) / 0.028) * 0.22) * fin;
  }
  gl_FragColor = vec4(c * jour, 1.0);
}
