// Il paraît doucement, puis il tourne doucement la tête, à droite puis à gauche
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D homme;
uniform float t, m, jour, la, tete;    // la : 0 absent, 1 présent ; tete : 0 à 7
varying vec2 u;
void main() {
  vec2 w = vec2(clamp(u.x + 0.0016 * sin(t * 0.8) * (1.0 - u.y), 0.004, 0.996), clamp(u.y - 0.0016 * sin(t * 1.1) * (1.0 - u.y), 0.003, 0.997)); float i = floor(min(tete, 6.999)), f = tete - i;
  vec4 c = mix(texture2D(homme, vec2((i + w.x) / 8.0, w.y)), texture2D(homme, vec2((i + 1.0 + w.x) / 8.0, w.y)), smoothstep(0.0, 1.0, f));
  // il paraît doucement, des pieds jusqu'au turban, dans une clarté dorée très douce
  float x = clamp((la * 1.75 - (1.0 - u.y) * 0.75) / 1.0, 0.0, 1.0), a = x * x * (3.0 - 2.0 * x), bord = a * (1.0 - a) * 4.0;
  vec3 k = c.rgb / max(c.a, 0.004) * (1.0 + 0.10 * m) + ORT * bord * 0.22; float al = c.a * a * jour;
  gl_FragColor = vec4(k * al, al);
}
