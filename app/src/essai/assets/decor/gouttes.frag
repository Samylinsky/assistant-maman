precision mediump float;
varying vec4 v;
void main() {
  vec2 q = (gl_PointCoord - 0.5) * 2.0; float d = length(q), c = max(0.0, 1.0 - d);
  float x = v.a < 0.5 ? c * c * 0.9 + pow(c, 6.0) * 1.3 : v.a < 1.5 ? c * c * 0.55 : pow(c, 5.0) * 1.6 + (max(0.0, 1.0 - abs(q.x) * 14.0) * pow(max(0.0, 1.0 - abs(q.y)), 3.0) + max(0.0, 1.0 - abs(q.y) * 14.0) * pow(max(0.0, 1.0 - abs(q.x)), 3.0)) * 0.7;
  gl_FragColor = vec4(v.rgb * x, 1.0);
}
