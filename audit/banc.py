"""Banc d'essai de l'audit : pilote l'émulateur Android 12, remplace Gemini par un faux serveur local, note les preuves.
Rien ne sort de l'émulateur : pas de carte SIM, faux WhatsApp, numéros réservés à la fiction."""
import subprocess, threading, time, re, json, os, base64, ssl, asyncio, traceback, shlex, http, math, struct, queue

N, T = 'fr.maman.vocal', 'fr.maman.vocal.essai'
OUT = os.environ.get('SORTIE', 'sortie'); os.makedirs(OUT, exist_ok=True)
SUITE = os.environ.get('SUITE', 'x')

def adb(*a, timeout=90, binaire=False):
    try: r = subprocess.run(['adb', *a], capture_output=True, timeout=timeout)
    except subprocess.TimeoutExpired: return b'' if binaire else 'DELAI DEPASSE'
    return r.stdout if binaire else (r.stdout + r.stderr).decode('utf8', 'replace')
def sh(c, timeout=90): return adb('shell', c, timeout=timeout)
def q(s): return shlex.quote(s)

# ---------------------------------------------------------------- journal du téléphone
class Log:
    GARDE = re.compile(r'AUDIT|LogoVivant|SonsNour|VoileNour|AudioHardening|MemoryLimit|BackgroundStart|Background activity|setMode|MODIFY_AUDIO|fr\.maman|AndroidRuntime|am_|DEBUG  |libc    |ANR|ForegroundService|AlarmManager.*maman|BackgroundActivity|FATAL|TalkBack|chromium.*maman')
    def __init__(s): s.l = []; s.f = open(f'{OUT}/journal-{SUITE}.txt', 'w'); s.vivant = True; s.lancer()
    def lancer(s):
        s.p = subprocess.Popen(['adb', 'logcat', '-v', 'epoch', '-b', 'main,system,crash,events', '-T', '1'], stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
        threading.Thread(target=s.lire, args=(s.p,), daemon=True).start()
    def lire(s, p):
        for b in p.stdout:
            x = b.decode('utf8', 'replace').rstrip()
            if not s.GARDE.search(x): continue
            m = re.match(r'\s*(\d+\.\d+)', x); s.l.append((float(m.group(1)) if m else 0, x)); s.f.write(x[:400] + '\n'); s.f.flush()
    def m(s): return len(s.l)
    def depuis(s, m, motif): r = re.compile(motif); return [x for x in s.l[m:] if r.search(x[1])]
    def attendre(s, motif, timeout, m=0):
        fin = time.time() + timeout; r = re.compile(motif)
        while time.time() < fin:
            for x in s.l[m:]:
                if r.search(x[1]): return x
            time.sleep(0.1)
        return None
    def audit(s, m, motif='.'):  # lignes des applis factices, sans l'en-tête
        r = re.compile(motif); o = []
        for t, x in s.l[m:]:
            k = x.find('AUDIT'); y = x[k:].split(': ', 1)
            if k >= 0 and len(y) > 1 and r.search(y[1]): o.append((t, y[1]))
        return o
    def voix(s, m): return [re.sub(r'^VOIX \[(\w+)\] ', r'[\1] ', x) for _, x in s.audit(m, r'^VOIX \[')]
log = None

def horloge(): return float(sh('echo $EPOCHREALTIME').strip() or 0)      # heure du téléphone

# ---------------------------------------------------------------- résultats
R = []
def note(ident, titre, statut, preuve):
    """statut : OK, BUG, INFO, ATTENTION, NON TESTE"""
    p = preuve if isinstance(preuve, str) else json.dumps(preuve, ensure_ascii=False)
    R.append(dict(suite=SUITE, id=ident, titre=titre, statut=statut, preuve=p[:1800])); print(f'[{statut}] {ident} {titre} :: {p[:700]}', flush=True)
    json.dump(R, open(f'{OUT}/resultats-{SUITE}.json', 'w'), ensure_ascii=False, indent=1)
def verifier(c, ident, titre, preuve): note(ident, titre, 'OK' if c else 'BUG', preuve); return c

def plantages(m, ident):
    v = [x[1][-260:] for x in log.depuis(m, r'ANR in fr\.maman|am_crash.*fr\.maman|am_anr.*fr\.maman|>>> fr\.maman')]; autres = []
    for k in range(m, len(log.l)):
        if 'FATAL EXCEPTION' not in log.l[k][1]: continue
        b = [re.sub(r'^.*?AndroidRuntime: ', '', x[1]) for x in log.l[k:k + 14] if 'AndroidRuntime' in x[1]]; p = re.search(r'Process: (\S+?),', ' '.join(b)); (v if p and p.group(1).startswith('fr.maman') else autres).append(' / '.join(b)[:900])
    if autres: note(ident + '-autres', 'Plantage d’une AUTRE appli de l’émulateur (pas la nôtre)', 'INFO', autres[:3])
    if v:
        os.makedirs(f'{OUT}/anr', exist_ok=True)
        for f in sh('ls -t /data/anr | head -4').split():
            x = sh(f'cat /data/anr/{f}'); i = x.find('fr.maman'); j = x.find('"main" prio', max(0, i)); open(f'{OUT}/anr/{SUITE}-{f}.txt', 'w').write(x[:300] + '\n...\n' + x[max(0, i - 200):i + 400] + '\n...\n' + x[j:j + 6000])
    if v: note(ident + '-plantage', 'Plantage ou blocage pendant ' + ident, 'BUG', v[:4])
    return v

def essai(f, *a):
    m = log.m(); nom = f.__name__
    try: f(*a)
    except Exception as e: note(nom, 'Erreur du banc (pas de l’appli)', 'NON TESTE', f'{type(e).__name__}: {e} | {traceback.format_exc()[-500:]}')
    plantages(m, nom)

def photo(nom):
    b = adb('exec-out', 'screencap', '-p', binaire=True); p = f'{OUT}/{SUITE}-{nom}.png'; open(p, 'wb').write(b)
    subprocess.run(['convert', p, '-resize', '420x', '-quality', '70', p[:-3] + 'jpg'], capture_output=True); os.path.exists(p[:-3] + 'jpg') and os.remove(p)

# ---------------------------------------------------------------- téléphone
def haut():
    m = re.search(r'(?:topResumedActivity|mResumedActivity)[=:]\s*ActivityRecord\{\S+ \S+ (\S+)', sh('dumpsys activity activities | grep -E "topResumedActivity|mResumedActivity"')); return m.group(1) if m else ''
def cmd(pkg, phrase): return sh(f'am start -n {pkg}/fr.maman.vocal.MainActivity --esal commande {q(phrase.replace(",", " "))}')
def ouvrir(pkg): return sh(f'am start -n {pkg}/fr.maman.vocal.MainActivity')
def couche_ecran():
    """Vidéo couchée ? Rend 1 (gauche) ou 3 (droite), sinon None."""
    x = sh('dumpsys window displays'); c = re.search(r'cur=(\d+)x(\d+)', x); r = re.search(r'mCurrentRotation=ROTATION_(\d+)|mRotation=(\d)', x)
    if not c or int(c.group(1)) < int(c.group(2)): return None
    r = (r.group(1) or r.group(2)) if r else '90'; return '3' if r in ('270', '3') else '1'
def toucher(x=540, y=1300): sh(f'input tap {x} {y}' if not couche_ecran() else 'input tap 1170 540')
def glisser(haut_=True):
    o = couche_ecran()          # vidéo couchée : le pouce de maman bouge toujours vers le haut DU TÉLÉPHONE
    if o: a, b = (1700, 600) if (o == '1') == haut_ else (600, 1700); sh(f'input swipe {a} 540 {b} 540 200')
    else: sh('input swipe 540 1700 540 700 200' if haut_ else 'input swipe 540 700 540 1700 200')
def appui(ms, x=540, y=1300): sh(f'input swipe {x} {y} {x} {y} {ms}')
def accueil(): sh('input keyevent HOME')
ACCES = None
def stop(pkg, remettre=True):
    sh(f'am force-stop {pkg}')                       # Android coupe aussi l'accessibilité : on la remet, comme sur le vrai téléphone
    if remettre and ACCES == pkg: accessibilite(pkg)
def uid(pkg): m = re.search(r'(?:userId|appId)=(\d+)', sh(f'dumpsys package {pkg} | grep -E "userId=|appId="')); return m.group(1) if m else '?'
def joueurs(pkg=None):
    o = []; u = uid(pkg) if pkg else None
    for x in sh('dumpsys audio').split('\n'):
        m = re.search(r'type:(\S+).*?u/pid:(\d+)/\d+.*?state:(\w+).*?usage=(\w+)', x)
        if m and (u is None or m.group(2) == u): o.append((m.group(1).split('.')[-1], m.group(3), m.group(4)))
    return o
def joue(pkg): return any(s == 'started' for _, s, _ in joueurs(pkg))
def modeson(): m = re.search(r'(?:mMode|Mode|mode)\s*[:=]\s*(MODE_\w+)', sh('dumpsys audio')); return m.group(1) if m else '?'
def tel(): m = re.search(r'mCallState=(\d)', sh('dumpsys telephony.registry')); return {'0': 'libre', '1': 'sonne', '2': 'en appel'}.get(m.group(1) if m else '', '?')
def appels(): return re.findall(r'tel:[^\s,\]]*', sh('dumpsys telecom'))[:4]
def lecteurs_depuis(pkg, t):
    """Heure exacte de chaque son commencé par l'appli (journal d'Android)."""
    u = uid(pkg); x = sh('dumpsys audio'); o = []; info = {}; an = time.localtime().tm_year
    for l in x.split('\n'):
        m = re.match(r'(\d\d)-(\d\d) (\d\d:\d\d:\d\d):(\d+) new player piid:(\d+) uid/pid:(\d+)/\d+ (?:package:\S+ )?type:(\S+) attr:AudioAttributes: usage=(\w+)', l)
        if m and m.group(6) == u: info[m.group(5)] = (m.group(7).split('.')[-1], m.group(8))
        m = re.match(r'(\d\d)-(\d\d) (\d\d:\d\d:\d\d):(\d+) player piid:(\d+) state:started', l) or re.match(r'(\d\d)-(\d\d) (\d\d:\d\d:\d\d):(\d+) player piid:(\d+) new state:started', l)
        if m and m.group(5) in info: o.append((m.group(3) + '.' + m.group(4)[:3], *info[m.group(5)]))
    return [y for y in o if y[0] >= t]
def heure(): return sh('date +%H:%M:%S').strip()
def durci(m):
    """Android 17 : sons coupés parce que l'appli n'est pas à l'écran (journal « AudioHardening »)."""
    return [x[1][-260:] for x in log.depuis(m, r'AudioHardening.*fr\.maman')][:4]
def bouge(nom=None):
    """Le visage bouge-t-il ? Compare deux photos d'écran à 1,2 s d'écart (0 = figé)."""
    from PIL import Image, ImageChops, ImageStat; import io
    def p(): return Image.open(io.BytesIO(adb('exec-out', 'screencap', '-p', binaire=True))).convert('L').crop((200, 500, 880, 1500)).resize((170, 250))
    a = p(); time.sleep(1.2); b = p(); time.sleep(0.9); c = p(); return round(max(ImageStat.Stat(ImageChops.difference(x, y)).mean[0] for x, y in ((a, b), (b, c))), 2)
def couches(pkg):  # fenêtres posées par-dessus les autres applis par le service d'accessibilité
    return len([b for b in sh('dumpsys window windows').split('  Window #')[1:] if 'package=fr.maman' in b and 'ty=BASE_APPLICATION' not in b and 'mHasSurface=true' in b])
def ecran(on): 
    e = 'mWakefulness=Awake' in sh('dumpsys power | grep mWakefulness=')
    if e != on: sh('input keyevent POWER')
def attendre(f, timeout, pas=0.3):
    fin = time.time() + timeout
    while time.time() < fin:
        v = f()
        if v: return v
        time.sleep(pas)
    return None
def pid(pkg): return sh(f'pidof {pkg}').strip()
def memoire(pkg):
    x = sh(f'dumpsys meminfo {pkg}'); m = re.search(r'TOTAL PSS:\s+(\d+)', x) or re.search(r'TOTAL\s+(\d+)', x); a = re.search(r'Activities:\s+(\d+)', x); v = re.search(r'Views:\s+(\d+)', x)
    return dict(mo=int(m.group(1)) // 1024 if m else 0, activites=int(a.group(1)) if a else -1, vues=int(v.group(1)) if v else -1)
def micro(**k):
    s = 'am broadcast -n fr.audit.banc/fr.audit.Commandes -a fr.audit.MICRO'
    for a, v in k.items(): s += f' --ez {a} true' if v is True else f' --ei {a} {v}' if isinstance(v, int) else f' --es {a} {q(v)}'
    sh(s)
def dz(attente=0, play=0, pub=False, silence=1500): sh(f'am broadcast --include-stopped-packages -n dz.audit.faux/fr.audit.Reglage -a fr.audit.DZ --ei attente {attente} --ei play {play} --ez pub {str(pub).lower()} --ei silence {silence}')
def tk(demarre=0, bloque=0): sh(f'am broadcast --include-stopped-packages -n com.zhiliaoapp.musically/fr.audit.Reglage -a fr.audit.TK --ei demarre {demarre} --ei bloque {bloque}')
def wa(mode): sh(f'am broadcast --include-stopped-packages -n com.whatsapp/fr.audit.Reglage -a fr.audit.WA --es mode {mode}')
def prefs(pkg, nom, d):  # écrit un réglage de l'appli (elle doit être arrêtée)
    x = '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>\n'
    for k, v in d.items():
        x += f'<boolean name="{k}" value="{str(v).lower()}" />\n' if isinstance(v, bool) else f'<int name="{k}" value="{v}" />\n' if isinstance(v, int) else f'<string name="{k}">{str(v).replace("&", "&amp;").replace("<", "&lt;")}</string>\n'
    b = base64.b64encode((x + '</map>\n').encode()).decode(); sh(f'run-as {pkg} sh -c "mkdir -p shared_prefs; echo {b} | base64 -d > shared_prefs/{nom}.xml"')
def lire_prefs(pkg, nom): return sh(f'run-as {pkg} cat shared_prefs/{nom}.xml')
CLE = 'AIzaFAUSSE_CLE_DE_TEST_AUDIT_0000000000'
PERMS = ['POST_NOTIFICATIONS', 'RECORD_AUDIO', 'READ_CONTACTS', 'CALL_PHONE', 'ANSWER_PHONE_CALLS', 'READ_PHONE_STATE', 'CAMERA']
def accessibilite(pkg):
    global ACCES; ACCES = pkg
    for k in range(5):
        sh('settings put secure enabled_accessibility_services ""; settings put secure accessibility_enabled 0'); time.sleep(0.7)
        if not pkg: return
        sh(f'settings put secure enabled_accessibility_services {pkg}/fr.maman.vocal.AppuiWhatsApp; settings put secure accessibility_enabled 1'); time.sleep(1.5)
        if re.search(r'Bound services:\{Service\[', sh('dumpsys accessibility | grep "Bound services"')): return
    print('ACCESSIBILITE PAS ACTIVE', pkg)
def neuf(pkg, perms=True, acces=True, cle=False, plus=None):
    """Appli remise à zéro, avec ou sans autorisations, clé factice et accessibilité."""
    stop(pkg, False); sh(f'pm clear {pkg}')
    for p in PERMS: sh(f'pm {"grant" if perms else "revoke"} {pkg} android.permission.{p}')
    if perms: sh(f'cmd notification allow_listener {pkg}/fr.maman.vocal.Notifs')
    if cle: prefs(pkg, 'ia', {'cle': CLE, 'averti': True})
    for n, d in (plus or {}).items(): prefs(pkg, n, d)
    accessibilite(None); accessibilite(pkg if acces else None)

def touche_volume(code, ms):  # vraie touche (le service d'accessibilité la voit)
    global VOL
    if 'VOL' not in globals():
        x = sh('getevent -lp'); d = None; VOL = None
        for l in x.split('\n'):
            m = re.search(r'add device \d+: (\S+)', l)
            if m: d = m.group(1)
            if 'KEY_VOLUMEUP' in l and not VOL: VOL = d
    sh(f'sendevent {VOL} 1 {code} 1; sendevent {VOL} 0 0 0; sleep {ms / 1000}; sendevent {VOL} 1 {code} 0; sendevent {VOL} 0 0 0')

# ---------------------------------------------------------------- faux Gemini (même protocole, en local)
class Gemini:
    def __init__(s, cert, cle, port=443):
        from websockets.asyncio.server import serve
        s.c = []; s.rep = queue.Queue(); s.textes = []; s.mode = {}; s.auto = True; s.n = 0; s.dit_ms = 1200; s.oreille = None; s.relu = None
        s.b = asyncio.new_event_loop(); ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); ctx.load_cert_chain(cert, cle)
        one = [int(900 * math.sin(i * 0.12)) for i in range(24000)]; s.pcm = struct.pack('<24000h', *one)
        async def go():
            s.srv = await serve(s.traiter, '127.0.0.1', port, ssl=ctx, process_request=s.porte, max_size=None, ping_interval=None)
        threading.Thread(target=s.b.run_forever, daemon=True).start(); asyncio.run_coroutine_threadsafe(go(), s.b).result(10)
    async def porte(s, cx, rq):
        s.portes = getattr(s, 'portes', 0) + 1; log and log.f.write(f'  SERVEUR porte {s.portes} {time.time():.2f}\n')
        if s.mode.get('http'): return cx.respond(http.HTTPStatus(s.mode['http']), 'refus du test\n')
        if s.mode.get('bloque'): await asyncio.sleep(600)
    async def traiter(s, ws):
        c = dict(t=time.time(), ws=ws, audio=0, video=0, textes=[], setup=None, fini=None, flux=[], client=[]); s.c.append(c)
        try:
            async for x in ws:
                m = json.loads(x)
                if 'setup' in m:
                    c['setup'] = m['setup']; c['sofia'] = 'tools' in m['setup']; log and log.f.write(f"  SERVEUR setup sofia={c['sofia']} {time.time():.2f}\n")
                    if s.mode.get('muet'): continue
                    if s.mode.get('refus'): await ws.close(*s.mode['refus']); continue
                    await asyncio.sleep(s.mode.get('delai', 0.2)); await s.env(c, {'setupComplete': {}}); c['pret'] = time.time()
                elif 'realtimeInput' in m:
                    r = m['realtimeInput']
                    if 'audio' in r: c['audio'] += 1; c['taudio'] = time.time(); c['dernier_audio'] = r['audio']['data'][:40]; c['flux'].append((time.time(), r['audio']['data'])); s.oreille and s.oreille(c, base64.b64decode(r['audio']['data']))
                    if 'video' in r: c['video'] += 1; c['image'] = r['video']['data']
                    if 'text' in r:
                        c['textes'].append((time.time(), r['text'])); s.textes.append((time.time(), r['text']))
                        if s.auto and not s.mode.get('silence'):
                            dis = r['text'].startswith('[DIS] ')           # phrase courte demandée pendant l'attente de la télé
                            asyncio.ensure_future(s.parler_(c, r['text'][6:] if dis else 'réponse à : ' + r['text'][:40], 2500 if dis else s.dit_ms))
                elif 'clientContent' in m:
                    c['client'].append((time.time(), m['clientContent'])); s.relu and s.relu(c, m['clientContent'])
                elif 'toolResponse' in m:
                    for f in m['toolResponse']['functionResponses']: s.rep.put((time.time(), f['id'], f['name'], f['response'].get('resultat', '')))
                    if s.auto: asyncio.ensure_future(s.parler_(c, 'D’accord Hajja', getattr(s, 'apres_ms', 900)))
        except Exception as e: c['erreur'] = repr(e)
        c['fini'] = time.time(); c['code'] = ws.close_code
    async def env(s, c, o): await c['ws'].send(json.dumps(o).encode())
    async def parler_(s, c, texte, ms, morceau=100, tour=True):
        try:
            await asyncio.sleep(0.25); t = 0
            while t < ms:
                await s.env(c, {'serverContent': {'modelTurn': {'parts': [{'inlineData': {'mimeType': 'audio/pcm;rate=24000', 'data': base64.b64encode(s.pcm[:morceau * 48]).decode()}}]}}}); t += morceau
            await s.env(c, {'serverContent': {'outputTranscription': {'text': texte}}}); await s.env(c, {'serverContent': {'generationComplete': True}})
            if tour: await s.env(c, {'serverContent': {'turnComplete': True}})
        except Exception: pass
    def _(s, co): return asyncio.run_coroutine_threadsafe(co, s.b)
    def vivants(s): return [c for c in s.c if c['fini'] is None and c.get('sofia')]
    def vivant(s): v = s.vivants(); return v[-1] if v else None
    def attendre(s, n, timeout=20):  # une nouvelle conversation prête
        fin = time.time() + timeout
        while time.time() < fin:
            v = [c for c in s.c[n:] if c.get('pret') and c.get('sofia')]
            if v: return v[-1]
            time.sleep(0.05)
        return None
    def dire(s, texte, ms=1200, **k): return s._(s.parler_(s.vivant(), texte, ms, **k))
    def entendu(s, texte): return s._(s.env(s.vivant(), {'serverContent': {'inputTranscription': {'text': texte}}})).result(5)
    def brut(s, o): return s._(s.env(s.vivant(), o)).result(5)
    def fermer(s, code=1011, raison='panne du test'):
        try: s._(s.vivant()['ws'].close(code, raison)).result(15)
        except Exception: pass
    def outil(s, _outil, timeout=10, **args):
        """Sofia demande une action : on rend ce que l'appli a répondu."""
        while not s.rep.empty(): s.rep.get()
        s.n += 1; i = f'o{s.n}'; t = time.time(); s.brut({'toolCall': {'functionCalls': [{'id': i, 'name': _outil, 'args': args}]}})
        try:
            while True:
                r = s.rep.get(timeout=timeout)
                if r[1] == i: return r[3]
        except queue.Empty: return None
g = None

HOTES = '/data/local/tmp/hosts'
def hotes(avatar=False, extra=''):
    """Dans l'émulateur seulement : le nom du serveur de Gemini mène au faux serveur du banc."""
    x = '127.0.0.1 localhost\n::1 ip6-localhost\n10.0.2.2 generativelanguage.googleapis.com\n' + ('' if avatar else '127.0.0.1 github.com\n') + extra
    b = base64.b64encode(x.encode()).decode(); sh(f'echo {b} | base64 -d > {HOTES}; chmod 644 {HOTES}; chcon u:object_r:system_file:s0 {HOTES}')
    if '10.0.2.2' not in sh('cat /system/etc/hosts'): sh(f'mount -o bind {HOTES} /system/etc/hosts')

def branchement():
    global log, g
    adb('root'); time.sleep(3); adb('wait-for-device'); sh('setenforce 0')
    ca = os.environ['CA']; h = subprocess.run(['openssl', 'x509', '-inform', 'PEM', '-subject_hash_old', '-noout', '-in', ca], capture_output=True, text=True).stdout.strip()
    adb('push', ca, f'/data/local/tmp/{h}.0')
    sh(f'mkdir -p -m 700 /data/local/tmp/ca && cp /system/etc/security/cacerts/* /data/local/tmp/ca/ && mount -t tmpfs tmpfs /system/etc/security/cacerts && mv /data/local/tmp/ca/* /system/etc/security/cacerts/ && mv /data/local/tmp/{h}.0 /system/etc/security/cacerts/ && chown root:root /system/etc/security/cacerts/* && chmod 644 /system/etc/security/cacerts/* && chcon u:object_r:system_file:s0 /system/etc/security/cacerts/*')
    global API; API = int(sh('getprop ro.build.version.sdk').strip() or 0)
    if API >= 34:       # Android 14 et plus : les autorités de sécurité sont dans un module, il faut les poser dans chaque processus
        sh('for z in $(pidof zygote) $(pidof zygote64); do nsenter --mount=/proc/$z/ns/mnt -- /bin/mount --bind /system/etc/security/cacerts /apex/com.android.conscrypt/cacerts; done; for p in $(for z in $(pidof zygote) $(pidof zygote64); do ps -o PID -P $z | grep -v PID; done); do nsenter --mount=/proc/$p/ns/mnt -- /bin/mount --bind /system/etc/security/cacerts /apex/com.android.conscrypt/cacerts; done; mount --bind /system/etc/security/cacerts /apex/com.android.conscrypt/cacerts', timeout=200)
    hotes(); log = Log()
    g = Gemini(os.environ['CERT'], os.environ['CLEF'])
    sh('settings put secure tts_default_synth fr.audit.banc; settings put secure voice_recognition_service fr.audit.banc/fr.audit.FauxMicro; settings put global stay_on_while_plugged_in 0; settings put system screen_off_timeout 1800000; settings put global hide_error_dialogs 1')
    sh('settings put secure immersive_mode_confirmations confirmed; locksettings set-disabled true; settings put global package_verifier_enable 0')
    for _ in range(4):          # « Pixel Launcher ne répond pas » au démarrage du téléphone d'essai : on ferme cette fenêtre
        x = re.search(r'Application Not Responding: ([\w.]+)', sh('dumpsys window windows'))
        if not x: break
        sh('am force-stop ' + x.group(1)); time.sleep(4)
    for p in ('WRITE_CONTACTS', 'READ_CONTACTS', 'RECORD_AUDIO'): sh(f'pm grant fr.audit.banc android.permission.{p}')
    if API >= 33: sh('pm grant com.whatsapp android.permission.POST_NOTIFICATIONS; pm set-permission-flags com.whatsapp android.permission.POST_NOTIFICATIONS user-set')
    sh('appops set --uid fr.audit.banc RECORD_AUDIO allow')
    note('banc', 'Le banc est prêt', 'INFO', dict(android=sh('getprop ro.build.version.release').strip(), api=sh('getprop ro.build.version.sdk').strip(), abi=sh('getprop ro.product.cpu.abilist').strip(), hote=sh('ping -c1 -W1 generativelanguage.googleapis.com | head -1').strip(), ecran=sh('wm size').strip()))
DEJA = set()
def contacts(nombre=0):
    if nombre in DEJA: return True
    DEJA.add(nombre); m = log.m(); sh(f'am broadcast -n fr.audit.banc/fr.audit.Commandes -a fr.audit.CONTACTS --ei nombre {nombre}'); return bool(log.attendre('BANC contacts prets', 180, m))
def discuter(pkg=T, attente=15):
    """Touche la dame et attend que la conversation soit prête."""
    n = len(g.c); toucher(); c = g.attendre(n, attente); time.sleep(0.5); return c
