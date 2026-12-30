precision mediump float;
varying vec4 v;
void main() {
  float c = max(0.0, 1.0 - length(gl_PointCoord - 0.5) * 2.0);
  gl_FragColor = vec4(v.rgb * (v.a > 0.5 ? c * c * c * 0.75 : c * c * 1.4) + vec3(1.0) * v.a * max(v.r, v.g) * pow(c, 14.0) * 2.2, 1.0);
}
