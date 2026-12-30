// Un poisson de lumière, vu d'en haut, qui ondule sous la surface
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform float t, nage, force, teinte, sens;
uniform vec2 r;
uniform sampler2D vagues, poisson;
varying vec2 u;
float S(float a, float b, float x) { float k = clamp((x - a) / (b - a), 0.0, 1.0); return k * k * (3.0 - 2.0 * k); }
void main() {
  vec2 w = gl_FragCoord.xy / r.x, n = texture2D(vagues, w * vec2(0.7, 1.5) + vec2(0.03, 0.08) * t).rg - 0.5;
  float eau = S(0.22, 0.78, texture2D(vagues, w * vec2(1.3, 7.5) + vec2(-0.04, 0.17) * t).b * 0.6 + texture2D(vagues, w * vec2(3.1, 14.0) + vec2(0.06, 0.29) * t).b * 0.4);
  vec2 q = u + n * vec2(0.030, 0.060); float x = sens > 0.0 ? q.x : 1.0 - q.x;       // x : 0 la queue, 1 la tête
  // le corps ondule : à peine à la tête, beaucoup à la queue ; les voiles suivent avec du retard
  float a = 0.016 + 0.125 * S(0.80, 0.0, x) * S(0.95, 0.25, x);
  float y = q.y - a * sin(x * 6.4 + nage) - 0.5; y *= 1.0 + 0.10 * sin(nage * 0.5) * S(0.16, 0.30, abs(y));
  vec3 M = texture2D(poisson, clamp(vec2(x + 0.010 * cos(x * 6.4 + nage) * S(0.5, 0.0, x), y + 0.5), 0.0, 1.0)).rgb;
  vec3 A = teinte < 0.5 ? vec3(0.06, 0.70, 0.78) : teinte < 1.5 ? vec3(1.0, 0.50, 0.12) : vec3(0.04, 0.66, 0.50), B = teinte < 0.5 ? vec3(0.80, 1.0, 1.0) : teinte < 1.5 ? vec3(1.0, 0.90, 0.64) : vec3(1.0, 0.94, 0.70);
  vec3 c = mix(A, B, M.b * 0.85) * M.r * 1.25 + mix(A, B, 0.45) * M.g * 0.85;
  float pres = clamp(M.r * 1.5 + M.g * 0.55, 0.0, 1.0), d = length((u - 0.5) * vec2(2.0, 2.0)), halo = exp(-d * d * 3.4) * S(1.0, 0.6, d);
  c *= 0.72 + 0.75 * M.r; float voile = 0.42 + 0.95 * eau;                                                  // la surface passe au-dessus de lui
  gl_FragColor = vec4((c * voile + A * halo * 0.26) * force, pres * (0.40 + 0.25 * (1.0 - eau)) * force);
}
