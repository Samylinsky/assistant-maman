precision mediump float;
varying vec4 v;
void main() {
  vec2 q = (gl_PointCoord - 0.5) * 2.0;
  float d = length(q), c = max(0.0, 1.0 - d);
  float x = v.a > 1.5 ? pow(c, 16.0) * 1.7 + pow(c, 4.0) * 0.20 + (max(0.0, 1.0 - abs(q.x) * 74.0 / (1.0 - 0.94 * abs(q.y) + 0.001)) * pow(max(0.0, 1.0 - abs(q.y)), 2.2) + max(0.0, 1.0 - abs(q.y) * 74.0 / (1.0 - 0.94 * abs(q.x) + 0.001)) * pow(max(0.0, 1.0 - abs(q.x) * 1.45), 2.2)) * 1.25
                : v.a > 0.5 ? pow(c, 7.0) * 2.4 + (max(0.0, 1.0 - abs(q.x) * 11.0) * pow(max(0.0, 1.0 - abs(q.y)), 3.0) + max(0.0, 1.0 - abs(q.y) * 11.0) * pow(max(0.0, 1.0 - abs(q.x)), 3.0)) * 0.55
                : c * c * 1.5;
  gl_FragColor = vec4(v.rgb * x + vec3(pow(c, 22.0)) * step(1.5, v.a), 1.0);
}
