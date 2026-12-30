// Dans le ciel : un croissant, une étoile à huit pointes, une rosace. Le trait d'or se dessine, reste un moment, puis s'efface.
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform float t, vie, genre, fin;      // vie : 0 à 1 du début à la fin ; fin : taille d'un point de l'écran dans le carré
varying vec2 u;
float S(float a, float b, float x) { float k = clamp((x - a) / (b - a), 0.0, 1.0); return k * k * (3.0 - 2.0 * k); }
float q2(float x) { return x * x; }      // un carré : pow() d'un nombre négatif n'existe pas sur toutes les cartes graphiques
float trait(float d, float w) { return S(w + fin, max(w - fin, 0.0), abs(d)) + 0.30 * exp(-abs(d) / (0.020 + fin)); }
vec2 tourne(vec2 q, float g) { float c = cos(g), s = sin(g); return vec2(c * q.x - s * q.y, s * q.x + c * q.y); }
float carre8(vec2 q) { q = abs(q); return min(max(q.x, q.y), (q.x + q.y) * 0.70710678); }
void main() {
  vec2 q = (u - 0.5) * 2.0; float d = length(q), an = atan(q.y, q.x), x = 0.0, ecrit = S(0.02, 0.30, vie), part = S(1.0, 0.74, vie);
  float av = fract((an + 1.5707963) / 6.2831853 + 0.5);                          // le trait avance autour du centre
  float dessin = S(0.0, 0.10, ecrit * 1.12 - abs(av - 0.5) * 2.0), lueur = exp(-d * d * 5.0);
  if (genre < 0.5) {                   // le croissant de lune, ajouré
    float a1 = d - 0.62, a2 = length(q - vec2(0.24, -0.10)) - 0.52, c = max(a1, -a2);
    x = trait(c, 0.006) * 1.05;
    float de = S(0.0, -0.03, c);
    float gr = abs(sin(an * 13.0) * sin((d - 0.62) * 34.0));
    x += de * (0.13 + 0.55 * S(0.14, 0.0, gr) * S(-0.018, -0.045, c));
    vec2 z = q - vec2(0.42, -0.16); float es = carre8(tourne(z, 0.39 + t * 0.12)) - 0.075;
    x += trait(es, 0.004) + S(0.0, -0.02, es) * 0.5;
  } else if (genre < 1.5) {            // l'étoile à huit pointes
    vec2 z = tourne(q, 0.10 * sin(t * 0.2));
    x = trait(carre8(z) - 0.60, 0.006) + 0.6 * trait(carre8(z) - 0.52, 0.003) + 0.8 * trait(carre8(tourne(z, 0.3926991)) - 0.34, 0.005) + 0.6 * trait(d - 0.17, 0.004);
    float se = abs(fract(an / 6.2831853 * 8.0 + 0.5) - 0.5) * 6.2831853 / 8.0 * d;
    x += 0.6 * trait(se, 0.003) * S(0.17, 0.19, d) * S(0.56, 0.50, d);
  } else {                             // la rosace à douze pétales
    vec2 z = tourne(q, t * 0.03); float a2 = atan(z.y, z.x), s = 6.2831853 / 12.0;
    for (int i = 0; i < 3; i++) {
      float f = float(i), b = mod(a2 + f * s * 0.5, s) - s * 0.5; vec2 y = d * vec2(cos(b), sin(b)) - vec2(0.44 - 0.12 * f, 0.0);
      float pe = length(vec2(y.x * 0.62, y.y * (1.5 + 0.4 * f))) - (0.125 - 0.022 * f); x += trait(pe, 0.004) * (0.85 - 0.18 * f);
    }
    x += 0.7 * trait(d - 0.70, 0.004) + 0.5 * trait(d - 0.74, 0.002) + 0.8 * trait(carre8(z) - 0.10, 0.004);
  }
  float poud = pow(max(0.0, sin(q.x * 61.0 + t) * sin(q.y * 57.0 - t * 1.3)), 14.0) * lueur;
  vec3 c = mix(vec3(1.0, 0.70, 0.32), vec3(1.0, 0.92, 0.74), S(0.6, 1.4, x)) * x * dessin + vec3(1.0, 0.72, 0.36) * lueur * 0.075 * ecrit + vec3(0.5, 0.95, 0.92) * poud * 0.35 * ecrit;
  float passe = exp(-q2((q.x + q.y * 0.6 - (vie - 0.30) * 5.5 + 1.0) / 0.22));
  gl_FragColor = vec4(c * (0.78 + 0.85 * passe) * part * S(1.0, 0.86, d), 1.0);
}
