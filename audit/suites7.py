"""Version 30 : le logo Nour vivant suit la voix, sans gêner le toucher, le micro ni les appels."""
from banc import *
from suites import G, L, prete, reparler, raccrocher
from suites4 import attends_sonne
import struct, math, banc
N1 = '0639980001'
def syllabes():
    v = []
    for i in range(24000):
        t = i / 24000; e = abs(math.sin(math.pi * t * 4.5)) ** .7
        v.append(int(9000 * e * math.sin(2 * math.pi * 210 * t)))
    return struct.pack('<24000h', *v)
def mesures(m): return [re.sub(r'^.*?LogoVivant\s*:\s*', '', x[1])[:150] for x in L().depuis(m, 'LogoVivant')]
def erreurs(m): return [x for x in mesures(m) if 'sans mouvement' in x and 'trop lent' not in x and 'pas de carte' not in x]

def s_logo():
    """Ce téléphone virtuel n'a pas de carte graphique : le logo reste sans mouvement tout de suite, et rien n'est ralenti."""
    G().pcm = syllabes(); G().dit_ms = 900; m = L().m(); neuf(T, cle=True); contacts(); t = time.time(); ouvrir(T)
    d = attendre(lambda: [x for x in mesures(m) if 'pas de carte graphique' in x], 40, .2); note('sans-carte', 'Pas de carte graphique : logo sans mouvement, tout de suite', 'OK' if d and time.time() - t < 12 else 'BUG', dict(secondes=round(time.time() - t, 1), journal=mesures(m)[-4:])); time.sleep(1); photo('1-repos')
    t = time.time(); c = discuter(); note('ouverture', 'Toucher : la discussion s’ouvre', 'OK' if c else 'BUG', dict(secondes=round(time.time() - t, 2)))
    n = len(c['textes']); G().dire('Bonjour Hajja', 9000); time.sleep(2.5); a0 = c['audio']; time.sleep(2); note('micro', 'Le micro continue pendant qu’elle parle', 'OK' if c['audio'] - a0 >= 17 else 'BUG', dict(morceaux_en_2_s=c['audio'] - a0))
    mb = L().m(); t = time.time(); toucher(); d = L().attendre('SonsNour.*fin', 6, mb); note('toucher', 'Toucher pendant qu’elle parle : elle s’arrête', 'OK' if d and time.time() - t < 1.5 else 'BUG', dict(secondes=round(time.time() - t, 2)))
    for k in range(6): discuter(); time.sleep(1.5); G().dire('phrase', 4000); time.sleep(.4); toucher(); time.sleep(1.2)
    discuter()
    time.sleep(3); note('coupures', 'Six arrêts de suite, puis elle se rouvre', 'OK' if G().vivant() else 'BUG', dict(vivant=bool(G().vivant())))
    fils = sh(f'ps -T -p {pid(T)} | grep -c voixSortie').strip(); note('un-seul-son', 'Un seul haut-parleur ouvert', 'OK' if fils == '1' else 'BUG', fils)
    G().fermer(); time.sleep(4); fils = sh(f'ps -T -p {pid(T)} | grep -c voixSortie').strip(); note('son-ferme', 'Discussion coupée : le haut-parleur est rendu', 'OK' if fils == '0' or G().vivant() else 'BUG', dict(fils=fils, reprise=bool(G().vivant())))
    # Le réglage automatique, forcé : ici chaque image est beaucoup trop lente
    m = L().m(); t = time.time(); prete(plus={'logo': {'mode': 2}}); d = attendre(lambda: [x for x in mesures(m) if 'trop lent' in x], 40, .2); note('retrait', 'Trop lent : le logo s’allège puis reste sans mouvement', 'OK' if d and not erreurs(m) else 'BUG', dict(secondes=round(time.time() - t, 1), journal=mesures(m)[-6:]))
    # Si la carte graphique faisait planter l'appli pendant la préparation : après deux fois, plus d'animation, et l'appli marche
    neuf(T, cle=True, plus={'logo': {'mode': 2}}); contacts(); morts = []
    for k in range(2):
        ouvrir(T); d = attendre(lambda: 'name="departs" value="%d"' % (k + 1) in sh(f'run-as {T} cat shared_prefs/logo.xml'), 12, .15); sh(f'run-as {T} kill -9 {pid(T)}'); morts.append(bool(d)); time.sleep(3)
    m = L().m(); accessibilite(None); accessibilite(T); accueil(); ouvrir(T); time.sleep(7); c = discuter(); photo('2-garde'); note('garde', 'La carte graphique plante deux fois : logo sans mouvement, l’appli s’ouvre et parle', 'OK' if all(morts) and c and not mesures(m) else 'BUG', dict(plantages=morts, discussion=bool(c), journal=mesures(m), reglages=sh(f'run-as {T} cat shared_prefs/logo.xml')[-120:]))

def s_dessin():
    """Finesse imposée (petite) : on regarde le vrai dessin d'Android à chaque étape."""
    G().pcm = syllabes(); G().dit_ms = 900; m = L().m(); prete(plus={'logo': {'mode': 200}}); time.sleep(6); photo('1-repos'); b0 = bouge()
    c = discuter(); time.sleep(3); photo('2-ecoute'); G().dire('Bonjour Hajja', 9000); time.sleep(.55); photo('3-fusion'); time.sleep(1.5); photo('4-parle'); b1 = bouge(); photo('5-parle'); time.sleep(9); photo('6-apres')
    note('dessin', 'La carte graphique accepte le logo et il bouge', 'BUG' if erreurs(m) or not mesures(m) or b1 < .3 else 'OK', dict(repos=b0, parole=b1, journal=mesures(m)[-6:]))
    note('memoire', 'Mémoire', 'INFO', str(memoire(T))); G().outil('ouvrir_application', nom='TikTok'); time.sleep(7); photo('7-tiktok'); toucher(); time.sleep(5); photo('8-pause')
    accueil(); time.sleep(1)
    for k in range(12): ouvrir(T); time.sleep(.8); accueil(); time.sleep(.6)
    ouvrir(T); time.sleep(5); photo('11-retour'); note('retours', 'Douze retours à l’écran d’accueil : le logo revient et bouge', 'OK' if not erreurs(m) and bouge() > .02 else 'BUG', mesures(m)[-3:]); note('memoire2', 'Mémoire après', 'INFO', str(memoire(T)))
    f1 = sh(f'ps -T -p {pid(T)} | grep -c logoVivant').strip(); note('un-seul-fil', 'Un seul fil de dessin', 'OK' if f1 == '1' else 'BUG', f1)
    ecran(False); time.sleep(3); u = lambda: int(sh(f'cat /proc/{pid(T)}/stat').split(')')[1].split()[11]); a = u(); time.sleep(10); b = u(); note('ecran-eteint', 'Écran éteint : le logo ne travaille plus', 'OK' if b - a < 60 else 'BUG', dict(centiemes_de_seconde_en_10_s=b - a)); ecran(True); time.sleep(3); photo('12-rallume')
    sh('cmd uimode night yes'); time.sleep(5); photo('13-mode-sombre'); f2 = sh(f'ps -T -p {pid(T)} | grep -c logoVivant').strip(); note('mode-sombre', 'Passage en mode sombre : toujours un seul logo', 'OK' if f2 == '1' and not erreurs(m) else 'BUG', dict(fils=f2, journal=mesures(m)[-2:])); sh('cmd uimode night no')

def s_personne():
    """Samia, Hocine, puis encore Samia sur WhatsApp : c'est toujours la bonne personne qui est appelée."""
    for pkg, nom in ((N, 'Assistant Maman'), (T, 'Maman TEST Gemini')):
        stop(N, False); stop(T, False); neuf(pkg, cle=pkg == T); contacts(); stop('com.whatsapp', False); wa('raccroche'); ouvrir(pkg); time.sleep(6)
        def appel(qui, mode='raccroche'):
            wa(mode); time.sleep(1); m = L().m(); t = time.time()
            if pkg == N: ouvrir(pkg); time.sleep(1.5); m = L().m(); t = time.time(); cmd(pkg, 'WhatsApp ' + qui)
            else: reparler(); m = L().m(); t = time.time(); G().outil('appeler', nom=qui, moyen='whatsapp'); G().outil('confirmer_appel')
            a = L().attendre(r'APPEL .faux. vers', 18, m); n = re.search(r'vers (\d+)', a[1]).group(1) if a else 'aucun appel'; d = round(time.time() - t, 1); time.sleep(3.5); wa('raccroche'); time.sleep(5); return n, d
        voulu = [('Samia', '33639980001'), ('Hocine Cousin', '33639980020'), ('Samia', '33639980001'), ('Hocine Cousin', '33639980020'), ('Hocine Cousin', '33639980020'), ('Samia', '33639980001')]
        r = [(q, n, *appel(q)) for q, n in voulu]; note(f'{nom} : bonne personne', f'{nom} : six appels WhatsApp de suite, toujours la bonne personne', 'OK' if all(x[1] == x[2] for x in r) else 'BUG', [dict(demande=x[0], appele=x[2], juste=x[1] == x[2], secondes=x[3]) for x in r])
        n, d = appel('Samia', 'muet'); note(f'{nom} : discussion muette', f'{nom} : WhatsApp affiche ses boutons tard et sans le signaler : l’appel part quand même', 'OK' if n == '33639980001' else 'BUG', dict(appele=n, secondes=d)); stop(pkg, False)

def s_repete():
    """Version 33 : toucher = seulement un bip. Aucune phrase d'accueil."""
    prete(); m = L().m(); c = discuter(); time.sleep(3); note('accueil', 'Toucher pour parler : aucune phrase, seulement le bip', 'OK' if not c['textes'] and sons(m) == ['parle'] else 'BUG', dict(textes=[y[:80] for _, y in c['textes']], sons=sons(m)))
    m = L().m()
    for k in range(5): time.sleep(2); n = len(G().c); toucher(); f = attendre(lambda: c['fini'], 5); toucher(); c = G().attendre(n, 10) or c; time.sleep(1.5)
    note('repete', 'Cinq fois : un toucher l’arrête, un toucher la rouvre avec un bip, aucune phrase', 'OK' if not c['textes'] and sons(m).count('parle') == 5 and 'erreur' not in sons(m) and c['fini'] is None else 'BUG', dict(sons=sons(m), textes=len(c['textes'])))
    m = L().m(); G().dire('Une longue phrase', 9000); time.sleep(2); toucher(); time.sleep(3); note('coupe', 'Toucher pendant une longue phrase : elle se tait et se ferme, trois notes', 'OK' if sons(m) == ['fin'] and c['fini'] else 'BUG', sons(m)); c = discuter()
    m = L().m(); G().entendu('TikTok'); G().outil('ouvrir_application', nom='TikTok'); x = L().attendre('TIKTOK devant', 15, m); note('tiktok', 'Puis « TikTok » : TikTok s’ouvre', 'OK' if x else 'BUG', bool(x)); time.sleep(5)
    m = L().m(); n = len(G().c); toucher(); c = G().attendre(n, 12); time.sleep(2.5); s_ = json.dumps(c['setup'], ensure_ascii=False) if c else ''; note('pause', 'Toucher sur TikTok : pause et bip, elle sait que TikTok est en pause', 'OK' if c and not c['textes'] and sons(m) == ['parle'] and 'TikTok en pause' in s_ else 'BUG', dict(textes=c and [y[:80] for _, y in c['textes']], sons=sons(m)))

def sons(m): return [re.sub(r'^.*?SonsNour\s*:\s*', '', x[1])[:60] for x in L().depuis(m, 'SonsNour')]
def double_bas():
    touche_volume(114, 30) if 'VOL' not in vars(banc) else None
    v = banc.VOL; e = lambda x: f'sendevent {v} 1 114 {x}; sendevent {v} 0 0 0'
    sh(f'{e(1)}; sleep 0.05; {e(0)}; sleep 0.15; {e(1)}; sleep 0.05; {e(0)}')

def s_quitter():
    """Version 32 : sons, double volume bas, silence, fermeture vérifiée."""
    prete(); m = L().m(); c = discuter(); time.sleep(5); b = sons(m); note('bip', 'Elle a fini sa phrase : un seul son « tu peux parler »', 'OK' if b == ['parle'] else 'BUG', b)
    m = L().m(); G().dire('Une phrase', 4000); time.sleep(3); a = sons(m); time.sleep(3); b = sons(m); note('bip-apres', 'Pas de son pendant qu’elle parle, un son après', 'OK' if a == [] and b == ['parle'] else 'BUG', dict(pendant=a, apres=b))
    for k in range(20): G().entendu('question'); G().dire('réponse', 500); time.sleep(1.9)
    time.sleep(1); b = sons(m)[1:]; note('vingt', 'Vingt questions de suite sans toucher : vingt sons', 'OK' if len(b) == 20 and set(b) == {'parle'} and c['fini'] is None else 'BUG', dict(sons=len(b), vivante=c['fini'] is None))
    touche_volume(114, 40); time.sleep(1.2); v1 = lire_prefs(T, 'conversation'); note('un-bas', 'Un seul appui : la voix baisse, la discussion continue', 'OK' if c['fini'] is None and '"volume_voix" value="90"' in v1 else 'BUG', c['fini'] is None)
    m = L().m(); G().dire('Une longue phrase', 9000); time.sleep(1.5); t = time.time(); double_bas(); f = attendre(lambda: c['fini'], 6, .05); d = round(time.time() - t, 1); time.sleep(4); r = sh('dumpsys audio | grep -iE "rec update|recording activity" -A3 | tail -5'); v2 = lire_prefs(T, 'conversation'); note('double-bas', 'Volume bas deux fois vite : tout se ferme, son de fin, « Retour à l’accueil »', 'OK' if f and sons(m) == ['fin'] and any('Retour' in x for x in L().voix(m)) and '"volume_voix" value="90"' in v2 and T in haut() else 'BUG', dict(secondes=d, sons=sons(m), voix=L().voix(m), fils=sh(f'ps -T -p {pid(T)} | grep -cE "microConv|voixSortie"').strip()))
    time.sleep(8); note('reste-ferme', 'Après, elle ne se rouvre pas toute seule', 'OK' if not G().vivants() else 'BUG', len(G().vivants())); n = len(G().c); toucher(); c = G().attendre(n, 10); note('rouvre', 'Un toucher : elle reparle', 'OK' if c else 'BUG', bool(c))
    time.sleep(2); m = L().m(); touche_volume(114, 1300); f = attendre(lambda: c['fini'], 6); time.sleep(3); note('long-bas', 'Volume bas appuyé longtemps : la discussion se ferme aussi', 'OK' if f and not G().vivants() and sons(m) == ['fin'] else 'BUG', sons(m))
    ouvrir(T); time.sleep(1); adb('emu', 'gsm', 'call', N1); attends_sonne(); time.sleep(2.5); toucher(); attendre(lambda: tel() == 'en appel', 9); time.sleep(4); double_bas(); time.sleep(3); note('appel', 'Pendant un appel, volume bas deux fois ne raccroche pas', 'OK' if tel() == 'en appel' else 'BUG', tel()); raccrocher(); time.sleep(4)
    neuf(T, cle=True, plus={'conversation': {'silence_s': 10}}); contacts(); ouvrir(T); time.sleep(6); m = L().m(); t = time.time(); c = discuter(); f = attendre(lambda: c['fini'], 90); x = [y[:70] for _, y in c['textes']]; time.sleep(2); note('silence', 'Silence : elle demande une fois, puis se ferme', 'OK' if f and sum('toujours là' in y for _, y in c['textes']) == 1 and sons(m)[-1:] == ['fin'] else 'BUG', dict(secondes=round(time.time() - t), textes=x, sons=sons(m)))
    c = reparler(); attendre(lambda: any('toujours là' in y for _, y in c['textes']), 30); time.sleep(3); G().entendu('oui je suis là'); time.sleep(8); note('silence-reponse', 'Elle répond « oui » : la discussion continue', 'OK' if c['fini'] is None else 'BUG', c['fini'] is None)

def s_tv():
    """Version 33 : elle finit sa phrase avant d'ouvrir la télé, la page PLAY TV est cachée, puis elle dit « c'est bon »."""
    import suites2; prete(); rid = lambda: 'voile}' in sh('dumpsys window windows')
    G().apres_ms = 9000; suites2.dz(attente=12000, play=2000); c = discuter(); time.sleep(3); m = L().m(); t = horloge(); G().outil('mettre_chaine', nom='Canal Algérie')
    o = L().attendre('DZTV ouverte', 25, m); note('phrase', 'Phrase de 9 secondes : dite en entier avant d’ouvrir la télé', 'OK' if o and 9 <= o[0] - t <= 13 else 'BUG', dict(ouverte_apres_s=o and round(o[0] - t, 1)))
    p = L().attendre('bouton PLAY TV affiche', 15, m); time.sleep(.2); r1 = rid(); photo('1-play-tv'); a = L().attendre('DZTV PLAY TV', 10, m); time.sleep(2); r2 = rid(); photo('2-liste'); note('cache', 'La page PLAY TV et la liste sont cachées par le logo', 'OK' if r1 and r2 else 'BUG', dict(pendant=[r1, r2], appui_apres_s=p and a and round(a[0] - p[0], 1)))
    x = L().attendre('image et son partis', 60, m); time.sleep(3.5); r3 = rid(); photo('3-chaine'); foc = [y for y in L().depuis(m, 'requestAudioFocus.*USAGE_MEDIA/CONTENT_TYPE_SPEECH') if x and y[0] > x[0] - 1.5]; note('ouvert', 'La chaîne part, le logo reste, elle dit « c’est bon »', 'OK' if x and r3 and foc else 'BUG', dict(rideau=r3, dit_apres_s=foc and round(foc[-1][0] - x[0], 1), total_s=x and round(x[0] - t, 1)))
    time.sleep(4); z = []
    for haut_ in (True, True, False): m = L().m(); g0 = len(G().c); glisser(haut_); x = L().attendre('image et son partis', 45, m); time.sleep(6); z.append(dict(chaine=bool(x), phrases=len(L().depuis(m, 'requestAudioFocus.*USAGE_MEDIA/CONTENT_TYPE_SPEECH')) + len(L().voix(m)), google=len(G().c) - g0))
    note('zapper', 'Trois changements de chaîne avec le pouce : la chaîne change, aucune phrase', 'OK' if all(y['chaine'] and not y['phrases'] for y in z) else 'BUG', z)
    time.sleep(3); n = len(G().c); toucher(); c = G().attendre(n, 12); note('toucher-tv', 'Un toucher : la télé s’arrête, elle revient', 'OK' if c and T in haut() and not rid() else 'BUG', haut())
    G().apres_ms = 900; suites2.dz(attente=999999); c = reparler(); m = L().m(); G().outil('mettre_chaine', nom='Samira'); L().attendre('PLAY TV affiche', 20, m); time.sleep(4); r = rid(); adb('emu', 'gsm', 'call', N1); attends_sonne(); time.sleep(3); r1 = rid(); photo('4-sonne'); note('appel-tv', 'Ça sonne pendant l’attente : le logo reste, avec l’hologramme', 'OK' if r and r1 else 'BUG', dict(avant=r, pendant=r1)); adb('emu', 'gsm', 'cancel', N1); time.sleep(3); accueil(); time.sleep(3); note('parti', 'Bouton rond : plus rien par-dessus l’écran', 'OK' if not rid() else 'BUG', rid()); suites2.dz()

def s_batterie():
    """Version 35 : la batterie, sans « Hajja », jamais la nuit, jamais pendant un appel."""
    from suites2 import regler_heure; h = lambda x: regler_heure(int(sh(f'date -d "2026-12-24 {x}:00" +%s').strip())); niv = lambda n: sh(f'dumpsys battery set level {n}')
    h('10:00'); sh('dumpsys battery set level 60; dumpsys battery unplug'); prete(); accueil(); time.sleep(6); res = {}
    def pas(nom, f, d=7): m = L().m(); f(); time.sleep(d); res[nom] = L().voix(m); return m
    m17 = L().m()
    for n in (31, 30, 29, 15, 14, 7, 6): pas(str(n), lambda: niv(n))
    pas('branche', lambda: sh('dumpsys battery set ac 1')); pas('branche-40', lambda: niv(40)); pas('debranche', lambda: sh('dumpsys battery unplug')); pas('30-encore', lambda: niv(30))
    ok = all(len(res[k]) == 1 for k in ('30', '15', '7', 'branche', '30-encore')) and not any(res[k] for k in ('31', '29', '14', '6', 'branche-40', 'debranche')) and 'Hajja' not in str(res)
    note('batterie', '30, 15, 7 % : une phrase chacun ; branché : une phrase', 'OK' if ok else 'BUG', res); note('batterie-son', 'Android ne coupe pas ce son', 'OK' if not durci(m17) else 'BUG', durci(m17))
    sh('dumpsys battery set ac 1'); time.sleep(6); h('23:00'); sh('dumpsys battery unplug'); res = {}; pas('nuit-12', lambda: niv(12)); m = L().m(); h('08:05'); niv(11); time.sleep(8); res['matin'] = L().voix(m); note('nuit', 'La nuit : silence ; le matin : elle prévient', 'OK' if not res['nuit-12'] and len(res['matin']) == 1 else 'BUG', res)
    sh('dumpsys battery set ac 1'); time.sleep(6); h('12:00'); sh('dumpsys battery unplug'); niv(28); time.sleep(7); m = L().m(); h('21:02'); niv(27); time.sleep(7); a = L().voix(m); m = L().m(); niv(26); time.sleep(6); note('soir', 'À 21 h : une dernière fois avant la nuit', 'OK' if len(a) == 1 and not L().voix(m) else 'BUG', dict(a_21h=a, apres=L().voix(m)))
    h('14:00'); ouvrir(T); time.sleep(3); adb('emu', 'gsm', 'call', N1); attends_sonne(); time.sleep(2.5); toucher(); attendre(lambda: tel() == 'en appel', 9); m = L().m(); niv(14); time.sleep(8); a = L().voix(m); raccrocher(); time.sleep(22); note('appel-batterie', 'Pendant un appel : rien ; après : elle prévient', 'OK' if not a and len(L().voix(m)) == 1 else 'BUG', dict(pendant=a, apres=L().voix(m)))
    ouvrir(T); time.sleep(2); c = discuter(); time.sleep(2); m = L().m(); niv(6); time.sleep(6); note('discussion-batterie', 'Pendant une discussion : c’est elle qui le dit', 'OK' if any('MESSAGE DU TÉLÉPHONE' in y for _, y in c['textes']) and not L().voix(m) and c['fini'] is None else 'BUG', [y[:120] for _, y in c['textes']])
    t = horloge(); m = L().m(); G().outil('ouvrir_application', nom='TikTok'); x = L().attendre('TIKTOK devant', 12, m); note('tiktok-vite', '« TikTok » : ouvert tout de suite, sans phrase', 'OK' if x and x[0] - t < 4 else 'BUG', x and round(x[0] - t, 1)); sh('dumpsys battery reset')
