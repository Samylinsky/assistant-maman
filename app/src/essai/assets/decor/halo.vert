// Le halo : des rubans de lumière qui tournent, ondulent avec la voix, et de petites comètes qui font le tour à l'intérieur du rond.
// Unités : comme le logo (1335 = la largeur de l'écran), centre du logo en (0, 0).
attribute vec4 q;                      // place le long du ruban (0 à 1), travers (-1 à 1), famille (0 à 9), fil dans la famille (0 à 1)
attribute float g;                     // genre : 0 fil, 1 voile, 2 comète du dedans
uniform vec2 r;
uniform float entier;                  // 1 : rien ne passe sur l'image de la famille
uniform float t, rot, a, l, p, m;      // les mêmes que le logo
uniform vec4 v0, v1, v2;               // la voix des dernières instants : elle descend du haut de chaque côté
varying vec4 v;                        // couleur, travers
varying vec2 k;                        // genre, douceur
float S(float x) { x = clamp(x, 0.0, 1.0); return x * x * (3.0 - 2.0 * x); }
float H(float n) { return fract(sin(n * 12.9898 + 4.137) * 43758.5453); }
float voix(float x) {                  // x : 0 en haut, 1 en bas
  float i = clamp(x, 0.0, 1.0) * 11.0; vec4 b = vec4(0.0, 1.0, 2.0, 3.0);
  vec4 w0 = max(vec4(0.0), 1.0 - abs(i - b)), w1 = max(vec4(0.0), 1.0 - abs(i - b - 4.0)), w2 = max(vec4(0.0), 1.0 - abs(i - b - 8.0));
  return dot(w0, v0) + dot(w1, v1) + dot(w2, v2);
}
void main() {
  float z = min(r.x, r.y * 0.8) / 1335.0, f = q.z, G = q.x * 6.2831853, h1 = H(f), h2 = H(f + 7.0), h3 = H(f + 13.0);
  vec3 T = vec3(0.16, 0.92, 0.90), V = vec3(0.10, 0.86, 0.50), O = vec3(1.0, 0.68, 0.28), B = vec3(0.86, 0.98, 1.0), c;
  float R, w, lum, dR = 0.0;
  if (g > 1.5) {                       // une petite comète, entre le dessin et les graduations
    float sens = mod(f, 2.0) < 0.5 ? 1.0 : -1.0, tete = sens * (t * (0.26 + 0.10 * h1) + rot * 0.5) + h2 * 6.2831853, lon = 0.34 + 0.22 * h3;
    G = tete - sens * q.x * lon;
    R = 424.0 + 5.0 * sin(G * 3.0 + t * 0.7 + h1 * 6.0);
    w = 1.7 * pow(max(0.0, 1.0 - q.x), 1.1) + 2.4 * exp(-q.x * q.x / 0.0012) + 0.15; w *= S(q.x / 0.03 + 0.12);
    float bat = S(sin(t * 0.23 + h1 * 6.28) * 1.6 + 0.6);
    lum = (pow(max(0.0, 1.0 - q.x), 3.2) * 0.75 + exp(-q.x * q.x / 0.004) * 0.7) * bat * (0.85 + 0.35 * p + 0.4 * m) * (1.0 - entier);
    c = mix(mix(O, T, step(0.5, h2)), B, pow(max(0.0, 1.0 - q.x), 14.0));
  } else {
    float sens = mod(f, 2.0) < 0.5 ? 1.0 : -1.0, n1 = 2.0 + mod(f, 3.0), n2 = 3.0 + mod(f * 2.0 + 1.0, 4.0), fil = q.w;
    float ht = abs(mod(G + 1.5707963 + 3.1415927, 6.2831853) - 3.1415927) / 3.1415927, vo = voix(ht * 0.85);
    float A = 10.0 + 6.0 * l + p * (24.0 + 30.0 * m) + 42.0 * vo;               // au repos il respire, avec la voix il s'ouvre
    A *= 0.60 + 0.80 * h3;
    float tw = (fil - 0.5) * (1.5 + 0.9 * h1);                                  // les fils d'un même ruban se tordent ensemble
    float o1 = sin(n1 * G + sens * (rot * (2.4 + 1.6 * h1) + t * 0.16) + h1 * 6.2831853 + tw), o2 = sin(n2 * G - sens * (rot * (3.0 + h2) + t * 0.11) + h2 * 6.2831853 + tw * 1.7);
    float fre = sin(9.0 * G + t * 3.1 + f) * vo * 4.0 + sin(14.0 * G - t * 4.3 + f * 2.0) * vo * 2.5;             // le frisson de la voix
    float o = 0.62 * o1 + 0.38 * o2;
    R = 556.0 + A * (o * (o > 0.0 ? 1.0 : 0.70) + 0.30) + (fil - 0.5) * (6.0 + 0.42 * A) + fre + 3.0 * sin(t * 1.3);
    R = min(R, 638.0 + 0.25 * max(0.0, R - 638.0)); R = max(R, 510.0 + 0.2 * max(0.0, R - 510.0));
    float env = 0.30 + 0.70 * pow(max(0.0, 0.5 + 0.5 * sin(G + sens * rot * 2.0 + h2 * 6.2831853)), 1.4), fc = mod(f, 5.0);
    vec3 c1 = fc < 0.5 ? T : fc < 1.5 ? O : fc < 2.5 ? mix(T, B, 0.55) : fc < 3.5 ? V : mix(O, B, 0.35);
    vec3 c2 = fc < 0.5 ? B : fc < 1.5 ? mix(O, B, 0.4) : fc < 2.5 ? V : fc < 3.5 ? T : O;
    c = mix(c1, c2, S(0.5 + 0.5 * sin(G * 2.0 - sens * rot * 3.0 + h3 * 6.2831853)));
    if (g > 0.5) {                     // un voile translucide, du coeur de l'anneau jusqu'au ruban
      float s = q.y * 0.5 + 0.5; R = mix(548.0, R, s); w = 0.0;
      lum = (0.022 + 0.050 * p + 0.065 * m) * env * pow(max(0.0, s), 1.5);
    } else {
      float bord = 1.0 - abs(fil - 0.5) * 1.1;
      w = 0.75 + 1.35 * bord * bord + 0.8 * vo;
      lum = (0.17 + 0.08 * l + 0.15 * p + 0.13 * m + 0.26 * vo) * env * (0.35 + 0.65 * bord);
    }
  }
  float px = max(w * z, 0.55), mou = 1.0;                                       // au moins un point d'écran : pas de pointillés
  if (g < 0.5 || g > 1.5) { lum *= min(1.0, w * z / 0.55); R += q.y * (px + mou) / z; }
  vec2 P = vec2(cos(G), sin(G)) * R * z;
  gl_Position = vec4(P.x / (0.5 * r.x), (r.y * 0.05 - P.y) / (0.5 * r.y), 0.0, 1.0);
  v = vec4(c * lum, q.y); k = vec2(g, (px + mou) / px);
}
