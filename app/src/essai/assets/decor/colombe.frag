#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D dessin;
uniform vec3 teinte;
varying vec4 v;
void main() { vec4 c = texture2D(dessin, v.xy); gl_FragColor = vec4(c.rgb * teinte * v.z, c.a) * v.a; }
