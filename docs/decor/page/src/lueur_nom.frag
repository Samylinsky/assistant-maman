// La lumière derrière le Nom : un éclat doux et des rayons très lents
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform float t, force;
uniform vec3 cor;
varying vec2 u;
void main() {
  vec2 q = (u - 0.5) * 2.0; float d = length(q), an = atan(q.y, q.x);
  float ra = (0.5 + 0.5 * sin(an * 16.0 + t * 0.12)) * (0.6 + 0.4 * sin(an * 7.0 - t * 0.17)), fin = clamp((1.0 - d) / 0.55, 0.0, 1.0);
  gl_FragColor = vec4(cor * (exp(-d * d * 5.0) * 0.34 + ra * exp(-d * 2.6) * 0.26) * fin * fin * force, 1.0);
}
