"""Version 27 : pour la prière, 3 « bip bip » doux 10 minutes avant, sans voix, sans allumer l'écran, sans rien arrêter."""
from banc import *
from suites import G, L, prete, reparler, raccrocher
from suites2 import maintenant, regler_heure, alarmes, hm, rappel_prefs, poser, mp
from suites4 import pistes, attends_sonne
import banc
TT = 'com.zhiliaoapp.musically'

def table(d):
    v = re.search(d[5:] + r' (\d\d:\d\d) (\d\d:\d\d) (\d\d:\d\d) (\d\d:\d\d) (\d\d:\d\d) (\d\d:\d\d)', open('app/src/main/java/fr/maman/vocal/Prieres.java').read()).groups(); return [v[i] for i in (0, 2, 3, 4, 5)]
def epoch(d, h): return int(sh(f'date -d "{d} {h}:00" +%s').strip())
def paris(): sh('settings put global auto_time 0; setprop persist.sys.timezone Europe/Paris; service call alarm 3 s16 Europe/Paris >/dev/null; appops set fr.maman.vocal.essai SCHEDULE_EXACT_ALARM allow'); time.sleep(1.5)

def sons(x=None):
    """Sons d'ALARME de l'appli de test notés par Android : {numéro: type, début, fin}."""
    u = uid(T); o = {}
    for l in (x or sh('dumpsys audio')).split('\n'):
        m = re.match(r'\d\d-\d\d (\d\d:\d\d:\d\d):(\d+) (.*)', l)
        if not m: continue
        h, y = m.group(1) + '.' + m.group(2), m.group(3); k = re.match(r'new player piid:(\d+) uid/pid:(\d+)/\d+ (?:package:\S+ )?type:(\S+) attr:AudioAttributes: usage=(\w+) content=(\w+)', y)
        if k:
            if k.group(2) == u and k.group(4) == 'USAGE_ALARM': o[int(k.group(1))] = dict(type=k.group(3).split('.')[-1], contenu=k.group(5))
            continue
        k = re.match(r'(releasing )?player piid:(\d+)(?: (?:new )?(?:state|event):(started|stopped))?', y)
        if k and int(k.group(2)) in o:
            v = o[int(k.group(2))]
            if k.group(3) == 'started': v.setdefault('debut', h)
            elif k.group(3) == 'stopped' or k.group(1): v.setdefault('fin', h)
    return o
def baisses(x=None): return re.findall(r'uid:\s*(\d+) piids:', (re.search(r'ducked players piids:.*?(?:muted player|\n\n|\Z)', x or sh('dumpsys audio'), re.S) or [''])[0])       # applis dont Android baisse le son
def dernier(): return max(list(sons()) or [0])
def bips(avant, delai):
    """Attend les bips (nouveau son d'alarme) et rend l'état du son du téléphone à ce moment-là."""
    fin = time.time() + delai
    while time.time() < fin:
        x = sh('dumpsys audio'); n = [v for k, v in sons(x).items() if k > avant and 'debut' in v]
        if n: return dict(debut=n[0]['debut'], type=n[0]['type'], baisses=baisses(x), alarme=volume_alarme(x))
        time.sleep(0.25)
    return None
def volume_alarme(x=None): m = re.search(r'- STREAM_ALARM:.*?streamVolume:(\d+)', x or sh('dumpsys audio'), re.S); return int(m.group(1)) if m else None
def secondes(h): a, b, c = h.split(':'); return int(a) * 3600 + int(b) * 60 + float(c)
def a_l_heure(b, z): return bool(b) and (secondes(b['debut']) - secondes(hm(z)) + 1) % 3600 < 6      # Android 12 écrit ce journal en heure UTC : on compare minutes et secondes
def eveille(): return 'mWakefulness=Awake' in sh('dumpsys power | grep mWakefulness=')

def prieres(jours):
    neuf(T, cle=False); paris(); ouvrir(T); time.sleep(6); jour = sh('date +%Y-%m-%d').strip()
    for d, nom, plus in jours:
        d = d or jour; res = []
        for h in table(d):
            z = epoch(d, h) + plus; regler_heure(z - 625); time.sleep(3); ouvrir(T); time.sleep(3); al = [x for x in alarmes(T) if x > maintenant()]; accueil(); time.sleep(1); ecran(False); time.sleep(1); a = dernier(); m = L().m(); b = bips(a, 40); time.sleep(3.5); n = {k: v for k, v in sons().items() if k > a}
            res.append(dict(priere=hm(z)[:5], alarme=hm(al[0]) if al else None, bips=b and b['debut'], fois=len(n), a_l_heure=a_l_heure(b, z - 600), voix=L().voix(m), ecran_allume=eveille())); stop(T, False); ecran(True); time.sleep(1)
        ok = all(r['a_l_heure'] and r['fois'] == 1 and not r['voix'] and not r['ecran_allume'] for r in res); note('bips ' + d, f'Les 5 prières, {nom} : bips 10 minutes avant, sans voix, écran éteint', 'OK' if ok else 'BUG', res)
def s_prieres(): prieres([(None, 'aujourd’hui', 0), ('2027-03-28', 'jour du changement d’heure', 3600)])
def s_prieres2(): prieres([('2027-06-21', 'un jour d’été', 3600), ('2028-02-29', '29 février', 0)])

SUITE_P = []
def suivante(avant=14):
    """Avance l'horloge juste avant les bips de la prière suivante. L'appli la programme toute seule, sans qu'on l'ouvre."""
    import datetime
    if not SUITE_P:
        j = datetime.date.fromisoformat(sh('date +%Y-%m-%d').strip()); n = maintenant()
        for k in range(9):
            d = (j + datetime.timedelta(days=k)).isoformat()
            for h in table(d)[1:]:
                z = epoch(d, h) - 600
                if z > n + 120: SUITE_P.append(z)
    z = SUITE_P.pop(0); regler_heure(z - avant); return z

def taper(texte):
    """Appuie sur un texte de l'écran, comme le fils dans les menus."""
    for _ in range(4):
        sh('uiautomator dump /sdcard/u.xml'); m = re.search(r'text="(' + texte + r')"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', sh('cat /sdcard/u.xml'), re.I)
        if m: a, b, c, d = map(int, m.groups()[1:]); sh(f'input tap {(a + c) // 2} {(b + d) // 2}'); time.sleep(1.5); return m.group(1)
        time.sleep(1)
    return None

def s_bips():
    # 0. mise à jour depuis la version 26, comme sur le vrai téléphone : l'appli n'est pas rouverte
    print(adb('install', '-r', '-d', '-t', 'ancien/t111.apk')); neuf(T, cle=True); paris(); ouvrir(T); time.sleep(8); z = suivante(100); time.sleep(4); av = [hm(x) for x in alarmes(T)]; x = adb('install', '-r', '-t', 'apks/t.apk').strip().split('\n')[-1]; accueil(); ecran(False); a = dernier(); m = L().m(); b = bips(a, 110); time.sleep(4)
    verifier(x == 'Success' and a_l_heure(b, z) and not L().voix(m), 'maj', 'Mise à jour de la version 26 vers la 27, sans rouvrir l’appli : des bips, plus de voix', dict(mise_a_jour=x, alarme_avant=av, attendu=hm(z), bips=b, voix=L().voix(m))); ecran(True); time.sleep(1)
    # 1. appli tuée, écran éteint
    neuf(T, cle=True); paris(); contacts(); ouvrir(T); time.sleep(6); accueil(); time.sleep(1); ecran(False); z = suivante(20); time.sleep(3); sh(f'am kill {T}'); tue = not pid(T); a = dernier(); m = L().m(); b = bips(a, 45); time.sleep(4); s = sh(f'dumpsys activity services {T} | grep -c "RappelService"').strip(); nt = len(re.findall('pkg=' + T, sh('dumpsys notification | grep "NotificationRecord"')))
    verifier(a_l_heure(b, z) and not L().voix(m) and not eveille(), 'eteint', 'Écran éteint : 3 bips à l’heure, pas de voix, l’écran reste éteint', dict(appli_tuee=tue, attendu=hm(z), bips=b, voix=L().voix(m), ecran_allume=eveille(), son_fini=[v for k, v in sons().items() if k > a], service_encore_la=s, notifications=nt))
    verifier(s == '0' and nt == 0, 'rien-ne-reste', 'Après les bips : plus rien en arrière-plan, pas de notification qui reste', dict(service=s, notifications=nt)); ecran(True); time.sleep(1)
    # 2. pendant TikTok
    ouvrir(T); time.sleep(4); cmd(T, 'TikTok'); attendre(lambda: joue(TT), 15); time.sleep(3); z = suivante(); a = dernier(); m = L().m(); b = bips(a, 40); time.sleep(4); y = [k for _, k in L().audit(m, 'TIKTOK')]; ap = baisses(); u = uid(TT)
    verifier(a_l_heure(b, z) and not L().voix(m) and joue(TT) and TT in haut() and not any('pause' in k for k in y), 'tiktok', 'Pendant TikTok : bips, la vidéo continue', dict(attendu=hm(z), bips=b, tiktok_joue=joue(TT), numero_de_tiktok=u, devant=haut(), journal_tiktok=y, encore_baisse_apres=ap, voix=L().voix(m)))
    if not (b and u in b['baisses']): print(sh('dumpsys audio')[:200]); note('tiktok-baisse', 'TikTok un peu moins fort pendant les bips', 'INFO', dict(numero=u, bips=b))
    # 3. pendant le Coran
    ouvrir(T); time.sleep(3); cmd(T, 'coran 2'); j = attendre(lambda: mp(T), 25); time.sleep(3); p0 = pistes(T)['a_nous']; z = suivante(); a = dernier(); m = L().m(); b = bips(a, 40); p1 = pistes(T)['a_nous']; time.sleep(4); p2 = pistes(T)['a_nous']
    verifier(a_l_heure(b, z) and bool(j) and mp(T) and not L().voix(m), 'coran', 'Pendant le Coran : bips, la récitation continue', dict(attendu=hm(z), bips=b, coran_joue_apres=mp(T), voix=L().voix(m))); note('coran-niveau', 'Niveau du Coran avant, pendant, après les bips', 'INFO', dict(avant=p0, pendant=p1, apres=p2)); cmd(T, 'stop'); time.sleep(3)
    # 4. pendant une discussion avec Sofia
    prete(); paris(); c = discuter(); time.sleep(3); z = suivante(); a = dernier(); m = L().m(); b = bips(a, 40); time.sleep(4); t = [y for _, y in c['textes']] if c else []; r = G().outil('heures_priere') if c and c['fini'] is None else None
    verifier(a_l_heure(b, z) and c and c['fini'] is None and not any('RAPPEL' in y for y in t) and not L().voix(m) and bool(r), 'sofia', 'Pendant une discussion avec Sofia : bips, Sofia ne s’arrête pas et ne l’annonce pas', dict(attendu=hm(z), bips=b, discussion_ouverte=bool(c and c['fini'] is None), textes=[y[:80] for y in t], elle_connait_les_bips='bip bip' in json.dumps(c['setup'], ensure_ascii=False) if c else None, outil=r and r[-90:]))
    # 5. elle touche l'écran pendant les bips
    if G().vivant(): G().fermer(1000, '')
    time.sleep(4); ouvrir(T); time.sleep(3); z = suivante(); a = dernier(); n = len(G().c); b = bips(a, 40); toucher(); c = G().attendre(n, 12); verifier(bool(b) and bool(c), 'toucher', 'Elle touche l’écran pendant les bips : Sofia écoute comme d’habitude', dict(bips=b, sofia=bool(c)))
    if G().vivant(): G().fermer(1000, '')
    time.sleep(3)
    # 6. pendant un appel, puis pendant que ça sonne
    for ident, nom in [('appel', 'Pendant un appel'), ('sonnerie', 'Pendant que le téléphone sonne')]:
        ouvrir(T); time.sleep(3)
        if ident == 'appel': sh('am start -a android.intent.action.CALL -d tel:0639980001'); ok = attendre(lambda: tel() == 'en appel', 12)
        else: adb('emu', 'gsm', 'call', '0639980001'); ok = attends_sonne()
        time.sleep(2); z = suivante(8); a = dernier(); m = L().m(); b = bips(a, 22); et = tel(); al = [x for x in alarmes(T) if 0 < x - z < 260]; adb('emu', 'gsm', 'cancel', '0639980001'); raccrocher(); time.sleep(3); b2 = None
        if al: a = dernier(); regler_heure(al[0] - 8); b2 = bips(a, 30)
        time.sleep(4); verifier(bool(ok) and not b and bool(b2) and not L().voix(m), ident, nom + ' : pas de bip, il revient 3 minutes après', dict(telephone=et, bips_pendant=b, redit_a=[hm(x) for x in al], bips_apres=b2, voix=L().voix(m)))
    # 7. un médicament à la même minute
    stop(T, False); z = suivante(90); h, mi = hm(z)[:5].split(':'); r, _ = rappel_prefs(T, 100, 'prends tes cachets'); r['h'], r['m'] = int(h), int(mi); poser(T, [r]); al = [hm(x) for x in alarmes(T)]; accueil(); ecran(False); a = dernier(); m = L().m(); v = L().attendre('VOIX .*cachets', 260, m); time.sleep(2); s = {k: w for k, w in sons().items() if k > a}; vo = L().voix(m)[:2]; ev = eveille(); ecran(True); time.sleep(1); toucher(); time.sleep(4); G().vivant() and G().fermer(1000, ''); r2 = [x for x in alarmes(T) if 0 < x - z < 260]; b2 = None
    if r2: a = dernier(); regler_heure(r2[0] - 8); b2 = bips(a, 30)
    verifier(bool(v) and bool(b2), 'medicament', 'Un médicament à la même minute que la prière : la voix dit le médicament, les bips reviennent 3 minutes après', dict(attendu=hm(z), alarmes=al, voix=vo, retard_s=v and round(v[0] - z, 1), sons=list(s.values())[:4], ecran_allume=ev, redit_a=[hm(x) for x in r2], bips_apres=b2)); time.sleep(3)
    if G().vivant(): G().fermer(1000, '')
    # 8. son des alarmes presque à zéro
    stop(T); ouvrir(T); time.sleep(5); accueil(); sh('cmd media_session volume --stream 4 --set 1'); v0 = volume_alarme(); z = suivante(); a = dernier(); b = bips(a, 40); time.sleep(4); v1 = volume_alarme(); verifier(bool(b) and b['alarme'] > 1 and v1 == v0, 'volume-bas', 'Son des alarmes presque à zéro : un peu plus fort pendant les bips, puis comme avant', dict(avant=v0, pendant=b and b['alarme'], apres=v1)); sh('cmd media_session volume --stream 4 --set 6')
    # 9. option « 3 bips aussi à l'heure exacte »
    stop(T, False); prefs(T, 'prieres', {'p5': True}); accessibilite(T); ouvrir(T); time.sleep(5); accueil(); z = suivante(); a = dernier(); m = L().m(); b = bips(a, 40); time.sleep(5); al = [x for x in alarmes(T) if x > maintenant()]; a = dernier(); regler_heure(z + 600 - 10); b2 = bips(a, 30); time.sleep(3)
    verifier(a_l_heure(b, z) and a_l_heure(b2, z + 600) and not L().voix(m), 'heure-exacte', 'Option du fils : bips 10 minutes avant ET à l’heure exacte, sans voix', dict(priere=hm(z + 600), bips=b, suivant=[hm(x) for x in al], bips_a_l_heure=b2, voix=L().voix(m))); stop(T, False); prefs(T, 'prieres', {'p5': False}); accessibilite(T)
    # 10. veille profonde et « ne pas déranger »
    ouvrir(T); time.sleep(5); accueil(); ecran(False); z = suivante(25); time.sleep(3); sh('dumpsys battery unplug; dumpsys deviceidle enable'); e = sh('dumpsys deviceidle force-idle deep').strip(); a = dernier(); b = bips(a, 60); verifier(a_l_heure(b, z), 'veille', 'Téléphone posé la nuit (veille profonde) : bips à l’heure', dict(etat=e, attendu=hm(z), bips=b)); sh('dumpsys deviceidle unforce; dumpsys battery reset'); ecran(True); time.sleep(3)
    for mode, nom in [('priority', 'prioritaires'), ('none', 'silence total')]:
        sh(f'cmd notification set_dnd {mode}'); z = suivante(); a = dernier(); b = bips(a, 40); x = sh('dumpsys audio | grep -A3 "STREAM_ALARM:"'); time.sleep(3); note('dnd ' + mode, f'Ne pas déranger ({nom}) : bips', 'OK' if b and 'Muted: true' not in x else 'INFO', dict(bips=b, son_alarme_coupe='Muted: true' in x)); sh('cmd notification set_dnd off')
    # 11. l'essai dans le menu du fils
    sh('settings put global auto_time 0'); cmd(T, 'administrateur'); time.sleep(4); k = [taper('Sofia et rappels'), taper('Heures de prière')]; photo('menu-prieres'); o = '3 bips aussi' in sh('cat /sdcard/u.xml') or '3 bips aussi' in (sh('uiautomator dump /sdcard/u.xml') + sh('cat /sdcard/u.xml')); k.append(taper('Essayer dans 1 minute')); t0 = maintenant(); a = dernier(); m = L().m(); b = bips(a, 80); time.sleep(4); photo('menu-essai'); verifier(bool(b) and not L().voix(m), 'essai-menu', 'Menu du fils, « Essayer dans 1 minute » : bips, sans voix', dict(menus=k, option_ecrite=o, demande_a=hm(t0), bips=b, voix=L().voix(m)))
