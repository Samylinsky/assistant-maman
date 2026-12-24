"""Version 36 : on ne voit que Nour. Le logo reste devant WhatsApp, les appels, TikTok et la télé ; la croix ; le retour tout seul ; la joue."""
from banc import *
from suites import G, L, prete, reparler, raccrocher
from suites2 import rappel_prefs, poser
from suites4 import attends_sonne
import banc, numpy as np, cv2
N1 = '0639980001'; TK = 'com.zhiliaoapp.musically'
def fen(n): x = sh('dumpsys window windows'); return any(re.search(r'Window\{\S+ \S+ ' + n + r'\}', b.split('\n')[0]) and 'mHasSurface=true' in b for b in x.split('  Window #')[1:])
def voile(): return fen('voile')
def pastille(): return fen('pastille')
def vn(m): return [re.sub(r'^.*?VoileNour\s*:\s*', '', x[1])[:80] for x in L().depuis(m, 'VoileNour')]
def D(): return int(re.search(r'(\d+)\s*$', sh('wm density').strip().split('\n')[-1]).group(1)) / 160
def taille(): w, h = re.findall(r'(\d+)x(\d+)', sh('wm size'))[-1]; return int(w), int(h)
def croix(ms, gauche=False): w, h = taille(); d = D(); x = int(38 * d if gauche else w - 38 * d); sh(f'input swipe {x} {int(74 * d)} {x} {int(74 * d)} {ms}')
def image(): return cv2.imdecode(np.frombuffer(adb('exec-out', 'screencap', '-p', binaire=True), np.uint8), cv2.IMREAD_GRAYSCALE)
REF = None
def zones(i):  # le logo (sans l'hologramme qui passe) et la mer, en petit
    i = cv2.resize(i, (270, 585), interpolation=cv2.INTER_AREA).astype('f4'); return i[130:400], i[430:570]
def ressemble(a, b):
    a, b = a - cv2.GaussianBlur(a, (0, 0), 12), b - cv2.GaussianBlur(b, (0, 0), 12); return float((a * b).sum() / (np.sqrt((a * a).sum() * (b * b).sum()) + 1e-3))
def nour(i): z = zones(i); r = zones(REF); return max(ressemble(z[0], r[0]), ressemble(z[1], r[1]))
class Film:
    """Filme l'écran pendant une action, puis regarde chaque image : est-ce qu'on voit autre chose que Nour ?"""
    def __init__(s, nom, duree=60): s.nom = nom; s.p = subprocess.Popen(['adb', 'shell', f'rm -f /sdcard/f.mp4; screenrecord --time-limit {duree} --bit-rate 3000000 --size 540x1170 /sdcard/f.mp4'], stdout=subprocess.PIPE, stderr=subprocess.STDOUT); time.sleep(1.5)
    def fin(s, seuil=.45):
        sh('pkill -2 screenrecord'); time.sleep(2.5); p = f'{OUT}/{SUITE}-{s.nom}.mp4'; adb('pull', '/sdcard/f.mp4', p); c = cv2.VideoCapture(p); n = 0; mauvais = []; pires = []
        while True:
            ok, i = c.read()
            if not ok: break
            t = c.get(cv2.CAP_PROP_POS_MSEC) / 1000; n += 1; k = nour(cv2.cvtColor(i, cv2.COLOR_BGR2GRAY)); pires.append((round(k, 2), round(t, 2)))
            if k < seuil:
                if len(mauvais) < 5: cv2.imwrite(f'{OUT}/{SUITE}-{s.nom}-autre-{len(mauvais)}.jpg', cv2.resize(i, (360, 780)))
                mauvais.append((round(t, 2), round(k, 2)))
        return dict(images=n, autre_chose_que_nour=len(mauvais), quand=mauvais[:12], pire=min(pires)[:1] if pires else None)
def propre(r): return r['images'] > 3 and not r['autre_chose_que_nour']
def reference():
    global REF; ouvrir(T); time.sleep(3); time.sleep(5); REF = image(); photo('0-nour')

def s_voile():
    """Appels, WhatsApp, TikTok, télé : chaque image filmée montre Nour."""
    import suites2; prete(); reference()
    note('plein-ecran', 'Écran de Nour : tout l’écran, sans la barre du bas', 'OK' if not re.search(r'NavigationBar0.*\n(?:.*\n){0,12}.*isVisible=true', sh('dumpsys window windows')) else 'INFO', '')
    # WhatsApp du début à la fin
    for vid in (False, True):
        c = reparler(); time.sleep(1); f = Film('whatsapp' + ('-video' if vid else '')); m = L().m(); G().outil('appeler', nom='Samia', moyen='whatsapp_video' if vid else 'whatsapp'); G().outil('confirmer_appel'); a = L().attendre(r'APPEL .faux. vers', 18, m); time.sleep(4.5); v = voile(); photo('1-whatsapp'); toucher(300, 1500); z = L().attendre('appel termine', 9, m); time.sleep(5); r = f.fin(); note('whatsapp' + ('-video' if vid else ''), 'Appel WhatsApp' + (' vidéo' if vid else '') + ', du début à la fin : on ne voit que Nour, toucher raccroche', 'OK' if a and v and z and propre(r) and T in haut() else 'BUG', dict(appel=bool(a), logo=v, raccroche=bool(z), film=r, devant=haut())); wa('raccroche'); time.sleep(3)
    # l'autre raccroche
    reparler(); f = Film('wa-autre'); m = L().m(); G().outil('appeler', nom='Samia', moyen='whatsapp'); G().outil('confirmer_appel'); a = L().attendre(r'APPEL .faux. vers', 18, m); time.sleep(4); wa('raccroche'); time.sleep(6); r = f.fin(); note('wa-autre', 'L’autre personne raccroche : on ne voit que Nour, elle revient', 'OK' if a and propre(r) and T in haut() and not voile() else 'BUG', dict(film=r, devant=haut(), logo=voile()))
    # appel normal
    reparler(); f = Film('telephone'); G().outil('appeler', nom='Nadia', moyen='telephone'); G().outil('confirmer_appel'); a = attendre(lambda: tel() == 'en appel', 14); time.sleep(4); v = voile(); photo('2-telephone'); toucher(300, 1500); z = attendre(lambda: tel() == 'libre', 9); time.sleep(5); r = f.fin(); note('telephone', 'Appel normal, du début à la fin : on ne voit que Nour', 'OK' if a and v and z and propre(r) and T in haut() else 'BUG', dict(appel=bool(a), logo=v, raccroche=bool(z), film=r, devant=haut())); raccrocher(); time.sleep(3)
    # appels qui arrivent : Nour devant, puis pendant TikTok
    for ou in ('nour', 'tiktok'):
        if ou == 'nour': ouvrir(T); time.sleep(3)
        else: reparler(); G().outil('ouvrir_application', nom='TikTok'); time.sleep(6)
        f = Film('entrant-' + ou); adb('emu', 'gsm', 'call', N1); s = attends_sonne(); time.sleep(3.5); photo('3-sonne-' + ou); toucher(); d = attendre(lambda: tel() == 'en appel', 9); time.sleep(4.5); photo('4-appel-' + ou); reste = tel() == 'en appel'; toucher(300, 1500); z = attendre(lambda: tel() == 'libre', 9); time.sleep(5); r = f.fin(); note('entrant-' + ou, f'Un appel arrive ({ou}) : toucher décroche, toucher raccroche, on ne voit que Nour', 'OK' if s and d and reste and z and propre(r) and T in haut() else 'BUG', dict(sonne=bool(s), decroche=bool(d), reste_en_ligne=reste, raccroche=bool(z), film=r, devant=haut())); adb('emu', 'gsm', 'cancel', N1); raccrocher(); time.sleep(4)
    # TikTok : ouverture, vidéo suivante, toucher
    c = reparler(); time.sleep(1); f = Film('tiktok'); m = L().m(); G().outil('ouvrir_application', nom='TikTok'); a = L().attendre('TIKTOK devant', 12, m); time.sleep(4); glisser(True); g_ = L().attendre('glisse suivante', 5, m); time.sleep(2); n = len(G().c); toucher(); c = G().attendre(n, 12); time.sleep(2); r = f.fin(); note('tiktok', 'TikTok s’ouvre, vidéo suivante, toucher pour parler : on ne voit que Nour', 'OK' if a and g_ and c and propre(r) else 'BUG', dict(ouvert=bool(a), suivante=bool(g_), parle=bool(c), film=r))
    # la télé : ouverture, chaîne suivante, arrêt ; l'écran ne se couche pas derrière le logo
    suites2.dz(attente=4000, play=1500); c = reparler(); time.sleep(1); f = Film('tele', 120); m = L().m(); G().outil('mettre_chaine', nom='Canal Algérie'); x = L().attendre('image et son partis', 60, m); time.sleep(4); photo('5-tele'); k = couche_ecran(); m = L().m(); glisser(True); y = L().attendre('image et son partis', 45, m); time.sleep(5); n = len(G().c); toucher(); c = G().attendre(n, 12); time.sleep(3); r = f.fin(); note('tele', 'La télé s’ouvre, chaîne suivante, arrêt : on ne voit que Nour, toujours debout', 'OK' if x and y and c and not k and propre(r) else 'BUG', dict(chaine=bool(x), suivante=bool(y), parle=bool(c), ecran_couche=k, film=r)); suites2.dz()

def s_croix():
    """La croix, la pastille et le retour tout seul (délais courts pour l'essai : 9 s sans son, 14 s avec le son)."""
    prete(plus={'voile': {'retour_s': 9, 'retour_son_s': 14}}); reference(); w, h = taille(); d = D()
    def tiktok(): reparler(); m = L().m(); G().outil('ouvrir_application', nom='TikTok'); x = L().attendre('TIKTOK devant', 12, m); time.sleep(3.5); return x
    tiktok(); photo('1-logo'); m = L().m(); croix(2400); time.sleep(1.5); a = not voile() and pastille(); sh(f'input tap {int(w - 29 * d)} {int(h * .22 + 23 * d)}'); time.sleep(2); note('croix-longue', 'La croix gardée longtemps : le logo s’enlève aussi', 'OK' if a and voile() and TK in haut() else 'BUG', dict(enleve=a, remis=voile()))
    m = L().m(); croix(90); time.sleep(1.5); photo('2-sans-logo'); k = nour(image()); note('croix-courte', 'Un simple toucher sur la croix : le logo s’enlève, TikTok se voit et joue encore', 'OK' if not voile() and pastille() and k < .45 and TK in haut() and not L().audit(m, 'pause|plus devant') else 'BUG', dict(logo=voile(), pastille=pastille(), ressemble_a_nour=round(k, 2), journal=vn(m)))
    m = L().m(); glisser(True); time.sleep(1.5); toucher(); time.sleep(1.5); toucher(); time.sleep(1.5); a = [x for _, x in L().audit(m, 'TIKTOK')]; note('yeux', 'Sans le logo, TikTok marche normalement (glisser, toucher)', 'OK' if any('suivante' in x for x in a) and sum('toucher centre' in x for x in a) == 2 and TK in haut() and not voile() else 'BUG', a)
    sh(f'input tap {int(w - 29 * d)} {int(h * .22 + 23 * d)}'); time.sleep(2); note('pastille', 'Le petit rond Nour remet le logo', 'OK' if voile() and not pastille() and TK in haut() else 'BUG', dict(logo=voile(), pastille=pastille()))
    croix(90); time.sleep(2); m = L().m(); t = time.time(); x = attendre(voile, 40, .5); note('oubli-video', 'Oublié pendant une vidéo : le logo revient tout seul, le son continue', 'OK' if x and time.time() - t > 8 and TK in haut() and not L().audit(m, 'pause|plus devant') else 'BUG', dict(apres_s=round(time.time() - t), devant=haut(), journal=vn(m), tiktok=[y for _, y in L().audit(m, 'TIKTOK')]))
    croix(90); time.sleep(2); m = L().m(); [(toucher(600, 400), time.sleep(4)) for _ in range(6)]; note('doigt', 'Quelqu’un touche l’écran de temps en temps : le logo ne revient pas', 'OK' if not voile() and TK in haut() else 'BUG', vn(m))
    toucher(); m = L().m(); t = time.time(); x = attendre(lambda: T in haut(), 40, .5); time.sleep(5); note('oubli-pause', 'Oublié, sans son : Nour revient toute seule, sans se mettre à parler', 'OK' if x and not G().vivants() and not voile() else 'BUG', dict(apres_s=round(time.time() - t), devant=haut(), discussions=len(G().vivants()), journal=vn(m)))
    # « Écran normal », gardé 3 secondes
    sh(f'input swipe {int(w - 60 * d)} {int(50 * d)} {int(w - 60 * d)} {int(50 * d)} 3400'); time.sleep(3); a = haut(); [(toucher(500, 700 + 60 * k), time.sleep(3)) for k in range(5)]; b = haut(); m = L().m(); t = time.time(); x = attendre(lambda: T in haut(), 40, .5); note('ecran-normal', '« Écran normal » : le téléphone normal ; oublié, Nour revient', 'OK' if 'launcher' in a and T not in b and x else 'BUG', dict(apres_3_s=a, en_touchant=b, revient_apres_s=round(time.time() - t), journal=vn(m)))
    # bouton rond derrière le logo
    tiktok(); f = Film('rond', 20); accueil(); x = attendre(lambda: T in haut(), 8); time.sleep(3); r = f.fin(); note('rond', 'Bouton rond pendant TikTok derrière le logo : Nour revient, on ne voit rien d’autre', 'OK' if x and propre(r) else 'BUG', dict(devant=haut(), film=r))
    # la croix pendant un appel : en haut à gauche
    reparler(); m = L().m(); G().outil('appeler', nom='Samia', moyen='whatsapp'); G().outil('confirmer_appel'); L().attendre('WHATSAPP connecte', 20, m); time.sleep(4); photo('3-croix-appel'); croix(150, True); time.sleep(1.5); court = voile() and not L().audit(m, 'appel termine'); croix(2400, True); time.sleep(1.5); a = court and not voile() and not L().audit(m, 'appel termine'); photo('4-appel-visible'); toucher(300, 700); time.sleep(1.5); b = not L().audit(m, 'appel termine'); wa('raccroche'); time.sleep(5); note('croix-appel', 'Pendant un appel : un simple toucher sur la croix ne fait rien, gardée 2 secondes elle montre WhatsApp, l’appel continue, Nour revient après', 'OK' if a and b and T in haut() else 'BUG', dict(simple_toucher_sans_effet=court, visible=a, appel_continue=b, devant=haut(), journal=vn(m)))

def s_eteint36():
    """Écran éteint pendant TikTok, la télé ou l'accueil : au prochain appui, Nour est là. L'écran ne se rallume pas tout seul."""
    import suites2; prete(); reference(); eveil = lambda: 'mWakefulness=Awake' in sh('dumpsys power | grep mWakefulness=')
    def cas(nom, titre, prep, verif):
        prep(); time.sleep(4); m = L().m(); ecran(False); time.sleep(1); e = []
        for _ in range(8): e.append(eveil()); time.sleep(1)
        v = verif(m); n = len(G().c); ecran(True); time.sleep(.7); i1 = image(); time.sleep(2.5); i2 = image(); photo(nom); note(nom, titre, 'OK' if not any(e) and v and T in haut() and nour(i1) > .45 and nour(i2) > .45 else 'BUG', dict(rallume_tout_seul=any(e), arrete=bool(v), devant=haut(), ressemble=[round(nour(i1), 2), round(nour(i2), 2)], journal=vn(m), discussions=len(G().c) - n)); v = G().vivant(); v and G().fermer(1000, ''); time.sleep(2)
    def tk(): reparler(); G().outil('ouvrir_application', nom='TikTok'); time.sleep(5)
    cas('eteint-tiktok', 'TikTok, bouton du côté : TikTok s’arrête, un autre appui : Nour', tk, lambda m: L().audit(m, 'plus devant|pause'))
    cas('eteint-accueil', 'Téléphone laissé sur son écran normal, il s’éteint : Nour au prochain appui', accueil, lambda m: True)
    cas('eteint-yeux', 'Logo enlevé avec la croix, puis écran éteint : Nour au prochain appui', lambda: (tk(), croix(90)), lambda m: L().audit(m, 'plus devant|pause'))
    suites2.dz(attente=1000, play=1000); cas('eteint-tele', 'La télé, bouton du côté : elle s’arrête, un autre appui : Nour', lambda: (reparler(), G().outil('mettre_chaine', nom='Canal Algérie'), L().attendre('image et son partis', 40), time.sleep(5)), lambda m: L().audit(m, 'lecteur ferme|plus devant|pause')); suites2.dz()
    cas('eteint-nour', 'Nour déjà devant : rien ne change', lambda: ouvrir(T), lambda m: True)
    # un appel n'est pas coupé quand l'écran s'éteint
    ouvrir(T); time.sleep(2); adb('emu', 'gsm', 'call', N1); attends_sonne(); time.sleep(2.5); toucher(); attendre(lambda: tel() == 'en appel', 9); time.sleep(4); ecran(False); time.sleep(4); a = tel(); ecran(True); time.sleep(3); v = voile(); toucher(300, 1500); z = attendre(lambda: tel() == 'libre', 9); note('eteint-appel', 'Écran éteint pendant un appel : l’appel continue, puis toucher raccroche', 'OK' if a == 'en appel' and v and z else 'BUG', dict(pendant=a, logo=v, raccroche=bool(z))); adb('emu', 'gsm', 'cancel', N1); raccrocher(); time.sleep(4)
    # un appel qui arrive allume quand même l'écran après ce retour
    tk(); ecran(False); time.sleep(4); a = eveil(); adb('emu', 'gsm', 'call', N1); s = attends_sonne(); b = attendre(eveil, 8); time.sleep(3); photo('eteint-sonne'); v = voile(); toucher(); d = attendre(lambda: tel() == 'en appel', 9); time.sleep(4); toucher(300, 1500); z = attendre(lambda: tel() == 'libre', 9); note('eteint-sonne', 'Après ce retour, un appel arrive : l’écran s’allume, toucher décroche, toucher raccroche', 'OK' if not a and s and b and v and d and z else 'BUG', dict(eteint_avant=not a, sonne=bool(s), allume=bool(b), logo=v, decroche=bool(d), raccroche=bool(z))); adb('emu', 'gsm', 'cancel', N1); raccrocher(); time.sleep(4)
    # un rappel allume quand même l'écran après ce retour
    r, t = rappel_prefs(T, 110); poser(T, [r]); reparler(); G().outil('ouvrir_application', nom='TikTok'); time.sleep(5); ecran(False); time.sleep(3); a = eveil(); m = L().m(); x = L().attendre(r'VOIX \[\w+\] .*cachets', 150, m); time.sleep(1); note('eteint-rappel', 'Après ce retour, un rappel allume l’écran et sonne', 'OK' if not a and x and eveil() and T in haut() else 'BUG', dict(eteint_avant=not a, sonne=bool(x), allume=eveil(), devant=haut()))

def s_joue():
    """La joue contre l'écran ne raccroche pas ; un vrai doigt, si."""
    prox = lambda v: adb('emu', 'sensor', 'set', 'proximity', str(v)); r = {}
    def appel(): ouvrir(T); time.sleep(2); adb('emu', 'gsm', 'call', N1); attends_sonne(); time.sleep(2.5); toucher(); attendre(lambda: tel() == 'en appel', 9); time.sleep(5)
    prete(plus={'voile': {'oreille': True}}); prox(1); m = L().m()      # ce téléphone d'essai n'a pas d'écouteur du haut : on fait comme si
    appel(); prox(0); time.sleep(1.2); toucher(300, 1500); time.sleep(2.5); r['a_l_oreille'] = tel(); prox(1); toucher(300, 1500); time.sleep(2.5); r['juste_apres_l_oreille'] = tel(); time.sleep(1); a = tel(); toucher(300, 1500); z = attendre(lambda: tel() == 'libre', 9); note('joue', 'Téléphone à l’oreille : les touchers de la joue ne raccrochent pas ; loin de l’oreille, un toucher raccroche', 'OK' if set(r.values()) == {'en appel'} and a == 'en appel' and z else 'BUG', dict(**r, avant_le_vrai_toucher=a, raccroche=bool(z), journal=vn(m))); adb('emu', 'gsm', 'cancel', N1); raccrocher(); time.sleep(4)
    prete(); appel(); prox(0); time.sleep(1.2); toucher(300, 1500); z = attendre(lambda: tel() == 'libre', 9); prox(1); note('joue-haut-parleur', 'Haut-parleur : une main près du téléphone n’empêche pas de raccrocher', 'OK' if z else 'BUG', tel()); adb('emu', 'gsm', 'cancel', N1); raccrocher()

def s_android36():
    """Les fenêtres d'Android : la bulle « plein écran » de la première fois, le menu Éteindre, les pages, le bouton rond pendant un appel."""
    neuf(T, cle=True); contacts(); sh('settings delete secure immersive_mode_confirmations'); time.sleep(1); f = Film('bulle', 30); bu = lambda: 'ImmersiveModeConfirmation' in sh('dumpsys window windows'); m = L().m(); ouvrir(T); x = attendre(bu, 12, .3); y = attendre(lambda: not bu(), 20, .3); time.sleep(1); reg = sh('settings get secure immersive_mode_confirmations').strip(); sh('pkill -2 screenrecord'); time.sleep(2); adb('pull', '/sdcard/f.mp4', f'{OUT}/{SUITE}-bulle.mp4'); note('bulle', 'La bulle « plein écran » d’Android (la première fois) se ferme toute seule', 'INFO' if not x else 'OK' if y and reg == 'confirmed' else 'BUG', dict(vue=bool(x), partie=bool(y), reglage=reg, journal=vn(m))); sh('settings put secure immersive_mode_confirmations confirmed')
    time.sleep(3); reference()
    def tiktok(): reparler(); m = L().m(); G().outil('ouvrir_application', nom='TikTok'); x = L().attendre('TIKTOK devant', 12, m); time.sleep(3.5); return x
    tiktok(); f = Film('assistant', 30); m = L().m(); sh('settings put global power_button_long_press 5'); time.sleep(1); sh('input keyevent --longpress POWER'); time.sleep(5); photo('1-assistant'); a = voile(); w = re.findall(r'com\.google\.android\.googlequicksearchbox', sh('dumpsys window windows | grep -E "Window #|mCurrentFocus"')); n = len(G().c); toucher(); c = G().attendre(n, 12); time.sleep(3); r = f.fin(); note('assistant', 'Appui long sur le bouton du côté : l’assistant Google reste derrière le logo, un toucher ramène Nour', 'OK' if a and c and propre(r) else 'BUG', dict(logo=a, assistant_ouvert=bool(w), nour_repond=bool(c), devant=haut(), film=r, journal=vn(m)))
    sh('settings put global power_button_long_press 1'); time.sleep(1); tiktok(); m = L().m(); sh('input keyevent --longpress POWER'); x = L().attendre('menu .teindre', 6, m); time.sleep(1.5); photo('2-menu'); a = voile(); w = 'globalactions' in sh('dumpsys window windows').lower(); sh('input keyevent BACK'); z = attendre(voile, 8, .3); time.sleep(1); photo('3-apres-menu'); note('menu', 'Appui long sur le bouton du côté : le menu Éteindre se voit, puis le logo revient', 'OK' if x and not a and z else 'BUG' if w or x else 'INFO', dict(vu=bool(x), logo_pendant=a, logo_apres=bool(z), menu_ouvert=w, devant=haut(), journal=vn(m)))
    if TK not in haut() or not voile(): tiktok()
    m = L().m(); sh('am start -n com.android.settings/.Settings'); time.sleep(6.5); a = voile(); photo('4-reglages'); sh('input keyevent BACK'); time.sleep(.5); x = L().attendre('TIKTOK devant', 6, m); z = attendre(voile, 6, .3); time.sleep(1); note('video-revenue', 'Une autre application passe devant TikTok puis s’en va : le logo revient avec la vidéo', 'OK' if not a and x and z else 'BUG', dict(logo_pendant=a, logo_apres=bool(z), devant=haut(), journal=vn(m)))
    if TK not in haut() or not voile(): tiktok()
    f = Film('pages', 20); sh('input keyevent APP_SWITCH'); x = attendre(lambda: T in haut(), 9); time.sleep(2.5); r = f.fin(); note('pages', 'Bouton des pages pendant TikTok derrière le logo : Nour revient, on ne voit rien d’autre', 'OK' if x and propre(r) else 'BUG', dict(devant=haut(), film=r))
    reparler(); m = L().m(); G().outil('appeler', nom='Samia', moyen='whatsapp'); G().outil('confirmer_appel'); L().attendre('WHATSAPP connecte', 20, m); time.sleep(4); f = Film('rond-appel', 30); accueil(); time.sleep(4); a = voile() and not L().audit(m, 'appel termine'); photo('3-rond-appel'); toucher(300, 1500); z = L().attendre('appel termine', 10, m); time.sleep(5); r = f.fin(); note('rond-appel', 'Bouton rond pendant un appel WhatsApp : l’appel continue derrière le logo, toucher raccroche', 'OK' if a and z and propre(r) and T in haut() else 'BUG', dict(continue_=bool(a), raccroche=bool(z), devant=haut(), film=r, whatsapp=[x for _, x in L().audit(m, 'WHATSAPP')][-4:])); wa('raccroche')

def s_echecs():
    """Quand ça ne s'ouvre pas : jamais bloquée derrière l'image, Nour revient et le dit."""
    prete(); reference(); reparler(); wa('sansbouton'); f = Film('echec', 40); m = L().m(); t = time.time(); G().outil('appeler', nom='Samia', moyen='whatsapp'); G().outil('confirmer_appel'); time.sleep(4); a = haut(); x = attendre(lambda: T in haut(), 30, .4); d = round(time.time() - t); time.sleep(4); r = f.fin(); note('wa-sans-bouton', 'WhatsApp sans bouton d’appel : Nour revient et le dit', 'OK' if 'whatsapp' in a and x and any('pas parti' in v for v in L().voix(m)) and propre(r) else 'BUG', dict(pendant=a, revient_apres_s=d, voix=L().voix(m), film=r)); time.sleep(2)
    reparler(); m = L().m(); G().outil('appeler', nom='Samia', moyen='whatsapp'); G().outil('confirmer_appel'); attendre(lambda: 'whatsapp' in haut(), 10); time.sleep(1); toucher(); time.sleep(1.5); a = haut(); time.sleep(2.5); toucher(); x = attendre(lambda: T in haut(), 8); time.sleep(3); note('annuler', 'Toucher pendant que ça cherche : le premier toucher ne compte pas, un autre après 3 secondes annule', 'OK' if 'whatsapp' in a and x and any('annul' in v for v in L().voix(m)) else 'BUG', dict(apres_le_premier=a, devant=haut(), voix=L().voix(m))); wa('normal'); time.sleep(2)
    sh(f'pm disable-user --user 0 {TK}'); time.sleep(2); c = reparler(); r = G().outil('ouvrir_application', nom='TikTok'); time.sleep(3); note('pas-installe', 'TikTok absent : elle le dit, rien ne se bloque', 'OK' if r and 'pas installé' in r and T in haut() and not voile() else 'BUG', r); sh(f'pm enable {TK}')

def s_vivant36():
    """Le vrai dessin de la carte graphique (imposé, petit) : même image dans l'écran de Nour et devant les autres applications."""
    from suites7 import mesures, erreurs
    m = L().m(); prete(plus={'logo': {'mode': 200}}); time.sleep(9); photo('1-lever'); reference(); time.sleep(10); photo('2-message'); time.sleep(4); photo('3-message'); b = bouge(); note('dessin36', 'Le décor vivant se dessine et bouge', 'OK' if mesures(m) and not erreurs(m) and b > .3 else 'BUG', dict(bouge=b, journal=mesures(m)[-6:]))
    c = reparler(); time.sleep(1); f = Film('ouverture', 30); G().outil('ouvrir_application', nom='TikTok'); time.sleep(6); toucher(); time.sleep(5); r = f.fin(.35); note('film36', 'Avec le vrai dessin : TikTok s’ouvre puis Nour revient, on ne voit que Nour', 'OK' if propre(r) else 'BUG', r)
    c = reparler(); G().outil('ouvrir_application', nom='TikTok'); time.sleep(5); photo('4-tiktok'); k = nour(image()); note('devant36', 'Devant TikTok : la même image vivante', 'OK' if voile() and k > .45 and not erreurs(m) else 'BUG', dict(ressemble=round(k, 2), journal=mesures(m)[-3:])); toucher(); time.sleep(5); photo('5-retour')
    for k in range(8): reparler(); G().outil('ouvrir_application', nom='TikTok'); time.sleep(2.5); toucher(); time.sleep(1.5)
    time.sleep(4); note('huit-allers', 'Huit allers-retours : toujours un seul fil de dessin, aucune erreur', 'OK' if sh(f'ps -T -p {pid(T)} | grep -c logoVivant').strip() == '1' and not erreurs(m) and bouge() > .02 else 'BUG', dict(fils=sh(f'ps -T -p {pid(T)} | grep -c logoVivant').strip(), journal=mesures(m)[-3:])); note('memoire36', 'Mémoire', 'INFO', str(memoire(T)))
    ecran(False); time.sleep(4); ecran(True); time.sleep(4); photo('6-rallume'); note('rallume36', 'Écran rallumé : le décor revient', 'OK' if bouge() > .02 and not erreurs(m) else 'BUG', mesures(m)[-2:])
