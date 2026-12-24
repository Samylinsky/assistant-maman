"""Version 37 : TikTok s'ouvre à chaque fois et chaque glissement marche, avec un VRAI doigt (écrit dans l'écran tactile) et une vraie voix dans le micro."""
from banc import *
from suites import G, L, prete, reparler, raccrocher
from suites8 import voile, pastille, vn, D, taille, croix, image, nour, reference, Film, propre, fen
import json, banc, random, base64, asyncio, struct, math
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
    note('doigt-toucher-apres', 'Un toucher juste après un glissement ne part jamais dans TikTok', 'OK' if not any('PARTI' in x[1] and x[0] >= 400 for x in r) else 'BUG', r)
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
        time.sleep(4); tient = joue(TK) and TK in haut(); note('ouvrir-verrou-' + nom, 'Téléphone verrouillé derrière Nour (' + ('sans code' if not code else 'avec code : il le demande, puis TikTok s’ouvre') + ')', 'OK' if x and tient else 'BUG', dict(verrouille=verrou, nour_ecoute=bool(c), tiktok_part=bool(x), joue_encore_apres_4_s=tient, devant=haut(), voix=L().voix(m), journal=vn(m)[-6:])); sh('locksettings clear --old 1234; locksettings set-disabled true'); time.sleep(1); ecran(False); time.sleep(1); ecran(True); sh('wm dismiss-keyguard'); time.sleep(2)

# ---------------------------------------------------------------- Google, avec ses vraies façons de se tromper
def force(b): v = struct.unpack(f'<{len(b) // 2}h', b[:len(b) // 2 * 2]); return math.sqrt(sum(x * x for x in v) / max(1, len(v)))
def google(mode, dit='TikTok', outil=('ouvrir_application', dict(nom='TikTok'))):
    """normal : il entend et agit. sourd : il n'entend pas le micro, seulement un mot redonné en entier. sourd-total : ce modèle n'entend rien, l'ancien modèle si. ecrit : il écrit ce qu'il a entendu mais ne fait rien."""
    g = G(); g.auto = False
    def agir(c, ecrire=True):
        c['compris'] = c.get('compris', 0) + 1
        if ecrire: asyncio.ensure_future(g.env(c, {'serverContent': {'inputTranscription': {'text': dit}}}))
        if mode != 'ecrit' and outil: g.n += 1; asyncio.ensure_future(g.env(c, {'toolCall': {'functionCalls': [{'id': f'x{g.n}', 'name': outil[0], 'args': outil[1]}]}}))
    def micro(c, b):
        neuf_ = '3.8' in c['setup']['model']
        if mode in ('sourd', 'sourd-total') and neuf_: return
        f = force(b); e = c.setdefault('vad', [0, 0]); fort = f > 250
        if fort: e[0] += 1; e[1] = 0
        elif e[0]: e[1] += 1
        if e[0] and e[1] >= 7: ok = e[0] >= 2; e[0] = e[1] = 0; ok and agir(c)
    def relu(c, m):
        son = b''.join(base64.b64decode(p['inlineData']['data']) for t in m.get('turns', []) for p in t.get('parts', []) if 'inlineData' in p)
        if mode == 'sourd-total' and '3.8' in c['setup']['model']: return
        if son and force(son) > 200: c['redonne_ms'] = len(son) // 32; agir(c, False)
    g.oreille, g.relu = micro, relu
def google_simple(): g = G(); g.oreille = g.relu = None; g.auto = True; g.mode.clear()
def fermer_tout():
    v = G().vivant(); v and G().fermer(1000, ''); time.sleep(.8); ouvrir(T); time.sleep(1.5)
def toucher_et_dire(pcm, apres_bip=.35, avant_bip=None):
    """Elle touche Nour, attend le bip (ou pas), et parle. Rend (discussion, heure de la fin du mot, bip entendu)."""
    import micro_grpc as mic
    m = L().m(); n = len(G().c); tape(); b = None
    if avant_bip is not None: time.sleep(avant_bip); mic.dans_le_micro(pcm + bytes(3200)); t = time.time(); b = L().attendre('SonsNour.*parle', 12, m)
    else: b = L().attendre('SonsNour.*parle', 12, m); time.sleep(max(0, apres_bip)); mic.dans_le_micro(pcm + bytes(3200)); t = time.time()
    v = [c for c in G().c[n:] if c.get('sofia')]; return (v[0] if v else None), t, bool(b), m

def s_micro37():
    """Une vraie voix dit « TikTok » dans le micro du téléphone, et Google se trompe de toutes les façons connues."""
    import micro_grpc as mic
    try: mic.preparer()
    except Exception as e: note('micro-banc', 'Le micro du banc', 'NON TESTE', repr(e)[:600]); return
    mot = mic.parole('TikTok', vitesse=170); prete(); c = discuter(); time.sleep(1); n = len(c['flux']); mic.dans_le_micro(mot + bytes(16000)); time.sleep(1); f1 = [round(force(base64.b64decode(x))) for _, x in c['flux'][n:]]
    note('micro-banc', 'Une vraie voix dans le micro arrive jusqu’au serveur', 'OK' if max(f1 or [0]) > 500 else 'NON TESTE', dict(pendant=f1, mot_ms=len(mot) // 32))
    def essai_(ident, titre, mode, fois=3, au_plus=6.0, verif=None, **k):
        r = []; google(mode)
        for _ in range(fois):
            fermer_tout(); n0 = len(G().c); c, t, b, m = toucher_et_dire(mot, **k); x = L().attendre('TIKTOK devant', 16, m); d = round(time.time() - t, 1); time.sleep(1.5); cs = G().c[n0:]
            r.append(dict(ouvert_en_s=d if x else 'JAMAIS', bip=b, modeles=[y['setup']['model'].split('/')[-1] for y in cs if y.get('setup')], redonne_ms=[y.get('redonne_ms') for y in cs if y.get('redonne_ms')], journal=vn(m)[:9]) | ({} if x else dict(forces=[round(force(base64.b64decode(z))) for y in cs for _, z in y.get('flux', [])][:60])))
        ok = all(x['ouvert_en_s'] != 'JAMAIS' and x['ouvert_en_s'] <= au_plus for x in r) and (verif is None or all(verif(x) for x in r)); note(ident, titre, 'OK' if ok else 'BUG', r); google_simple(); return r
    essai_('voix-normale', 'Google entend bien : TikTok s’ouvre, rien n’est redonné', 'normal', verif=lambda x: not x['redonne_ms'] and len(x['modeles']) == 1, au_plus=4)
    essai_('voix-sourd', 'Google n’entend pas « TikTok » (panne connue) : l’appli lui redonne le mot, TikTok s’ouvre', 'sourd', verif=lambda x: x['redonne_ms'])
    r = essai_('voix-sourd-total', 'Google reste sourd : l’appli change de modèle toute seule et redit le mot', 'sourd-total', fois=1, au_plus=14, verif=lambda x: len(x['modeles']) == 2 and '3.1' in x['modeles'][1])
    essai_('voix-sourd-ensuite', 'Les fois suivantes, elle passe tout de suite par le modèle qui entend', 'sourd-total', fois=2, au_plus=5, verif=lambda x: '3.1' in x['modeles'][0]); stop(T); ouvrir(T); time.sleep(5)
    essai_('voix-ecrit', 'Google a entendu « TikTok » mais ne fait rien : l’appli l’ouvre', 'ecrit', au_plus=6)
    G().mode['delai'] = 1.6; r = []; google('normal')
    for _ in range(3):
        fermer_tout(); G().mode['delai'] = 1.6; c, t, b, m = toucher_et_dire(mot, avant_bip=.6); x = L().attendre('TIKTOK devant', 12, m); r.append(dict(ouvert=bool(x), bip=b, journal=vn(m)[:7])); time.sleep(1)
    note('voix-avant-le-bip', 'Elle dit « TikTok » sans attendre le bip : le mot n’est pas perdu', 'OK' if all(x['ouvert'] for x in r) else 'BUG', r); google_simple()
    essai_('voix-sur-le-bip', 'Elle parle en même temps que le bip', 'normal', apres_bip=0, au_plus=5)
    # Google accepte la ligne et ne répond jamais
    google('normal'); fermer_tout(); G().mode['muet'] = True; m = L().m(); n = len(G().c); t = time.time(); tape(); attendre(lambda: len(G().c) > n, 8); time.sleep(1); G().mode.clear(); b = L().attendre('SonsNour.*parle', 14, m); d = round(time.time() - t, 1); time.sleep(.3); mic.dans_le_micro(mot + bytes(3200)); x = L().attendre('TIKTOK devant', 9, m); note('google-muet', 'Google accepte la ligne mais ne répond pas : elle recommence toute seule', 'OK' if b and d < 10 and x else 'BUG', dict(bip_en_s=d if b else 'JAMAIS', tiktok=bool(x), journal=vn(m)[:8])); google_simple()
    # ce qui ne doit PAS être pris pour un ordre
    google('sourd'); fermer_tout(); m = L().m(); n = len(G().c); tape(); L().attendre('SonsNour.*parle', 12, m); time.sleep(.5); alea = random.Random(3); p = 0; o = []
    for _ in range(16000 * 4): p = .9 * p + alea.gauss(0, 1); o.append(max(-32768, min(32767, int(p * 130))))
    mic.dans_le_micro(struct.pack(f'<{len(o)}h', *o)); time.sleep(5); cs = [c for c in G().c[n:] if c.get('sofia')]; note('voix-bruit', 'Un ventilateur dans la pièce : rien n’est redonné à Google', 'OK' if cs and not cs[0]['client'] and len(cs) == 1 else 'BUG', dict(force=round(force(struct.pack(f'<{len(o)}h', *o))), redonne=len(cs[0]['client']) if cs else None, journal=vn(m))); google_simple()
    # elle vient de raconter quelque chose (pas une question) : un bruit de voix dans la pièce n'est pas redonné ; après une question, « oui » l'est
    oui = mic.parole('oui', vitesse=150); res = {}; fl = {}
    for nom, phrase in (('phrase', 'Il est quinze heures.'), ('question', 'Voulez-vous appeler Samia sur WhatsApp ?')):
        google('sourd', outil=('heure_et_date', {})); fermer_tout(); c = discuter(); time.sleep(.5); m = L().m(); G().dire(phrase, 1500); L().attendre('SonsNour.*parle', 9, m); time.sleep(.4); mic.dans_le_micro(oui + bytes(3200)); time.sleep(5); res[nom] = len(c['client']); fl[nom] = [round(force(base64.b64decode(z))) for _, z in c['flux'][-90:]]; google_simple()
    note('voix-question', 'Après une question, un « oui » que Google rate lui est redonné ; après une simple phrase, non', 'OK' if res == dict(phrase=0, question=1) else 'BUG', res | dict(mot=round(force(oui)), forces=fl.get('question')))
    # Google écrit ce qu'elle dit mais croit qu'on ne lui parle pas
    google('ecrit', dit='WhatsApp Samia'); fermer_tout(); c, t, b, m = toucher_et_dire(mic.parole('WhatsApp Samia', vitesse=150)); x = attendre(lambda: c and [y for y in c['textes'] if 'bien à toi' in y[1]], 9); note('voix-relance', 'Google a entendu « WhatsApp Samia » mais reste muet : l’appli le relance, une fois', 'OK' if x and len(x) == 1 else 'BUG', dict(texte=[y[1][:140] for y in (c or {}).get('textes', [])], journal=vn(m))); google_simple(); fermer_tout()

def s_boucle37():
    """Le vrai geste de tous les jours, quinze fois de suite : toucher Nour, bip, dire « TikTok » dans le micro, TikTok joue, toucher pour revenir, et recommencer. Google rate un mot de temps en temps."""
    import micro_grpc as mic
    try: mic.preparer()
    except Exception as e: note('boucle-banc', 'Le micro du banc', 'NON TESTE', repr(e)[:600]); return
    mot = mic.parole('TikTok', vitesse=170); prete(); fermer_tout(); r = []; m0 = L().m()
    for k in range(15):
        google('sourd' if k % 4 == 2 else 'normal'); m = L().m()
        tape(); b = L().attendre('SonsNour.*parle', 14, m); time.sleep(.35); mic.dans_le_micro(mot + bytes(3200)); t = time.time()
        x = L().attendre('TIKTOK son joue', 16, m); d = round(time.time() - t, 1); time.sleep(3.5)
        r.append(dict(n=k + 1, sourd=k % 4 == 2, bip=bool(b), ouvert_en_s=d if x else 'JAMAIS', tient=joue(TK) and TK in haut() and voile(), lignes_google=len(G().vivants())) | ({} if x else dict(journal=vn(m)[-8:])))
        if not x: fermer_tout()
    google_simple(); fils = sh(f'ls /proc/$(pidof {T})/task | wc -l').strip()
    note('boucle-voix', 'Quinze fois de suite, à la voix : TikTok s’ouvre et joue à chaque fois', 'OK' if all(x['ouvert_en_s'] != 'JAMAIS' and x['tient'] for x in r) else 'BUG', dict(ouverts=f"{sum(x['ouvert_en_s'] != 'JAMAIS' for x in r)} sur {len(r)}", secondes=[x['ouvert_en_s'] for x in r], rates=[x for x in r if x['ouvert_en_s'] == 'JAMAIS' or not x['tient']][:4]))
    note('boucle-reste', 'Rien ne s’empile (lignes Google, fils)', 'OK' if max(x['lignes_google'] for x in r) <= 1 and int(fils or 999) < 140 else 'BUG', dict(lignes=[x['lignes_google'] for x in r], fils=fils))

def volet_ouvert(): return bool(re.search(r'mCurrentFocus=.*NotificationShade', sh('dumpsys window')))
def s_page37():
    """Les notifications malgré la page de Nour ; la page s'enlève d'un coup ; le bouton du côté la ramène."""
    prete(); reference(); d = D(); w, h = taille(); tirer = lambda: doigt(trace(430 * d, 260, x=w * .4, y=5 * d, garde=20))
    m = L().m(); tirer(); time.sleep(2); a = volet_ouvert(); photo('1-notifs-nour'); sh('cmd statusbar collapse'); time.sleep(2); note('notifs-nour', 'Le doigt descend du haut de l’écran de Nour : les notifications s’ouvrent du premier coup, Nour est là après', 'OK' if a and T in haut() and not volet_ouvert() else 'BUG', dict(ouvert=a, devant=haut(), journal=vn(m)[-4:]))
    r = []
    for k in range(6):
        tiktok(); m = L().m(); tirer(); time.sleep(2); a = volet_ouvert() and not voile(); k == 0 and photo('2-notifs-tiktok'); time.sleep(3); reste = volet_ouvert() and not voile(); sh('cmd statusbar collapse'); x = attendre(voile, 6); r.append(dict(ouvert=a, reste_ouvert=reste, logo_revenu=bool(x), tiktok_glisse=[y for _, y in L().audit(m, 'glisse')], devant=haut().split('/')[0], journal=vn(m)[:4]))
    note('notifs-tiktok', 'Pendant TikTok derrière le logo : les notifications se voient, puis le logo revient', 'OK' if all(x['ouvert'] and x['reste_ouvert'] and x['logo_revenu'] and not x['tiktok_glisse'] and x['devant'] == TK for x in r) else 'BUG', r)
    r = []
    for k in range(5):
        ouvrir(T); time.sleep(2.5); tape(w - 60 * d, 52 * d); a = attendre(lambda: 'launcher' in haut(), 5); k == 0 and photo('3-page-enlevee'); time.sleep(1.5); reste = 'launcher' in haut() and not voile(); ecran(False); time.sleep(2.5); ecran(True); b = attendre(lambda: T in haut(), 6); time.sleep(1); r.append(dict(enlevee=bool(a), reste_enlevee=reste, revenue=bool(b), ressemble=round(nour(image()), 2)))
    note('page', 'Un toucher enlève la page de Nour ; le bouton du côté (éteindre, rallumer) la ramène', 'OK' if all(x['enlevee'] and x['reste_enlevee'] and x['revenue'] and x['ressemble'] > .45 for x in r) else 'BUG', r)
    r = []
    for k in range(4):
        tiktok(); tape(w - 38 * d, 74 * d); time.sleep(1.2); a = not voile() and TK in haut(); ecran(False); time.sleep(2.5); ecran(True); b = attendre(lambda: T in haut(), 6); time.sleep(1); r.append(dict(enleve=a, revenue=bool(b), tiktok_joue=joue(TK)))
    note('page-tiktok', 'TikTok : un toucher sur la croix enlève Nour ; le bouton du côté la ramène', 'OK' if all(x['enleve'] and x['revenue'] and not x['tiktok_joue'] for x in r) else 'BUG', r)


def s_entre39():
    """Un toucher l'arrête pour de bon, un autre la rouvre ; des gens parlent entre eux : elle se tait, puis ferme le micro."""
    prete(); c = discuter(); time.sleep(2.5); G().dire('Une longue histoire', 12000); time.sleep(2); m = L().m(); t = time.time(); toucher(); f = attendre(lambda: c['fini'], 6, .05); d = round(time.time() - t, 2); time.sleep(2); a = c['audio']; time.sleep(2)
    son = [x[1].split(':')[-1].strip() for x in L().depuis(m, 'SonsNour')]; note('arret', 'Un toucher pendant qu’elle parle : elle s’arrête, micro fermé, trois notes', 'OK' if f and d < 1.5 and c['audio'] == a and son == ['fin'] else 'BUG', dict(secondes=d, sons=son, journal=vn(m)[:5]))
    n = len(G().c); m = L().m(); toucher(); c = G().attendre(n, 10); b = L().attendre('SonsNour.*parle', 8, m); note('rouvre', 'Un autre toucher : un bip, elle écoute', 'OK' if c and b else 'BUG', dict(discussion=bool(c), bip=bool(b)))
    s_ = json.dumps(c['setup'], ensure_ascii=False); note('consigne', 'La consigne et l’outil sont envoyés à Google', 'OK' if 'PARLENT ENTRE EUX' in s_ and 'se_taire' in s_ else 'BUG', len(s_))
    r = G().outil('se_taire'); note('premier-mot', 'Juste après un toucher : c’est toujours pour elle', 'OK' if r and 'bien à toi' in r and c['fini'] is None else 'BUG', r)
    time.sleep(1); G().dire('Bonjour', 1000); time.sleep(3); m = L().m(); r = G().outil('se_taire'); G().dire('Ah bon', 1500); time.sleep(2.5); s1 = len(L().depuis(m, 'SonsNour')); v = c['fini'] is None; note('se-tait', 'Des gens parlent entre eux : elle reste muette, la discussion reste ouverte', 'OK' if r and 'Ne dis rien' in r and v and not s1 else 'BUG', dict(reponse=r, ouverte=v, bips=s1))
    time.sleep(2); G().dire('Oui, je vous écoute', 1500); time.sleep(3); b = L().depuis(m, 'SonsNour'); note('revient', 'On lui reparle : elle répond', 'OK' if b and c['fini'] is None else 'BUG', len(b))
    m = L().m(); t = time.time(); G().outil('se_taire'); f = attendre(lambda: c['fini'], 40); d = round(time.time() - t); time.sleep(2); note('ferme', 'Personne ne lui parle pendant 20 secondes : micro fermé, trois notes', 'OK' if f and 17 <= d <= 26 and L().depuis(m, 'SonsNour.*fin') else 'BUG', dict(secondes=d, journal=vn(m)[:5]))
    n = len(G().c); toucher(); c = G().attendre(n, 10); time.sleep(1); G().dire('Bonjour', 800); time.sleep(3); t = time.time()
    for k in range(3): G().outil('se_taire', timeout=4); time.sleep(1.5)
    note('trois', 'Trois phrases entre eux : elle se ferme tout de suite', 'OK' if c['fini'] and time.time() - t < 14 else 'BUG', round(time.time() - t))
    n = len(G().c); toucher(); time.sleep(.4); toucher(); c = G().attendre(n, 10); time.sleep(3); note('double', 'Deux touchers de suite : elle s’ouvre et reste ouverte', 'OK' if c and c['fini'] is None else 'BUG', bool(c))
    tiktok(); m = L().m(); n = len(G().c); toucher(); c = G().attendre(n, 10); p = L().attendre('TIKTOK son en pause', 5, m); time.sleep(3); m = L().m(); toucher(); x = L().attendre('TIKTOK son joue', 9, m); note('tiktok', 'Sur TikTok : un toucher, elle écoute ; un autre, elle s’arrête et TikTok reprend', 'OK' if c and p and x and c['fini'] else 'BUG', dict(pause=bool(p), reprend=bool(x), devant=haut()))
