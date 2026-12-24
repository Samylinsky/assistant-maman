// Message caché : des étoiles quittent leur place, tournent autour de Nour, s'envolent et écrivent dans le ciel. Puis elles retombent en pluie d'or sur la mer.
attribute vec4 c, s;                   // place dans le texte (x, y), force, coeur ; 4 nombres au hasard
uniform vec2 r, incl;
uniform float t, tm, vue;              // tm : secondes depuis le début du message
varying vec4 v;
float S(float x) { x = clamp(x, 0.0, 1.0); return x * x * (3.0 - 2.0 * x); }
void main() {
  float e = r.y / r.x, u = min(1.0, e * 0.8) / 1335.0, g0 = s.y * 6.2831853;
  vec2 C = vec2(0.5, 0.45 * e);
  vec2 m = vec2(s.x * 1.04 - 0.02, (0.03 + 0.62 * s.z) * e) + incl * 0.02;                                   // chez elle, dans le ciel
  vec2 b = vec2(0.5 + (c.x - 0.5) * 0.90, 0.1665 * e + (c.y - 0.102) * 0.90) + incl * 0.012;                 // sa place dans le mot
  float d1 = 1.0 * s.w, x1 = tm - d1, e1 = S(x1 / 1.7), d2 = 2.5 + 2.1 * c.x + 0.35 * s.x, e2 = S((tm - d2) / 1.5);
  float g = atan(m.y - C.y, m.x - C.x) + max(0.0, x1) * (1.1 + 0.5 * s.z) + 0.25 * max(0.0, x1) * max(0.0, x1), R = u * (565.0 + 85.0 * s.z + 14.0 * sin(t * 2.0 + g0));
  vec2 o = C + R * vec2(cos(g), sin(g)), q = mix(m, o, e1);
  vec2 h = vec2(mix(0.5, b.x, 0.30) + 0.16 * (s.w - 0.5), 0.262 * e);                                        // elles partent du haut de l'anneau
  q = mix(mix(q, h, e2), mix(h, b, e2), e2) + 0.0011 * vec2(sin(t * 1.7 + g0), cos(t * 1.3 + g0 * 2.0)) * e2;
  float chute = tm - (11.6 + 1.5 * s.y + 0.5 * c.x), eau = (0.757 + 0.215 * pow(s.z, 1.4)) * e, fin = 0.0;
  if (chute > 0.0) {
    float G = 0.62 * e, tb = sqrt(2.0 * max(0.0, eau - b.y) / G);
    float x = min(chute, tb);
    q = b + vec2((s.w - 0.5) * 0.10 * x, 0.5 * G * x * x);
    fin = clamp((chute - tb) / 0.55, 0.0, 1.0);
  }
  float etat = e2 * (1.0 - S(chute * 1.2)), vol = max(e1 * (1.0 - e2), step(0.001, chute) * (1.0 - fin));    // écrit ; en voyage
  float repos = step(0.80, s.w) * (0.10 + 0.32 * s.y) * (1.0 - e1), re = 0.55 + 0.45 * sin(t * (2.0 + 4.0 * s.x) + g0 * 3.0);
  float loin = length(q - C) / u, der = mix(smoothstep(545.0, 590.0, loin), 1.0, max(e2, step(0.001, chute) * 0.75));
  float passe = exp(-pow((c.x - (tm - 6.9) * 0.75) / 0.05, 2.0)) + exp(-pow((c.x - (tm - 9.4) * 0.75) / 0.05, 2.0));
  float bat = c.w > 0.5 ? 0.35 * pow(0.5 + 0.5 * sin(tm * 6.2831853 * 1.1), 6.0) : 0.0;
  if (c.w > 0.5) q += (b - vec2(0.5 + (0.944 - 0.5) * 0.90, 0.1665 * e + (0.093 - 0.102) * 0.90)) * bat * 0.35 * etat;
  vec3 orc = mix(vec3(1.0, 0.76, 0.38), vec3(1.0, 0.95, 0.82), s.x * s.x), rose = mix(vec3(1.0, 0.22, 0.20), vec3(1.0, 0.62, 0.45), s.x * s.x);
  vec3 k = mix(vec3(0.80, 0.93, 1.0), c.w > 0.5 ? rose : orc, max(e2, e1 * 0.75));
  float on = repos * re + vol * (0.30 + 0.45 * re) * mix(1.0, 0.6, step(0.001, chute)) + etat * c.z * (0.62 + 0.30 * re + bat + 1.5 * passe) + 1.1 * sin(3.1415927 * fin) * step(0.001, chute);
  gl_Position = vec4(q.x * 2.0 - 1.0, 1.0 - 2.0 * q.y / e, 0.0, 1.0);
  gl_PointSize = (4.0 + 3.0 * s.y + 4.5 * etat + 3.0 * vol + 7.0 * passe * etat + 12.0 * sin(3.1415927 * fin)) * r.x / 1080.0;
  v = vec4(k * on * der * vue, 0.0);
}
