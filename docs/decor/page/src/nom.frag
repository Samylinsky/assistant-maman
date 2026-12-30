// Un Nom seul, écrit en lumière dans le ciel
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D noms;
uniform vec3 cor;
uniform vec2 cel;
uniform float force, taille;           // taille : points d'écran de la case
varying vec2 u;
void main() {
  float s = texture2D(noms, (cel + clamp(u, 0.004, 0.996)) * 0.1).r, fin = clamp(160.0 / (18.0 * taille), 0.012, 0.3), n = smoothstep(0.5 - fin, 0.5 + fin, s), au = smoothstep(0.02, 0.5, s);
  vec3 c = mix(cor, vec3(1.0, 0.96, 0.86), 0.55); float al = max(n, au * 0.34); gl_FragColor = vec4((c * n + cor * au * (1.0 - n) * 0.30) * force, al * force * 0.96);
}
