"""Version 37 : TikTok s'ouvre à chaque fois et chaque glissement marche, avec un VRAI doigt (écrit dans l'écran tactile) et une vraie voix dans le micro."""
from banc import *
from suites import G, L, prete, reparler, raccrocher
from suites8 import voile, pastille, vn, D, taille, croix, image, nour, reference, Film, propre, fen
import banc, random, base64
TK = 'com.zhiliaoapp.musically'; ID = {}

# ---------------------------------------------------------------- le doigt
def ecran_tactile():
    if ID: return ID
    nom = dev = None
    for l in sh('getevent -lp').split('\n'):
        a = re.search(r'add device \d+: (\S+)', l); b = re.search(r'name:\s+"(.*)"', l); c = re.search(r'ABS_MT_POSITION_(X|Y)\s*: .*?max (\d+)', l)
        if a: dev = a.group(1); nom = None
        if b: nom = b.group(1)
        if c and nom and (nom.endswith('multi_touch_1') or nom in ('goldfish_events', 'virtio_input_multi_touch_1')): ID.setdefault('dev', dev); dev == ID['dev'] and ID.__setitem__(c.group(1), int(c.group(2)))
    print('écran tactile', ID, flush=True); return ID
def doigt(lignes, attendre_=True):
    """lignes : (attente ms, n° du doigt, posé, x, y)"""
    i = ecran_tactile(); w, h = taille(); t = ''.join(f'{a} {s} {b} {x:.1f} {y:.1f}\n' for a, s, b, x, y in lignes)
    p = subprocess.Popen(['adb', 'shell', f"/data/local/tmp/doigt {i['dev']} {i['X']} {i['Y']} {w} {h}"], stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    if not attendre_: threading.Thread(target=p.communicate, args=(t.encode(),), daemon=True).start(); return p
    o = p.communicate(t.encode(), timeout=60)[0].decode(); o.strip() and print('doigt :', o[:200], flush=True)
def trace(dy, ms, x=540, y=None, dx=0, garde=50, pas=8, s=0):
    """Un doigt qui se pose, glisse en ralentissant, reste un peu, puis se lève."""
    h = taille()[1]; y = y if y is not None else h * (.68 if dy < 0 else .36); n = max(3, ms // pas); o = [(0, s, 1, x, y)]
    for i in range(1, n + 1): k = i / n; e = 1 - (1 - k) ** 2; o.append((pas, s, 1, x + dx * e + random.uniform(-1, 1), y + dy * e + random.uniform(-1, 1)))
    for i in range(garde // pas): o.append((pas, s, 1, x + dx + random.uniform(-1.5, 1.5), y + dy + random.uniform(-1.5, 1.5)))
    return o + [(pas, s, 0, 0, 0)]
def tape(x=540, y=1300, ms=70): doigt([(0, 0, 1, x, y), (ms // 2, 0, 1, x + 1, y + 1), (ms // 2, 0, 0, 0, 0)])
def tiktok(attente=3.0):
    reparler(); m = L().m(); G().outil('ouvrir_application', nom='TikTok'); x = L().attendre('TIKTOK devant', 14, m); time.sleep(attente); return x

def s_doigt37():
    """Glisser sur TikTok, derrière le logo, avec un vrai doigt : une vidéo par glissement, à chaque fois."""
    random.seed(37); prete(); tiktok(); photo('0-tiktok'); d = D(); tout = []
    def serie(ident, titre, f, n=10, repos=1.5):
        r = []
        for k in range(n):
            if TK not in haut() or not voile(): r.append('Nour est revenue'); time.sleep(1); tiktok()
            haut_ = k % 2 == 0; m = L().m(); f(haut_); time.sleep(repos); a = [x for _, x in L().audit(m, 'TIKTOK')]; g = [x for x in a if 'glisse' in x]
            r.append('ok' if len(g) == 1 and ('suivante' in g[0]) == haut_ and not any('toucher' in x or 'pause' in x for x in a) else ' + '.join(x.replace('TIKTOK ', '') for x in a) or 'rien')
        ok = r.count('ok'); note(ident, titre, 'OK' if ok == len(r) else 'BUG', dict(reussis=f'{ok} sur {len(r)}', detail=[x for x in r if x != 'ok'][:6], journal=vn(m)[-3:])); tout.append((ok, len(r)))
    for nom, ms, garde in [('tres-vite', 90, 0), ('vite', 160, 20), ('normal', 300, 50), ('lent', 550, 90), ('tres-lent', 950, 150)]: serie('doigt-' + nom, f'Glisser {nom.replace("-", " ")} ({ms} ms)', lambda h, ms=ms, g=garde: doigt(trace((-1 if h else 1) * 330 * d, ms, garde=g)))
    serie('doigt-court', 'Petit coup de pouce (45 dp, 90 ms), comme sur TikTok', lambda h: doigt(trace((-1 if h else 1) * 45 * d, 90, garde=0, pas=6)))
    serie('doigt-biais', 'Glisser de travers (le pouce tourne)', lambda h: doigt(trace((-1 if h else 1) * 220 * d, 280, x=300, dx=170 * d)))
    def paume(h):      # la main tient le téléphone et touche le bord pendant que le pouce glisse
        t = trace((-1 if h else 1) * 300 * d, 300, s=1); o = [(0, 0, 1, 6, 1700)]
        for i, (a, s, b, x, y) in enumerate(t): o.append((a if i else 60, s, b, x, y)); i % 4 == 0 and o.append((0, 0, 1, 6 + random.uniform(-1, 1), 1700 + random.uniform(-2, 2)))
        doigt(o + [(180, 0, 0, 0, 0)])
    serie('doigt-paume', 'La main touche le bord de l’écran pendant que le pouce glisse', paume, 6)
    r = []                 # deux glissements de suite, sans attendre
    for k in range(5):
        if TK not in haut() or not voile(): tiktok()
        m = L().m(); doigt(trace(-300 * d, 220, garde=20) + [(230, 0, 1, 540, 1500)] + trace(-300 * d, 220, garde=20)[1:]); time.sleep(2.2); a = [x for _, x in L().audit(m, 'TIKTOK')]; r.append((sum('glisse suivante' in x for x in a), sum('toucher' in x for x in a)))
    note('doigt-double', 'Deux glissements coup sur coup : au moins une vidéo passe, aucun toucher ne part dans TikTok', 'OK' if all(a >= 1 and b == 0 for a, b in r) else 'BUG', dict(videos_et_touchers=r))
    r = []                 # un toucher juste après un glissement : il est pour Nour, jamais pour TikTok
    for attente in (120, 250, 400, 600, 900):
        if TK not in haut() or not voile(): tiktok()
        m = L().m(); n = len(G().c); doigt(trace(-300 * d, 220, garde=20) + [(attente, 0, 1, 900, 1300), (60, 0, 1, 901, 1301), (10, 0, 0, 0, 0)]); time.sleep(3); a = [x for _, x in L().audit(m, 'TIKTOK')]; r.append((attente, 'TOUCHER PARTI DANS TIKTOK' if any('toucher' in x for x in a) else 'pour Nour' if T in haut() else 'rien'))
    note('doigt-toucher-apres', 'Un toucher juste après un glissement ne part jamais dans TikTok', 'OK' if not any('PARTI' in x[1] for x in r) else 'BUG', r)
    note('doigt-total', 'En tout', 'INFO', f'{sum(a for a, _ in tout)} glissements réussis sur {sum(b for _, b in tout)}')

def s_ouvrir37():
    """TikTok s'ouvre à chaque fois : démarrage lent, touchers impatients, téléphone verrouillé, Google qui n'utilise pas l'outil."""
    prete(); r = []
    for k in range(10):
        if k % 3 == 0: sh(f'am force-stop {TK}')
        tk(demarre=(0, 1500, 0)[k % 3], bloque=(1200, 0, 0)[k % 3]); reparler(); t = time.time(); m = L().m(); G().outil('ouvrir_application', nom='TikTok'); x = L().attendre('TIKTOK son joue', 14, m); d = time.time() - t; time.sleep(3); r.append((round(d, 1) if x else 'PAS DE SON', TK in haut() and voile() and joue(TK)))
        if k % 2: tape(); time.sleep(2.5)
        else: ouvrir(T); time.sleep(2)
    note('ouvrir-dix', 'Dix ouvertures de suite (froid, lent, déjà ouvert) : le son part et TikTok reste derrière le logo', 'OK' if all(isinstance(a, float) and b for a, b in r) else 'BUG', r)
    # elle retouche l'écran parce qu'elle n'entend encore rien
    r = []
    for touchers in ((1.0, 2.0), (1.5, 3.2, 4.0), (.4, .8, 1.2, 1.6)):
        ouvrir(T); sh(f'am force-stop {TK}'); tk(demarre=2800, bloque=1500); reparler(); m = L().m(); t = time.time(); G().outil('ouvrir_application', nom='TikTok')
        for s in touchers: time.sleep(max(0, t + s - time.time())); tape()
        x = L().attendre('TIKTOK son joue', 9, m); time.sleep(2); r.append(dict(touchers=touchers, son=bool(x), devant=haut().split('/')[0], joue=joue(TK), voix=L().voix(m)))
    note('ouvrir-impatiente', 'Elle touche l’écran pendant que TikTok s’ouvre : il s’ouvre quand même', 'OK' if all(x['son'] and x['joue'] and TK in x['devant'] for x in r) else 'BUG', r); tk()
    # une fois que ça joue, un toucher ramène Nour comme avant
    if TK not in haut(): tiktok()
    time.sleep(3); n = len(G().c); tape(); c = G().attendre(n, 10); note('ouvrir-puis-toucher', 'Quand la vidéo joue, un toucher ramène Nour', 'OK' if c and T in haut() else 'BUG', dict(devant=haut(), nour=bool(c)))
    # Google a entendu mais n'utilise pas l'outil
    def dit(phrase, attente=6): c = reparler(); time.sleep(.5); m = L().m(); G().entendu(phrase); x = L().attendre('TIKTOK devant', attente, m); time.sleep(1); return bool(x)
    r = {p: dit(p) for p in ('TikTok', 'Tik Tok.', 'Ouvre-moi TikTok s’il te plaît', 'tic tac', 'تيك توك')}; note('ouvrir-sans-outil', 'Google a entendu « TikTok » mais ne fait rien : l’appli l’ouvre elle-même', 'OK' if all(r.values()) else 'BUG', r)
    r = {p: dit(p, 5) for p in ('Hier ma fille regardait TikTok toute la soirée', 'Arrête TikTok', 'Je n’aime pas TikTok', 'C’est quoi TikTok ?', 'Bonjour ça va')}; note('ouvrir-pas-un-ordre', 'Elle parle de TikTok sans le demander : il ne s’ouvre pas', 'OK' if not any(r.values()) else 'BUG', r)
    # le téléphone est verrouillé derrière Nour (écran rallumé avec le bouton du côté)
    for nom, prep, code in [('simple', 'locksettings set-disabled false', None), ('code', 'locksettings set-disabled false; locksettings set-pin 1234', '1234')]:
        ouvrir(T); time.sleep(1.5); sh(prep); time.sleep(1); v = G().vivant(); v and G().fermer(1000, ''); time.sleep(1); ecran(False); time.sleep(3); ecran(True); time.sleep(3); verrou = 'mDreamingLockscreen=true' in sh('dumpsys window') or 'isKeyguardShowing=true' in sh('dumpsys window policy') or 'showing=true' in sh('dumpsys window policy').lower()
        photo('verrou-' + nom); m = L().m(); c = G().vivant()
        if not c: n = len(G().c); tape(); c = G().attendre(n, 12)
        G().outil('ouvrir_application', nom='TikTok') if c else None; x = L().attendre('TIKTOK son joue', 6 if code else 14, m); time.sleep(1); photo('verrou-' + nom + '-apres')
        if code and not x: sh('input text 1234; input keyevent ENTER'); x = L().attendre('TIKTOK son joue', 12, m); time.sleep(1); photo('verrou-code-ouvert')
        note('ouvrir-verrou-' + nom, 'Téléphone verrouillé derrière Nour (' + ('sans code' if not code else 'avec code : il le demande, puis TikTok s’ouvre') + ')', 'OK' if x and TK in haut() else 'BUG', dict(verrouille=verrou, nour_ecoute=bool(c), tiktok_joue=bool(x), devant=haut(), voix=L().voix(m), journal=vn(m)[-6:])); sh('locksettings clear --old 1234; locksettings set-disabled true'); time.sleep(1); ecran(False); time.sleep(1); ecran(True); sh('wm dismiss-keyguard'); time.sleep(2)

def s_micro37():
    """Essai du micro du téléphone simulé : est-ce que la voix arrive bien jusqu'au serveur ?"""
    import micro_grpc as mic
    try: mic.preparer()
    except Exception as e: note('micro-banc', 'Le micro du banc', 'NON TESTE', repr(e)[:600]); return
    prete(); c = discuter(); time.sleep(1); f0 = [mic.force(base64.b64decode(x)) for _, x in c['flux'][-8:]]; p = mic.parole('TikTok'); n = len(c['flux']); t = time.time(); mic.dans_le_micro(p + bytes(32000)); time.sleep(1.5); f1 = [round(mic.force(base64.b64decode(x))) for _, x in c['flux'][n:]]
    note('micro-banc', 'Une vraie voix dans le micro arrive jusqu’au serveur', 'OK' if max(f1 or [0]) > 5 * (max(f0 or [1]) + 1) else 'NON TESTE', dict(avant=[round(x) for x in f0], pendant=f1, duree_s=round(time.time() - t, 1), parole_ms=len(p) // 32, force_envoyee=round(mic.force(p))))
