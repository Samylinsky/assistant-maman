#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform vec2 r, incl;
uniform vec4 lieu;
uniform float m, jour;
uniform sampler2D foule, priere, lampes;
varying vec4 v;                        // case, lumière, présence
varying vec2 k;                        // distance (0 : 50 m, 1 : 150 m)
void main() {
  // derrière la Kaaba, le Hijr ou le Maqam : on ne le voit pas
  vec2 s = vec2(gl_FragCoord.x, r.y - gl_FragCoord.y) / r, q = (vec2(s.x - 0.5, s.y * r.y / r.x - lieu.x) + incl * vec2(0.006, 0.0015)) / lieu.y;
  float cache = texture2D(lampes, vec2(q.x / PLAQUE.x + 0.5, (q.y - PLAQUE.z) / PLAQUE.y + 0.5)).r;
  if (cache < k.x) discard;
  vec2 w = 0.02 + 0.96 * gl_PointCoord; vec4 c = v.y > 15.5 ? texture2D(priere, (vec2(v.x, v.y - 16.0) + w) / 16.0) : texture2D(foule, (v.xy + w) / 16.0);
  if (c.a < 0.01) discard;
  c.rgb /= c.a;
  vec3 b = c.rgb * mix(FROID, CHAUD, v.z) * (0.62 + 0.52 * v.z + 0.12 * m);
  b = mix(b, LOIN, 0.30 * smoothstep(0.45, 0.85, k.x) * step(0.10, dot(c.rgb, vec3(0.33))));
  float al = c.a * v.a * jour;
  gl_FragColor = vec4(b * al, al);
}
