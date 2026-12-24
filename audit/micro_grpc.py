"""Parler dans le micro du téléphone simulé (service « gRPC » de l'émulateur)."""
import os, sys, glob, subprocess, struct, threading, time, math, wave
D = '/tmp/emu_grpc'; PORT = 8554; M = None
def preparer():
    """Fabrique le client à partir de la description livrée avec l'émulateur. Rend ce qui a été trouvé (pour le journal)."""
    global M
    if M: return M
    os.makedirs(D, exist_ok=True); p = [x for r in (os.environ.get('ANDROID_HOME', ''), os.environ.get('ANDROID_SDK_ROOT', '')) if r for x in glob.glob(r + '/emulator/lib/emulator_controller.proto')]
    if not p: raise Exception('emulator_controller.proto introuvable')
    subprocess.run([sys.executable, '-m', 'grpc_tools.protoc', '-I', os.path.dirname(p[0]), f'--python_out={D}', f'--grpc_python_out={D}', p[0]], check=True); sys.path.insert(0, D)
    import grpc, emulator_controller_pb2 as pb, emulator_controller_pb2_grpc as rpc
    c = grpc.insecure_channel(f'127.0.0.1:{PORT}'); grpc.channel_ready_future(c).result(20); M = (pb, rpc.EmulatorControllerStub(c)); return M
def lire(f):
    w = wave.open(f); b = w.readframes(w.getnframes()); assert w.getsampwidth() == 2 and w.getnchannels() == 1, f; return b, w.getframerate()
def parole(texte, voix='fr', vitesse=150):
    """Une vraie phrase (voix de synthèse), en 16 kHz."""
    f = f'/tmp/p-{abs(hash((texte, voix, vitesse)))}'; subprocess.run(['espeak-ng', '-v', voix, '-s', str(vitesse), '-w', f + '.wav', texte], check=True); subprocess.run(['ffmpeg', '-loglevel', 'error', '-y', '-i', f + '.wav', '-ac', '1', '-ar', '16000', '-af', 'silenceremove=start_periods=1:start_threshold=-45dB', f + '-16.wav'], check=True); return lire(f + '-16.wav')[0]
def dans_le_micro(pcm, taux=16000, attendre=True):
    pb, s = preparer()
    f = pb.AudioFormat(samplingRate=taux, channels=pb.AudioFormat.Mono, format=pb.AudioFormat.AUD_FMT_S16)
    pas = taux * 2 // 10 * 1                                     # 100 ms
    def paquets():
        for i in range(0, len(pcm), pas): yield pb.AudioPacket(format=f, audio=pcm[i:i + pas])
    def go():
        try: s.injectAudio(paquets(), timeout=60)
        except Exception as e: print('micro :', repr(e)[:300], flush=True)
    t = threading.Thread(target=go, daemon=True); t.start()
    if attendre: t.join()
    return t
def force(b): v = struct.unpack(f'<{len(b) // 2}h', b[:len(b) // 2 * 2]); return math.sqrt(sum(x * x for x in v) / max(1, len(v)))
