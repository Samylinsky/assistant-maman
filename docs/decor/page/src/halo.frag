precision mediump float;
varying vec4 v;
varying vec2 k;
void main() {
  float x = abs(v.a) * k.y, i = k.x > 0.5 && k.x < 1.5 ? 1.0 : clamp((k.y - x) / max(k.y - 1.0, 0.01) , 0.0, 1.0) * (0.55 + 0.45 * max(0.0, 1.0 - x * x));
  gl_FragColor = vec4(v.rgb * i * min(1.0, 1.0), 1.0);
}
