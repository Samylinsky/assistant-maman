precision mediump float;
varying float v;
varying float b;
void main() {
  vec2 e = abs(gl_PointCoord - 0.5) * 2.0;
  float d = length(e), f = pow(max(0.0, 1.0 - d), 1.6) + 0.5 * max(0.0, 1.0 - d) * exp(-min(e.x, e.y) * 14.0);
  gl_FragColor = vec4(mix(vec3(1.0, 0.70, 0.26), vec3(1.0, 0.94, 0.74), b) * f * v, 1.0);
}
