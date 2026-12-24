// Décor vivant : ciel, Voie lactée, plaques dorées, mosquée et mer. Dessiné à part, 30 fois par seconde, puis posé derrière le logo.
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
uniform sampler2D fond, details, vagues;

const float HY = 0.735, HP = 0.7188;                    // l'horizon : sur l'écran, dans l'image
const vec3 O = vec3(1.0, 0.72, 0.32), T = vec3(0.16, 0.86, 0.84);

float hasard(vec2 q) { vec3 k = fract(vec3(q.xyx) * 0.1031); k += dot(k, k.yzx + 33.33); return fract((k.x + k.y) * k.z); }
float lum(vec3 c) { return dot(c, vec3(0.3, 0.55, 0.15)); }

// plaques d'or à huit pointes dans les deux coins du haut : serrées dans le coin, elles se retournent par vagues et se détachent en s'éloignant
float khatim(vec2 f) { f = abs(f); return min(max(f.x, f.y), (f.x + f.y) * 0.70710678); }
vec3 plaques(vec2 s) {
  const float C = 82.0;
  float droite = step(540.0, s.x), x = mix(s.x, 1080.0 - s.x, droite);
  vec2 g = (vec2(x, s.y) + vec2(24.0, 18.0) + incl * vec2(mix(-14.0, 14.0, droite), 12.0)) / C, id = floor(g), f = fract(g) - 0.5;
  float h = hasard(id + droite * 19.0 + 3.0), h2 = hasard(id * 1.7 + droite * 7.0 + 11.0), dc = length((id + 0.3) * vec2(1.0, 0.86));
  float la = smoothstep(4.4, 2.4, dc + 1.9 * h2 - 0.4);
  if (la <= 0.0) return vec3(0.0);
  float ec = smoothstep(1.6, 3.8, dc + 0.8 * h);
  f -= ec * 0.10 * vec2(sin(t * 0.5 + h * 40.0), cos(t * 0.43 + h2 * 23.0));
  float ro = ec * (0.9 * sin(t * 0.21 + h * 19.0) + 1.6 * (h2 - 0.5)), k = cos(ro), n = sin(ro);
  f = vec2(k * f.x - n * f.y, n * f.x + k * f.y) * (1.0 + 0.55 * ec);
  float tour = fract(t * 0.060 - dc * 0.055 + h * 0.06 + droite * 0.41), an = smoothstep(0.0, 0.26, tour) * 6.2831853, c = max(abs(cos(an)), 0.05);
  vec2 z = h2 < 0.5 ? vec2(f.x / c, f.y) : vec2(f.x, f.y / c);
  float e = khatim(z), px = 1080.0 / r.x / C, ep = px * 1.1 / max(c, 0.4);
  float bord = smoothstep(ep + 0.014, ep * 0.3, abs(e - 0.342)), fil = smoothstep(ep + 0.006, 0.0, abs(e - 0.268)), rose = smoothstep(ep + 0.006, 0.0, abs(khatim(vec2(z.x + z.y, z.x - z.y) * 0.70710678 * 1.04) - 0.150));
  // la petite croix entre quatre étoiles, tant que la mosaïque est entière
  vec2 y = abs(fract(g + 0.5) - 0.5); float cr = max(min(y.x, y.y) - 0.045, max(y.x, y.y) - 0.13), croix = smoothstep(px * 1.6, 0.0, abs(cr)) * (1.0 - smoothstep(0.0, 0.35, ec));
  float dedans = smoothstep(0.345, 0.325, e), biais = 0.5 + 0.5 * sin(an + z.x * 3.0 + z.y * 5.0 + h * 6.0);
  float reflet = pow(max(0.0, sin(an * 0.5)), 1.0) * pow(max(0.0, 1.0 - abs(z.x * 0.7 + z.y - 1.6 * cos(an))), 6.0);
  float passe = exp(-pow((s.y + x - mod(t * 150.0 + droite * 460.0, 2100.0) + 200.0) / 60.0, 2.0));
  vec3 or1 = mix(vec3(0.62, 0.36, 0.12), vec3(1.0, 0.82, 0.48), 0.25 + 0.75 * biais);
  vec3 q = or1 * (bord * 1.05 + fil * 0.42 + rose * 0.62 + croix * 0.55) * (0.62 + 0.5 * m) + dedans * or1 * (0.055 + 0.10 * biais * biais);
  q += vec3(1.0, 0.88, 0.62) * (dedans * reflet * 1.1 + (bord + 0.5 * fil + 0.6 * rose + 0.7 * croix + 0.10 * dedans) * passe * 1.7);
  return q * la * (1.0 - 0.30 * ec);
}

vec3 ciel(vec2 s) {
  vec2 u = vec2(0.5 + (s.x - 0.5) * 0.965, s.y * HP / HY) + incl * vec2(0.010, 0.0035) * smoothstep(HY, HY - 0.12, s.y);
  vec3 z = texture2D(details, u).rgb;
  // les nuages glissent lentement vers les bords, sans fin
  float k0 = fract(t * 0.016), k1 = fract(t * 0.016 + 0.5), nu = z.b;
  vec2 dir = vec2(s.x < 0.5 ? -1.0 : 1.0, -0.16) * 0.055 * nu;
  vec3 c = mix(texture2D(fond, u - dir * (k0 - 0.5)).rgb, texture2D(fond, u - dir * (k1 - 0.5)).rgb, abs(k0 * 2.0 - 1.0));
  // la Voie lactée : ses étoiles scintillent, une lueur la remonte
  float g = z.g, h = hasard(floor(u * vec2(150.0, 325.0))), le = u.x * 0.9 - u.y * 2.2;
  float bande = smoothstep(0.30, 0.20, s.y);
  c += c / max(lum(c), 0.10) * g * (1.35 * pow(0.5 + 0.5 * sin(t * (1.2 + 3.0 * h) + h * 50.0), 2.0) - 0.45);
  c *= 1.0 + bande * (0.24 * sin(le * 9.0 - t * 0.55) + 0.18 * sin(le * 21.0 + t * 0.38) - 0.12 + 0.35 * m);
  // rayons de lumière derrière la mosquée, brume dorée
  vec2 q = (s - vec2(0.5, HY - 0.030)) * vec2(r.x / r.y, 1.0) * 2.16;
  float d = length(q), an = atan(q.x, -q.y);
  float ra = (0.5 + 0.5 * sin(an * 11.0 + t * 0.13 + 1.7 * sin(an * 4.0 - t * 0.09))) * (0.5 + 0.5 * sin(an * 23.0 - t * 0.21 + 2.0));
  float libre = mix(1.0, smoothstep(0.16, 0.34, lum(c)), smoothstep(HY - 0.075, HY - 0.055, s.y));
  c += O * vec3(1.0, 0.86, 0.72) * libre * (ra * exp(-d * 3.4) * 0.55 * smoothstep(0.03, 0.22, d) + exp(-d * 9.0) * 0.16) * (0.75 + 0.18 * sin(t * 0.7) + 0.9 * m);
  c += vec3(1.0, 0.62, 0.22) * z.r * (0.5 + 0.5 * sin(t * 1.9 + s.x * 900.0)) * 0.8;
  return c * (1.0 - mot * 0.45 * smoothstep(0.34, 0.24, s.y));
}

vec2 pente(vec2 w) {
  vec2 n = texture2D(vagues, w * vec2(0.55, 0.42) + vec2(0.010, 0.060) * t).rg - 0.5;
  n += (texture2D(vagues, w * vec2(1.25, 0.95) + vec2(-0.035, 0.105) * t).rg - 0.5) * 0.8;
  n += (texture2D(vagues, w * vec2(2.9, 2.3) + vec2(0.080, 0.170) * t).rg - 0.5) * 0.55;
  return n;
}

vec3 mer(vec2 s) {
  float d = (s.y - HY) / (1.0 - HY), z = 1.0 / (d + 0.055), A = smoothstep(0.0, 0.16, d), pr = 0.25 + 0.75 * d;
  vec2 w = vec2((s.x - 0.5) * z * 0.62 + incl.x * 0.02, z * 0.95), n = pente(w) * A;
  // la voix : des cercles de lumière avancent sur l'eau
  vec2 q = vec2((s.x - 0.5) * 1.15, (d - 0.10) * (0.42 + 0.35 * d));
  float dv = length(q), an = 0.0; vec4 e = (vec4(dv) - ond * 0.42 - 0.02) / (0.020 + 0.05 * dv);
  float cercles = dot(exp(-e * e), max(vec4(0.0), 1.0 - ond / 1.35)) * (0.35 + 0.65 * p);
  n += normalize(q + 0.0001) * cercles * 0.35;
  vec2 u = vec2(0.5 + (s.x - 0.5) * 0.965, HP + (s.y - HY) * (1.0 - HP) / (1.0 - HY));
  u += vec2(n.x * 0.085, n.y * 0.050) * pr + incl * vec2(0.010, 0.0);
  u.y = clamp(u.y, HP + 0.0015, 0.998);
  vec3 c = texture2D(fond, u).rgb;
  c *= 0.90 + 1.15 * clamp(n.y * 1.6 + 0.10, -0.42, 0.9) * A;
  // éclats : le haut des vagues accroche la lumière
  float ecl = texture2D(vagues, w * vec2(3.7, 3.1) + vec2(-0.11, 0.23) * t).b * texture2D(vagues, w * vec2(2.3, 1.7) + vec2(0.09, 0.14) * t).b;
  ecl = smoothstep(0.40, 0.62, ecl) * A;
  float L = lum(c);
  c += (c / max(L, 0.12)) * ecl * (0.04 + 1.5 * L);
  // l'anneau du logo se reflète, ses couleurs tournent
  vec2 y = vec2((s.x - 0.5 + n.x * 0.10 * pr) * 1290.0, (2.0 * HY - s.y - 0.45 + n.y * 0.09) * 1290.0 * r.y / r.x);
  float da = abs(length(y * vec2(1.0, 0.62) - vec2(0.0, 0.0)) - 548.0), ga = atan(y.y, y.x);
  vec3 ca = mix(T, O, smoothstep(-0.25, 0.25, sin(ga * 2.0 + t * 0.35)));
  c += ca * exp(-da / 46.0) * (0.06 + 0.10 * l + 0.55 * m + 0.05 * sin(t * 1.3)) * (0.35 + 1.6 * clamp(n.y + 0.35, 0.0, 1.0)) * A;
  c += mix(T, O, 0.5 + 0.5 * sin(dv * 18.0 - t * 2.0)) * cercles * (0.10 + 0.4 * clamp(n.y + 0.4, 0.0, 1.0)) * A;
  // les comètes laissent une traînée sur l'eau
  vec2 x = (vec2(s.x) + n.x * 0.09 * pr - vec2(c1.x, c2.x)) / (0.012 + 0.05 * d);
  vec2 fc = exp(-x * x) * vec2(c1.z, c2.z) * (0.25 + 1.6 * clamp(n.y + 0.30, 0.0, 1.0)) * A * (1.0 - 0.6 * d);
  c += mix(O, T, c1.w) * fc.x * 0.42 + mix(O, T, c2.w) * fc.y * 0.42;
  c += O * or_ * (0.05 + 0.5 * ecl + 0.22 * clamp(n.y + 0.2, 0.0, 1.0)) * A * exp(-pow((s.x - 0.5) * 2.4, 2.0));
  // brume sur l'horizon
  float br = texture2D(vagues, vec2(s.x * 0.55 + t * 0.006, 0.31 + d * 0.3)).b;
  c = mix(c, texture2D(fond, vec2(u.x, HP - 0.004)).rgb * 1.05, exp(-d * 26.0) * (0.35 + 0.65 * br));
  return c;
}

void main() {
  vec2 s = vec2(gl_FragCoord.x, r.y - gl_FragCoord.y) / r;
  vec3 c = s.y < HY ? ciel(s) : mer(s);
  if (s.y < 0.20) { float y = s.y * r.y / r.x * 1080.0; c = c * (1.0 - 0.30 * smoothstep(420.0, 60.0, y + abs(s.x < 0.5 ? s.x : 1.0 - s.x) * 1080.0)) + plaques(vec2(s.x * 1080.0, y)); }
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
