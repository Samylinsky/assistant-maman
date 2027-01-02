// Les lettres se posent quand leurs paillettes arrivent, scintillent, puis se défont.
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D mot;
uniform vec4 zone;
uniform float t, k, o, m;               // temps, arrivée, départ (0 à 1), voix de la phrase
varying vec2 q, u;
float ss(float a, float b, float x) { float k = clamp((x - a) / (b - a), 0.0, 1.0); return k * k * (3.0 - 2.0 * k); }
float hasard(vec2 c) { return fract(sin(dot(mod(c, 289.0), vec2(12.9898, 78.233))) * 437.585); }
void main() {
  vec4 C = texture2D(mot, u);
  vec2 g = floor(q * 0.8);
  float h = hasard(g), x = u.x * 0.45;
  float la = ss(x + 0.15 * h + 0.28, x + 0.15 * h + 0.42, k) * (1.0 - ss(x + 0.15 * h, x + 0.15 * h + 0.14, o));
  float passe = (fract(t / 5.2) * 1.9 - 0.45) * zone.z + zone.x, e = (q.x + q.y * 0.35 - passe) / 26.0;
  float brille = step(0.90, h) * pow(0.5 + 0.5 * sin(t * (1.5 + 3.0 * hasard(g + 7.0)) + h * 90.0), 6.0);
  vec3 c = C.rgb * (1.0 + 0.45 * exp(-e * e) + 0.9 * brille + 0.15 * m) + C.rgb * C.rgb * 0.25 * exp(-e * e);
  gl_FragColor = vec4(min(c, vec3(C.a)), C.a) * la;
}
