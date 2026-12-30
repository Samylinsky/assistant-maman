#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D balcon, vagues;
uniform float t, m, jour, la, bas;     // la : le muezzin est là ; bas : où la brume commence (0 à 1)
varying vec2 u;
void main() {
  vec4 c = texture2D(balcon, u); vec3 k = c.rgb / max(c.a, 0.004);
  float br = texture2D(vagues, vec2(u.x * 0.24 + t * 0.011, u.y * 0.40 - t * 0.006)).b, f = 1.0 - smoothstep(bas, bas + 0.16, u.y + 0.12 * (br - 0.5));
  k *= 0.90 + 0.10 * m + 0.05 * sin(t * 1.3) * smoothstep(0.55, 0.30, u.y) + 0.10 * la;
  k = mix(BL, k, smoothstep(0.0, 0.8, f)); float al = c.a * f * jour; gl_FragColor = vec4(k * al, al);
}
