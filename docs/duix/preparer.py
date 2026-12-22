"""Prépare le module duix-sdk (Duix Mobile, licence communautaire duix.com, gratuit sous 1000 utilisateurs/mois).
Le code est téléchargé par GitHub Actions (commit fixé) puis adapté ici. Usage : python3 preparer.py <dossier duix-sdk> <version NDK>"""
import re, sys, pathlib
sdk = pathlib.Path(sys.argv[1]); ndk = sys.argv[2]
g = sdk / "build.gradle"; s = g.read_text()
s = s.replace("compileSdk 33", "compileSdk 34")
s = s.replace("abiFilters 'arm64-v8a', \"armeabi-v7a\"", "abiFilters 'arm64-v8a'")      # S23 Ultra : 64 bits
s = s.replace('version "3.18.1"', 'version "3.31.5"')
s = s.replace("namespace 'ai.guiji.duix.sdk.client'", "namespace 'ai.guiji.duix.sdk.client'\n    ndkVersion '%s'\n    buildFeatures { buildConfig true }" % ndk)
s = re.sub(r"\n\s*android\.libraryVariants\.all \{.*?\n\s*\}\n\s*\}\n", "\n", s, flags=re.S)   # renommage de l'aar : inutile
assert "libraryVariants" not in s and "arm64-v8a'" in s and ndk in s, s
g.write_text(s)
# Le son de la dame passe comme un appel (le téléphone retire sa voix du micro : Hajja peut lui couper la parole)
a = sdk / "src/main/java/ai/guiji/duix/sdk/client/audio/AudioPlayer.java"; t = a.read_text()
assert t.count("AudioManager.STREAM_MUSIC") == 1
a.write_text(t.replace("AudioManager.STREAM_MUSIC", "AudioManager.STREAM_VOICE_CALL"))
# Texte « duix.com » sur le mur : remplacé par la couleur du mur, les cheveux ne sont pas touchés (image 720 x 1280).
# La licence autorise la modification ; la mention « Powered by Duix.com » est dans le menu du fils, « À propos ».
SHADER = """#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
varying vec2 textureCoordinate;
uniform sampler2D inputImageTexture;
uniform sampler2D inputImageTexture2;
const vec2 P = vec2(1.0 / 720.0, 1.0 / 1280.0);
vec3 img(vec2 p) { return texture2D(inputImageTexture, p * P).rgb; }
float lum(vec3 c) { return (c.r + c.g + c.b) / 3.0; }
vec3 mur(vec3 c) {
  vec2 p = textureCoordinate / P;
  if (p.x < 102.0 || p.x > 252.0 || p.y < 114.0 || p.y > 156.0) return c;
  vec3 ref = (img(vec2(p.x - 4.0, 106.0)) + img(vec2(p.x, 106.0)) + img(vec2(p.x + 4.0, 106.0))) / 3.0
           + img(vec2(98.0, p.y)) - img(vec2(98.0, 106.0));
  float l = lum(ref), v = 0.0;
  for (int i = -1; i <= 1; i++)
    for (int j = -1; j <= 1; j++)
      v = max(v, lum(img(p + 2.0 * vec2(float(i), float(j)))));
  v = max(v, max(lum(img(p + vec2(4.0, 0.0))), lum(img(p - vec2(4.0, 0.0)))));
  v = max(v, max(lum(img(p + vec2(0.0, 4.0))), lum(img(p - vec2(0.0, 4.0)))));
  float m = smoothstep(0.05, 0.12, v - l) * smoothstep(-0.22, -0.10, lum(c) - l);
  return mix(c, ref, m);
}
void main() {
  vec3 c = mur(texture2D(inputImageTexture, textureCoordinate).rgb);
  vec3 k = texture2D(inputImageTexture2, textureCoordinate).rgb;
  gl_FragColor = vec4(c.b, c.g, c.r, lum(k));
}
"""
d = sdk / "src/main/java/ai/guiji/duix/sdk/client/render/ImageDrawer.java"; u = d.read_text()
java = " +\n            ".join('"%s\\n"' % l for l in SHADER.strip().split("\n"))
u, n = re.subn(r'(fragmentShaderCode =\n).*?;\n(?=\n\n)', lambda m: m.group(1) + "            " + java + ";\n", u, count=1, flags=re.S)
SIMPLE = "precision mediump float;varying vec2 textureCoordinate;uniform sampler2D inputImageTexture;uniform sampler2D inputImageTexture2;void main(){vec3 c=texture2D(inputImageTexture,textureCoordinate).rgb;vec3 k=texture2D(inputImageTexture2,textureCoordinate).rgb;gl_FragColor=vec4(c.b,c.g,c.r,(k.r+k.g+k.b)/3.0);}"
L = "        mProgram = OpenGLUtil.createProgram(vertexShaderCode, fragmentShaderCode);\n"
assert u.count(L) == 1
u = u.replace(L, L + '        if (mProgram <= 0) mProgram = OpenGLUtil.createProgram(vertexShaderCode, "%s");   // secours : dessin simple\n' % SIMPLE)
assert n == 1 and "vec3 mur" in u and "maskColor" not in u and "vertexData" in u
d.write_text(u)
print("duix-sdk prêt")
