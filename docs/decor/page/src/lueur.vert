// La lueur douce derrière les lettres
attribute vec2 p;
uniform vec2 r, incl;
varying vec2 u;
void main() {
  float e = r.y / r.x; u = p;
  vec2 q = vec2(0.5 + (p.x - 0.5) * 0.90, 0.1665 * e + (p.y * 0.25 - 0.102) * 0.90) + incl * 0.012;
  gl_Position = vec4(q.x * 2.0 - 1.0, 1.0 - 2.0 * q.y / e, 0.0, 1.0);
}
