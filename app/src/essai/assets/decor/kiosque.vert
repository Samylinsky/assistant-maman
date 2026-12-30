// Les deux balcons, de chaque côté, au premier plan
attribute vec2 p;
uniform vec2 r, incl;
uniform vec4 lieu;
uniform float cote;                    // 0 : à gauche, 1 : à droite
varying vec2 u;
void main() {
  float e = r.y / r.x; u = p;
  vec2 q = vec2(p.x * 0.26 * lieu.y - 0.004, lieu.x + (-0.115 + 0.55 * p.y) * lieu.y);
  if (cote > 0.5) q.x = 1.0 - q.x;
  q += incl * vec2(-0.016, 0.004);
  gl_Position = vec4(q.x * 2.0 - 1.0, 1.0 - 2.0 * q.y / e, 0.0, 1.0);
}
