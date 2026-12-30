// L'appel à la prière : aucune musique, seulement des ondes de lumière très douces qui partent du balcon
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform float t, ad, jour;
varying vec2 u;
float q2(float x) { return x * x; }      // un carré : pow() d'un nombre négatif n'existe pas sur toutes les cartes graphiques
void main() {
  vec2 q = (u - 0.5) * 2.0; float d = length(q), o = 0.0;
  for (int i = 0; i < 4; i++) { float k = fract(t * 0.13 + float(i) * 0.25); o += exp(-q2((d - k) / 0.020)) * (1.0 - k) * (1.0 - k) * smoothstep(0.0, 0.10, k); }
  float an = atan(q.y, q.x), fe = 0.55 + 0.45 * sin(an * 16.0 + t * 0.2);
  gl_FragColor = vec4(vec3(1.0, 0.78, 0.44) * (o * 0.085 * fe + exp(-d * d * 22.0) * 0.05) * ad * jour * smoothstep(1.0, 0.7, d), 1.0);
}
