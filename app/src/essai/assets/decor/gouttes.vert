// Éclaboussures, écume et gouttes : x, y (largeurs d'écran), taille, force ; genre (0 goutte, 1 brume, 2 étincelle) et teinte
attribute vec4 q;
attribute vec2 g;
uniform vec2 r;
varying vec4 v;
void main() {
  gl_Position = vec4(q.x * 2.0 - 1.0, 1.0 - 2.0 * q.y * r.x / r.y, 0.0, 1.0);
  gl_PointSize = max(q.z * r.x, 1.5);
  v = vec4(mix(vec3(0.72, 0.97, 1.0), vec3(1.0, 0.80, 0.48), g.y) * q.w, g.x);
}
