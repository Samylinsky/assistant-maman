import datetime
from banc import *
from suites import G, L, prete, reparler, devant_pendant, raccrocher
import banc

def maintenant(): return int(sh('date +%s').strip())
def regler_heure(ts):  # avance ou recule l'horloge de l'émulateur
    sh('settings put global auto_time 0'); sh('date ' + sh(f'date -d @{int(ts)} +%m%d%H%M%Y.%S').strip()); sh('am broadcast -a android.intent.action.TIME_SET >/dev/null')
def alarmes(pkg):
    x = sh('dumpsys alarm'); o = []
    for m in re.finditer(r'RTC_WAKEUP #\d+: Alarm\{\S+ type \d origWhen (\d+)[^\n]*?' + re.escape(pkg) + r'\}', x): o.append(int(m.group(1)) // 1000)
    return sorted(set(o))
def hm(ts): return sh(f'date -d @{int(ts)} +%H:%M:%S').strip()
def rappel_prefs(pkg, dans_s, quoi='prends tes cachets', unique=True, ident=1):
    """Rappel écrit comme l'appli l'écrit, puis programmé par l'appli à son ouverture."""
    t = maintenant() + dans_s; h, m, d = sh(f'date -d @{t} "+%H %M %Y-%m-%d"').split(); return dict(id=ident, h=int(h), m=int(m), quoi=quoi, ar='', date=d if unique else '', priere=0, numero=0), t - t % 60
def poser(pkg, l): stop(pkg, False); prefs(pkg, 'rappels', {'liste': json.dumps(l), 'numero': 9}); accessibilite(pkg); ouvrir(pkg); time.sleep(5)

def s_rappels():
    neuf(T, cle=True); sh('settings put global auto_time 0; setprop persist.sys.timezone Europe/Paris; service call alarm 3 s16 Europe/Paris >/dev/null; appops set fr.maman.vocal.essai SCHEDULE_EXACT_ALARM allow'); time.sleep(2)
    note('fuseau', 'Fuseau de l’émulateur', 'INFO', sh('date').strip())
    # A. écran éteint, appli fermée du menu des applis récentes
    r, t = rappel_prefs(T, 125); poser(T, [r]); a = alarmes(T); note('alarme-posee', 'Le rappel est bien programmé dans Android', 'OK' if t in a else 'BUG', dict(prevu=hm(t), alarmes=[hm(x) for x in a]))
    accueil(); time.sleep(1); ecran(False); time.sleep(2); sh(f'am kill {T}'); m = L().m(); tue = not pid(T); x = L().attendre(r'VOIX \[\w+\] .*cachets', 150, m); v = L().audit(m, r'^VOIX \['); e = round(v[0][0] - t, 1) if v else None
    note('ecran-eteint', 'Rappel médicament : écran éteint, appli fermée : il sonne à l’heure', 'OK' if x and e is not None and e < 15 else 'BUG', dict(appli_tuee_avant=tue, retard_s=e, voix=[b for _, b in v][:2])); time.sleep(1); note('ecran-rallume', 'L’écran s’allume et Sofia est devant', 'OK' if 'Awake' in sh('dumpsys power | grep mWakefulness=') and T in haut() else 'BUG', dict(ecran=sh('dumpsys power | grep mWakefulness=').strip(), devant=haut())); photo('rappel')
    n = len(G().c); toucher(); time.sleep(6); k = L().m(); time.sleep(15); note('rappel-toucher', 'Toucher l’écran : le rappel se tait et Sofia répond', 'OK' if not L().voix(k) and len(G().c) > n else 'BUG', dict(parle_encore=L().voix(k), sofia=len(G().c) > n)); [G().fermer(1000, '') for _ in range(1) if G().vivant()]
    # B. personne ne répond : 6 fois, puis encore 10 minutes après
    r, t = rappel_prefs(T, 70, 'va chez le docteur'); poser(T, [r]); accueil(); ecran(False); m = L().m(); L().attendre('VOIX .*docteur', 120, m); time.sleep(95); v = [round(a - t) for a, b in L().audit(m, 'VOIX .*docteur')]; al = [x for x in alarmes(T) if x > maintenant()]; note('rappel-repete', 'Personne ne répond : il répète, puis redit 10 minutes plus tard', 'OK' if len(v) >= 4 and any(500 < x - t < 800 for x in al) else 'BUG', dict(repetitions_s=v, prochaines=[hm(x) for x in al], notification=len(re.findall('pkg=' + T, sh('dumpsys notification | grep "NotificationRecord"')))))
    # C. téléphone éteint à l'heure du rappel : au redémarrage
    r, t = rappel_prefs(T, 75, 'rendez-vous chez le cardiologue'); poser(T, [r]); stop(T); time.sleep(max(0, t + 20 - maintenant())); m = L().m(); sh(f'am broadcast -a android.intent.action.BOOT_COMPLETED -f 0x20 -n {T}/fr.maman.vocal.RappelReceiver'); time.sleep(12); liste = re.sub('&quot;', '"', lire_prefs(T, 'rappels')); note('eteint-a-l-heure', 'Téléphone éteint à l’heure du rendez-vous : au rallumage, le rappel manqué est dit', 'OK' if L().voix(m) or 'cardiologue' in liste else 'BUG', dict(voix=L().voix(m), rappel_encore_dans_la_liste='cardiologue' in liste))
    # D. deux rappels à la même minute
    a_, t = rappel_prefs(T, 75, 'le cachet rouge', ident=1); b_, _ = rappel_prefs(T, 75, 'le cachet bleu', ident=2); b_['h'], b_['m'] = a_['h'], a_['m']; poser(T, [a_, b_]); accueil(); ecran(False); m = L().m(); L().attendre('VOIX .*cachet', 110, m); time.sleep(8); ecran(True); toucher(); time.sleep(4); [G().fermer(1000, '') for _ in range(1) if G().vivant()]; time.sleep(135); v = [(round(a - t), b[-22:]) for a, b in L().audit(m, 'VOIX .*cachet')]; note('deux-rappels', 'Deux rappels à la même minute : les deux sont dits', 'OK' if any('rouge' in x[1] for x in v) and any('bleu' in x[1] for x in v) else 'BUG', v[:8]); toucher(); time.sleep(3)
    # E. pendant un appel téléphonique
    r, t = rappel_prefs(T, 75, 'prends ta tension'); poser(T, [r]); sh('am start -a android.intent.action.CALL -d tel:0639980001'); attendre(lambda: tel() == 'en appel', 12); m = L().m(); time.sleep(max(0, t + 15 - maintenant())); v = L().voix(m); al = [x for x in alarmes(T) if x > maintenant()]; note('pendant-appel', 'Pendant un appel : il ne coupe pas, il redit après', 'OK' if not v and any(x - t < 260 for x in al) else 'BUG', dict(voix=v, redit_a=[hm(x) for x in al][:3])); raccrocher()

def s_prieres():
    neuf(T, cle=False); sh('settings put global auto_time 0; service call alarm 3 s16 Europe/Paris >/dev/null; setprop persist.sys.timezone Europe/Paris'); time.sleep(1)
    MAWAQIT = os.environ.get('PRIERES', ''); jour = sh('date +%Y-%m-%d').strip()
    ouvrir(T); time.sleep(6); src = open('app/src/main/java/fr/maman/vocal/Prieres.java').read()
    def table(d): v = re.search(d[5:] + r' (\d\d:\d\d) (\d\d:\d\d) (\d\d:\d\d) (\d\d:\d\d) (\d\d:\d\d) (\d\d:\d\d)', src).groups(); return [v[i] for i in (0, 2, 3, 4, 5)]
    def epoch(d, h): return int(sh(f'date -d "{d} {h}:00" +%s').strip())
    for d, nom in [(jour, 'aujourd’hui'), ('2027-06-21', 'un jour d’été, heure d’été'), ('2027-03-28', 'jour du changement d’heure'), ('2028-02-29', '29 février')]:
        res = []
        for i, h in enumerate(table(d)):
            z = epoch(d, h) + (3600 if '2027-06' in d or (d == '2027-03-28') else 0); regler_heure(z - 620); time.sleep(3); ouvrir(T); time.sleep(3); al = [x for x in alarmes(T) if x > maintenant()]; m = L().m(); x = L().attendre(r'VOIX \[\w+\] .*prière', 45, m); v = L().audit(m, 'VOIX .*prière'); res.append(dict(priere=hm(z)[:5], alarme=hm(al[0]) if al else None, dit=v[0][1][:80] if v else None)); stop(T, False); time.sleep(1)
        ok = all(r['dit'] and '10 minutes' in r['dit'] for r in res); note('prieres ' + d, f'Les 5 prières, {nom} : rappel 10 minutes avant', 'OK' if ok else 'BUG', res)

def s_veille():
    """Veille profonde, vrai redémarrage, pas d'internet, ne pas déranger, Coran en cours."""
    neuf(T, cle=True); sh('settings put global auto_time 0'); 
    r, t = rappel_prefs(T, 130, 'prends tes cachets'); poser(T, [r]); accueil(); ecran(False); time.sleep(4); sh('dumpsys battery unplug; dumpsys deviceidle enable'); time.sleep(1); etat = sh('dumpsys deviceidle force-idle deep').strip() + ' / ' + sh('dumpsys deviceidle get deep').strip(); m = L().m(); L().attendre('VOIX .*cachets', 170, m); v = L().audit(m, 'VOIX .*cachets'); note('veille', 'Rappel en veille profonde (téléphone posé la nuit)', 'OK' if v and v[0][0] - t < 20 else 'BUG', dict(etat=etat, retard_s=round(v[0][0] - t, 1) if v else None)); sh('dumpsys deviceidle unforce; dumpsys battery reset'); ecran(True); toucher(); time.sleep(3); [G().fermer(1000, '') for _ in range(1) if G().vivant()]
    # pas d'internet du tout
    r, t = rappel_prefs(T, 70, 'prends tes cachets'); poser(T, [r]); sh('svc wifi disable; svc data disable'); accueil(); ecran(False); m = L().m(); x = L().attendre('VOIX .*cachets', 110, m); note('sans-internet', 'Rappel sans internet : la voix du téléphone le dit', 'OK' if x else 'BUG', L().voix(m)[:2]); time.sleep(1); toucher(); time.sleep(3); sh('svc wifi enable; svc data enable'); time.sleep(6)
    # mode « ne pas déranger »
    for mode, nom in [('priority', 'Ne pas déranger (prioritaires)'), ('none', 'Ne pas déranger (silence total)')]:
        r, t = rappel_prefs(T, 70, 'prends tes cachets'); poser(T, [r]); sh(f'cmd notification set_dnd {mode}'); accueil(); ecran(False); m = L().m(); L().attendre('VOIX .*cachets', 110, m); time.sleep(1); x = sh('dumpsys audio | grep -A4 "STREAM_ALARM"'); mu = 'Muted: true' in x; note('dnd ' + mode, nom + ' : le rappel s’entend', 'OK' if L().voix(m) and not mu else 'ATTENTION', dict(parle=L().voix(m)[:1], son_alarme_coupe=mu, detail=x.replace('\n', ' ')[:200])); sh('cmd notification set_dnd off'); toucher(); time.sleep(3)
    # pendant le Coran
    r, t = rappel_prefs(T, 95, 'prends tes cachets'); poser(T, [r]); cmd(T, 'coran 2'); j0 = attendre(lambda: any(x[0] == 'MediaPlayer' and x[1] == 'started' for x in joueurs(T)), 25); m = L().m(); L().attendre('VOIX .*cachets', 120, m); time.sleep(1); j = joueurs(T); note('pendant-coran', 'Rappel pendant le Coran : le Coran se met en pause', 'BUG' if any(x[0] == 'MediaPlayer' and x[1] == 'started' for x in j) else 'OK' if j0 else 'NON TESTE', dict(coran_jouait=bool(j0), pendant_le_rappel=j)); toucher(); time.sleep(3); stop(T)
    # pendant une discussion avec Sofia
    r, t = rappel_prefs(T, 95, 'prends tes cachets'); poser(T, [r]); n = len(G().c); toucher(); c = G().attendre(n, 10); m = L().m(); x = attendre(lambda: any('RAPPEL À DIRE' in y[1] for y in c['textes']), 120); d = [y for y in c['textes'] if 'RAPPEL' in y[1]]; note('pendant-discussion', 'Rappel pendant la discussion : Sofia le dit elle-même', 'OK' if x else 'BUG', [y[1][:160] for y in d]); z = L().attendre('VOIX .*cachets', 80, m); note('pendant-discussion-2', 'Hajja ne répond pas à Sofia : ça sonne une minute après', 'OK' if z else 'BUG', L().voix(m)[:2]); toucher(); time.sleep(3)
    # vrai redémarrage du téléphone
    r, t = rappel_prefs(T, 420, 'prends tes cachets', unique=False); poser(T, [r]); a0 = [hm(x) for x in alarmes(T)]; adb('reboot'); time.sleep(20); adb('wait-for-device', timeout=200); attendre(lambda: sh('getprop sys.boot_completed').strip() == '1', 200, 2); time.sleep(45); adb('root'); time.sleep(5); adb('wait-for-device'); a1 = [hm(x) for x in alarmes(T)]; note('redemarrage', 'Après un vrai redémarrage, sans ouvrir l’appli : les rappels sont reprogrammés', 'OK' if hm(t) in a1 else 'BUG', dict(avant=a0, apres=a1, attendu=hm(t)))

def mp(pkg=T): return any(x[0] == 'MediaPlayer' and x[1] == 'started' and x[2] == 'USAGE_MEDIA' for x in joueurs(pkg))      # le Coran (la vidéo muette de la dame n'a pas ce type)
def numero(pkg): s = re.search(r'sourate" value="(\d+)"', lire_prefs(pkg, 'coran')); return int(s.group(1)) if s else None
def s_coran():
    for pkg, nom in [(N, 'Assistant Maman'), (T, 'Maman TEST Gemini')]:
        neuf(pkg, cle=pkg == T); contacts(); ouvrir(pkg); time.sleep(6)
        for ph, num in [('coran', 1), ('coran yassine', 36), ('coran 112', 112), ('coran al baqara', 2), ('sourate yassine', 36), ('coran ayat el kursi', 2), ('coran asr', 103), ('coran qaf', 50)]:
            cmd(pkg, 'stop'); time.sleep(4); m = L().m(); cmd(pkg, ph); j = attendre(lambda: numero(pkg) == num and mp(pkg), 16); s = numero(pkg); note(f'{nom} : {ph}', f'{nom} : « {ph} » lit la sourate {num}', 'OK' if j and s == num else 'BUG', dict(joue=bool(j), sourate=s, voix=L().voix(m)))
        cmd(pkg, 'coran 112'); attendre(lambda: numero(pkg) == 112 and mp(pkg), 14); z = [];
        for i in range(3): glisser(True); time.sleep(5); s = re.search(r'sourate" value="(\d+)"', lire_prefs(pkg, 'coran')); z.append((s and s.group(1), mp(pkg)))
        note(f'{nom} : pouce', f'{nom} : pouce vers le haut = sourate suivante (jusqu’à 114)', 'OK' if z[:2] == [('113', True), ('114', True)] else 'BUG', z)
        appui(2000); time.sleep(3); note(f'{nom} : appui long', f'{nom} : appui long arrête le Coran', 'OK' if not mp(pkg) else 'BUG', joueurs(pkg)); v = G().vivant(); v and G().fermer(1000, '')
        # internet lent : elle touche pour mettre en pause pendant le chargement
        stop(pkg); ouvrir(pkg); time.sleep(5); sh('iptables -I OUTPUT -p tcp --dport 443 -d 10.0.2.2 -j ACCEPT; iptables -I OUTPUT 2 -p tcp --dport 443 -j DROP'); cmd(pkg, 'coran 2'); time.sleep(5); toucher(); time.sleep(3); sh('iptables -F OUTPUT'); j = attendre(lambda: mp(pkg), 40); note(f'{nom} : pause pendant chargement', f'{nom} : internet lent, elle touche pour arrêter pendant le chargement : le Coran ne démarre pas tout seul après', 'BUG' if j else 'OK', dict(coran_demarre_quand_meme=bool(j), discussion_en_cours=bool(G().vivant()))); stop(pkg); time.sleep(1); v = G().vivant()
        # la sourate ne se charge pas (site en panne)
        ouvrir(pkg); time.sleep(5); banc.hotes(extra='127.0.0.1 cdn.mp3quran.net\n'); m = L().m(); h0 = heure(); cmd(pkg, 'coran 36'); fin = time.time() + 18; e = []
        while time.time() < fin: e.append(any(x[0] == 'MediaPlayer' and x[1] == 'started' and x[2] != 'USAGE_MEDIA' for x in joueurs(pkg))); time.sleep(0.4)
        from suites4 import nouveaux_sons; ns = nouveaux_sons(pkg, h0); v = L().voix(m); note(f'{nom} : site en panne', f'{nom} : le site du Coran est en panne : la dame le dit', 'OK' if any('charge pas' in x for x in v) or len(ns) > 1 else 'BUG', dict(voix_du_telephone=v or 'aucune pendant 18 s', phrases_enregistrees=ns[1:] or 'aucune (le premier lecteur est celui du Coran)')); banc.hotes(); stop(pkg)
        # appel entrant pendant le Coran
        ouvrir(pkg); time.sleep(5); cmd(pkg, 'coran 2'); a = attendre(lambda: mp(pkg), 20); adb('emu', 'gsm', 'call', '0639980001'); attendre(lambda: tel() == 'sonne', 8); time.sleep(3); s1 = mp(pkg); sh('input keyevent CALL'); d = attendre(lambda: tel() == 'en appel', 8); time.sleep(4); s2 = mp(pkg); note(f'{nom} : appel pendant Coran', f'{nom} : le téléphone sonne pendant le Coran : la récitation se tait', 'BUG' if s1 or s2 else 'OK' if a else 'NON TESTE', dict(coran_jouait=bool(a), joue_pendant_la_sonnerie=s1, joue_pendant_l_appel=s2, decroche=bool(d))); adb('emu', 'gsm', 'cancel', '0639980001'); raccrocher(); stop(pkg); time.sleep(3)
        # écran éteint
        ouvrir(pkg); time.sleep(5); cmd(pkg, 'coran 2'); attendre(lambda: mp(pkg), 20); m = L().m(); ecran(False); time.sleep(40); dc = durci(m); note(f'{nom} : écran éteint', f'{nom} : le Coran continue 40 s écran éteint', 'OK' if mp(pkg) and not dc else 'BUG', dict(joue=mp(pkg), son_coupe_par_android=dc, service=bool(re.search('LecteurService|EcouteService', sh(f'dumpsys activity services {pkg}'))))); ecran(True); stop(pkg)

def s_tele():
    prete(); dz(attente=0)
    def chrono(nom, duree=45, **k):
        """Demande une chaîne à Sofia et note tout, à la seconde près."""
        c = reparler(20); dz(**k); m = L().m(); t = horloge(); h0 = heure(); r = G().outil('mettre_chaine', nom=nom); fin = time.time() + duree; dev = []; sof = None
        while time.time() < fin:
            h = haut().split('/')[0]; x = round(horloge() - t, 1)
            if not dev or dev[-1][1] != h: dev.append((x, h))
            if L().audit(m, 'image et son partis') and sof is None: time.sleep(6); sof = [y[0] for y in lecteurs_depuis(T, h0) if y[2] == 'USAGE_MEDIA']; break
        j = [(round(a - t, 1), b) for a, b in L().audit(m, 'DZTV')]; return dict(reponse=(r or '')[:150], devant=dev, journal=j, sofia_dit_c_est_bon=sof, dis=[(round(a, 0), b) for a, b in []])
    m17 = L().m(); p = chrono('Ennahar', attente=12000, play=2000); p['son_coupe_par_android'] = durci(m17); ok = any('image et son partis Hanar' in x[1] for x in p['journal']); son = [sh(f'date -d @{int(a)} +%H:%M:%S').strip() + f'.{int(a * 1000) % 1000:03d}' for a, b in L().audit(0, 'image et son partis')]; sec = lambda h: sum(float(y) * z for y, z in zip(h.split(':'), (3600, 60, 1))); ap = [round(sec(x) - sec(son[-1]), 1) for x in p['sofia_dit_c_est_bon'] or []] if son else []; retard = next((x for x in ap if x >= 0), None) if ok else None
    note('dz-attente', 'DZ TV fait attendre 12 s : la chaîne s’ouvre toute seule', 'OK' if ok else 'BUG', p); note('dz-c-est-bon', '« C’est bon, tu peux écouter » arrive juste après le son', 'OK' if retard is not None and retard < 4 and not p['son_coupe_par_android'] else 'BUG', dict(son_a=son, sofia_a=p['sofia_dit_c_est_bon'], retard_s=retard, son_coupe_par_android=p['son_coupe_par_android'])); photo('dz')
    revient = [x for x in p['devant'][1:] if x[1] == T]; note('dz-retour-parasite', 'Pendant l’attente, notre appli ne repasse pas devant DZ TV', 'BUG' if revient else 'OK', dict(devant=p['devant'], dz_ouverte=len([1 for x in p['journal'] if x[1] == 'DZTV ouverte'])))
    note('dz-couche', 'La vitre invisible de Hajja est bien posée sur la télé', 'OK' if couches(T) else 'BUG', dict(couches=couches(T), ecran_couche=couche_ecran(), fenetres=[x.strip()[:160] for x in sh('dumpsys window windows | grep -E "Window #|mBounds|mFrame|frame="').split('\n') if 'maman' in x][:4])); photo('dz-2')
    m = L().m(); glisser(True); x = L().attendre('image et son partis', 40, m); note('dz-pouce', 'Pouce vers le haut : chaîne suivante', 'OK' if x else 'BUG', [y for _, y in L().audit(m, 'DZTV')]); time.sleep(6)
    m = L().m(); n = len(G().c); toucher(); c = G().attendre(n, 12); note('dz-toucher', 'Toucher : la télé s’arrête et Sofia revient', 'OK' if c and L().audit(m, 'lecteur ferme|en pause') and T in haut() else 'BUG', dict(devant=haut(), sofia=bool(c), dit=[x[1][:80] for x in (c or {}).get('textes', [])], journal=[y for _, y in L().audit(m, 'DZTV')]))
    c = reparler(20); dz(pub=True); m = L().m(); n = len(G().c); t = horloge(); G().outil('mettre_chaine', nom='Echorouk'); c = G().attendre(n, 40); time.sleep(1); note('dz-pub', 'DZ TV demande une pub : refusée, Sofia l’explique', 'OK' if c and L().audit(m, 'pub NON') and not L().audit(m, 'pub OUI') else 'BUG', dict(journal=[y for _, y in L().audit(m, 'DZTV')], sofia=[x[1][:200] for x in (c or {}).get('textes', [])])); stop(T)
    prete(); c = reparler(); dz(attente=999999); m = L().m(); n = len(G().c); t = time.time(); G().outil('mettre_chaine', nom='Samira'); c = G().attendre(n, 95); note('dz-jamais', 'DZ TV ne marche jamais : après 1 minute, Sofia l’explique', 'OK' if c else 'BUG', dict(apres_s=round(time.time() - t), sofia=[x[1][:220] for x in (c or {}).get('textes', [])], appuis=len(L().audit(m, 'pas encore')))); dz(); stop(T)
    # chaîne en direct (sans DZ TV)
    prete(plus={'tv_admin': {'ok_makkah': True, 'droits_makkah': True, 'sanspub_makkah': True, 'lect_makkah': '✓ test', 'dztv': False}}); c = reparler(); r = G().outil('mettre_chaine', nom='La Mecque'); md = lambda: [y for y in joueurs(T) if y[1] == 'started' and y[2] == 'USAGE_MEDIA']; j = attendre(md, 25); note('mecque', 'La Mecque en direct (vrai flux, depuis les États-Unis)', 'OK' if j else 'INFO', dict(reponse=r, son=j)); n = len(G().c); toucher(); c = G().attendre(n, 10); note('mecque-toucher', 'Toucher : pause et Sofia', 'OK' if c and not md() else 'BUG', dict(sofia=bool(c), son=md())); r = c and G().outil('reprendre_son'); j = attendre(md, 12); note('mecque-reprendre', 'Reprendre la chaîne', 'OK' if j else 'BUG', r)

def fuite(pkg):
    """Pourquoi les anciens écrans restent en mémoire : photo de la mémoire, lue par Shark (LeakCanary)."""
    sh(f'am dumpheap {pkg} /data/local/tmp/m.hprof', timeout=120); time.sleep(12); adb('pull', '/data/local/tmp/m.hprof', 'm.hprof', timeout=200)
    b = [os.path.join(d, 'shark-cli') for d, _, f in os.walk('shark') if 'shark-cli' in f]
    if b: x = subprocess.run(['bash', b[0], '-h', 'm.hprof', 'analyze'], capture_output=True, text=True, timeout=600); open(f'{OUT}/fuite-{pkg}.txt', 'w').write(x.stdout[-60000:] + x.stderr[-3000:]); print(x.stdout[:3500])
def s_fuite():
    for pkg in (N, T):
        neuf(pkg, cle=pkg == T); ouvrir(pkg); time.sleep(8)
        for k in range(4): sh(f'cmd uimode night {"yes" if k % 2 == 0 else "no"}'); time.sleep(3)
        sh(f'kill -10 {pid(pkg)}'); time.sleep(4); note('fuite ' + pkg, 'Écran recréé 4 fois', 'INFO', memoire(pkg)); fuite(pkg); stop(pkg)

def s_stress():
    for pkg, nom in [(N, 'Assistant Maman'), (T, 'Maman TEST Gemini')]:
        neuf(pkg, cle=pkg == T); contacts(); ouvrir(pkg); time.sleep(8); m0 = memoire(pkg)
        for k in range(40): accueil(); time.sleep(0.35); ouvrir(pkg); time.sleep(0.5)
        time.sleep(5); m1 = memoire(pkg); note(f'{nom} : 40 ouvertures', f'{nom} : ouvrir et fermer 40 fois', 'OK' if m1['mo'] < m0['mo'] * 1.6 + 40 and pid(pkg) else 'BUG', dict(avant=m0, apres=m1))
        for k in range(12): sh(f'cmd uimode night {"yes" if k % 2 == 0 else "no"}'); time.sleep(2.5)
        sh(f'am send-trim-memory {pkg} RUNNING_CRITICAL'); sh(f'kill -10 {pid(pkg)}'); time.sleep(4); m2 = memoire(pkg); fuite(pkg); note(f'{nom} : fuite', f'{nom} : écran recréé 12 fois (mode sombre) : pas de fuite de mémoire', 'OK' if m2['activites'] <= 2 else 'BUG', dict(apres=m2, note='activites = nombre d’écrans gardés en mémoire, 1 est normal'))
        for g_ in (11, 22, 33):
            m = L().m(); x = sh(f'monkey -p {pkg} -s {g_} --throttle 40 --pct-syskeys 0 --pct-appswitch 5 --ignore-security-exceptions -v 6000', timeout=700); f = re.search(r'Events injected: (\d+)', x); c = plantages(m, f'{nom} monkey {g_}'); note(f'{nom} : monkey {g_}', f'{nom} : Android Monkey, 6000 gestes au hasard (tirage {g_})', 'BUG' if c or 'CRASH' in x or 'NOT RESPONDING' in x else 'OK', dict(gestes=f and f.group(1), fin=x.strip().split('\n')[-1][:150], conversations_ouvertes_en_meme_temps=len(G().vivants()))); raccrocher(); sh('settings put system accelerometer_rotation 0; svc wifi enable; svc data enable'); accessibilite(pkg); ouvrir(pkg); time.sleep(4)
        note(f'{nom} : après', f'{nom} : après Monkey, l’appli répond encore', 'OK' if pid(pkg) and pkg in haut() else 'BUG', dict(memoire=memoire(pkg), devant=haut())); stop(pkg)

def s_charge():
    """2 000 contacts, processeur au repos, batterie, mémoire après 25 discussions."""
    neuf(T, cle=True); contacts(2000); m = L().m(); nb = sh('content query --uri content://com.android.contacts/data/phones --projection display_name | grep -c Personne').strip(); ex = sh('content query --uri content://com.android.contacts/data/phones --projection display_name | grep -c "Numero1234$"').strip(); ouvrir(T); time.sleep(12); c = reparler(); t = time.time(); r = G().outil('appeler', nom='Personne Numero1234', moyen='telephone'); note('2000-contacts', '2 000 contacts : le bon est trouvé, et vite', 'OK' if r and 'Numero1234' in r else 'BUG', dict(secondes=round(time.time() - t, 2), reponse=(r or '')[:120], dans_le_telephone=nb, existe=ex, memoire=memoire(T)))
    v = G().vivant(); v and G().fermer(1000, ''); time.sleep(4); stop(T); ouvrir(T); time.sleep(8); m0 = memoire(T)
    for k in range(25):
        n = len(G().c); toucher(); c = G().attendre(n, 10)
        if c: time.sleep(1.5); G().outil('terminer_conversation', timeout=5); attendre(lambda: c['fini'], 8); time.sleep(0.6)
    time.sleep(5); note('25-discussions', '25 discussions de suite : toutes démarrent, la mémoire ne gonfle pas', 'OK' if memoire(T)['mo'] < m0['mo'] * 1.6 + 40 and len(G().vivants()) == 0 else 'BUG', dict(avant=m0, apres=memoire(T), discussions=len([1 for c in G().c if c.get('pret')]), encore_ouvertes=len(G().vivants())))
    def cpu(p): x = [l for l in sh('top -b -n 2 -d 5 -o %CPU,ARGS', timeout=60).split('\n') if p in l]; return x[-1].split()[:1] if x else []
    for pkg in (N, T):
        neuf(pkg, cle=pkg == T); ouvrir(pkg); time.sleep(20); x = sh(f'dumpsys cpuinfo | grep {pkg}'); a = cpu(pkg); accueil(); time.sleep(15); b = cpu(pkg); note('processeur ' + pkg, 'Processeur au repos (écran de la dame / en arrière-plan)', 'INFO', dict(pour_cent_d_un_coeur_devant=a, arriere_plan=b, cpuinfo=x.strip()[:200])); stop(pkg)
    sh('dumpsys batterystats --reset'); 

def s_endurance():
    """Une vraie longue discussion : 17 minutes (Google coupe à 15), puis 5 minutes de silence."""
    prete(); c = discuter(); m0 = memoire(T); t = time.time(); n0 = len(G().c)
    while time.time() - t < 17 * 60:
        v = G().vivant()
        if v: G().entendu('Hajja raconte son histoire numéro %d' % (time.time() - t)); G().dire('Sofia répond longuement', 5000)
        time.sleep(18)
    coup = [(round(x['t'] - t), x['textes'][0][1][:60] if x['textes'] else 'reprise sans rien dire') for x in G().c[n0:]]; note('17-minutes', 'Discussion de 17 minutes : la coupure de Google à 14-15 min passe inaperçue', 'OK' if G().vivant() and len(coup) == 1 else 'BUG', dict(reprises=coup, vivante=bool(G().vivant()), memoire_avant=m0, memoire_apres=memoire(T)))
    c = G().vivant(); t = time.time(); x = attendre(lambda: c and c['fini'], 420, 1); r = [y[1][:90] for y in c['textes'] if 'repose' in y[1]] if c else []; note('repos', '5 minutes de silence : Sofia dit qu’elle se repose et coupe le micro', 'OK' if x and r else 'BUG', dict(apres_s=round(time.time() - t), message=r)); n = len(G().c); toucher(); note('repos-toucher', 'Après le repos : un toucher et elle répond', 'OK' if G().attendre(n, 8) else 'BUG', '')

def s_avatar():
    """Le vrai visage de Sofia (Duix), téléchargé pour de vrai, dans l'émulateur : bouge-t-il toujours ?"""
    neuf(T, cle=True, plus={'ecran': {'textes': True}}); banc.hotes(avatar=True); contacts(); m0 = memoire(T); t = time.time(); ouvrir(T); d = 0
    while time.time() - t < 420 and d < 0.25: time.sleep(10); d = bouge()
    note('visage', 'Le visage de Sofia se télécharge, s’affiche et bouge', 'OK' if d >= 0.25 else 'BUG', dict(secondes=round(time.time() - t), mouvement=d, memoire=memoire(T))); photo('avatar'); time.sleep(15)
    def vif(ident, titre): d = max(bouge(), bouge()); photo('avatar-' + ident); note('visage-' + ident, titre, 'OK' if d >= 0.25 else 'BUG', dict(mouvement=d))
    for k in range(5): accueil(); time.sleep(1.5); ouvrir(T); time.sleep(2)
    vif('accueil', 'Après 5 allers-retours sur l’écran d’accueil : Sofia bouge encore')
    for k in range(5): ecran(False); time.sleep(2); ecran(True); time.sleep(2)
    v = G().vivant(); v and G().fermer(1000, ''); time.sleep(3); vif('ecran', 'Après 5 extinctions de l’écran : Sofia bouge encore')
    c = reparler(20); 
    if c: time.sleep(2); G().dire('Bonjour Hajja, comment vas-tu ?', 6000); time.sleep(1.5); vif('parle', 'Pendant qu’elle parle'); G().auto = False; G().dire('Une très longue histoire', 12000); time.sleep(2); toucher(); time.sleep(0.5); x = time.time(); r = G().outil('heure_et_date', timeout=20); G().auto = True; note('visage-couper', 'Couper la parole avec le visage animé : elle réagit tout de suite', 'OK' if r and time.time() - x < 2 else 'BUG', dict(delai_s=round(time.time() - x, 1)))
    c = reparler(20); G().outil('ouvrir_application', nom='TikTok'); time.sleep(12); photo('avatar-tiktok'); a = haut(); d = bouge(); note('visage-tiktok', 'Sofia par-dessus TikTok bouge', 'OK' if d >= 0.05 else 'INFO', dict(devant=a, mouvement=d)); toucher(); time.sleep(6); vif('retour-tiktok', 'Retour de TikTok : Sofia bouge')
    sh('cmd uimode night yes'); time.sleep(6); vif('sombre', 'Après le passage en mode sombre : Sofia bouge'); sh('cmd uimode night no'); x = [l for l in sh('top -b -n 2 -d 5 -o %CPU,ARGS', timeout=60).split('\n') if T in l]; note('visage-charge', 'Charge du téléphone avec le visage animé', 'INFO', dict(avant=m0, memoire=memoire(T), processeur=x[-1].split()[:1] if x else None, note='émulateur : puce différente d’un vrai téléphone')); banc.hotes()

def s_maj():
    """Mise à jour par-dessus l'appli : réglages, clé, rappels, accessibilité gardés ?"""
    neuf(T, cle=True); r, t = rappel_prefs(T, 7200, 'prends tes cachets', unique=False); poser(T, [r]); a0 = [hm(x) for x in alarmes(T)]; accueil(); x = adb('install', '-r', '-t', 'apks/t.apk', timeout=200).strip().split('\n')[-1]; time.sleep(12); a1 = [hm(x) for x in alarmes(T)]; ac = bool(re.search(r'Bound services:\{Service\[', sh('dumpsys accessibility | grep "Bound services"'))); note('mise-a-jour', 'Mise à jour de l’appli : clé, rappels et accessibilité sont gardés', 'OK' if a0 and a0 == a1 and CLE in lire_prefs(T, 'ia') and ac else 'BUG', dict(installation=x, alarmes_avant=a0, apres=a1, cle=CLE in lire_prefs(T, 'ia'), accessibilite=ac))
    stop(T, False); time.sleep(3); x = sh('settings get secure enabled_accessibility_services').strip(); note('forcer-arret', 'Bouton « Forcer l’arrêt » d’Android', 'INFO', dict(accessibilite_apres=x or 'coupée par Android', alarmes=[hm(x) for x in alarmes(T)]))

def s_arabe():
    """Téléphone réglé en arabe."""
    sh('setprop persist.sys.locale ar-DZ; settings put system system_locales ar-DZ; setprop ctl.restart zygote'); time.sleep(25); attendre(lambda: sh('getprop sys.boot_completed').strip() == '1' and 'topResumed' in sh('dumpsys activity activities | grep topResumed'), 120, 2); time.sleep(25); banc.log.lancer(); neuf(N); banc.DEJA.clear(); contacts(); nb = sh('content query --uri content://com.android.contacts/data/phones --projection display_name | grep -c Row').strip(); print('contacts', nb); ouvrir(N); time.sleep(8); m = L().m(); cmd(N, 'quelle heure est-il'); time.sleep(6); v = L().voix(m); note('arabe-heure', 'Téléphone en arabe : l’heure est dite', 'OK' if any('Il est' in y for y in v) else 'BUG', dict(langue=sh('getprop persist.sys.locale').strip(), voix=v)); cmd(N, 'appelle Samia'); a = attendre(lambda: tel() == 'en appel', 12); time.sleep(4); toucher(); f = attendre(lambda: tel() == 'libre', 10); note('arabe-raccrocher', 'Téléphone en arabe : appeler puis raccrocher en touchant', 'OK' if a and f else 'BUG', dict(appel=bool(a), raccroche=bool(f))); photo('arabe'); time.sleep(4); accueil(); time.sleep(2); adb('emu', 'gsm', 'call', '0639980001'); attendre(lambda: tel() == 'sonne', 8); time.sleep(4); photo('arabe-sonne'); toucher(); d = attendre(lambda: tel() == 'en appel', 9); note('arabe-decrocher', 'Téléphone en arabe : décrocher en touchant', 'OK' if d else 'BUG', tel()); adb('emu', 'gsm', 'cancel', '0639980001'); raccroche = sh('input keyevent ENDCALL') if tel() != 'libre' else ''
    ecran(True); neuf(T, cle=True); ouvrir(T); time.sleep(8); c = discuter(); r = G().outil('heures_priere') if c else None; note('arabe-prieres', 'Téléphone en arabe : heures de prière', 'OK' if r and '07:23' in r else 'BUG', r); r = G().outil('programmer_rappel', quoi='prends tes cachets', quoi_arabe='x', dans_minutes=1) if c else None; note('arabe-rappel', 'Téléphone en arabe : rappel', 'OK' if r and 'PAS ENCORE' in r else 'BUG', r)
