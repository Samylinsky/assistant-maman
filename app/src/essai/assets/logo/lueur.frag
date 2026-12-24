precision mediump float;
uniform sampler2D mots;
uniform float tm, vue;
varying vec2 u;
void main() {
  vec3 x = texture2D(mots, u).rgb;
  float ecrit = smoothstep(0.0, 1.0, (tm - 3.6 - 2.1 * u.x) / 0.9), fin = 1.0 - smoothstep(11.5, 12.9, tm);
  float passe = exp(-pow((u.x - (tm - 6.9) * 0.75) / 0.07, 2.0)) + exp(-pow((u.x - (tm - 9.4) * 0.75) / 0.07, 2.0)), bat = 0.5 + 0.5 * sin(tm * 6.2831853 * 1.1);
  vec3 c = mix(vec3(1.0, 0.70, 0.30), vec3(1.0, 0.20, 0.16), smoothstep(0.885, 0.90, u.x));
  gl_FragColor = vec4(c * (x.g * (0.34 + 0.5 * passe) + x.r * (0.30 + 0.55 * passe + 0.25 * pow(bat, 6.0) * step(0.89, u.x))) * ecrit * fin * vue, 1.0);
}
