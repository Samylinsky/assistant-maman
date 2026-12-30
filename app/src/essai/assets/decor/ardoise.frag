#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D noms;
uniform vec3 cor, email;               // l'or des traits ; l'émail du dos
uniform float t, m;
varying vec4 a, b;
varying vec2 c;
float S(float x0, float x1, float x) { float k = clamp((x - x0) / (x1 - x0), 0.0, 1.0); return k * k * (3.0 - 2.0 * k); }
float q2(float x) { return x * x; }      // un carré : pow() d'un nombre négatif n'existe pas sur toutes les cartes graphiques
float khatim(vec2 f) { f = abs(f); return min(max(f.x, f.y), (f.x + f.y) * 0.70710678); }
float fil(float d, float w, float e) { return S(w + e, max(w - e, 0.0), abs(d)); }
void main() {
  vec2 q = a.xy; float e = khatim(q) * 1.12, ep = c.x * 1.25, dedans = S(1.0 + ep, 1.0 - ep, e);
  if (dedans <= 0.0) discard;
  float biais = 0.5 + 0.5 * sin(b.z * 3.0 + q.x * 1.2 + q.y * 2.0), nappe = exp(-q2((q.x * 0.75 + q.y + b.z * 2.6) / 0.30));
  vec3 or1 = cor * mix(vec3(0.60, 0.50, 0.42), vec3(1.06, 1.10, 1.22), 0.25 + 0.75 * biais);
  vec3 z; float al;
  if (a.z < 0.5) {                     // l'étoile à huit pointes, comme avant
    float x = fil(e - 0.955, 0.034, ep) * 1.05 + fil(e - 0.785, 0.010, ep) * 0.55 + fil(khatim(vec2(q.x + q.y, q.x - q.y) * 0.70710678) * 1.16 - 0.44, 0.012, ep) * 0.75 + fil(e - 0.16, 0.012, ep) * 0.5;
    z = or1 * x * (0.72 + 0.4 * m) + or1 * (0.055 + 0.10 * biais * biais) + vec3(1.0, 0.90, 0.68) * nappe * (0.16 + 0.75 * x);
    al = 0.30 + 0.30 * min(x, 1.0);
  } else {                             // le dos : l'émail profond, le double filet d'or, et le Nom
    float d = length(q), x = fil(e - 0.955, 0.036, ep) + fil(e - 0.865, 0.009, ep) * 0.7;
    float ec = abs(sin(atan(q.y, q.x) * 8.0)) * S(0.80, 0.70, e) * S(0.55, 0.78, d);
    z = email * (0.55 + 0.75 * S(1.0, 0.0, d)) + email * ec * 0.55 + cor * 0.035;
    vec2 w = (vec2(q.x, q.y) / 0.80 * 0.5 + 0.5); float s = 0.0;
    if (w.x > 0.0 && w.x < 1.0 && w.y > 0.0 && w.y < 1.0) s = texture2D(noms, (b.xy + clamp(w, 0.004, 0.996)) * 0.1).r;
    float fin = clamp(160.0 / (18.0 * 0.80 * c.y * 2.0), 0.014, 0.34), nom = S(0.5 - fin, 0.5 + fin, s), aura = S(0.06, 0.52, s);
    vec3 cn = mix(cor * 1.05, vec3(1.0, 0.97, 0.88), 0.45 + 0.40 * S(0.5, 0.85, s));
    z += cor * aura * (0.10 + 0.42 * b.w); z = mix(z, cn * (0.92 + 0.30 * b.w), nom);
    z += or1 * x * 0.95 + vec3(1.0, 0.92, 0.72) * nappe * (0.10 + 0.5 * x);
    al = 0.94;
  }
  al *= dedans * a.w; gl_FragColor = vec4(z * dedans * a.w, al);
}
