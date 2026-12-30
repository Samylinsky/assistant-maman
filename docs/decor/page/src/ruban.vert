// Queue des comètes (ruban) : x, y (0 à 1), travers (-1 à 1), force ; teinte à part
attribute vec4 q;
attribute float g;
varying vec3 v;
void main() { gl_Position = vec4(q.x * 2.0 - 1.0, 1.0 - 2.0 * q.y, 0.0, 1.0); v = vec3(q.z, q.w, g); }
