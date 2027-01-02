// Chaque paillette vient se poser sur sa place dans une lettre, puis s'envole. Elles restent en bas du cercle : jamais sur le visage.
attribute vec2 c;                       // sa place dans la lettre
attribute vec4 g;                       // 4 nombres au hasard
uniform vec2 r;
uniform vec4 zone;
uniform float t, k, o;
varying float v;
varying float b;
void main() {
  float x = (c.x - zone.x) / zone.z * 0.45 + 0.15 * g.x;
  float a = clamp((k - x) / 0.40, 0.0, 1.0), s = clamp((o - x) / 0.40, 0.0, 1.0);
  float loin = 1.0 - a * a * (3.0 - 2.0 * a), vole = s * s;
  vec2 q = c + loin * vec2((g.y - 0.5) * 330.0 - 60.0 + 34.0 * sin(a * 5.0 + g.w * 6.28), (g.z - 0.35) * 150.0 + 22.0 * sin(a * 6.0 + g.x * 6.28))
             + vole * vec2(70.0 + (g.y - 0.5) * 300.0, (g.w - 0.35) * 150.0 + 20.0 * sin(s * 6.0 + g.z * 6.28));
  float bouge = sin(3.1415927 * min(a * 1.02, 1.0)) * step(0.001, a) + step(0.001, s) * (1.0 - s) * 1.1;
  float pose = step(0.999, a) * step(s, 0.001) * step(0.93, g.w) * pow(0.5 + 0.5 * sin(t * (1.2 + 2.5 * g.y) + g.x * 60.0), 8.0);
  v = (bouge * (0.55 + 0.45 * sin(t * (6.0 + 9.0 * g.y) + g.z * 40.0)) + pose) * (1.0 - smoothstep(425.0, 455.0, length(q))) * smoothstep(95.0, 150.0, q.y);
  b = g.x;
  float z = min(r.x, r.y * 0.8) / 1335.0;
  gl_Position = vec4(vec2(q.x * z, r.y * 0.05 - q.y * z) / (0.5 * r), 0.0, 1.0);
  gl_PointSize = max(1.5, (3.2 + 5.5 * g.z * g.z * g.z + 5.0 * pose) * z * 1.5);
}
