// Étoiles : tout le ciel tourne très lentement autour de la grande étoile. Elles s'effacent derrière le logo et près de l'horizon.
attribute vec4 s;                      // 4 nombres au hasard ; s.x < 0 : la grande étoile
uniform vec2 r, incl;
uniform float t, m, vue, mot, tait;     // tait : la grande étoile baisse quand un Nom s'écrit sur elle
varying vec4 v;
void main() {
  float e = r.y / r.x, g = s.y * 6.2831853 + t * 0.0034, h = fract(s.w * 7.13 + s.y * 3.7);
  vec2 P = vec2(0.504, 0.0553 * e), q = P + sqrt(max(s.x, 0.0)) * 1.75 * vec2(cos(g), sin(g));
  if (s.x < 0.0) q = P;
  q += incl * vec2(0.034, 0.026) * (0.25 + 0.75 * s.z);
  float u = 1335.0 / min(1.0, e * 0.8), d = length(q - vec2(0.5, 0.45 * e)) * u, y = q.y / e;
  float on = smoothstep(560.0, 700.0, d) * smoothstep(0.70, 0.56, y) * vue;
  float sc = 0.62 + 0.38 * sin(t * (0.8 + 3.4 * h) + h * 60.0), gros = pow(s.w, 9.0);
  gl_Position = vec4(q.x * 2.0 - 1.0, 1.0 - 2.0 * y, 0.0, 1.0);
  vec3 c = h < 0.55 ? vec3(0.84, 0.94, 1.0) : h < 0.8 ? vec3(1.0, 0.86, 0.62) : vec3(0.55, 0.92, 0.96);
  gl_PointSize = (3.0 + 5.0 * s.w * s.w + 26.0 * gros) * r.x / 1080.0;
  v = vec4(c * (0.16 + 0.62 * s.w * s.w + 0.4 * gros) * sc * on * (1.0 - 0.55 * mot), step(0.86, s.w));
  if (s.x < 0.0) { gl_PointSize = (330.0 + 34.0 * sin(t * 1.1) + 90.0 * m) * r.x / 1080.0; v = vec4(vec3(1.0, 0.80, 0.52) * (0.86 + 0.14 * sin(t * 1.9)) * vue * (1.0 - 0.88 * tait), 2.0); }
}
