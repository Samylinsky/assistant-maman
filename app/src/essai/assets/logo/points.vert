// Particules : elles suivent l'anneau, tournent autour de la dame ou montent du prénom.
// Leurs vitesses vont par huitièmes : quand fl repart de zéro (après 16 pi), rien ne saute à l'écran.
attribute vec4 s;                       // 4 nombres au hasard
uniform vec2 r;
uniform float t, fl, a, l, p, entier;    // entier : rien ne passe sur l'image de la famille
varying vec4 v;
void main() {
  float g, R, on = 0.18 + 0.2 * l + 0.65 * p + 0.5 * a;
  vec2 q;
  if (s.z < 0.45) {
    g = s.x * 6.2831853 + fl * (s.y < 0.5 ? 1.0 : -1.0) * (floor(s.w * 8.0) + 4.0) / 8.0;
    R = 548.0 + (32.0 + 24.0 * p) * sin(g * 3.0 + s.w * 6.2831853 + fl) + 26.0 * a * sin(s.x * 40.0 + t * 5.0);
    q = R * vec2(cos(g), sin(g));
  } else if (s.z < 0.8) {
    g = s.x * 6.2831853 + fl * (floor(s.w * 6.0) + 6.0) / 8.0;
    R = 190.0 + 190.0 * s.y + 16.0 * sin(t * 0.7 + s.w * 9.0) + 24.0 * a;
    q = vec2(cos(g) * R, sin(g) * R * 0.86 - 40.0);
  } else {
    float k = fract(s.w + fl / 50.2654825 * (floor(s.y * 16.0) + 13.0));
    q = vec2((s.x - 0.5) * 560.0 * (1.0 - 0.6 * k) + 40.0 * sin(k * 6.0 + s.y * 9.0), 300.0 - 560.0 * k);
    on *= p * sin(k * 3.1415927) * 1.2;
  }
  if (s.z >= 0.45) on *= 1.0 - entier;
  float z = min(r.x, r.y * 0.8) / 1335.0;
  vec2 e = vec2(q.x * z, r.y * 0.05 - q.y * z) / (0.5 * r);
  gl_Position = vec4(e, 0.0, 1.0);
  float sc = 0.6 + 0.4 * sin(t * (1.5 + 3.0 * s.y) + s.w * 30.0);
  gl_PointSize = (5.0 + 9.0 * s.y * s.y + 6.0 * a) * z * 1.6;
  vec3 c = s.x < 0.3 ? vec3(0.3, 0.92, 0.95) : s.x < 0.42 ? vec3(0.2, 0.9, 0.55) : s.x < 0.85 ? vec3(1.0, 0.75, 0.42) : vec3(1.0);
  v = vec4(c * on * sc, 1.0);
}
