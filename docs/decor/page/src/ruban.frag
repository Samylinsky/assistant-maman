precision mediump float;
varying vec3 v;
void main() {
  float e = 1.0 - abs(v.x), f = v.y;
  vec3 c = mix(vec3(1.0, 0.70, 0.30), vec3(0.20, 0.90, 0.88), v.z);
  gl_FragColor = vec4((c * (pow(e, 1.6) * 0.42 + pow(e, 5.0) * 0.8) + vec3(1.0, 0.97, 0.90) * pow(e, 9.0) * f * 1.3) * f * f, 1.0);
}
