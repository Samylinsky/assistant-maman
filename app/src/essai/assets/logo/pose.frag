precision mediump float;
uniform sampler2D decor;
uniform vec2 r;
void main() { gl_FragColor = vec4(texture2D(decor, gl_FragCoord.xy / r).rgb, 1.0); }
