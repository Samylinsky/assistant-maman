// Le balcon du muezzin et le muezzin : place dans l'écran (x, y, largeur, hauteur, en largeurs d'écran)
attribute vec2 p;
uniform vec2 r, incl;
uniform vec4 place;
varying vec2 u;
void main() { u = p; vec2 q = place.xy + p * place.zw + incl * vec2(-0.022, 0.005); gl_Position = vec4(q.x * 2.0 - 1.0, 1.0 - 2.0 * q.y * r.x / r.y, 0.0, 1.0); }
