// La prononciation et le sens, écrits sous le Nom
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D texte;
uniform float force;
varying vec2 u;
void main() { vec4 c = texture2D(texte, u); gl_FragColor = c * force; }
