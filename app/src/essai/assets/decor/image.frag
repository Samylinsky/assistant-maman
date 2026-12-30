// Un dessin posé dans le décor : voilier, palmiers… bouge : les feuilles au vent ; bas : où il se perd dans la brume
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D dessin, vagues;
uniform vec3 fond;
uniform float t, force, bouge, bas;
varying vec2 u;
void main() {
  float h = 1.0 - u.y, v = bouge * h * h; vec2 w = u + vec2(sin(t * 0.7 + u.y * 3.0) * 0.010 + sin(t * 1.9 + u.x * 9.0 + u.y * 5.0) * 0.004, cos(t * 0.9 + u.x * 6.0) * 0.004) * v;
  vec4 c = texture2D(dessin, clamp(w, 0.002, 0.998)); float f = 1.0;
  if (bas < 1.5) { float b = texture2D(vagues, vec2(u.x * 0.3 + t * 0.010, u.y * 0.4 - t * 0.006)).b; f = 1.0 - smoothstep(bas, bas + 0.16, u.y + 0.12 * (b - 0.5)); c.rgb = mix(fond * c.a, c.rgb, smoothstep(0.0, 0.8, f)); }
  gl_FragColor = c * f * force;
}
