// Les colombes : x, y (largeurs d'écran), place dans la planche ; lumière, présence
attribute vec4 q;
attribute vec2 g;
uniform vec2 r;
varying vec4 v;
void main() { gl_Position = vec4(q.x * 2.0 - 1.0, 1.0 - 2.0 * q.y * r.x / r.y, 0.0, 1.0); v = vec4(q.zw, g); }
