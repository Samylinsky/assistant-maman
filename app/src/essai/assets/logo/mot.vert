// Les lettres d'or posées en bas du cercle (voir Lettres.java). Unités : celles du logo, y vers le bas.
attribute vec2 p;                       // de 0 à 1
uniform vec2 r;
uniform vec4 zone;                      // gauche, haut, largeur, hauteur
varying vec2 q, u;
void main() {
  u = p;
  q = zone.xy + p * zone.zw;
  float z = min(r.x, r.y * 0.8) / 1335.0;
  gl_Position = vec4(vec2(q.x * z, r.y * 0.05 - q.y * z) / (0.5 * r), 0.0, 1.0);
}
