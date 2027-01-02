// Logo Nour vivant : anneau de métal liquide, dame holographique, onde qui devient le prénom.
// Unités : pixels du dessin d'origine (1226 x 1240), centre des graduations en (0, 0), y vers le bas.
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform vec2 r;            // taille de l'écran
uniform float t, rot, hp;  // temps, angle de l'anneau, phase de l'onde
uniform float a, l, p, f;  // voix maintenant, écoute, parole, fusion onde -> prénom (0 à 1)
uniform float m;           // voix en moyenne : la grande lumière suit la phrase sans clignoter, les détails suivent chaque syllabe
uniform float photo;       // 1 : une photo choisie par la famille est au milieu (elle reste dans le téléphone)
uniform float entier;      // 1 : l'image de la famille est déjà complète, elle est montrée telle quelle (ses traits remplacent ceux de Nour)
uniform vec4 face;         // son visage dans cette image (centre, demi-tailles) : la lumière ne s'y pose jamais
uniform vec4 ond;          // âge des 4 dernières syllabes (secondes)
uniform sampler2D anneau, centre, relief, zones, nom, onde, hist;

const vec3 T = vec3(0.10, 0.82, 0.84), V = vec3(0.04, 0.62, 0.36), O = vec3(1.0, 0.68, 0.26), S = vec3(0.94, 0.95, 1.0);
const float VOILE = 0.50, ECLAT = 0.68;                       // l'image complète : ce qu'elle cache du décor, et sa lumière (plus forte : elle reste claire, pas grise) ; Avatar fait pareil sur l'image fixe
const float OY = 256.0;                                       // hauteur de l'onde
const vec2 NC = vec2(0.0, 269.5), NT = vec2(327.3, 163.65);    // centre et demi-taille de l'image du prénom

// comme smoothstep, mais dans les deux sens
float ss(float a, float b, float x) { float k = clamp((x - a) / (b - a), 0.0, 1.0); return k * k * (3.0 - 2.0 * k); }
float voix(float age) { return texture2D(hist, vec2(clamp(age, 0.008, 0.992), 0.5)).r; }
float flot(vec2 s) { return 0.5 + 0.25 * sin(s.x * 1.7 + t * 0.6 + sin(s.y * 1.3 - t * 0.5) * 1.6) + 0.25 * sin(s.y * 1.9 - t * 0.5 + sin(s.x * 1.5 + t * 0.4) * 1.5); }
float lum(vec3 c) { return dot(c, vec3(0.35, 0.5, 0.15)); }
vec3 froid(float x) { return mix(T, V, 0.5 + 0.5 * sin(x)); }

// or, argent, turquoise et vert qui se reflètent dans un métal bombé (n : pente, ph : couleur qui avance)
vec3 metal(vec2 n, float ph, float dore) {
  float b = 0.5 + 0.5 * sin(n.y * 3.4 + n.x * 1.9 + ph * 2.0);
  float s = dore + 0.62 * sin(ph + n.x * 1.1);
  vec3 c = mix(mix(froid(ph + 2.0) * 0.72, S * 0.72, smoothstep(0.02, 0.36, s)), O * 0.97, smoothstep(0.36, 0.74, s));
  c = mix(c * 0.45, c, smoothstep(0.0, 0.5, b));
  c = mix(c, S, smoothstep(0.72, 1.0, b) * 0.9);
  return c + S * pow(max(0.0, dot(n, vec2(-0.55, -0.83))), 5.0) * 0.55;
}

// trois filets de métal qui se rejoignent
float filets(float d, float g) {
  float r1 = 549.0 + 21.0 * sin(g * 2.0 + rot * 4.0) + 12.0 * a * sin(g * 7.0 - rot * 9.0);
  float r2 = 546.0 + 24.0 * sin(g * 3.0 - rot * 5.0 + 2.1) + 10.0 * a * sin(g * 5.0 + rot * 11.0);
  float r3 = 551.0 + 22.0 * sin(g * 4.0 + rot * 3.0 + 4.0) + 8.0 * a * sin(g * 9.0 - rot * 8.0);
  float d1 = abs(d - r1) - 6.5 - 3.0 * sin(g * 3.0 + rot * 6.0) - 4.0 * a;
  float d2 = abs(d - r2) - 5.5 - 3.0 * sin(g * 2.0 - rot * 7.0) - 4.0 * a;
  float d3 = abs(d - r3) - 4.0 - 2.0 * sin(g * 5.0 + rot * 5.0) - 3.0 * a;
  float k = 15.0;
  float h = clamp(0.5 + 0.5 * (d2 - d1) / k, 0.0, 1.0); float e = mix(d2, d1, h) - k * h * (1.0 - h);
  h = clamp(0.5 + 0.5 * (d3 - e) / k, 0.0, 1.0); return mix(d3, e, h) - k * h * (1.0 - h);
}

// avancement de la fusion à cet endroit : elle part du centre et gagne les bords
float avance(vec2 q) { return smoothstep(0.0, 1.0, f * 1.5 - abs(q.x) / 300.0 * 0.38 - 0.1 - 0.1 * sin(q.x * 0.031 + q.y * 0.02 + 1.0)); }

// distance au contour : l'onde (0) gonfle en gouttes de métal, puis les gouttes deviennent les lettres du prénom (1)
float forme(vec2 q, float k) {
  float x = q.x / 325.0, e = max(0.0, 1.0 - x * x), g = k * (1.0 - k) * 4.0;
  float v = voix(abs(x) * 0.42);
  vec2 s = q - NC; s.y -= 4.5 * v * sin(q.x * 0.022 - hp * 1.3) + 5.0 * g * sin(q.x * 0.03 + hp * 1.3);
  vec2 u = s / NT * 0.5 + 0.5, w = clamp(u, 0.0, 1.0);
  vec4 c = texture2D(nom, w);
  float loin = length((u - w) * NT * 2.0), fin = (c.g - 0.5) * 12.78, gros = (c.r - 0.5) * 61.4;
  float dn = mix(gros, fin, ss(6.0, 4.5, abs(gros))) + loin - 0.9 - 1.7 * v;
  float df = (c.b - 0.5) * 61.4 + loin + 2.2 * g * sin(q.x * 0.055 + hp) * sin(q.y * 0.07 - hp * 0.7);
  float dw = abs(q.y - OY - e * e * (12.0 + 38.0 * v) * sin(x * 6.8 + hp)) - 1.0 - 5.0 * e * e + max(0.0, abs(x) - 0.96) * 325.0;
  return mix(mix(dw, df, smoothstep(0.0, 0.62, k)), dn, smoothstep(0.42, 1.0, k));
}

void main() {
  vec2 q = (gl_FragCoord.xy - 0.5 * r) * vec2(1.0, -1.0);
  q.y += r.y * 0.05;
  q *= 1335.0 / min(r.x, r.y * 0.8);
  vec2 q0 = q;                                                              // l'image complète ne bouge pas avec la respiration du logo
  q /= 1.0 + 0.006 * sin(t * 1.3) + 0.008 * l + 0.012 * m + 0.004 * a;
  float d = length(q);
  if (d > 860.0) { gl_FragColor = vec4(0.0); return; }                     // plus loin : seulement le décor
  float g = atan(q.y, q.x), souffle = sin(t * 1.3), pli = f * (1.0 - f) * 4.0;     // pli : l'instant de la fusion
  float visage = photo * ss(445.0, 425.0, d);                               // un visage ne se déforme pas et ne clignote pas
  vec3 c = vec3(0.0);

  // lumière derrière la dame et autour de l'anneau
  c += mix(froid(t * 0.3), O, smoothstep(0.25, 0.75, flot(q / 210.0))) * exp(-d * d / 90000.0) * (0.015 + 0.03 * l + 0.04 * p + 0.11 * m) * (1.0 - 0.8 * visage) * (1.0 - entier);
  c += mix(froid(g * 3.0 + rot), O, 0.5 + 0.5 * cos(g - rot - 0.4)) * exp(-max(d - 588.0, 0.0) / 58.0) * smoothstep(566.0, 600.0, d) * (0.11 + 0.035 * souffle + 0.12 * l + 0.08 * p + 0.32 * m + 0.04 * a);

  // anneau : le dessin au repos, du métal liquide pendant la parole
  if (d > 478.0) {
    float an = rot + p * (0.05 + 0.05 * a) * sin(g * 3.0 + rot * 6.0), k = cos(an), s = sin(an);
    float e = d + p * (4.0 + 8.0 * a) * sin(g * 4.0 - rot * 7.0) + 9.0 * pli * sin(g * 5.0 + rot * 6.0);
    vec2 z = q / d * e;
    c += texture2D(anneau, vec2(k * z.x + s * z.y, k * z.y - s * z.x) / 1240.0 + 0.5).rgb * ss(616.0, 604.0, e) * smoothstep(488.0, 506.0, d)
         * (0.94 + 0.07 * souffle + 0.28 * l + 0.34 * m + 0.05 * a) * (1.0 - 0.42 * p);
    if (p > 0.01 && d < 650.0) {
      float w = filets(d, g);
      if (w < 45.0) {
        float gd = filets(d + 1.5, g) - w, gg = filets(d, g + 1.5 / d) - w;
        vec2 n = (q / d * gd + vec2(-q.y, q.x) / d * gg) / 1.5;
        float bord = clamp(1.0 + w / 11.0, 0.0, 1.0);
        vec3 M = metal(n * (0.25 + 0.75 * bord), g + rot * 3.0 + d * 0.012, 0.5);
        float plein = ss(0.9, -0.9, w) * p * smoothstep(486.0, 498.0, d);
        c = mix(c, M * (0.95 + 0.5 * m + 0.12 * a), plein * 0.9);
        c += mix(froid(g * 2.0 - rot * 2.0), O, 0.5 + 0.5 * sin(g + rot * 3.0)) * exp(-max(w, 0.0) / 9.0) * (1.0 - plein) * p * (0.14 + 0.38 * m + 0.06 * a) * smoothstep(480.0, 505.0, d);
      }
    }
  }

  // graduations : la voix descend du haut vers le bas de chaque côté
  if (entier < 0.5 && d > 432.0 && d < 506.0) {
    const float N = 168.0;
    float A = g / 6.2831853 * N, k = floor(A + 0.5), ga = k / N * 6.2831853, da = (A - k) / N * 6.2831853 * d;
    float ht = abs(mod(ga + 1.5707963 + 3.1415927, 6.2831853) - 3.1415927) / 3.1415927;
    float vo = voix(ht * 0.55) * (0.65 + 0.35 * sin(k * 2.4));
    float hl = min(10.5 + 5.5 * cos(8.0 * ga - 2.72) + 1.5 * l - 3.0 * p + 17.0 * vo, 23.0);
    float D = length(vec2(max(abs(da) - 0.9, 0.0), max(abs(d - 470.0) - hl, 0.0)));
    float tour = pow(0.5 + 0.5 * cos(ga - t * 1.6), 6.0);
    vec3 C = mix(O, mix(T, V, 0.12), smoothstep(-0.12, 0.12, sin(2.0 * ga - 0.698 - 2.0 * p * rot)));
    c += (mix(C, vec3(1.0), 0.72) * exp(-D * D / 1.7) + C * exp(-max(D - 1.0, 0.0) / 2.4) * 0.34) * (0.8 + 0.2 * l + 0.9 * l * tour + 0.9 * vo);
  }

  // arche, lune, dame, lettres et braille
  if (entier < 0.5 && d < 432.0) {
    float tor = (1.0 - photo) * 0.055 * pli * sin(d * 0.012 - t * 2.0) * ss(330.0, 280.0, q.y), k = cos(tor), s = sin(tor);
    vec2 z = vec2(k * q.x - s * q.y, s * q.x + k * q.y) + (1.0 - photo) * p * (1.0 + 3.0 * a) * ss(318.0, 270.0, q.y) * vec2(sin(q.y * 0.028 + t * 2.0), cos(q.x * 0.026 + t * 1.7));
    vec2 u = (z + vec2(0.0, 16.0)) / 860.0 + 0.5;
    vec3 C = texture2D(centre, u).rgb, Z = texture2D(zones, u).rgb;
    vec3 R = texture2D(relief, u).rgb;
    float y0 = lum(C), eclat = mix(1.0 + 0.1 * l + 0.34 * m + 0.1 * a, 1.0 + 0.03 * l + 0.06 * m, photo * (1.0 - smoothstep(0.02, 0.3, R.b)));
    if (p > 0.005) {                             // lettres et croissant : le métal devient liquide
      if (R.b > 0.02) {
        float ph = z.x * 0.007 + z.y * 0.004 - rot * 4.0;
        vec3 M = metal((R.rg - 0.5) * 2.0, ph, 0.78);
        float or_ = 0.5 + 0.5 * sin(ph + 0.9);                       // l'or domine, l'argent et le turquoise passent en vagues
        C = mix(C, mix(M * (0.55 + 0.75 * y0), C * 1.12, 0.30 + 0.35 * or_), p * R.b * 0.92);
      }
      float da = p * Z.r;
      if (da > 0.01) {                                               // la dame : hologramme léger
        float dec = (2.0 + 2.5 * a) / 860.0;
        vec3 H = vec3(texture2D(centre, u + vec2(dec, 0.0)).r, C.g, texture2D(centre, u - vec2(dec, 0.0)).b);
        float y = lum(H), ligne = 0.82 + 0.18 * sin(q.y * 1.15 - t * 7.0), faisceau = exp(-abs(q.y + 345.0 - fract(t * 0.35) * 300.0) / 8.0);
        C = mix(C, y * mix(T, S, 0.5 + 0.28 * sin(q.y * 0.02 + t)) * (1.35 + 0.7 * a) * ligne + T * faisceau * (0.03 + y * 0.8), da * 0.72);
      }
      // l'arche et les points d'or scintillent avec la voix, qui part de l'étoile et descend de chaque côté
      float ar = Z.b * smoothstep(0.02, 0.2, y0);
      C *= 1.0 + p * ar * (0.35 * sin(z.x * 0.21 + z.y * 0.17 + t * 5.0) + 1.6 * voix(length(q - vec2(0.0, -400.0)) * 0.0011));
      C *= 1.0 + p * Z.g * (1.5 * voix(abs(q.x) * 0.0032) - 0.3);  // le braille s'allume du centre vers les côtés
    }
    float de = length(q - mix(vec2(105.5, -293.0), vec2(44.3, -361.3), photo)) / mix(1.0, 0.40, photo);                      // l'étoile bat doucement, plus fort avec la voix
    float bat = 0.05 + 0.05 * sin(t * 2.2) + 0.55 * a * (0.3 + 0.7 * p);
    C *= 1.0 + bat * ss(34.0, 22.0, de);
    c += vec3(1.0, 0.12, 0.08) * exp(-de * de / 900.0) * bat * 0.5;
    c += C * eclat * ss(431.0, 420.0, d);
  }

  // onde sonore -> prénom
  float wy = q.y - OY;
  if (photo < 0.5 && abs(q.x) < 352.0 && wy > -100.0 && wy < 122.0) {
    float k = avance(q), x = q.x / 325.0;
    if (k < 0.99) {                                                  // l'onde du dessin : elle respire, ondule et grandit avec la voix
      float e = max(0.0, 1.0 - x * x), v = voix(abs(x) * 0.35);
      float A = 0.86 + 0.05 * souffle + 0.05 * l + 0.16 * sin(q.x * 0.017 - hp) * e + 0.35 * v;
      vec2 u = vec2(q.x + 7.0 * e * sin(q.x * 0.014 + hp * 0.7), (wy - 4.0 * e * sin(q.x * 0.02 + hp * 1.3)) / A) / vec2(680.0, 170.0) + 0.5;
      if (abs(u.y - 0.5) < 0.5) c += texture2D(onde, u).rgb * (1.0 + 0.16 * sin(q.x * 0.028 - hp * 1.3) + 0.22 * l + 0.5 * v) * (1.0 - k) * (1.0 - k);
    }
    if (k > 0.005) {
      float w = forme(q, k);
      if (w < 60.0) {
        vec2 n = vec2(forme(q + vec2(1.2, 0.0), k) - w, forme(q + vec2(0.0, 1.2), k) - w) / 1.2;
        float bord = clamp(1.0 + w / mix(20.0, 5.0, k), 0.0, 1.0), vis = smoothstep(0.0, 0.18, k), plein = ss(0.8, -0.8, w) * vis;
        c *= 1.0 - 0.6 * vis * exp(-max(w, 0.0) / 9.0) * ss(29.0, 14.0, w) * smoothstep(174.0, 186.0, q.y);
        float ph = q.x * 0.012 - rot * 5.0;
        n = clamp(n, -1.2, 1.2) * (0.3 + 0.7 * bord) + (1.0 - k) * (1.0 - bord) * 0.75 * vec2(sin(q.y * 0.09 + q.x * 0.03 + hp), cos(q.x * 0.06 - q.y * 0.04 - hp));
        vec3 M = metal(n, ph + (1.0 - k) * 0.9 * sin(q.x * 0.035 + q.y * 0.05 + hp), mix(0.5, 0.7, k));
        vec3 lisible = mix(vec3(1.0, 0.94, 0.74), vec3(1.0, 0.74, 0.30), smoothstep(-52.0, 46.0, q.y - NC.y));
        M = mix(M, max(M * 0.9, lisible), 0.72 * k);                  // le prénom reste doré et clair, toujours lisible
        c = mix(c, M * (1.0 + 0.55 * a), plein);
        c += mix(O, froid(ph), 0.5 + 0.5 * sin(ph)) * vis * (1.0 - plein) * (exp(-max(w, 0.0) / 5.0) * (0.22 + 0.42 * a) + exp(-max(w, 0.0) / 16.0) * ss(29.0, 10.0, w) * (0.05 + 0.18 * a));
      }
    }
  }

  // chaque syllabe envoie une vague de lumière depuis le prénom
  float dn = length(q - vec2(0.0, 262.0)); vec4 rr = (vec4(dn) - ond * 760.0) / 34.0;
  float vague = dot(exp(-rr * rr), max(vec4(0.0), 1.0 - ond / 1.25)) * (1.0 - 0.8 * visage);
  c += c * vague * 0.7 + mix(T, O, 0.5 + 0.5 * sin(g * 2.0 + rot)) * vague * 0.03 * ss(640.0, 560.0, d);

  // entre deux phrases, le prénom encore affiché : le logo garde la lumière du repos
  c *= 1.0 + 0.22 * (1.0 - 0.8 * visage) * p * (1.0 - smoothstep(0.0, 0.25, m));

  // les couleurs du dessin restent exactes ; une lumière trop forte tire vers le blanc sans changer la teinte de l'or
  float mx = max(max(c.r, c.g), max(c.b, 0.001)), mm = min(mx, 0.9) + 0.1 * (1.0 - exp(-max(mx - 0.9, 0.0) / 0.3));
  c = mix(c * (mm / mx), vec3(mm), clamp((mx - 1.0) * 0.42, 0.0, 0.75));
  vec2 voile = vec2(1.0);                                                      // l'image de la maman est transparente : le décor vivant se voit à travers
  float d0 = length(q0), plein0 = entier * ss(509.0, 501.0, d0);
  if (plein0 > 0.0) {                                                       // l'image complète : ses couleurs exactes, et la lumière chaude derrière elle qui respire
    vec3 I = texture2D(centre, q0 / 1018.0 + 0.5).rgb;
    float F = 0.08 + 0.17 * (0.5 + 0.5 * sin(t * 0.9)) + 0.08 * l + 0.50 * m + 0.05 * a, y = lum(I);
    vec2 w = (q0 - face.xy) / face.zw;
    float hors = smoothstep(1.0, 1.35, length(w)), dedans = ss(452.0, 436.0, d0);
    float sombre = ss(0.40, 0.10, y) * exp(-dot(w, w) * 0.16) * ss(1.1, 0.3, w.y);
    vec3 J = I + (I * vec3(1.0, 0.84, 0.58) * smoothstep(0.10, 0.34, I.r - I.b) * 1.1 + vec3(1.0, 0.68, 0.30) * sombre * 0.34) * F * hors * dedans;
    float ht = abs(mod(atan(q0.y, q0.x) + 1.5707963 + 3.1415927, 6.2831853) - 3.1415927) / 3.1415927;
    J *= 1.0 + 1.1 * voix(ht * 0.55) * (1.0 - dedans);                      // ses propres traits suivent la voix
    c = mix(c, min(J, vec3(1.0)), plein0);
    voile = mix(vec2(1.0), vec2(ECLAT, VOILE), dedans);                                        // ses traits, tout autour, restent nets
  }
  // l'intérieur du rond reste noir ; l'anneau est comme du verre : le décor se voit entre ses filets de lumière
  float noir = max(ss(566.0, 486.0, d), plein0), verre = ss(604.0, 560.0, d) * 0.30;
  gl_FragColor = vec4(c * ss(860.0, 740.0, d), max(noir, max(verre, clamp(mm * 1.15, 0.0, 1.0) * ss(660.0, 600.0, d)))) * voile.xxxy;
}
