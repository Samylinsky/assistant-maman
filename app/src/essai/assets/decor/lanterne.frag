// Une lanterne de papier et d'or qui monte dans la nuit
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D dessin;
uniform float t, force, h;
varying vec2 u;
void main() {
  vec2 q = (u - 0.5) * 2.0; vec2 w = (u - 0.5) * vec2(2.144, 1.55) + 0.5; vec4 c = texture2D(dessin, clamp(w, 0.0, 1.0)); if (w.x < 0.0 || w.x > 1.0 || w.y < 0.0 || w.y > 1.0) c = vec4(0.0);
  float vie = 0.88 + 0.08 * sin(t * 2.1) + 0.05 * sin(t * 5.3), d = length(q * vec2(1.0, 1.15)), lu = exp(-d * d * 4.5) * smoothstep(1.0, 0.5, d);
  vec3 a = h < 0.55 ? vec3(1.0, 0.68, 0.28) : h < 0.82 ? vec3(0.40, 1.0, 0.72) : vec3(1.0, 0.84, 0.56);
  gl_FragColor = vec4((c.rgb * mix(vec3(1.0), a * 1.25, 0.45) * vie + a * lu * 0.30 * vie) * force, c.a * force);
}
