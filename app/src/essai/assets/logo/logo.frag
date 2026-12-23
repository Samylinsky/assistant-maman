// Logo vivant : anneau de métal liquide, dame holographique, onde qui devient le prénom.
// Unités : pixels du dessin (1254 x 1254), centre de l'anneau en (0, 0), y vers le bas.
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform vec2 r;            // taille de l'écran
uniform float t, rot, hp;  // temps (remis à zéro), angle de l'anneau, phase de l'onde
uniform float a, l, p, f;  // voix maintenant, écoute, parole, fusion onde -> prénom (0 à 1)
uniform vec4 ond;          // âge des 4 dernières syllabes (secondes)
uniform sampler2D m, nom, hist;   // dessin, prénom (distances), voix des 1,3 dernières secondes

const vec3 T = vec3(0.16, 0.84, 0.88), O = vec3(1.0, 0.68, 0.32), S = vec3(0.93, 0.95, 1.0);
const vec2 NC = vec2(4.0, 291.0), NT = vec2(310.0, 106.56);   // centre et demi-taille de l'image du prénom

// comme smoothstep, mais dans les deux sens
float ss(float a, float b, float x) { float k = clamp((x - a) / (b - a), 0.0, 1.0); return k * k * (3.0 - 2.0 * k); }
vec3 im(vec2 q) {
  vec2 u = (q + vec2(624.0, 612.0)) / 1254.0;
  vec2 b = smoothstep(vec2(0.0), vec2(0.012), u) * smoothstep(vec2(0.0), vec2(0.012), 1.0 - u);
  return texture2D(m, clamp(u, 0.0, 1.0)).rgb * b.x * b.y;
}
float voix(float age) { return texture2D(hist, vec2(clamp(age, 0.008, 0.992), 0.5)).r; }
float flot(vec2 s) { return 0.5 + 0.25 * sin(s.x * 1.7 + t * 0.6 + sin(s.y * 1.3 - t * 0.5) * 1.6) + 0.25 * sin(s.y * 1.9 - t * 0.5 + sin(s.x * 1.5 + t * 0.4) * 1.5); }
float lum(vec3 c) { return dot(c, vec3(0.35, 0.5, 0.15)); }

// or, argent et turquoise qui se reflètent dans un métal bombé (n : pente, ph : couleur qui avance)
vec3 metal(vec2 n, float ph) {
  float b = 0.5 + 0.5 * sin(n.y * 3.4 + n.x * 1.9 + ph * 2.0);
  vec3 c = mix(T * 0.55, O * 0.9, smoothstep(0.25, 0.75, 0.5 + 0.5 * sin(ph + n.x * 1.1)));
  c = mix(c * 0.45, c, smoothstep(0.0, 0.5, b));
  c = mix(c, S, smoothstep(0.72, 1.0, b) * 0.9);
  return c + S * pow(max(0.0, dot(n, vec2(-0.55, -0.83))), 5.0) * 0.55;
}

// trois filets de métal qui se rejoignent
float filets(float d, float g) {
  float r1 = 541.0 + 24.0 * sin(g * 2.0 + rot * 4.0) + 13.0 * a * sin(g * 7.0 - rot * 9.0);
  float r2 = 538.0 + 27.0 * sin(g * 3.0 - rot * 5.0 + 2.1) + 11.0 * a * sin(g * 5.0 + rot * 11.0);
  float r3 = 543.0 + 25.0 * sin(g * 4.0 + rot * 3.0 + 4.0) + 9.0 * a * sin(g * 9.0 - rot * 8.0);
  float d1 = abs(d - r1) - 6.5 - 3.0 * sin(g * 3.0 + rot * 6.0) - 5.0 * a;
  float d2 = abs(d - r2) - 5.5 - 3.0 * sin(g * 2.0 - rot * 7.0) - 5.0 * a;
  float d3 = abs(d - r3) - 4.0 - 2.0 * sin(g * 5.0 + rot * 5.0) - 3.0 * a;
  float k = 15.0;
  float h = clamp(0.5 + 0.5 * (d2 - d1) / k, 0.0, 1.0); float e = mix(d2, d1, h) - k * h * (1.0 - h);
  h = clamp(0.5 + 0.5 * (d3 - e) / k, 0.0, 1.0); return mix(d3, e, h) - k * h * (1.0 - h);
}

// avancement de la fusion à cet endroit : elle part du centre et gagne les bords
float avance(vec2 q) { return smoothstep(0.0, 1.0, f * 1.5 - abs(q.x) / 330.0 * 0.38 - 0.1 - 0.1 * sin(q.x * 0.031 + q.y * 0.02 + 1.0)); }

// distance au contour : onde (0) qui se déforme jusqu'au prénom (1)
float forme(vec2 q, float k) {
  float x = q.x / 430.0, e = max(0.0, 1.0 - x * x); e *= e;
  float v = voix(abs(x) * 0.5);
  vec2 s = q - NC; s.y -= 5.0 * v * sin(q.x * 0.02 - hp * 1.3);
  vec2 u = s / NT * 0.5 + 0.5, w = clamp(u, 0.0, 1.0);
  vec4 c = texture2D(nom, w);
  float fin = (c.g - 0.5) * 12.12, gros = (c.r - 0.5) * 58.18;
  float dn = mix(gros, fin, ss(6.0, 4.5, abs(gros))) + length((u - w) * NT * 2.0) - 1.0 - 1.8 * v;
  float dw = abs(q.y - 265.0 - e * (10.0 + 40.0 * v) * sin(x * 9.0 + hp)) - 1.5 - 4.0 * e;
  dw += max(0.0, abs(x) - 0.96) * 430.0;
  // au milieu, tout se rejoint en gouttes de métal, puis les lettres se séparent
  float h = clamp(0.5 + 0.5 * (dn - dw) / 24.0, 0.0, 1.0);
  float lie = mix(dn, dw, h) - 24.0 * h * (1.0 - h), g = k * (1.0 - k) * 4.0;
  float bout = 260.0 * (1.0 - k);                                     // l'onde se retire vers le centre
  lie = max(lie, abs(q.x) - 190.0 - bout);
  return mix(mix(dw, dn, k), lie, g * 0.75) - 7.0 * g * (0.55 + 0.45 * sin(q.x * 0.045 + hp));
}

void main() {
  vec2 q = (gl_FragCoord.xy - 0.5 * r) * vec2(1.0, -1.0);
  q.y += r.y * 0.04;
  q *= 1250.0 / min(r.x, r.y * 0.8);
  q /= 1.0 + 0.007 * sin(t * 1.3) + 0.008 * l + 0.014 * a;
  float d = length(q);
  if (d > 900.0) { gl_FragColor = vec4(0.0, 0.0, 0.0, 1.0); return; }
  float g = atan(q.y, q.x);
  vec3 c = vec3(0.0);

  // lumière derrière la dame et autour de l'anneau
  c += mix(T, O, smoothstep(0.25, 0.75, flot(q / 210.0))) * exp(-d * d / 90000.0) * (0.05 + 0.05 * l + 0.05 * p + 0.12 * a);
  c += mix(T, O, 0.5 + 0.5 * cos(g - rot - 0.4)) * exp(-max(d - 580.0, 0.0) / 58.0) * smoothstep(560.0, 592.0, d) * (0.13 + 0.03 * sin(t * 1.3) + 0.13 * l + 0.08 * p + 0.28 * a);

  // anneau : le dessin au repos, du métal liquide pendant la parole
  if (d > 470.0) {
    float an = rot + p * (0.05 + 0.05 * a) * sin(g * 3.0 + rot * 6.0), k = cos(an), s = sin(an);
    float e = d + p * (5.0 + 9.0 * a) * sin(g * 4.0 - rot * 7.0);
    vec2 z = q / d * e;
    c += im(vec2(k * z.x + s * z.y, k * z.y - s * z.x)) * (1.0 - smoothstep(596.0, 618.0, e)) * smoothstep(478.0, 522.0, d)
         * (0.92 + 0.08 * sin(t * 1.3) + 0.3 * l + 0.3 * a) * (1.0 - 0.45 * p);
    if (p > 0.01 && d < 640.0) {
      float w = filets(d, g);
      if (w < 45.0) {
        float gd = filets(d + 1.5, g) - w, gg = filets(d, g + 1.5 / d) - w;
        vec2 n = (q / d * gd + vec2(-q.y, q.x) / d * gg) / 1.5;
        float bord = clamp(1.0 + w / 11.0, 0.0, 1.0);
        vec3 M = metal(n * (0.25 + 0.75 * bord), g + rot * 3.0 + d * 0.012);
        float plein = ss(0.9, -0.9, w) * p;
        c = mix(c, M * (0.95 + 0.6 * a), plein * 0.9);
        c += mix(T, O, 0.5 + 0.5 * sin(g + rot * 3.0)) * exp(-max(w, 0.0) / 9.0) * (1.0 - plein) * p * (0.16 + 0.4 * a);
      }
    }
  }

  // graduations : la voix descend du haut vers le bas de chaque côté
  if (d > 365.0 && d < 505.0) {
    const float N = 144.0;
    float A = g / 6.2831853 * N, k = floor(A + 0.5), ga = k / N * 6.2831853, da = (A - k) / N * 6.2831853 * d;
    float u = abs(mod(ga + 0.7853982, 1.5707963) - 0.7853982), v = 0.7853982 - u;
    float ht = abs(mod(ga + 1.5707963 + 3.1415927, 6.2831853) - 3.1415927) / 3.1415927;
    float vo = voix(ht * 0.55) * (0.65 + 0.35 * sin(k * 2.4));
    float hl = 5.0 + 15.0 * exp(-u * u / 0.012) + 24.0 * step(u, 0.01) + 10.0 * exp(-v * v / 0.012) + 14.0 * step(v, 0.01);
    hl = min(hl * (0.92 + 0.12 * l - 0.25 * p) + 30.0 * vo, 50.0);
    float D = length(vec2(max(abs(da) - 1.1, 0.0), max(abs(d - 427.0) - hl, 0.0)));
    float tour = pow(0.5 + 0.5 * cos(ga - t * 1.6), 6.0);
    vec3 C = mix(mix(O, T, ss(0.15, -0.55, cos(ga + p * rot * 2.0))), vec3(1.0), 0.18);
    c += C * (exp(-D * D / 2.2) * 1.1 + exp(-D / 5.0) * 0.22) * (0.55 + 0.35 * l + 1.1 * l * tour + 1.1 * vo) * mix(smoothstep(5.0, 14.0, abs(q.y - 265.0)), 1.0, f)
       * (1.0 - 0.85 * f * ss(345.0, 300.0, abs(q.x)) * ss(95.0, 70.0, abs(q.y - NC.y)));
  }

  // lune, dame et lettres
  if (d < 384.0) {
    vec2 z = q + p * (1.2 + 3.5 * a) * vec2(sin(q.y * 0.028 + t * 2.0), cos(q.x * 0.026 + t * 1.7));
    float wy = z.y - 265.0, haut = mix(-52.0, -86.0, exp(-pow(z.x / 75.0, 2.0)));
    float garde = (1.0 - smoothstep(haut - 3.0, haut + 5.0, wy) * (1.0 - smoothstep(80.0, 88.0, wy))) * (1.0 - smoothstep(366.0, 378.0, d));
    vec3 C = im(z);
    float da = p * ss(1.0, 0.72, length((q - vec2(20.0, -118.0)) / vec2(122.0, 148.0)));
    if (da > 0.01) {                                 // la dame : hologramme léger
      float dec = 2.5 + 3.0 * a;
      vec3 H = vec3(im(z + vec2(dec, 0.0)).r, C.g, im(z - vec2(dec, 0.0)).b);
      float y = lum(H), ligne = 0.8 + 0.2 * sin(q.y * 1.15 - t * 7.0), faisceau = exp(-abs(q.y + 290.0 - fract(t * 0.35) * 340.0) / 9.0);
      C = mix(C, y * mix(T, S, 0.45 + 0.3 * sin(q.y * 0.02 + t)) * (1.45 + 0.9 * a) * ligne + T * faisceau * (0.05 + y), da * 0.75);
    }
    float y = lum(C);                                // or et turquoise qui se mélangent
    vec3 F = y * mix(O * 1.35, T * 1.45, smoothstep(0.35, 0.8, flot(q / 130.0 + vec2(rot * 2.0, 0.0))));
    C = mix(C, mix(F, vec3(y * 1.25), smoothstep(0.55, 0.95, y)), p * 0.6 * (1.0 - da));
    c += C * garde * (1.0 + 0.1 * l + 0.45 * a);
  }

  // onde sonore -> prénom
  float wy = q.y - 265.0;
  if (abs(q.x) < 470.0 && wy > -150.0 && wy < 170.0) {
    float k = avance(q), x = q.x / 430.0;
    if (k < 0.99 && abs(x) < 1.0) {
      float e = pow(1.0 - x * x, 2.0), amp = 13.0 + 14.0 * l + 72.0 * voix(abs(x) * 0.4); vec3 V = vec3(0.0);
      for (int i = 0; i < 9; i++) {
        float j = float(i) / 8.0, y = e * amp * (2.0 * j - 1.0) * (sin(x * 11.0 + hp) * 0.62 + sin(x * 6.3 - hp * 0.7 + j * 1.2) * 0.5);
        float dy = abs(wy - y);
        V += (exp(-dy * dy / 3.0) * 0.55 + exp(-dy / 7.0) * 0.07) * mix(T, O, 0.5 + 0.5 * sin(x * 7.0 + hp * 0.4 + j * 2.5));
      }
      c += V * ss(1.0, 0.8, abs(x)) * (0.62 + 0.25 * l + 0.35 * a) * (1.0 - k) * (1.0 - k);
    }
    if (k > 0.005) {
      float w = forme(q, k);
      if (w < 60.0) {
        vec2 n = vec2(forme(q + vec2(1.2, 0.0), k) - w, forme(q + vec2(0.0, 1.2), k) - w) / 1.2;
        float bord = clamp(1.0 + w / 5.0, 0.0, 1.0), vis = smoothstep(0.0, 0.18, k), plein = ss(0.8, -0.8, w) * vis;
        c *= 1.0 - 0.55 * vis * exp(-max(w, 0.0) / 14.0);
        float ph = q.x * 0.012 - rot * 5.0;
        vec3 M = metal(clamp(n, -1.2, 1.2) * (0.3 + 0.7 * bord), ph);
        M = mix(M, max(M, mix(O, S, 0.38) * 1.1), 0.62 * k);          // le prénom reste clair, toujours lisible
        c = mix(c, M * (1.05 + 0.7 * a), plein);
        c += mix(O, T, 0.5 + 0.5 * sin(ph)) * vis * (1.0 - plein) * (exp(-max(w, 0.0) / 5.0) * (0.22 + 0.45 * a) + exp(-max(w, 0.0) / 22.0) * (0.05 + 0.16 * a));
      }
    }
  }

  // chaque syllabe envoie une vague de lumière depuis le prénom
  float dn = length(q - vec2(0.0, 285.0)); vec4 rr = (vec4(dn) - ond * 760.0) / 34.0;
  float vague = dot(exp(-rr * rr), max(vec4(0.0), 1.0 - ond / 1.25));
  c += c * vague * 0.8 + mix(T, O, 0.5 + 0.5 * sin(g * 2.0 + rot)) * vague * 0.035 * ss(640.0, 560.0, d);

  c = 1.0 - exp(-c * 1.6);
  gl_FragColor = vec4(c, 1.0);
}
