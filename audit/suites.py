import sys, banc
from banc import *
def G(): return banc.g
def L(): return banc.log

# =====================================================================================================  Assistant Maman (appli normale) : commandes
def jouer_cmd(pkg, phrase, attente=4.5):
    m = L().m(); cmd(pkg, phrase); fin = time.time() + attente + 2; enr = False
    while time.time() < fin: enr = enr or any(x[0] == 'MediaPlayer' and x[1] == 'started' for x in joueurs(pkg)); time.sleep(0.25)
    v = L().voix(m) + (['(phrase enregistrée de la dame)'] if enr else [])
    return dict(voix=v, autres=[x for _, x in L().audit(m, r'^(?!VOIX|MICRO|BANC)')], haut=haut(), tel=tel())
def raccrocher():
    if tel() != 'libre': sh('input keyevent ENDCALL'); attendre(lambda: tel() == 'libre', 6)
def journal_appels(): return re.findall(r'number=([^,]*)', sh('content query --uri content://call_log/calls --projection number:date --sort "date DESC"'))[:3]

def demarrage(pkg):
    v = []
    for i in range(4):
        stop(pkg); time.sleep(1); x = sh(f'am start -W -n {pkg}/fr.maman.vocal.MainActivity'); k = re.search(r'TotalTime: (\d+)', x); v.append(int(k.group(1)) if k else -1); time.sleep(3)
    note('demarrage', 'Temps d’ouverture de l’appli (ms)', 'OK' if max(v) < 5000 else 'ATTENTION', dict(ms=v, note='émulateur, un vrai téléphone est différent')); photo('ouverture')

def s_commandes():
    neuf(N); contacts(); demarrage(N)
    voix = lambda *m: lambda r: any(all(k.lower() in x.lower() for k in m) for x in r['voix'])
    au = lambda m: lambda r: any(re.search(m, x) for x in r['autres'])
    T_ = [('quelle heure est-il', voix('Il est'), 'donne l’heure'), ('quel jour on est', voix('Nous sommes le'), 'donne la date'), ('aide', voix('Dites'), 'explique'), ('test', voix('contacts'), 'compte les contacts'),
          ('WhatsApp Samia', au(r'APPEL \(faux\) vers 33639980001 video=false'), 'appel WhatsApp vers Samia', 10), ('WhatsApp Nadia', voix('WhatsApp'), 'dit que Nadia n’a pas WhatsApp'),
          ('WhatsApp', lambda r: 'com.whatsapp' in r['haut'], 'ouvre WhatsApp'), ('appelle Farid', voix('plusieurs'), 'demande quel Farid'), ('WhatsApp Hocine Voisin', lambda r: not any('33639980020' in x for x in r['autres']), 'Hocine Voisin n’a pas WhatsApp : n’appelle pas un AUTRE Hocine', 10), ('appelle Leila', voix('plusieurs'), '2 personnes différentes nommées Leila : demande laquelle'),
          ('appelle Bertrand', voix('enregistrée'), 'dit que le contact n’existe pas'), ('appelle', voix('enregistrée'), 'demande le prénom'), ('TikTok', au('TIKTOK devant'), 'ouvre TikTok'), ('tic tac', au('TIKTOK devant'), 'ouvre TikTok même mal prononcé'),
          ('TikTok chats', au('TIKTOK cherche « chats »'), 'cherche dans TikTok', 14), ('blablabla', voix('enregistrée'), 'dit qu’elle n’a pas compris'), ('télé', voix('Aucune chaîne'), 'explique qu’aucune chaîne n’est choisie'), ('mets La Mecque', voix('Aucune chaîne'), 'explique'),
          ('bilan des chaînes', voix('chaînes disponibles'), 'bilan'), ('regarde', voix('clé Gemini'), 'dit qu’il manque la clé')]
    for x in T_:
        ph, ok, t = x[:3]; r = jouer_cmd(N, ph, x[3] if len(x) > 3 else 4.5)
        if r['tel'] != 'libre': r['journal'] = 'un appel est parti'; raccrocher()
        if ph == 'TikTok chats': r['couche_dame_par_dessus'] = couches(N); r['touchers_recus_par_tiktok'] = [x for x in r['autres'] if 'toucher en' in x]; photo('tiktok-chats')
        note('cmd ' + ph, f'« {ph} » : {t}', 'OK' if ok(r) else 'BUG', r); sh('input keyevent BACK') if 'regarde' in ph else None; wa('raccroche') if 'WhatsApp' in ph else None; time.sleep(1)
    # appels téléphone (réseau simulé par l'émulateur, numéros de fiction)
    for ph, num, t in [('appelle Samia', '0639980001', 'appelle Samia'), ('appelle Farid Beta', '0639980004', 'appelle le bon Farid'), ('appelle Zoé Anaïs', '639980011', 'nom avec accents et tiret'), ('appelle محمد', '0639980007', 'contact écrit en arabe'), ('appelle Omar', '0639980010', 'nom avec un emoji'), ('Samia', '0639980001', 'prénom seul')]:
        avant = journal_appels(); r = jouer_cmd(N, ph, 6); r['tel2'] = attendre(lambda: tel() != 'libre' and tel(), 4) or 'libre'; photo('appel-' + num) if num == '0639980001' and ph.startswith('app') else None
        raccrocher(); time.sleep(1.5); r['journal'] = journal_appels(); ok = bool(r['journal']) and re.sub(r'\D', '', r['journal'][0])[-9:] == num[-9:] and (r['tel2'] != 'libre' or avant != r['journal'])
        note('appel ' + ph, f'« {ph} » : {t}', 'OK' if ok else 'BUG', r)
    r = jouer_cmd(N, 'appelle Yasmina', 6); r['journal'] = journal_appels(); r['ecran'] = haut(); photo('appel-sans-numero'); raccrocher()
    note('appel-sans-numero', '« appelle Yasmina » : contact WhatsApp sans numéro de téléphone', 'OK' if any('Yasmina' in x or 'num' in x.lower() for x in r['voix']) and 'maman' in r['ecran'] else 'BUG', r); accueil()

def s_appels():
    """Décrocher et raccrocher, en touchant n'importe où."""
    neuf(N); contacts(); ouvrir(N); time.sleep(4)
    # 1. appel lancé par la voix, raccroché en touchant
    cmd(N, 'appelle Samia'); a = attendre(lambda: tel() == 'en appel', 12); time.sleep(4); c = couches(N); t = time.time(); toucher(); f = attendre(lambda: tel() == 'libre', 10); note('raccrocher-toucher', 'Toucher l’écran pendant un appel : raccroche', 'OK' if a and f else 'BUG', dict(appel=bool(a), couche_dame=c, raccroche_s=round(time.time() - t, 1) if f else None)); photo('pendant-appel')
    time.sleep(4); note('retour-apres-appel', 'Après l’appel, la dame revient devant', 'OK' if N in haut() else 'BUG', haut()); raccrocher()
    # 2. appel entrant, la dame à l'écran
    for nom, prep in [('dame à l’écran', lambda: ouvrir(N)), ('écran d’accueil du téléphone', accueil), ('pendant TikTok', lambda: cmd(N, 'TikTok')), ('écran éteint', lambda: (ouvrir(N), time.sleep(2), ecran(False)))]:
        prep(); time.sleep(5); m = L().m(); adb('emu', 'gsm', 'call', '0639980001'); s = attendre(lambda: tel() == 'sonne', 8); time.sleep(4); photo('sonne-' + nom.split()[0]); c = couches(N); h = haut(); t = time.time(); toucher(); d = attendre(lambda: tel() == 'en appel', 9)
        note('decrocher ' + nom, f'Appel entrant ({nom}) : toucher l’écran décroche', 'OK' if s and d else 'BUG', dict(sonne=bool(s), couche_dame=c, devant=h, decroche_s=round(time.time() - t, 1) if d else None, tel=tel()))
        time.sleep(4); toucher(); f = attendre(lambda: tel() == 'libre', 9); note('raccrocher ' + nom, f'Puis toucher l’écran raccroche ({nom})', 'OK' if f else 'BUG', dict(raccroche=bool(f)))
        adb('emu', 'gsm', 'cancel', '0639980001'); raccrocher(); ecran(True); time.sleep(4)
    # 3. l'autre personne raccroche avant
    ouvrir(N); time.sleep(3); adb('emu', 'gsm', 'call', '0639980001'); attendre(lambda: tel() == 'sonne', 8); time.sleep(3); adb('emu', 'gsm', 'cancel', '0639980001'); attendre(lambda: tel() == 'libre', 6); time.sleep(5); note('appel-manque', 'L’autre raccroche avant qu’elle réponde : tout redevient normal', 'OK' if N in haut() and couches(N) == 0 else 'BUG', dict(devant=haut(), couches=couches(N)))
    # 4. WhatsApp (faux) : confirmation, bouton absent, appel entrant, l'autre raccroche
    stop('com.whatsapp'); wa('confirmation'); m = L().m(); ouvrir(N); time.sleep(2); cmd(N, 'WhatsApp Samia'); a = L().attendre('APPEL .faux. vers', 14, m); note('wa-confirmation', 'WhatsApp demande « Appeler ? » : l’appli confirme toute seule', 'OK' if a else 'BUG', [x for _, x in L().audit(m, 'WHATSAPP')]); time.sleep(4); toucher(); f = L().attendre('appel termine', 9, m); note('wa-raccrocher', 'Appel WhatsApp : toucher raccroche', 'OK' if f else 'BUG', [x for _, x in L().audit(m, 'WHATSAPP')][-3:]); wa('raccroche'); stop('com.whatsapp'); time.sleep(4)
    stop('com.whatsapp'); wa('sansbouton'); m = L().m(); ouvrir(N); time.sleep(2); m2 = L().m(); cmd(N, 'WhatsApp Samia'); time.sleep(25); v = L().voix(m2); note('wa-sans-bouton', 'WhatsApp ouvert mais bouton d’appel introuvable : la dame le dit et revient', 'OK' if N in haut() or any('march' in x or 'pas pu' in x for x in v) else 'BUG', dict(apres_25_s=haut(), voix=v, whatsapp=[x for _, x in L().audit(m, 'WHATSAPP')])); photo('wa-bloque'); wa('normal'); accueil(); time.sleep(2)
    ouvrir(N); time.sleep(3); m = L().m(); sh('am start -n com.whatsapp/fr.audit.Entrant'); time.sleep(4); c = couches(N); toucher(); d = L().attendre('WHATSAPP decroche', 8, m); time.sleep(4); toucher(); f = L().attendre('appel termine', 9, m); note('wa-entrant', 'Appel WhatsApp entrant : toucher décroche, toucher encore raccroche', 'OK' if d and f else 'BUG', dict(couche=c, journal=[x for _, x in L().audit(m, 'WHATSAPP')])); wa('raccroche'); accueil(); time.sleep(3)
    # 5. après un appel raté, un écran ordinaire avec « Terminer » ne doit pas être pris pour un appel
    stop('com.whatsapp'); wa('sansbouton'); ouvrir(N); time.sleep(2); cmd(N, 'WhatsApp Samia'); time.sleep(16); m = L().m(); sh('am start -n fr.audit.banc/fr.audit.Terminer'); time.sleep(5); c = couches(N); photo('terminer'); k0 = bool(L().audit(m, 'Terminer clique')); toucher(540, 700); time.sleep(3); k = L().audit(m, 'Terminer clique'); note('faux-appel', 'Après un appel raté : un écran ordinaire avec un bouton « Terminer » reste normal', 'BUG' if c or k else 'OK', dict(couche_dame_par_dessus=c, bouton_clique_sans_toucher=k0, bouton_clique_apres_un_toucher_ailleurs=bool(k), note='le toucher était à 540,700, le bouton est au milieu')); wa('normal'); accueil()

def s_micro():
    from suites4 import nouveaux_sons
    neuf(N, plus={'salut': {'jour': 'x'}}); contacts(); ouvrir(N); time.sleep(6)
    def tour(t, prep, attendu, duree=9):
        ouvrir(N); time.sleep(1); sh('am broadcast -n fr.audit.banc/fr.audit.Commandes -a fr.audit.VIDER'); prep(); m = L().m(); h0 = heure(); toucher(); time.sleep(duree); from suites4 import nouveaux_sons; ns = nouveaux_sons(N, h0); v = L().voix(m) + [f'(phrase enregistrée à {x[0]})' for x in ns]; mi = [x for _, x in L().audit(m, 'MICRO|TIKTOK')]; note('micro ' + t, 'Toucher puis parler : ' + t, 'OK' if attendu(v, mi) else 'BUG', dict(voix=v, micro=mi))
    tour('premier toucher du jour (vidéo « Salam »)', lambda: micro(texte='quelle heure est-il'), lambda v, x: any('Il est' in y for y in v), 14)
    tour('deuxième fois (« Oui, hajja »)', lambda: micro(texte='quelle heure est-il'), lambda v, x: any('Il est' in y for y in v) and any('الحاجة' in y or 'hajja' in y for y in v))
    tour('phrase mal comprise puis bonne (2e proposition)', lambda: micro(texte='kel zeur|quelle heure est-il'), lambda v, x: any('Il est' in y for y in v))
    for e, t, k in [(7, 'rien compris', 'enregistrée'), (6, 'silence', 'enregistrée'), (2, 'pas de réseau', 'enregistrée'), (8, 'micro occupé une fois', None), (9, 'micro interdit', 'autoriser')]:
        tour('erreur ' + t, lambda: (micro(erreur=e), micro(texte='quelle heure est-il')), lambda v, x: any((k or 'Il est') in y for y in v), 11)
    ouvrir(N); time.sleep(2); sh('am broadcast -n fr.audit.banc/fr.audit.Commandes -a fr.audit.VIDER'); micro(muet=True); m = L().m(); toucher(); time.sleep(3); h0 = heure(); time.sleep(40); ns = nouveaux_sons(N, h0); v = L().voix(m); note('micro-muet', 'La reconnaissance vocale ne répond jamais : la dame finit par le dire', 'OK' if ns or len(v) > 1 else 'BUG', dict(apres_40_s=v, phrases_enregistrees=ns)); photo('micro-muet'); toucher(); time.sleep(3); note('micro-muet-toucher', 'Toucher encore annule bien', 'OK' if L().audit(m, 'MICRO annule') else 'BUG', [x for _, x in L().audit(m, 'MICRO')])
    # appui long volume + : écoute par-dessus TikTok, trois fois
    cmd(N, 'TikTok'); time.sleep(6); o = []
    for k in range(3): m = L().m(); micro(texte='suivant'); touche_volume(115, 1200); L().attendre('glisse suivante', 9, m); time.sleep(3); o.append([x for _, x in L().audit(m)][:12])
    b = sum(any('glisse suivante' in y for y in x) for x in o); note('volume-long', 'TikTok : appui long sur volume +, « suivant » passe à la vidéo suivante (3 essais)', 'OK' if b == 3 else 'BUG', dict(reussis=b, essais=o))
    m = L().m(); touche_volume(114, 1500); time.sleep(4); note('volume-moins-long', 'TikTok : appui long sur volume − arrête tout et la dame revient', 'OK' if N in haut() else 'BUG', dict(devant=haut(), journal=[x for _, x in L().audit(m)][:10]))
    cmd(N, 'TikTok'); time.sleep(5); m = L().m(); glisser(True); time.sleep(3); glisser(False); time.sleep(3); toucher(); time.sleep(3); note('tete-tiktok', 'TikTok : pouce haut, pouce bas, toucher = suivante, précédente, pause', 'OK' if L().audit(m, 'suivante') and L().audit(m, 'precedente') and L().audit(m, 'toucher centre|pause') else 'BUG', dict(couches=couches(N), journal=[x for _, x in L().audit(m)])); photo('tete-tiktok')

# =====================================================================================================  Sofia (appli de test) : outils
def prete(**k): neuf(T, cle=True, **k); contacts(); ouvrir(T); time.sleep(6)
def reparler(attente=15):
    """Revient sur la dame et reparle avec elle."""
    v = G().vivant()
    if v and T in haut(): return v
    ouvrir(T); time.sleep(1.5); n = len(G().c); v = G().vivant()
    if v: return v
    c = G().attendre(n, 4)               # elle reprend parfois toute seule
    return c or discuter(T, attente)
def devant_pendant(duree, pas=0.4):
    """Quelle appli est devant, seconde par seconde."""
    t0 = time.time(); o = []
    while time.time() - t0 < duree:
        h = haut().split('/')[0]
        if not o or o[-1][1] != h: o.append((round(time.time() - t0, 1), h))
        time.sleep(pas)
    return o

def s_sofia():
    prete(); c = discuter(); photo('conversation')
    if not verifier(bool(c), 'connexion', 'Toucher Sofia : la conversation démarre', dict(connexions=len(G().c), portes=getattr(G(), 'portes', 0), devant=haut())): return
    s = c['setup']; outils = [f['name'] for t in s['tools'] for f in t['functionDeclarations']]
    note('reglages', 'Réglages envoyés à Gemini', 'INFO', dict(modele=s['model'], voix=s['generationConfig'].get('speechConfig'), outils=outils, consigne_caracteres=len(s['systemInstruction']['parts'][0]['text'])))
    time.sleep(3); n0 = c['audio']; time.sleep(3); verifier(c['audio'] - n0 > 15, 'micro-envoye', 'Le micro est bien envoyé en continu', f"{c['audio'] - n0} morceaux de 100 ms en 3 s"); verifier(bool(c['textes']), 'accueil', 'Sofia dit bonjour en premier', [x[1][:90] for x in c['textes']])
    G().dire('Je parle', 4000); time.sleep(1.5); j = joueurs(T); verifier(any(x[1] == 'started' for x in j), 'voix-sortie', 'Sa voix sort du téléphone', j)
    o = G().outil; rend = lambda i, t, r, ok: note(i, t, 'OK' if r and ok(r) else 'BUG', r or 'AUCUNE RÉPONSE en 10 s')
    h = time.strftime('%H'); r = o('heure_et_date'); rend('heure', 'Heure et date', r, lambda x: 'Nous sommes le' in x)
    r = o('heures_priere'); rend('prieres', 'Heures de prière', r, lambda x: all(p in x for p in ('Fajr', 'Dohr', 'Asr', 'Maghrib', 'Isha')))
    for nom, ok, t in [('Samia', lambda x: 'Contact trouvé : Samia' in x, 'contact trouvé, demande confirmation'), ('Farid', lambda x: 'Plusieurs' in x, 'demande quel Farid'), ('Hocine Voisin', lambda x: 'Hocine Voisin' in x, 'il n’a pas WhatsApp, un autre Hocine en a : le bon est trouvé'), ('Leila', lambda x: 'Plusieurs' in x, 'deux personnes différentes nommées Leila : demande laquelle'), ('محمد', lambda x: 'Contact trouvé' in x, 'contact écrit en arabe'), ('Mohamed', lambda x: 'Contact trouvé' in x, 'contact écrit en arabe, demandé en français'), ('Bertrand', lambda x: 'Aucun contact' in x, 'contact inconnu')]: rend('appeler ' + nom, f'Appeler « {nom} » : {t}', o('appeler', nom=nom), ok)
    rend('retenir', 'Retenir une information', o('retenir_info', info='Hajja aime le couscous du vendredi'), lambda x: 'Retenu' in x); verifier('couscous' in lire_prefs(T, 'conversation'), 'retenir-garde', 'L’information est gardée dans le téléphone', re.findall(r'couscous[^<]*', lire_prefs(T, 'conversation')))
    rend('oublier', 'Oublier une information', o('oublier_info', info='le couscous du vendredi'), lambda x: 'Effacé' in x); time.sleep(3); verifier('couscous' not in lire_prefs(T, 'conversation'), 'oublier-garde', 'Elle est bien effacée du téléphone', re.findall(r'[^\n<>]*couscous[^\n<>]*', lire_prefs(T, 'conversation')) or 'plus rien')
    rend('qui-parle', 'Changer de personne', o('qui_parle', nom='Samy'), lambda x: 'PAS Hajja' in x); rend('qui-parle-retour', 'Revenir à Hajja', o('qui_parle', nom='Hajja'), lambda x: x.startswith("C'est Hajja"))
    rend('parler', 'Retenir une correction d’accent', o('retenir_parler', correction='dis wach raki'), lambda x: 'Retenu' in x)
    for a, k in [('plus', {}), ('moins', {}), ('niveau', {'niveau': 0}), ('niveau', {'niveau': 150}), ('niveau', {'niveau': 60})]: rend(f'volume {a}{k.get("niveau", "")}', f'Volume : {a} {k.get("niveau", "")}', o('regler_volume', action=a, **k), lambda x: 'pour cent' in x)
    rend('rappel', 'Préparer un rappel', o('programmer_rappel', quoi='prends tes cachets', quoi_arabe='اشربي دواك', heure='16:00'), lambda x: 'PAS ENCORE' in x); rend('rappel-ok', 'Confirmer le rappel', o('confirmer_rappel'), lambda x: 'enregistré' in x and 'PAS' not in x)
    for hh in ['25:00', 'midi', '8h30', '']: r = o('programmer_rappel', quoi='test', quoi_arabe='x', heure=hh); note('rappel-heure ' + hh, f'Rappel avec l’heure « {hh} »', 'OK' if r else 'BUG', r)
    r = o('programmer_rappel', quoi='test', quoi_arabe='x', heure='10:00', date='2020-01-01'); rend('rappel-passe', 'Rappel dans le passé : refusé', r, lambda x: 'passée' in x)
    r = o('lister_rappels'); rend('liste', 'Lister les rappels', r, lambda x: 'cachets' in x); k = re.search(r'n° (\d+)', r or ''); k = int(k.group(1)) if k else 0
    rend('supprimer-sans-oui', 'Supprimer sans confirmation : refusé', o('supprimer_rappel', numero=k, confirme=False), lambda x: 'PAS supprimé' in x); rend('supprimer', 'Supprimer après oui', o('supprimer_rappel', numero=k, confirme=True), lambda x: 'supprimé' in x and 'PAS' not in x)
    rend('inconnu', 'Outil inconnu : réponse propre', o('outil_inventé'), lambda x: 'inconnu' in x); rend('viber', 'Appli pas installée', o('ouvrir_application', nom='Viber'), lambda x: 'pas installé' in x); rend('interdite', 'Appli pas autorisée', o('ouvrir_application', nom='Banque'), lambda x: 'pas autorisée' in x)
    rend('sourate-200', 'Sourate 200 : refusée', o('lire_sourate', numero=200), lambda x: 'invalide' in x); rend('reprendre-rien', 'Reprendre alors que rien n’est en pause', o('reprendre_son'), lambda x: 'rien' in x)
    # caméra
    v0 = c['video']; r = o('regarder', quoi='ce qu’il y a devant'); time.sleep(6); yeux = [x[1] for x in c['textes'] if x[1].startswith('[YEUX]')]; note('camera', 'Regarde : la caméra envoie des images et Sofia est interrogée', 'OK' if c['video'] - v0 >= 3 and yeux else 'BUG', dict(reponse=r, images=c['video'] - v0, demande=(yeux or [''])[0][:200]))
    if c.get('image'): open(f'{OUT}/{SUITE}-camera.jpg', 'wb').write(base64.b64decode(c['image']))
    v1 = c['video']; time.sleep(20); yeux2 = [x for x in c['textes'] if 'a bougé le téléphone' in x[1]]; note('camera-continu', 'Regarde en continu : elle reparle quand l’image change', 'OK' if yeux2 else 'INFO', dict(images_en_20_s=c['video'] - v1, relances=len(yeux2), note='caméra virtuelle animée'))
    r = o('arreter_regarder'); time.sleep(1.5); v2 = c['video']; time.sleep(4); verifier(c['video'] == v2, 'camera-stop', 'La caméra s’arrête quand on le demande', dict(reponse=r, images_apres=c['video'] - v2))
    # tasbih
    t0 = len(c['textes']); r = o('tasbih', quoi='subhanallah', nombre=9); time.sleep(25); tas = [x[1][:60] for x in c['textes'][t0:] if 'TASBIH' in x[1]]; note('tasbih', 'Tasbih : 9 fois, par paquets de 3', 'OK' if len([x for x in tas if x.startswith('[TASBIH]')]) >= 3 else 'BUG', dict(reponse=r, ordres=tas))
    # elle demande quelqu'un d'introuvable juste après avoir préparé un autre appel
    o('appeler', nom='Samia'); r1 = o('appeler', nom='Bertrand'); m = L().m(); r = o('confirmer_appel'); note('mauvaise-personne', 'Contact introuvable, puis « oui » : personne d’autre n’est appelé à la place', 'BUG' if 'lancement' in (r or '') else 'OK', dict(prepare_avant='Samia', demande='Bertrand', reponse=r1, confirme=r)); time.sleep(6 if 'lancement' in (r or '') else 0); wa('raccroche'); time.sleep(3); c = reparler()
    # fin de conversation
    r = o('terminer_conversation'); f = attendre(lambda: c['fini'], 8); note('fin', '« Bonne nuit » : la conversation se termine', 'OK' if f else 'BUG', dict(reponse=r, code=c.get('code'))); time.sleep(2); x = sh(f'cmd appops get {T} RECORD_AUDIO').strip(); note('micro-libere', 'Le micro est libéré après la conversation', 'BUG' if 'running' in x else 'OK', x)

def s_actions():
    """Les actions qui sortent de Sofia : TikTok, appel, vidéo… et surtout : est-ce que ça RESTE devant ?"""
    prete()
    def action(ident, titre, nom, args, motif, duree=10, avant=None):
        c = reparler()
        if not c: note(ident, titre, 'NON TESTE', 'pas de conversation'); return None, []
        if avant: avant()
        m = L().m(); r = G().outil(nom, **args); d = devant_pendant(duree); j = [x for _, x in L().audit(m, r'^(?!VOIX|MICRO|BANC)')]; ok = any(re.search(motif, x) for x in j); return dict(reponse=r, devant=d, journal=j[:14]), ok
    p, ok = action('tiktok', '', 'ouvrir_application', dict(nom='TikTok'), 'TIKTOK devant', 12); pk = 'com.zhiliaoapp.musically'
    reste = p and p['devant'] and p['devant'][-1][1] == pk and sum(1 for x in p['devant'] if x[1] == T) <= 1
    note('tiktok', 'Ouvrir TikTok : il s’ouvre et RESTE devant 12 secondes', 'OK' if ok and reste else 'BUG', p); photo('tiktok-sofia')
    m = L().m(); toucher(); n = len(G().c); c = G().attendre(n, 12); note('tiktok-toucher', 'Toucher Sofia par-dessus TikTok : pause et conversation', 'OK' if c and L().audit(m, 'pause') else 'BUG', dict(conversation=bool(c), journal=[x for _, x in L().audit(m)][:8]))
    if c: time.sleep(4); m = L().m(); r = G().outil('reprendre_son'); d = devant_pendant(12); note('tiktok-reprendre', 'Reprendre la vidéo après avoir parlé', 'OK' if pk in haut() and L().audit(m, 'son joue') else 'BUG', dict(reponse=r, devant=d, journal=[x for _, x in L().audit(m)][:12]))
    prete(); action('', '', 'ouvrir_application', dict(nom='TikTok'), 'x', 9); m = L().m(); n = len(G().c); appui(2600); c = G().attendre(n, 12); note('tiktok-long', 'Appui long 2 s sur TikTok : tout s’arrête, Sofia demande autre chose', 'OK' if c and T in haut() else 'BUG', dict(devant=haut(), conversation=bool(c), dit=[x[1][:80] for x in (c or {}).get('textes', [])]))
    for ident, titre, nom, moyen, motif in [('wa', 'Appel WhatsApp confirmé', 'Samia', 'whatsapp', r'APPEL .faux. vers 33639980001 video=false'), ('wa-video', 'Appel WhatsApp vidéo confirmé', 'Samia', 'whatsapp_video', r'video=true')]:
        reparler(); m = L().m(); r1 = G().outil('appeler', nom=nom, moyen=moyen); r2 = G().outil('confirmer_appel'); a = L().attendre(motif, 16, m); time.sleep(4); d = haut(); toucher(); f = L().attendre('appel termine', 9, m); note(ident, titre + ', puis toucher raccroche', 'OK' if a and f else 'BUG', dict(prepare=r1, confirme=r2, devant=d, journal=[x for _, x in L().audit(m, 'WHATSAPP')])); wa('raccroche'); time.sleep(6)
    reparler(); r1 = G().outil('appeler', nom='Nadia', moyen='telephone'); r2 = G().outil('confirmer_appel'); a = attendre(lambda: tel() == 'en appel', 14); time.sleep(4); toucher(); f = attendre(lambda: tel() == 'libre', 9); note('tel', 'Appel téléphone confirmé, puis toucher raccroche', 'OK' if a and f else 'BUG', dict(prepare=r1, confirme=r2, appel=bool(a), raccroche=bool(f), journal=journal_appels())); raccrocher(); time.sleep(6)
    c = reparler(); r = G().outil('chercher_youtube', recherche='recette couscous'); d = devant_pendant(10); note('youtube', 'Chercher sur YouTube : YouTube s’ouvre et reste devant', 'OK' if d and 'youtube' in d[-1][1] else ('INFO' if 'pas installé' in (r or '') else 'BUG'), dict(reponse=r, devant=d))
    from suites2 import mp
    # TikTok mis en pause pour parler, puis le Coran, puis « reprends » : c'est le Coran qui doit reprendre
    prete(); action('', '', 'ouvrir_application', dict(nom='TikTok'), 'x', 9); n = len(G().c); toucher(); c = G().attendre(n, 12); time.sleep(3); r0 = c and G().outil('lire_sourate', numero=36); a = attendre(lambda: mp(T), 25); time.sleep(4); n = len(G().c); toucher(); c = G().attendre(n, 10); time.sleep(3); m = L().m(); r = c and G().outil('reprendre_son'); time.sleep(12)
    note('tiktok-puis-coran', 'TikTok en pause, elle met le Coran, le met en pause, puis dit « reprends » : le Coran reprend', 'NON TESTE' if not (a and c) else 'BUG' if pk in haut() or not mp(T) else 'OK', dict(coran_jouait=bool(a), reponse=r, devant=haut(), coran_joue=mp(T), journal=[x for _, x in L().audit(m, 'TIKTOK')][:4]))
    prete(); c = reparler(); r = G().outil('lire_sourate', numero=2); j = attendre(lambda: mp(T) and joueurs(T), 25); note('sourate', 'Lire une sourate', 'OK' if j else 'BUG', dict(reponse=r, son=j)); time.sleep(4)
    n = len(G().c); toucher(); c = G().attendre(n, 10); time.sleep(1); note('sourate-toucher', 'Toucher pendant le Coran : pause et conversation', 'OK' if c and not mp(T) else 'BUG', joueurs(T)); r = c and G().outil('reprendre_son'); j = attendre(lambda: mp(T), 12); note('sourate-reprendre', 'Reprendre le Coran après avoir parlé', 'OK' if j else 'BUG', r)
    c = reparler(); r = G().outil('lire_sourate', numero=36); attendre(lambda: c['fini'], 10); time.sleep(0.6); n = len(G().c); toucher(); c = G().attendre(n, 10); time.sleep(8); note('sourate-toucher-vite', 'Toucher tout de suite après avoir demandé une sourate (elle charge encore) : pas de Coran par-dessus Sofia', 'BUG' if mp(T) and c and c['fini'] is None else 'OK', dict(coran_joue=mp(T), discussion=bool(c and c['fini'] is None)))

def s_imprevus():
    prete()
    # A. appel entrant pendant qu'elle parle avec Sofia
    c = reparler(); G().dire('Je te raconte une histoire', 15000); time.sleep(1); adb('emu', 'gsm', 'call', '0639980001'); s = attendre(lambda: tel() == 'sonne', 8); time.sleep(3); photo('appel-pendant-sofia'); h = haut(); n = len(c['textes']); toucher(); d = attendre(lambda: tel() == 'en appel', 8)
    note('appel-pendant-sofia', 'Le téléphone sonne pendant la discussion : toucher l’écran décroche', 'OK' if d else 'BUG', dict(sonne=bool(s), devant=h, decroche=bool(d), sofia_a_recu=[x[1][:80] for x in c['textes'][n:]], discussion_continue=c['fini'] is None))
    if not d: n = len(c['textes']); toucher(); d2 = attendre(lambda: tel() == 'en appel', 6); note('appel-pendant-sofia-2', 'Deuxième toucher', 'OK' if d2 else 'BUG', dict(decroche=bool(d2), tel=tel()))
    adb('emu', 'gsm', 'cancel', '0639980001'); raccrocher(); time.sleep(5)
    # B. couper la parole : combien de temps avant que Sofia se taise
    c = reparler(); time.sleep(2); G().dire('Une très longue histoire', 25000); time.sleep(3); n = len(c['textes']); t = time.time(); toucher(); x = attendre(lambda: len(c['textes']) > n and c['textes'][n], 25, 0.05); note('couper-parole', 'Toucher pour couper la parole : Sofia s’arrête en moins de 1,5 s', 'OK' if x and x[0] - t < 1.5 else 'BUG', dict(secondes=round(x[0] - t, 2) if x else None, message=x[1][:60] if x else None, note='sans le visage animé (pas encore téléchargé)'))
    # B2. pendant qu'elle parle, est-ce qu'elle entend encore ? (toucher, puis une demande juste après)
    for nom, touche in [('sans toucher', False), ('après avoir touché', True)]:
        stop(T); ouvrir(T); time.sleep(5); c = discuter(); time.sleep(2); G().auto = False; G().dire('Une très longue histoire', 12000); time.sleep(2); touche and toucher(); time.sleep(0.5); t = time.time(); r = G().outil('heure_et_date', timeout=20); G().auto = True
        note('sourde ' + nom, f'Pendant une longue phrase ({nom}) : l’appli réagit tout de suite à la suite', 'OK' if r and time.time() - t < 2 else 'BUG', dict(delai_s=round(time.time() - t, 1), note='sans le visage animé : tant que ce délai dure, l’ancienne phrase continue dans le haut-parleur'))
    # C. pannes de Google
    def panne(ident, titre, mode, duree, avant=None, apres=None):
        stop(T); time.sleep(2); ouvrir(T); time.sleep(6); G().mode = mode; avant and avant(); m = L().m(); t = horloge(); toucher(); fin = time.time() + duree; v = None
        while time.time() < fin and not v:
            v = [(round(a - t, 1), b) for a, b in L().audit(m, r'^VOIX \[')]; time.sleep(0.5)
        time.sleep(3); v = [(round(a - t, 1), b) for a, b in L().audit(m, r'^VOIX \[')]; G().mode = {}; apres and apres(); return v
    v = panne('muet', '', {'muet': True}, 75); note('google-muet', 'Google accepte la connexion mais ne répond jamais : la dame le dit', 'OK' if v and v[0][0] < 30 else 'BUG', dict(premiere_parole=v[:2] or 'silence total pendant 75 s'))
    v = panne('403', '', {'http': 403}, 40); note('cle-refusee', 'Clé Gemini refusée : la dame le dit, la clé reste', 'OK' if v and CLE in lire_prefs(T, 'ia') else 'BUG', dict(voix=v[:2], cle_gardee=CLE in lire_prefs(T, 'ia')))
    v = panne('quota', '', {'refus': (1011, 'You exceeded your current quota')}, 40); note('quota', 'Limite gratuite de Google atteinte : la dame le dit', 'OK' if v else 'BUG', dict(voix=v[:2]))
    v = panne('trou', '', {}, 150, lambda: sh('iptables -I OUTPUT -o lo -j ACCEPT; iptables -I OUTPUT 2 -p tcp --sport 5555 -j ACCEPT; iptables -I OUTPUT 3 -j DROP; ip6tables -I OUTPUT 1 ! -o lo -j DROP; (sleep 175; iptables -F OUTPUT; ip6tables -F OUTPUT) >/dev/null 2>&1 &'), lambda: sh('iptables -F OUTPUT; ip6tables -F OUTPUT')); note('wifi-sans-internet', 'Wi-Fi allumé mais internet en panne (box) : la dame le dit vite', 'OK' if v and v[0][0] < 20 else 'BUG', dict(premiere_parole=v[:2] or 'silence total pendant 150 s')); time.sleep(3)
    v = panne('sansreseau', '', {}, 20, lambda: (sh('svc wifi disable; svc data disable'), time.sleep(4)), lambda: (sh('svc wifi enable; svc data enable'), time.sleep(8))); note('sans-reseau', 'Aucun réseau : la dame le dit tout de suite', 'OK' if v and v[0][0] < 5 else 'BUG', dict(voix=v[:3]))
    c = reparler(20); m = L().m(); t = horloge(); sh('svc wifi disable; svc data disable'); f = attendre(lambda: L().audit(m, r'^VOIX \['), 60); v = [(round(a - t, 1), b) for a, b in L().audit(m, r'^VOIX \[')]; note('reseau-coupe', 'Internet coupé pendant la discussion : la dame le dit', 'OK' if v and v[0][0] < 15 else 'BUG', dict(voix=v[:2] or 'silence 60 s')); sh('svc wifi enable; svc data enable'); time.sleep(10)
    stop(T); ouvrir(T); time.sleep(6); c = discuter(); time.sleep(3); m = L().m(); v = bool(G().vivant()); G().fermer(1011, 'Internal error'); time.sleep(8); note('google-coupe', 'Google coupe la discussion d’un coup : la dame le dit', 'NON TESTE' if not v else 'OK' if L().voix(m) else 'BUG', dict(discussion_vivante_avant=v, voix=L().voix(m))); time.sleep(3)

def s_permission():
    """Le mode « appel » demandé pour Sofia est-il accepté par Android ?"""
    prete(); m = L().m(); c = discuter(); time.sleep(3); r = [x[1][-200:] for x in L().depuis(m, 'setMode|MODIFY_AUDIO')]; x = sh('dumpsys audio | grep -iE "mode|communication" | head -12'); note('mode-appel', 'Android accepte le réglage « comme un appel » (haut-parleur, écho retiré)', 'BUG' if any('Denial' in y for y in r) else 'OK', dict(refus=r[:3], etat=x[:500]))

def s_reveil():
    """Rallumer l'écran, puis toucher une fois (3 essais)."""
    prete(plus={'salut': {'jour': 'x'}}); o = []
    for k in range(3):
        ecran(False); time.sleep(4); m = L().m(); ecran(True); time.sleep(2.5); a = [x for _, x in L().audit(m, 'MICRO|VOIX')]; n = len(G().c); toucher(); c = G().attendre(n, 6); b = [x for _, x in L().audit(m, 'MICRO')]; d = None
        if not c: toucher(); d = G().attendre(n, 8)
        o.append(dict(ancienne_ecoute=a, apres_1_toucher=bool(c), apres_2_touchers=bool(c or d), micro=b)); v = G().vivant(); v and G().fermer(1000, ''); time.sleep(1); stop(T); ouvrir(T); time.sleep(6)
    note('reveil', 'Rallumer l’écran puis toucher UNE fois : Sofia répond (3 essais)', 'OK' if all(x['apres_1_toucher'] for x in o) else 'BUG', o)
    ecran(False); time.sleep(4); micro(texte='quelle heure est-il'); m = L().m(); ecran(True); time.sleep(7); note('reveil-ordre', 'Rallumer l’écran et parler tout de suite (l’ancienne écoute) : une voix répond', 'OK' if L().voix(m) or len(G().vivants()) else 'BUG', dict(micro=[x for _, x in L().audit(m, 'MICRO')], voix=L().voix(m) or 'silence'))

def s_ecran():
    """Écran éteint, rallumé, mode sombre, deux Sofia à la fois, touches nerveuses."""
    prete()
    # rallumer l'écran puis toucher une fois
    ecran(False); time.sleep(4); m = L().m(); ecran(True); time.sleep(4); mi = [x for _, x in L().audit(m, 'MICRO|VOIX')]; k = sh('dumpsys window | grep -iE "mShowingLockscreen|isKeyguardShowing|mKeyguardShowing" | head -2').strip(); n = len(G().c); toucher(); c = G().attendre(n, 6); note('rallumer', 'Rallumer l’écran puis toucher UNE fois : Sofia répond', 'OK' if c else 'BUG', dict(ancienne_ecoute_lancee=mi, conversation_apres_1_toucher=bool(c), verrou=k))
    if not c: toucher(); c = G().attendre(n, 8); note('rallumer-2', 'Il faut un deuxième toucher', 'INFO', bool(c))
    # discussion pendant que l'écran s'éteint
    c = reparler(); time.sleep(1); a0 = c['audio']; time.sleep(2); a0 = c['audio'] - a0; ecran(False); suivi = []
    for _ in range(12): x = c['audio']; time.sleep(1); suivi.append(c['audio'] - x)
    note('ecran-eteint-detail', 'Micro envoyé chaque seconde après l’extinction de l’écran', 'INFO', dict(avant_en_2_s=a0, chaque_seconde=suivi, verrous=sh('cat /sys/power/wake_lock').strip()[:300], service=re.findall(r'isForeground=\w+[^\n]*', sh(f'dumpsys activity services {T}/fr.maman.vocal.EcouteService'))[:2], permission=sh(f'cmd appops get {T} RECORD_AUDIO').strip()[:200], enregistrement=sh('dumpsys audio | grep -iE "silenced|session:" | tail -3').strip()[:400])); a = c['audio']; time.sleep(3); note('ecran-eteint', 'L’écran s’éteint pendant la discussion : Sofia écoute encore', 'OK' if c['fini'] is None and c['audio'] - a > 15 else 'BUG', dict(vivante=c['fini'] is None, micro=c['audio'] - a)); sh('cmd uimode night yes'); time.sleep(2); ecran(True); time.sleep(5); viv = len(G().vivants()); n = len(G().c); toucher(); time.sleep(5); viv2 = len(G().vivants())
    note('mode-sombre', 'Le téléphone passe en mode sombre écran éteint : une seule Sofia après', 'OK' if viv2 <= 1 else 'BUG', dict(discussions_avant=viv, apres_un_toucher=viv2, nouvelles=len(G().c) - n)); sh('cmd uimode night no'); time.sleep(3); stop(T); time.sleep(2)
    # dix touchers nerveux
    ouvrir(T); time.sleep(6); n = len(G().c); [toucher() for _ in range(10)]; time.sleep(8); note('dix-touchers', 'Dix touchers d’affilée : une seule discussion', 'OK' if len(G().vivants()) == 1 else 'BUG', dict(ouvertes=len(G().c) - n, vivantes=len(G().vivants()))); stop(T); time.sleep(2)
    # deux demandes de parler en même temps (toucher par-dessus TikTok deux fois)
    ouvrir(T); time.sleep(6); n = len(G().c); [sh(f'am start -n {T}/fr.maman.vocal.MainActivity --es parler TikTok') for _ in range(2)]; time.sleep(8); note('deux-sofia', 'Deux demandes rapprochées : une seule Sofia parle', 'OK' if len(G().vivants()) <= 1 else 'BUG', dict(ouvertes=len(G().c) - n, vivantes_en_meme_temps=len(G().vivants()))); stop(T); time.sleep(2)
    # bouton rond pendant la discussion, puis retour
    ouvrir(T); time.sleep(6); c = discuter(); accueil(); f = attendre(lambda: c['fini'], 6); note('bouton-rond', 'Bouton rond pendant la discussion : le micro se coupe', 'OK' if f else 'BUG', dict(coupee=bool(f))); n = len(G().c); ouvrir(T); time.sleep(3); toucher(); c = G().attendre(n, 8); note('retour', 'Retour dans l’appli : un toucher et elle répond', 'OK' if c else 'BUG', bool(c))
    # volume pendant la discussion
    c = reparler(); a = re.search(r'volume_voix" value="(\d+)"', lire_prefs(T, 'conversation')); touche_volume(114, 80); time.sleep(1.5); touche_volume(114, 80); time.sleep(1.5); b = re.search(r'volume_voix" value="(\d+)"', lire_prefs(T, 'conversation')); note('volume-touches', 'Bouton volume − pendant la discussion : la voix baisse', 'OK' if b and int(b.group(1)) < 100 else 'BUG', dict(avant=a and a.group(1), apres=b and b.group(1)))
    m = L().m(); n = len(c['textes']); touche_volume(115, 1200); time.sleep(6); note('volume-long-sofia', 'Appui long volume + pendant la discussion : rien de bizarre', 'OK' if c['fini'] is None and len(c['textes']) == n else 'ATTENTION', dict(vivante=c['fini'] is None, sofia_a_recu=[x[1][:70] for x in c['textes'][n:]], devant=haut())); photo('volume-long')
    # une autre appli demande d'appeler, sans rien demander à personne
    m = L().m(); accueil(); time.sleep(2); sh(f'am start -n {N}/fr.maman.vocal.MainActivity >/dev/null'); cmd(T, 'appelle Nadia'); a = attendre(lambda: tel() != 'libre' and tel(), 10); note('intent-appel', 'Une autre appli du téléphone peut-elle lancer un appel à travers Assistant Maman ?', 'BUG' if a else 'OK', dict(appel_parti=a or 'non', journal=journal_appels())); raccrocher()

