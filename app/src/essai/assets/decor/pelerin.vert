// Les pèlerins : x, y (0 à 1), taille, distance ; case de la planche, lumière, présence
attribute vec4 q, g;
uniform vec2 r;
varying vec4 v;
varying vec2 k;
void main() {
  gl_Position = vec4(q.x * 2.0 - 1.0, 1.0 - 2.0 * q.y, 0.0, 1.0);
  gl_PointSize = q.z * r.x;
  v = vec4(g.xy, g.z, g.w); k = vec2(q.w, 0.0);
}
