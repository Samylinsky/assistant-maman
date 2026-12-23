import glob, socket
from banc import *
from suites import G, L, prete, reparler
import banc

def s_espresso():
    """Espresso + contrôles d'accessibilité de Google, dans les applis publiées."""
    for pkg, f, nom in [(N, 'n', 'Assistant Maman'), (T, 't', 'Maman TEST Gemini')]:
        neuf(pkg, cle=pkg == T); x = adb('install', '-r', '-t', glob.glob(f'tests/*-{f}-debug.apk')[0]).strip().split('\n')[-1]; m = L().m()
        x = sh(f'am instrument -w -r fr.audit.espresso.{f}/androidx.test.runner.AndroidJUnitRunner', timeout=600); ok = len(re.findall('INSTRUMENTATION_STATUS_CODE: 0', x)); ko = re.findall(r'INSTRUMENTATION_STATUS: stack=(.*)', x); note(f'{nom} : espresso', f'{nom} : tests Espresso', 'OK' if ok >= 4 and not ko else 'BUG' if ko else 'NON TESTE', dict(reussis=ok, echecs=[k[:300] for k in ko], fin=x.strip().split('\n')[-1][:200]))
        a = [y for _, y in L().audit(m, 'ATF')]; open(f'{OUT}/accessibilite-{f}.txt', 'w').write('\n'.join(a)); note(f'{nom} : accessibilité', f'{nom} : contrôles d’accessibilité de Google (écrans et menus)', 'INFO', [y for y in a if 'TOTAL' in y] + [y[:230] for y in a if 'ERROR' in y][:12])
        c = [y for _, y in L().audit(m, 'CLIC')]; note(f'{nom} : clic talkback', f'{nom} : l’action « cliquer » de TalkBack est acceptée par l’écran', 'OK' if c and 'action_acceptee=true' in c[0] else 'BUG', c); e = [y for _, y in L().audit(m, 'MENU|RECREATION')]; note(f'{nom} : menus', f'{nom} : tous les menus du fils s’ouvrent', 'BUG' if any('ECHEC' in y for y in e) else 'OK', e); stop(pkg)

class Doigt:
    """Un vrai doigt sur l'écran de l'émulateur : TalkBack le voit (contrairement à « adb input »)."""
    def __init__(s):
        s.s = socket.create_connection(('127.0.0.1', 5554), 10); time.sleep(0.5); s.s.recv(4096); p = os.path.expanduser('~/.emulator_console_auth_token'); s.e(f'auth {open(p).read().strip()}'); time.sleep(0.5)
    def e(s, x): s.s.sendall((x + '\n').encode())
    def poser(s, x, y): s.e(f'event mouse {x} {y} 0 1')
    def lever(s, x, y): s.e(f'event mouse {x} {y} 0 0')
    def tap(s, x=540, y=1300, ms=60): s.poser(x, y); time.sleep(ms / 1000); s.lever(x, y)
    def deux(s, x=540, y=1300): s.tap(x, y); time.sleep(0.11); s.tap(x, y)
    def glisser(s, y1, y2, x=540): 
        s.poser(x, y1)
        for k in range(1, 9): time.sleep(0.02); s.poser(x, y1 + (y2 - y1) * k // 8)
        s.lever(x, y2)

def s_talkback():
    a = glob.glob('talkback*/*.apk') + glob.glob('talkback*.apk')
    if not a: note('talkback', 'TalkBack', 'NON TESTE', 'pas construit'); return
    print(adb('install', '-r', '-t', a[0])); tb = 'com.android.talkback/com.google.android.marvin.talkback.TalkBackService'
    x = sh('pm list packages | grep -i talkback'); neuf(N); contacts(); ACCES_TB = None; sh(f'pm grant com.android.talkback android.permission.POST_NOTIFICATIONS; settings put secure enabled_accessibility_services {tb}:{N}/fr.maman.vocal.AppuiWhatsApp; settings put secure accessibility_enabled 1'); time.sleep(12); photo('talkback-accueil'); accueil(); time.sleep(2); d = Doigt(); m = L().m(); ouvrir(N); time.sleep(8); photo('talkback-dame')
    e = sh('dumpsys accessibility | grep -iE "touchExplorationEnabled|Bound services|Enabled services" | head -5'); v = L().voix(m); note('talkback-ouverture', 'TalkBack (code source de Google, version 16.2) : ce qu’on entend à l’ouverture', 'INFO', dict(paquet=x.strip(), etat=e.strip()[:300], voix=v))
    m = L().m(); d.tap(); time.sleep(5); v = L().voix(m); note('talkback-un', 'TalkBack : un toucher lit l’écran, sans rien lancer', 'OK' if v and not L().audit(m, 'MICRO ecoute') else 'BUG', dict(voix=v, micro=[y for _, y in L().audit(m, 'MICRO')]))
    m = L().m(); micro(texte='quelle heure est-il'); d.deux(); time.sleep(14); v = L().voix(m); note('talkback-deux', 'TalkBack : deux touchers = parler', 'OK' if L().audit(m, 'MICRO ecoute') and any('Il est' in y for y in v) else 'BUG', dict(voix=v, micro=[y for _, y in L().audit(m, 'MICRO')])); photo('talkback-deux')
    cmd(N, 'coran 112'); time.sleep(8); j = any(z[0] == 'MediaPlayer' and z[1] == 'started' for z in joueurs(N)); s0 = lire_prefs(N, 'coran'); d.glisser(1700, 700); time.sleep(5); s1 = lire_prefs(N, 'coran'); note('talkback-glisser', 'TalkBack : glisser un doigt change de sourate', 'OK' if s0 != s1 else 'BUG', dict(coran_joue=j, avant=re.findall(r'value="(\d+)"', s0), apres=re.findall(r'value="(\d+)"', s1), note='TalkBack garde ce geste pour lui ; à deux doigts, il le laisse passer'))
    d.deux(); time.sleep(3); note('talkback-pause', 'TalkBack : deux touchers = pause du Coran', 'OK' if not any(z[0] == 'MediaPlayer' and z[1] == 'started' for z in joueurs(N)) else 'BUG', joueurs(N)); cmd(N, 'stop'); time.sleep(3)
    cmd(N, 'TikTok'); time.sleep(6); m = L().m(); d.deux(); time.sleep(5); note('talkback-tiktok', 'TalkBack : deux touchers par-dessus TikTok = pause', 'OK' if L().audit(m, 'pause') else 'BUG', dict(couches=couches(N), journal=[y for _, y in L().audit(m)][:8]))
    accueil(); time.sleep(1); ouvrir(N); time.sleep(2); adb('emu', 'gsm', 'call', '0639980001'); attendre(lambda: tel() == 'sonne', 8); time.sleep(5); h = haut(); photo('talkback-sonne'); d.deux(); k = attendre(lambda: tel() == 'en appel', 8); note('talkback-decrocher', 'TalkBack : deux touchers = décrocher', 'OK' if k else 'BUG', dict(telephone=tel(), devant=h)); time.sleep(3); d.deux(); k = attendre(lambda: tel() == 'libre', 8); note('talkback-raccrocher', 'TalkBack : deux touchers = raccrocher', 'OK' if k else 'BUG', tel()); adb('emu', 'gsm', 'cancel', '0639980001'); sh('input keyevent ENDCALL'); stop(N, False)
    neuf(T, cle=True); sh(f'settings put secure enabled_accessibility_services {tb}:{T}/fr.maman.vocal.AppuiWhatsApp; settings put secure accessibility_enabled 1'); time.sleep(14); accueil(); time.sleep(2); ouvrir(T); time.sleep(8); h = haut(); n = len(G().c); m = L().m(); d.tap(); time.sleep(3); d.deux(); c = G().attendre(n, 10); time.sleep(5); note('talkback-sofia', 'TalkBack : deux touchers = parler avec Sofia', 'OK' if c else 'BUG', dict(devant=h, conversation=bool(c), voix_de_talkback_en_meme_temps=L().voix(m))); photo('talkback-sofia')

FLUX = {
 'ouverture': ('test', '- assertVisible: "Touchez l.écran pour parler"\n- assertVisible: "Écran normal"\n'),
 'heures-priere': ('administrateur', '- tapOn: "Sofia et rappels"\n- tapOn: "Heures de prière"\n- assertVisible: ".*Assalam Tourcoing.*"\n- assertVisible: "Fajr.*"\n- assertVisible: "Isha.*"\n- tapOn: "Fermer"\n'),
 'ajouter-rappel': ('administrateur', '- tapOn: "Sofia et rappels"\n- tapOn: "Rappels .médicaments, rendez-vous."\n- tapOn: "Ajouter"\n- tapOn: "Exemple : prends tes cachets"\n- inputText: "prends ta vitamine"\n- hideKeyboard\n- tapOn: "Choisir l.heure"\n- tapOn: "OK"\n- assertVisible: ".*prends ta vitamine, tous les jours à 16 h 00.*"\n- tapOn: ".*prends ta vitamine.*"\n- tapOn: "Supprimer"\n- assertVisible: "Aucun rappel.*"\n'),
 'qui-est-hajja': ('administrateur', '- tapOn: "Sofia et rappels"\n- tapOn: "Qui est Hajja .*"\n- assertVisible: ".*Son prénom.*"\n- tapOn: "Enregistrer"\n'),
 'correction': ('administrateur', '- tapOn: "Sofia et rappels"\n- tapOn: "Comment Sofia parle .corrections."\n- tapOn: "Écrire"\n- tapOn: "Exemple : ne dis pas.*"\n- inputText: "dis wach raki"\n- hideKeyboard\n- tapOn: "Enregistrer"\n- assertVisible: "dis wach raki"\n- tapOn: "dis wach raki"\n- assertVisible: "Aucune correction.*"\n'),
 'chaine-refusee': ('administrateur', '- tapOn: "Sofia et rappels"\n- tapOn: "Ajouter une chaîne"\n- tapOn: "Nom .dit à voix haute."\n- inputText: "Essai"\n- hideKeyboard\n- tapOn: "Ajouter"\n- assertVisible: "Chaînes de maman.*"\n'),
 'dz-tv': ('administrateur', '- tapOn: "Sofia et rappels"\n- scrollUntilVisible:\n    element: "DZ TV : .*"\n- tapOn: "DZ TV : .*"\n- assertVisible: "DZ TV : désactivée.*"\n- tapOn: "DZ TV : désactivée.*"\n- assertNotVisible: "DZ TV : désactivée.*"\n'),
 'a-propos': ('administrateur', '- tapOn: "Sofia et rappels"\n- scrollUntilVisible:\n    element: "À propos"\n- tapOn: "À propos"\n- assertVisible: ".*Logo : .*Voix de Sofia.*"\n- tapOn: "Fermer"\n'),
 'logo': ('administrateur', '- tapOn: "Sofia et rappels"\n- scrollUntilVisible:\n    element: "Logo : animé .changer."\n- tapOn: "Logo : animé .changer."\n- scrollUntilVisible:\n    element: "Logo : sans mouvement .changer."\n- tapOn: "Logo : sans mouvement .changer."\n- scrollUntilVisible:\n    element: "Logo : animé .changer."\n- tapOn: "Fermer"\n'),
}
def s_maestro():
    neuf(T, cle=True, plus={'conversation': {'profil': ''}}); M = os.path.expanduser('~/.maestro/bin/maestro'); os.makedirs('flux', exist_ok=True); print(subprocess.run([M, '--version'], capture_output=True, text=True))
    for n, (c, y) in FLUX.items():
        stop(T); ouvrir(T); time.sleep(5); cmd(T, c); time.sleep(3); open(f'flux/{n}.yaml', 'w').write(f'appId: {T}\n---\n{y}'); x = subprocess.run([M, 'test', f'flux/{n}.yaml'], capture_output=True, text=True, timeout=240, env={**os.environ, 'MAESTRO_CLI_NO_ANALYTICS': '1', 'CI': 'true'}); s = x.stdout + x.stderr; etapes = len(re.findall('COMPLETED|✅', s)); ko = [l.strip()[:200] for l in s.split('\n') if 'FAILED' in l or '❌' in l or 'Assertion' in l]; photo('maestro-' + n); note('maestro ' + n, f'Maestro : {n}', 'OK' if x.returncode == 0 else 'BUG', dict(etapes_reussies=etapes, echec=ko[:4]))
