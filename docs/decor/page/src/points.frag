precision mediump float;
float ss(float a, float b, float x) { float k = clamp((x - a) / (b - a), 0.0, 1.0); return k * k * (3.0 - 2.0 * k); }
varying vec4 v;
void main() {
  float d = length(gl_PointCoord - 0.5) * 2.0;
  gl_FragColor = vec4(v.rgb * (pow(max(0.0, 1.0 - d), 2.0) * 0.6 + ss(0.3, 0.1, d) * 0.7), 1.0);
}
