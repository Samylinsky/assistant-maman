// Poussière et tête des comètes : x, y (0 à 1), taille, force ; teinte à part (2 et plus : la tête)
attribute vec4 q;
attribute float g;
uniform vec2 r;
varying vec4 v;
void main() {
  gl_Position = vec4(q.x * 2.0 - 1.0, 1.0 - 2.0 * q.y, 0.0, 1.0);
  gl_PointSize = q.z * r.x / 1080.0;
  v = vec4(mix(vec3(1.0, 0.76, 0.40), vec3(0.32, 0.94, 0.92), fract(g * 0.5) * 2.0) * q.w, step(1.99, g));
}
