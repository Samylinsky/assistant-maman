#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D kiosque, vagues;
uniform vec4 lieu;
uniform float t, m, jour, cote;
varying vec2 u;
float q2(float x) { return x * x; }      // un carré : pow() d'un nombre négatif n'existe pas sur toutes les cartes graphiques
void main() {
  float ad = 0.0, x = u.x, y = u.y;
  // le muezzin respire à peine
  vec2 w = vec2(x + ad * 0.0014 * sin(t * 0.9) * smoothstep(0.52, 0.42, y) * step(0.40, y), y);
  vec4 A = texture2D(kiosque, vec2(clamp(x, 0.004, 0.996) * 0.5, y)), B = texture2D(kiosque, vec2(clamp(w.x, 0.004, 0.996) * 0.5 + 0.5, w.y));
  float app = smoothstep(0.0, 1.0, ad);
  vec4 c = mix(A, B, app);
  float lan = exp(-q2(length((vec2(x, y) - vec2(0.489, 0.395)) * vec2(1.0, 2.1)) / 0.23));
  vec3 k = c.rgb / max(c.a, 0.004) * KIOSQUE * mix(vec3(0.74, 0.80, 0.84), vec3(1.0), smoothstep(0.75, 0.25, y)) * (0.80 + 0.10 * m);
  k *= 1.0 + lan * (0.04 + 0.12 * app + 0.05 * sin(t * 1.7));
  float br = texture2D(vagues, vec2(x * 0.22 + cote * 0.4 + t * 0.010, y * 0.55 - t * 0.006)).b;
  float bas = 1.0 - smoothstep(0.80, 0.93, y + 0.10 * (br - 0.5));
  k = mix(BL, k, smoothstep(0.0, 0.85, bas));
  float al = c.a * bas * jour;
  gl_FragColor = vec4(k * al + vec3(1.0, 0.70, 0.34) * lan * (0.03 + 0.07 * app) * jour, al);
}
