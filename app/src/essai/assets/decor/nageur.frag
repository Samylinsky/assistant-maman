// Une tortue ou une raie, vue d'en haut, juste sous la surface
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D vagues, dessin;
uniform vec2 r;
uniform float t, nage, force, genre, sens;
varying vec2 u;
float S(float a, float b, float x) { float k = clamp((x - a) / (b - a), 0.0, 1.0); return k * k * (3.0 - 2.0 * k); }
void main() {
  vec2 w = gl_FragCoord.xy / r.x, n = texture2D(vagues, w * vec2(0.6, 1.3) + vec2(0.03, 0.08) * t).rg - 0.5;
  float eau = S(0.22, 0.78, texture2D(vagues, w * vec2(1.2, 7.0) + vec2(-0.04, 0.17) * t).b * 0.6 + texture2D(vagues, w * vec2(3.0, 13.0) + vec2(0.06, 0.29) * t).b * 0.4);
  vec2 q = u + n * vec2(0.018, 0.034); float x = sens > 0.0 ? q.x : 1.0 - q.x, y = q.y - 0.5, lum = 1.0; vec4 c;
  if (genre > 0.5) {                   // la raie : ses ailes montent et descendent comme une vague
    float a = abs(y) * 2.0, ph = nage * 1.5 - (1.0 - x) * 2.6 - a * 1.1, le = 1.0 + 0.30 * a * (0.5 + 0.5 * sin(ph)); y *= le; x += 0.030 * a * a * cos(ph); lum = 1.0 + 0.40 * a * cos(ph);
    c = texture2D(dessin, clamp(vec2(x, y + 0.5), 0.0, 1.0));
  } else {                             // la tortue : quatre nageoires qui rament
    float p = sin(nage), bat = S(0.13, 0.42, abs(y)) * S(0.40, 0.62, x), arr = S(0.10, 0.30, abs(y)) * S(0.42, 0.22, x); x += bat * p * 0.105 * S(0.10, 0.50, abs(y)) + arr * sin(nage + 1.4) * 0.040; y *= 1.0 + bat * 0.16 * cos(nage);
    c = texture2D(dessin, clamp(vec2(x, y + 0.5), 0.0, 1.0));
  }
  vec3 k = c.rgb * lum * (0.62 + 0.62 * eau); float d = length((u - 0.5) * 2.0), ha = exp(-d * d * 3.0) * S(1.0, 0.6, d);
  float al = c.a * (0.80 - 0.18 * eau) * force; gl_FragColor = vec4(k * al * 1.12 + mix(vec3(0.10, 0.75, 0.70), vec3(0.16, 0.80, 0.95), genre) * ha * 0.085 * force, al);
}
