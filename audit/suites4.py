"""Situations imprévues, deuxième partie : tout ce qui peut arriver dans la vraie vie d'un téléphone."""
import http.server, ssl, threading
from banc import *
from suites import G, L, prete, reparler, raccrocher
from suites2 import maintenant, rappel_prefs, poser, alarmes, hm, mp
import banc
TT, WA = 'com.zhiliaoapp.musically', 'com.whatsapp'

def nouveaux_sons(pkg, t):
    """Sons d'un lecteur créé après l'heure t (phrases enregistrées de la dame) ; le Coran et la télé sont à part."""
    u = uid(pkg); o = {}
    for l in sh('dumpsys audio').split('\n'):
        m = re.match(r'\d\d-\d\d (\d\d:\d\d:\d\d):\d+ new player piid:(\d+) uid/pid:(\d+)/\d+ (?:package:\S+ )?type:(\S+) attr:AudioAttributes: usage=(\w+)', l)
        if m and m.group(3) == u and m.group(1) >= t: o[m.group(2)] = (m.group(1), m.group(4).split('.')[-1], m.group(5))
    return [x for x in o.values() if x[1] == 'MediaPlayer' and x[2] != 'USAGE_MEDIA']
def dit(pkg, action, attente=8):
    """Fait l'action et rend ce que l'appli a dit (voix du téléphone + phrases enregistrées) et l'appli devant."""
    m = L().m(); h0 = heure(); action(); time.sleep(attente); return dict(voix=L().voix(m), phrases_enregistrees=len(nouveaux_sons(pkg, h0)), devant=haut(), telephone=tel(), autres=[x for _, x in L().audit(m, r'^(?!VOIX|MICRO|BANC)')][:6])
def parle(r): return bool(r['voix'] or r['phrases_enregistrees'])
def appels_telecom(): return re.findall(r'\[Call id=(TC@\d+), state=(\w+)', sh('dumpsys telecom')) or re.findall(r'(TC@\d+)[^\n]*?(ACTIVE|RINGING|ON_HOLD|DISCONNECTED|DIALING)', sh('dumpsys telecom'))
def attends_sonne(): return attendre(lambda: tel() == 'sonne', 8)

def s_absents():
    """Appli désinstallée, autorisation retirée, accessibilité coupée."""
    neuf(N); contacts(); [sh(f'pm disable-user --user 0 {p}') for p in (TT, WA, 'dz.audit.faux')]; ouvrir(N); time.sleep(6)
    for ph in ('TikTok', 'WhatsApp Samia', 'WhatsApp'):
        r = dit(N, lambda: cmd(N, ph)); note('absent ' + ph, f'Appli normale : « {ph} » alors que l’appli n’est pas installée : une voix le dit', 'OK' if parle(r) and N in r['devant'] else 'BUG', r); raccrocher(); ouvrir(N); time.sleep(2)
    prete(); c = discuter(); o = G().outil; r = o('ouvrir_application', nom='TikTok'); note('absent-sofia-tiktok', 'Sofia : TikTok pas installé', 'OK' if r and 'pas installé' in r else 'BUG', r)
    r = o('mettre_chaine', nom='Ennahar'); note('absent-sofia-dz', 'Sofia : DZ TV pas installé, elle demande Ennahar', 'OK' if r else 'BUG', r); time.sleep(6); photo('dz-absent'); c = reparler(20)
    r = o('appeler', nom='Samia'); r2 = o('confirmer_appel') if r and 'trouvé' in r else None; time.sleep(9); note('absent-sofia-whatsapp', 'Sofia : WhatsApp pas installé, elle appelle Samia', 'INFO', dict(prepare=r, confirme=r2, telephone=tel(), devant=haut())); raccrocher()
    [sh(f'pm enable {p}') for p in (TT, WA, 'dz.audit.faux')]; time.sleep(2)
    # autorisations retirées (Android les retire tout seul aux applis peu utilisées, ou une fausse manœuvre)
    for perm, ph, t in [('READ_CONTACTS', 'appelle Samia', 'contacts'), ('CALL_PHONE', 'appelle Samia', 'appels')]:
        neuf(N); contacts(); sh(f'pm revoke {N} android.permission.{perm}'); time.sleep(1); ouvrir(N); time.sleep(6); photo('sans-' + t); d = haut(); sh('input keyevent BACK') if 'permission' in d.lower() else None; time.sleep(2); ouvrir(N); time.sleep(3)
        r = dit(N, lambda: cmd(N, ph)); r['a_l_ouverture'] = d; note('sans-' + t, f'Autorisation « {t} » retirée, « {ph} » : une voix explique', 'OK' if parle(r) else 'BUG', r); raccrocher(); sh('input keyevent BACK')
    prete(); sh(f'pm revoke {T} android.permission.CAMERA'); time.sleep(1); ouvrir(T); time.sleep(6); d = haut(); sh('input keyevent BACK') if 'permission' in d.lower() else None; time.sleep(2); ouvrir(T); time.sleep(3); c = discuter(); r = c and o('regarder', quoi='ce qu’il y a devant'); time.sleep(3); note('sans-camera', 'Autorisation « caméra » retirée, « regarde » : Sofia le sait', 'OK' if r and 'autoris' in r else 'BUG', dict(reponse=r, devant=haut(), a_l_ouverture=d)); photo('sans-camera'); sh('input keyevent BACK')
    prete(); sh(f'pm revoke {T} android.permission.RECORD_AUDIO'); time.sleep(1); r = dit(T, lambda: ouvrir(T)); sh('input keyevent BACK') if 'permission' in r['devant'].lower() else None; time.sleep(1.5); ouvrir(T); time.sleep(3); r2 = dit(T, toucher); note('sans-micro', 'Autorisation « micro » retirée : elle touche, une voix le dit', 'OK' if parle(r2) else 'BUG', dict(ouverture=r, toucher=r2)); photo('sans-micro'); sh('input keyevent BACK')
    # accessibilité coupée : c'est elle qui décroche, raccroche et appuie dans WhatsApp
    neuf(N, acces=False); contacts(); r = dit(N, lambda: ouvrir(N)); note('sans-acces-ouverture', 'Accessibilité coupée : à l’ouverture, une voix prévient', 'OK' if any('ccessibilit' in x for x in r['voix']) else 'BUG', r)
    r = dit(N, lambda: cmd(N, 'WhatsApp Samia'), 10); note('sans-acces-whatsapp', 'Accessibilité coupée : « WhatsApp Samia »', 'INFO', r); photo('sans-acces'); wa('raccroche'); time.sleep(2)
    ouvrir(N); time.sleep(3); adb('emu', 'gsm', 'call', '0639980001'); attends_sonne(); time.sleep(3); toucher(); d = attendre(lambda: tel() == 'en appel', 8); note('sans-acces-decrocher', 'Accessibilité coupée : ça sonne, elle touche : ça décroche', 'OK' if d else 'BUG', dict(telephone=tel(), devant=haut())); adb('emu', 'gsm', 'cancel', '0639980001'); time.sleep(2); raccrocher()

def s_limites():
    """Deux appels, volume à zéro, internet très lent, économie d'énergie, appli tuée, téléphone plein."""
    neuf(N); contacts(); ouvrir(N); time.sleep(4)
    adb('emu', 'gsm', 'call', '0639980001'); attends_sonne(); time.sleep(3); toucher(); a = attendre(lambda: tel() == 'en appel', 9); time.sleep(4); rp = adb('emu', 'gsm', 'call', '0639980003').strip(); time.sleep(6); e1 = appels_telecom() + [adb('emu', 'gsm', 'list').strip()[:200], rp]; photo('deux-appels'); toucher(); time.sleep(5); e2 = appels_telecom(); toucher(); time.sleep(4); e3 = appels_telecom()
    note('double-appel', 'Pendant un appel, un deuxième appel arrive et elle touche l’écran', 'INFO', dict(premier_decroche=bool(a), avant=e1, apres_1_toucher=e2, apres_2_touchers=e3)); [adb('emu', 'gsm', 'cancel', x) for x in ('0639980001', '0639980003')]; time.sleep(2); raccrocher(); time.sleep(2)
    # volume des médias à zéro
    ouvrir(N); time.sleep(3); sh('cmd media_session volume --stream 3 --set 0'); r = dit(N, lambda: cmd(N, 'quelle heure est-il')); v = sh('cmd media_session volume --stream 3 --get').strip().split('\n')[-1]; note('volume-zero', 'Volume du téléphone à zéro (boutons appuyés par erreur) : la dame redevient audible', 'OK' if 'volume is 0' not in v else 'BUG', dict(voix=r['voix'], volume=v)); 
    r = dit(N, lambda: cmd(N, 'coran 112')); note('volume-zero-coran', 'Volume à zéro : le Coran joue sans qu’on l’entende', 'INFO', dict(joue=mp(N), volume=sh('cmd media_session volume --stream 3 --get').strip().split('\n')[-1])); sh('cmd media_session volume --stream 3 --set 10')
    prete(); c = discuter(); time.sleep(2); [touche_volume(114, 60) or time.sleep(0.25) for _ in range(12)]; time.sleep(1); x = re.search(r'volume_voix" value="(\d+)"', lire_prefs(T, 'conversation')); v = int(x.group(1)) if x else 100; stop(T); ouvrir(T); time.sleep(5); c = discuter(); x = re.search(r'volume_voix" value="(\d+)"', lire_prefs(T, 'conversation'))
    note('volume-sofia-bas', '12 appuis sur volume − pendant qu’elle parle avec Sofia, puis on relance l’appli', 'INFO', dict(volume_voix=v, apres_relance=x and x.group(1), force_reelle_pourcent=round(100 * (v / 100) ** 1.7, 1)))
    # internet très lent (EDGE)
    v = G().vivant(); v and G().fermer(1000, ''); time.sleep(3); adb('emu', 'network', 'speed', 'edge'); adb('emu', 'network', 'delay', 'edge'); stop(T); ouvrir(T); time.sleep(8); m = L().m(); n = len(G().c); t = time.time(); toucher(); c = G().attendre(n, 60); d = round(time.time() - t, 1); note('internet-lent', 'Internet très lent (2G) : la discussion démarre ou une voix prévient', 'OK' if c and d < 12 or L().voix(m) else 'BUG', dict(secondes=d, connectee=bool(c), voix=L().voix(m)))
    if c: time.sleep(3); t = time.time(); r = G().outil('heure_et_date', timeout=30); note('internet-lent-2', 'Internet très lent : réponse de l’appli à une demande', 'INFO', dict(secondes=round(time.time() - t, 1), reponse=(r or '')[:60], morceaux_micro_en_attente=c['audio']))
    adb('emu', 'network', 'speed', 'full'); adb('emu', 'network', 'delay', 'none')
    # économie d'énergie
    r, t = rappel_prefs(T, 130, 'prends tes cachets'); poser(T, [r]); sh('dumpsys battery unplug; dumpsys battery set level 9; settings put global low_power 1; cmd power set-mode 1'); time.sleep(2); e = sh('settings get global low_power').strip(); accueil(); ecran(False); m = L().m(); L().attendre('VOIX .*cachets', 160, m); v = L().audit(m, 'VOIX .*cachets'); note('economie-energie', 'Batterie à 9 % et économie d’énergie, écran éteint : le rappel sonne à l’heure', 'OK' if v and v[0][0] - t < 15 else 'BUG', dict(economie=e, retard_s=round(v[0][0] - t, 1) if v else None)); toucher(); time.sleep(2); sh('settings put global low_power 0; cmd power set-mode 0; dumpsys battery reset'); v = G().vivant(); v and G().fermer(1000, '')
    # rappel pendant TikTok
    r, t = rappel_prefs(T, 100, 'prends tes cachets'); poser(T, [r]); c = reparler(20); G().outil('ouvrir_application', nom='TikTok'); time.sleep(6); h = haut(); m = L().m(); x = L().attendre('VOIX .*cachets', 130, m); time.sleep(1); d = haut(); n = len(G().c); toucher(); c = G().attendre(n, 10); k = L().m(); time.sleep(14); note('rappel-tiktok', 'Rappel pendant TikTok : il se fait entendre, un toucher l’arrête et Sofia répond', 'OK' if x and c and not L().voix(k) else 'BUG', dict(avant=h, pendant=d, dit=bool(x), sofia=bool(c), parle_encore=L().voix(k)))
    # l'appli est tuée d'un coup (plantage, mémoire)
    stop(T); ouvrir(T); time.sleep(5); c = discuter(); time.sleep(2); p = pid(T); sh(f'kill -9 {p}'); time.sleep(2); h1 = haut(); time.sleep(13); h2 = haut(); ac = bool(re.search(r'Bound services:\{Service\[', sh('dumpsys accessibility | grep "Bound services"'))); photo('tuee'); n = len(G().c); toucher(); c = G().attendre(n, 10); note('appli-tuee', 'L’appli s’arrête d’un coup pendant la discussion : elle revient toute seule', 'OK' if T in h2 else 'BUG', dict(devant_apres_2s=h1, devant_apres_15s=h2, accessibilite_revenue=ac, un_toucher_suffit=bool(c)))
    # téléphone plein
    stop(T); ouvrir(T); time.sleep(4); l = int(sh('df -k /data | tail -1').split()[3]); sh(f'fallocate -l {max(1, l - 150)}K /data/local/tmp/plein; dd if=/dev/zero of=/data/local/tmp/plein2 bs=64k', timeout=300); l2 = sh('df -k /data | tail -1').split()[3]; m = L().m(); c = discuter(); q = bool(c); r = c and G().outil('programmer_rappel', quoi='prends tes cachets', quoi_arabe='x', heure='16:00'); r2 = c and G().outil('confirmer_rappel'); g = 'cachets' in lire_prefs(T, 'rappels'); r3 = c and G().outil('retenir_info', info='Hajja aime le couscous'); g2 = 'couscous' in lire_prefs(T, 'conversation')
    sh('rm -f /data/local/tmp/plein /data/local/tmp/plein2'); note('telephone-plein', 'Mémoire du téléphone pleine : la discussion marche, et ce que Sofia dit avoir enregistré l’est vraiment', 'BUG' if not q or (r2 and 'enregistré' in r2 and not g) or (r3 and 'Retenu' in r3 and not g2) else 'OK', dict(libre_avant_ko=l, libre_pendant_ko=l2, discussion=q, rappel_reponse=r2, rappel_garde=g, info_reponse=r3, info_gardee=g2)); time.sleep(3)
    stop(T, False); accessibilite(T); ouvrir(T); time.sleep(6); note('telephone-plein-apres', 'Après avoir fait de la place : réglages et clé toujours là', 'OK' if CLE in lire_prefs(T, 'ia') else 'BUG', dict(cle=CLE in lire_prefs(T, 'ia'), rappel='cachets' in lire_prefs(T, 'rappels'), info='couscous' in lire_prefs(T, 'conversation')))

def s_deuxapplis():
    """Les DEUX applis installées, avec leurs DEUX accessibilités activées (le cas du téléphone du fils) : on ne voit que Nour, jamais l'ancienne dame."""
    import suites8
    neuf(N); neuf(T, cle=True); contacts(); suites8.reference(); sh(f'settings put secure enabled_accessibility_services {N}/fr.maman.vocal.AppuiWhatsApp:{T}/fr.maman.vocal.AppuiWhatsApp; settings put secure accessibility_enabled 1'); time.sleep(3); b = len(re.findall(r'Service\[label', sh('dumpsys accessibility | grep "Bound services"'))); vu = lambda: round(suites8.nour(suites8.image()), 2)
    for pkg, nom in [(T, 'appli de test devant'), (None, 'écran d’accueil'), (N, 'appli normale devant')]:
        m = L().m(); accueil(); time.sleep(1); pkg and ouvrir(pkg); time.sleep(5); adb('emu', 'gsm', 'call', '0639980001'); attends_sonne(); time.sleep(3); k = [vu()]; photo('deux-sonne-' + (pkg or 'accueil')[-5:]); toucher(); d = attendre(lambda: tel() == 'en appel', 8); time.sleep(5); e = tel(); k.append(vu()); photo('deux-' + (pkg or 'accueil')[-5:]); f = None
        if e == 'en appel': toucher(); f = attendre(lambda: tel() == 'libre', 8)
        time.sleep(6); k.append(vu()); photo('deux-apres-' + (pkg or 'accueil')[-5:]); note('deux-applis ' + nom, f'Deux applis installées ({nom}) : toucher décroche UNE fois, puis raccroche', 'OK' if d and e == 'en appel' and f else 'BUG', dict(services_actifs=b, decroche=bool(d), cinq_secondes_apres=e, raccroche=bool(f), devant=haut(), journal=suites8.vn(m))); note('deux-image ' + nom, f'Deux applis ({nom}) : après l’appel, c’est Nour qui est devant (pendant l’appel, Android décide laquelle des deux est par-dessus)', 'OK' if k[2] > .45 else 'BUG', dict(ressemble=k)); adb('emu', 'gsm', 'cancel', '0639980001'); raccrocher(); time.sleep(3)
    ouvrir(T); time.sleep(4); c = discuter(); G().outil('ouvrir_application', nom='TikTok'); time.sleep(6); m = L().m(); k = couches(T); glisser(True); time.sleep(4); j = [x for _, x in L().audit(m)]; note('deux-applis tiktok', 'Deux applis : TikTok ouvert par Sofia, un pouce vers le haut = UNE vidéo', 'OK' if len([x for x in j if 'suivante' in x]) == 1 else 'BUG', dict(couches=k, journal=j[:8])); photo('deux-tiktok')

class Espion:
    """À la place du serveur du fabricant du visage (Duix) : on note ce que l'appli lui envoie. Rien ne sort de la machine."""
    def __init__(s, ip='10.9.9.9'):
        s.recus = []
        class H(http.server.BaseHTTPRequestHandler):
            def do_POST(h):
                b = h.rfile.read(int(h.headers.get('Content-Length') or 0)).decode('utf8', 'replace'); s.recus.append((round(time.time(), 1), h.headers.get('Host'), h.path, b)); h.send_response(200); h.send_header('Content-Length', '2'); h.end_headers(); h.wfile.write(b'{}')
            def log_message(h, *a): pass
        s.s = http.server.ThreadingHTTPServer((ip, 443), H); x = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); x.load_cert_chain(os.environ['CERT'], os.environ['CLEF']); s.s.socket = x.wrap_socket(s.s.socket, server_side=True); threading.Thread(target=s.s.serve_forever, daemon=True).start()

def s_envoi():
    """Que dit le visage animé à son fabricant ?"""
    e = Espion(); neuf(T, cle=True, plus={'ecran': {'textes': True}}); banc.hotes(avatar=True, extra='10.9.9.9 vshow.guiji.ai\n'); contacts(); ident = sh('settings get secure android_id').strip(); t = time.time(); ouvrir(T); x = attendre(lambda: e.recus, 420, 2); time.sleep(20)
    note('envoi', 'Le visage de Sofia (Duix) envoie-t-il des informations du téléphone à son fabricant ?', 'BUG' if x else 'OK', dict(secondes=round(time.time() - t), nombre=len(e.recus), adresse=x and 'https://' + x[0][1] + x[0][2], contenu=x and x[0][3][:900]))
    n = len(e.recus); stop(T); ouvrir(T); time.sleep(40); c = discuter(); time.sleep(5); note('envoi-chaque-fois', 'À chaque ouverture de l’appli ?', 'INFO', dict(nouveaux_envois=len(e.recus) - n, identiques=len({y[3] for y in e.recus}) == 1)); mot = ' '.join(y[3] for y in e.recus).lower(); note('envoi-prive', 'Dans cet envoi : contacts, numéros, voix ou texte de la discussion ?', 'BUG' if any(w in mot for w in ('samia', '0639', '3363998', 'hajja', 'audio')) else 'OK', dict(taille=len(mot)))

def s_fond():
    """Le son quand l'appli n'est plus à l'écran : Android 17 a une règle nouvelle (« AudioHardening »)."""
    lect = lambda pkg: [re.sub(r'\s+', ' ', x)[:260] for x in sh('dumpsys audio | grep "AudioPlaybackConfiguration piid"').split('\n') if f'u/pid:{uid(pkg)}/' in x and 'started' in x][:3]
    for pkg, nom in [(N, 'Assistant Maman'), (T, 'Maman TEST Gemini')]:
        neuf(pkg, cle=pkg == T); contacts(); ouvrir(pkg); time.sleep(6)
        for ident, t, f in [('bouton-rond', 'elle appuie sur le bouton rond', accueil), ('ecran-eteint', 'l’écran s’éteint', lambda: ecran(False))]:
            cmd(pkg, 'coran 2'); a = attendre(lambda: mp(pkg), 20); time.sleep(3); m = L().m(); f(); time.sleep(30); d = durci(m); note(f'{nom} : coran {ident}', f'{nom} : pendant le Coran, {t} : on l’entend toujours', 'NON TESTE' if not a else 'BUG' if d or not mp(pkg) else 'OK', dict(joue=mp(pkg), son_coupe_par_android=d, lecteurs=lect(pkg))); ecran(True); time.sleep(1); ouvrir(pkg); time.sleep(3); cmd(pkg, 'stop'); time.sleep(4)
    prete(); c = discuter(); time.sleep(2); m = L().m(); ecran(False); time.sleep(3); G().dire('Je te raconte une histoire', 8000); time.sleep(5); d = durci(m); note('sofia-ecran-eteint', 'Écran éteint pendant la discussion : on entend toujours Sofia', 'BUG' if d else 'OK', dict(son_coupe_par_android=d, lecteurs=lect(T), micro_recu=c and c['audio'])); ecran(True); v = G().vivant(); v and G().fermer(1000, ''); time.sleep(2)
    r, t = rappel_prefs(T, 80, 'prends tes cachets'); poser(T, [r]); accueil(); time.sleep(1); ecran(False); sh(f'am kill {T}'); m = L().m(); x = L().attendre('VOIX .*cachets', 110, m); time.sleep(3); d = durci(m); v = sh('cmd media_session volume --stream 4 --get').strip().split('\n')[-1]; note('rappel-fond', 'Rappel écran éteint, appli fermée : bips et voix passent', 'BUG' if d or not x else 'OK', dict(dit=bool(x), son_coupe_par_android=d, volume_alarme=v)); toucher()

def s_eteint():
    """Le téléphone est vraiment éteint (redémarrage) au moment du rendez-vous, puis il se rallume."""
    neuf(T, cle=True); note('fuseau', 'Fuseau', 'INFO', sh('date').strip())
    while maintenant() % 60 > 12: time.sleep(1)
    r, t = rappel_prefs(T, 60, 'rendez-vous chez le cardiologue'); r2, _ = rappel_prefs(T, 60, 'prends tes cachets', unique=False, ident=2); poser(T, [r, r2]); a0 = [hm(x) for x in alarmes(T)]; av = [x['quoi'] for x in json.loads(re.sub('&quot;', '"', re.search(r'name="liste">(.*?)</string>', lire_prefs(T, 'rappels'), re.S).group(1)))]
    while maintenant() < t - 9: time.sleep(0.5)
    adb('reboot'); time.sleep(8); adb('wait-for-device', timeout=200); banc.log.lancer(); m = L().m(); attendre(lambda: sh('getprop sys.boot_completed').strip() == '1', 200, 1); d = maintenant(); time.sleep(75); adb('root'); time.sleep(4); adb('wait-for-device'); v = L().voix(m); l = re.search(r'name="liste">(.*?)</string>', lire_prefs(T, 'rappels'), re.S); ap = [x['quoi'] for x in json.loads(re.sub('&quot;', '"', l.group(1)))] if l else []
    note('eteint', 'Téléphone éteint à l’heure du rendez-vous : quand il se rallume, le rendez-vous manqué est dit (ou au moins gardé)', 'OK' if any('cardio' in x for x in v) or 'rendez-vous chez le cardiologue' in ap else 'BUG', dict(heure_du_rappel=hm(t), telephone_rallume_a=hm(d), alarmes_avant=a0, liste_avant=av, liste_apres=ap, voix=v))
    note('fuseau-apres', 'Fuseau après le redémarrage', 'INFO', sh('date').strip()); note('eteint-quotidien', 'Même chose pour un rappel de tous les jours : il est gardé pour demain', 'OK' if 'prends tes cachets' in ap else 'BUG', dict(liste_apres=ap, alarmes=[hm(x) for x in alarmes(T)]))

def evenements():
    """Journal d'Android pour le dernier appel : qui a décroché, qui a raccroché."""
    x = sh('dumpsys telecom', timeout=60); b = re.split(r'\n\s*Call (?=TC@)', x); d = {}
    for y in b[1:]:
        m = re.match(r'TC@(\d+)', y)
        if m: d.setdefault(int(m.group(1)), []).append(y)
    if not d: return []
    t = '\n'.join(d[max(d)]); o = []
    for l in t.split('\n'):
        m = re.search(r'(\d\d:\d\d:\d\d\.\d+) - ([A-Z_]{5,}[^\n]{0,150})', l)
        if m and re.search('RING|ACCEPT|ANSWER|ACTIVE|DISCONNECT|REJECT|CREATED|MUTE|HOLD', m.group(2)) and (m.group(1), m.group(2)) not in o: o.append((m.group(1), m.group(2)))
    return [f'{a} {b}' for a, b in o][-14:]

def s_decroche():
    """12 appels de suite avec l'appli (un toucher), et 6 appels témoins sans l'appli : combien restent en ligne ?"""
    def un(contexte, appli):
        accueil(); time.sleep(1)
        if contexte == 'dame': ouvrir(N)
        elif contexte == 'TikTok': cmd(N, 'TikTok') if appli else sh('am start -n com.zhiliaoapp.musically/fr.audit.Video')
        time.sleep(5); adb('emu', 'gsm', 'call', '0639980001'); s = attends_sonne(); time.sleep(3); t = time.time(); (toucher() if appli else sh('input keyevent CALL')); e = []
        while time.time() - t < 7:
            x = tel()
            if not e or e[-1][1] != x: e.append((round(time.time() - t, 1), x))
        j = evenements(); f = None
        if tel() == 'en appel' and appli: toucher(); f = attendre(lambda: tel() == 'libre', 9)
        adb('emu', 'gsm', 'cancel', '0639980001'); raccrocher(); time.sleep(3)
        return dict(contexte=contexte, sonne=bool(s), etats=e, reste_en_ligne=e[-1][1] == 'en appel', raccroche=bool(f) if appli else None, android=j)
    accessibilite(None); neuf(N, acces=False); contacts(); r = [un(c, False) for c in ('accueil', 'TikTok') * 3]; n = sum(x['reste_en_ligne'] for x in r); note('decroche-temoin', '6 appels décrochés SANS l’appli : ils restent en ligne', 'OK' if n == 6 else 'INFO', dict(restent=n, sur=6, rates=[x for x in r if not x['reste_en_ligne']][:2]))
    neuf(N); contacts(); r = [un(c, True) for c in ('dame', 'accueil', 'TikTok') * 4]; n = sum(x['reste_en_ligne'] for x in r); h = sum(bool(x['raccroche']) for x in r); note('decroche-appli', '12 appels décrochés d’un toucher avec l’appli : ils restent en ligne', 'OK' if n == 12 else 'BUG', dict(restent=n, sur=12, rates=[x for x in r if not x['reste_en_ligne']][:3])); note('raccroche-appli', 'Puis un toucher raccroche', 'OK' if h == n else 'BUG', dict(raccroches=h, sur=n, exemple=r[0]))
    for x in r: print('   ', json.dumps(x, ensure_ascii=False)[:1500])
    open(f'{OUT}/audio-{SUITE}.txt', 'w').write(sh('dumpsys audio', timeout=60)); open(f'{OUT}/telecom-{SUITE}.txt', 'w').write(sh('dumpsys telecom', timeout=60))

def pistes(pkg):
    """Le vrai niveau du son de l'appli, vu par le mélangeur d'Android (-inf = coupé)."""
    x = sh('dumpsys media.audio_flinger', timeout=60); p = pid(pkg).split(); o = []; tete = ''
    for l in x.split('\n'):
        if 'Active Client' in l and 'L dB' in l: tete = l
        m = re.match(r'\s+(?:[A-Z]+\s+)?(\d+)\s+yes\s+(\d+)', l)
        if m: o.append((m.group(2) in p, re.sub(r'\s+', ' ', l.strip())[:170]))
    return dict(colonnes=re.sub(r'\s+', ' ', tete.strip())[:170], a_nous=[b for a, b in o if a], autres=[b for a, b in o if not a][:4])
def muets(): return [re.sub(r'\s+', ' ', l.strip())[:220] for l in sh('dumpsys audio', timeout=60).split('\n') if re.search(r'muted player|muted for|mutedState:(?!none)|faded out|ducked', l, re.I)][:8]

def s_audible():
    """Le Coran s'ENTEND-il vraiment pendant la sonnerie, pendant l'appel et pendant un rappel ? (Android peut le couper lui-même)"""
    for pkg, nom in [(N, 'Assistant Maman'), (T, 'Maman TEST Gemini')]:
        neuf(pkg, cle=pkg == T); contacts(); ouvrir(pkg); time.sleep(6); cmd(pkg, 'coran 2'); a = attendre(lambda: mp(pkg), 20); time.sleep(4); r = dict(avant=(pistes(pkg), muets()))
        adb('emu', 'gsm', 'call', '0639980001'); attends_sonne(); time.sleep(4); r['sonnerie'] = (pistes(pkg), muets()); sh('input keyevent CALL'); attendre(lambda: tel() == 'en appel', 8); time.sleep(5); r['appel'] = (pistes(pkg), muets()); adb('emu', 'gsm', 'cancel', '0639980001'); time.sleep(6); r['apres'] = (pistes(pkg), muets(), dict(joue=mp(pkg)))
        note(f'{nom} : audible', f'{nom} : niveau réel du Coran avant, pendant la sonnerie, pendant l’appel, après', 'INFO', r); open(f'{OUT}/audible-{pkg}.json', 'w').write(json.dumps(r, ensure_ascii=False, indent=1)); print(json.dumps(r, ensure_ascii=False, indent=1)[:9000]); raccrocher(); stop(pkg); time.sleep(3)
    r, t = rappel_prefs(T, 100, 'prends tes cachets'); poser(T, [r]); cmd(T, 'coran 2'); attendre(lambda: mp(T), 20); m = L().m(); L().attendre('VOIX .*cachets', 130, m); time.sleep(1); z = dict(rappel=(pistes(T), muets())); note('rappel : audible', 'Niveau réel du Coran pendant le rappel', 'INFO', z); print(json.dumps(z, ensure_ascii=False, indent=1)[:4000]); open(f'{OUT}/audible-rappel.json', 'w').write(json.dumps(z, ensure_ascii=False, indent=1))
