#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D baleine, relief, vagues;
uniform vec3 dore, ciel;               // les couleurs du modèle
uniform float t, eau, force, m, ombre, miroir, sens;   // eau : hauteur de la surface ; ombre : 1 la nageoire du fond ; miroir : 1 le reflet ; sens : 1 vers la droite, -1 vers la gauche
varying vec4 v;                                 // place dans l'image, place à l'écran
varying vec2 k;                                 // direction du corps (vers la tête)
void main() {
  vec4 c = texture2D(baleine, v.xy);
  if (c.a < 0.02) discard;
  vec3 R = texture2D(relief, v.xy).rgb, al = c.rgb / c.a; al *= al;
  vec2 n = R.rg * 2.0 - 1.0; float nz = sqrt(max(0.0, 1.0 - dot(n, n)));
  vec2 T = normalize(k), N = vec2(-T.y, T.x) * sens;
  // l'image a été faite tête à droite, dos en haut
  vec3 w = normalize(vec3(T * n.x + N * n.y, nz));
  float gr = texture2D(vagues, v.xy * vec2(5.0, 2.2) + vec2(0.0, 0.25) * t).b - 0.5, g2 = texture2D(vagues, v.xy * vec2(9.0, 5.0) - vec2(0.05, 0.4) * t).b;
  w = normalize(w + vec3(gr * 0.30, (g2 - 0.5) * 0.30, 0.0));                       // l'eau ruisselle
  vec3 or1 = normalize(vec3((0.5 - v.z) * 1.1, 0.85, -0.18)), ci = normalize(vec3(0.25, 0.70, 0.66));
  float do_ = pow(max(0.0, dot(w, or1) * 0.6 + 0.4), 3.0), di = max(0.0, dot(w, ci) * 0.75 + 0.25), bord = pow(max(0.0, 1.0 - w.z), 2.5);
  vec3 z = al * (vec3(0.38, 0.74, 0.84) * di * di * 1.75 + vec3(0.030, 0.115, 0.135)) * (0.25 + 0.75 * R.b);
  z += dore * vec3(1.0, 0.88, 0.84) * do_ * (0.06 + 1.55 * bord) * (0.85 + 0.5 * m) + al * dore * do_ * 1.5;
  z += vec3(0.80, 1.0, 1.0) * pow(max(0.0, dot(w, normalize(vec3(0.15, 0.62, 0.77)))), 46.0) * 0.75 * (0.4 + 1.1 * g2);
  z += ciel * bord * 0.16 * max(0.0, -w.y + 0.5);
  z *= mix(1.0, 0.42, ombre);
  z = pow(clamp(z, 0.0, 1.0), vec3(0.4545));
  // sous la surface : une forme de lumière turquoise, qui s'efface avec la profondeur
  float on = 0.0045 * sin(v.z * 90.0 + t * 3.2) + 0.0035 * sin(v.z * 47.0 - t * 2.3), pr = v.w - (eau + on);
  float des = 1.0 - smoothstep(-0.0015, 0.0015, pr), ec = exp(-abs(pr) / 0.006);
  if (miroir > 0.5) { z = z * vec3(0.55, 0.85, 0.90); float f = 0.30 * exp(-max(pr, 0.0) / 0.10) * (0.45 + 0.9 * g2); gl_FragColor = vec4(z * c.a * f * force * (1.0 - des), c.a * f * 0.8 * force * (1.0 - des)); return; }
  float A = c.a * (des + (1.0 - des) * 0.70 * exp(-max(pr, 0.0) / 0.075)) * force;
  vec3 zz = mix(ciel * 0.44 * (0.35 + di * (0.5 + g2)), z, des) + vec3(0.85, 1.0, 1.0) * ec * (0.30 + 0.5 * g2);
  gl_FragColor = vec4(zz * A, A);
}
