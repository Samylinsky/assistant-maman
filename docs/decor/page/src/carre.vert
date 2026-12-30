// Un carré posé dans l'image : centre et demi-taille (en largeurs d'écran), angle
attribute vec2 p;
uniform vec2 r;
uniform vec4 place;
uniform float angle;
varying vec2 u;
void main() {
  float e = r.y / r.x, c = cos(angle), n = sin(angle); u = p;
  vec2 q = (p - 0.5) * 2.0 * place.zw; q = place.xy + vec2(c * q.x - n * q.y, n * q.x + c * q.y);
  gl_Position = vec4(q.x * 2.0 - 1.0, 1.0 - 2.0 * q.y / e, 0.0, 1.0);
}
