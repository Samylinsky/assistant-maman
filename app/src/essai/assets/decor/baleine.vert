// La baleine : une bande souple qui suit son dos. x, y (largeurs d'écran), place dans l'image ; direction du corps
attribute vec4 q;
attribute vec2 g;
uniform vec2 r;
varying vec4 v;
varying vec2 k;
void main() {
  gl_Position = vec4(q.x * 2.0 - 1.0, 1.0 - 2.0 * q.y * r.x / r.y, 0.0, 1.0);
  v = vec4(q.zw, q.xy); k = g;
}
