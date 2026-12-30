// Les ardoises : chaque coin est déjà placé (le calcul en relief est fait avant). u, v : place sur l'ardoise (-1 à 1)
attribute vec4 q;                      // x, y (largeurs d'écran), u, v
attribute vec4 g;                      // face (0 l'étoile d'or, 1 le Nom), numéro du Nom, éclat du métal, présence
attribute vec2 h;                      // demi-taille (largeurs d'écran), lumière du Nom
uniform vec2 r;
varying vec4 a, b;
varying vec2 c;
void main() {
  gl_Position = vec4(q.x * 2.0 - 1.0, 1.0 - 2.0 * q.y * r.x / r.y, 0.0, 1.0);
  a = vec4(q.zw, g.x, g.w); b = vec4(mod(g.y, 10.0), floor(g.y / 10.0 + 0.001), g.z, h.y); c = vec2(1.0 / max(h.x * r.x, 1.0), h.x * r.x);
}
