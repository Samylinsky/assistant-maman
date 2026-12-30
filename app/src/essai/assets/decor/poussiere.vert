// Poussière d'or et de turquoise qui monte de la mer jusqu'aux étoiles, du fond jusque tout près de nous
attribute vec4 s;                      // 4 nombres au hasard
uniform vec2 r, incl;
uniform vec4 lieu;
uniform float t, m, vue;
varying vec4 v;
void main() {
  float e = r.y / r.x, pro = s.z * s.z, vi = 0.010 + 0.022 * s.w, k = fract(s.y + t * vi), h = fract(s.w * 7.31 + s.x * 3.17);
  float x = s.x * 1.1 - 0.05 + 0.035 * sin(t * (0.10 + 0.15 * h) + s.y * 40.0) + 0.018 * sin(k * 17.0 + s.w * 9.0), y = 1.02 - 1.04 * k;
  vec2 q = vec2(x, y * e) + incl * vec2(0.02 + 0.10 * pro, 0.01 + 0.05 * pro);
  float d = length(q - vec2(0.5, 0.45 * e)), hors = smoothstep(0.47, 0.56, d);
  float vieq = sin(k * 3.1415927), sc = 0.45 + 0.55 * sin(t * (0.7 + 1.8 * h) + s.x * 70.0);
  float gros = step(0.93, s.z);        // quelques lumières floues, tout près
  gl_Position = vec4(q.x * 2.0 - 1.0, 1.0 - 2.0 * q.y / e, 0.0, 1.0);
  gl_PointSize = (gros > 0.5 ? 26.0 + 46.0 * h : 3.0 + 7.0 * pro + 2.0 * m) * r.x / 1080.0;
  vec3 c = h < 0.62 ? vec3(1.0, 0.74, 0.36) : h < 0.88 ? vec3(0.32, 0.92, 0.90) : vec3(0.30, 0.95, 0.62);
  v = vec4(c * vieq * vue * hors * (gros > 0.5 ? 0.050 + 0.05 * m : (0.22 + 0.5 * pro) * sc * (0.8 + 0.8 * m)), gros);
}
