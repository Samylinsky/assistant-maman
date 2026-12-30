precision mediump float;
varying vec4 v;
void main() {
  float d = length(gl_PointCoord - 0.5) * 2.0, c = max(0.0, 1.0 - d);
  gl_FragColor = vec4(v.rgb * (v.a > 0.5 ? smoothstep(1.0, 0.80, d) * (0.55 + 0.45 * d) : c * c * 1.5 + pow(c, 8.0) * 1.5), 1.0);
}
