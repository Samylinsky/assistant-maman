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
print("duix-sdk prêt")
