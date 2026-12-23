"""Version 30 : le logo Nour vivant suit la voix, sans gêner le toucher, le micro ni les appels."""
from banc import *
from suites import G, L, prete, raccrocher
from suites4 import attends_sonne
import struct, math
N1 = '0639980001'
def syllabes():
    v = []
    for i in range(24000):
        t = i / 24000; e = abs(math.sin(math.pi * t * 4.5)) ** .7
        v.append(int(9000 * e * math.sin(2 * math.pi * 210 * t)))
    return struct.pack('<24000h', *v)
def mesures(m): return [re.sub(r'^.*?LogoVivant\s*:\s*', '', x[1])[:150] for x in L().depuis(m, 'LogoVivant')]
def erreurs(m): return [x for x in mesures(m) if 'sans mouvement' in x and 'trop lent' not in x]

def s_logo():
    """Réglage automatique : ce téléphone virtuel n'a pas de carte graphique, le logo doit se retirer tout seul, très vite."""
    G().pcm = syllabes(); G().dit_ms = 900; m = L().m(); neuf(T, cle=True); contacts(); t = time.time(); ouvrir(T)
    d = attendre(lambda: [x for x in mesures(m) if 'sans mouvement' in x], 40, .2); note('retrait', 'Sans carte graphique : le logo s’allège puis reste sans mouvement', 'OK' if d and not erreurs(m) else 'BUG', dict(secondes=round(time.time() - t, 1), journal=mesures(m)[-8:])); time.sleep(2); photo('1-repos')
    t = time.time(); c = discuter(); note('ouverture', 'Toucher : la discussion s’ouvre', 'OK' if c else 'BUG', dict(secondes=round(time.time() - t, 2)))
    n = len(c['textes']); G().dire('Bonjour Hajja', 9000); time.sleep(2.5); a0 = c['audio']; time.sleep(2); note('micro', 'Le micro continue pendant qu’elle parle', 'OK' if c['audio'] - a0 >= 17 else 'BUG', dict(morceaux_en_2_s=c['audio'] - a0))
    t = time.time(); toucher(); d = attendre(lambda: any('Oui' in y and x > t for x, y in c['textes'][n:]), 6, .02); note('toucher', 'Toucher pendant qu’elle parle : elle se tait et écoute', 'OK' if d and time.time() - t < 1.5 else 'BUG', dict(secondes=round(time.time() - t, 2)))
    for k in range(12): G().dire('phrase', 4000); time.sleep(.4); toucher(); time.sleep(.3)
    time.sleep(3); note('coupures', 'Douze coupures de parole de suite', 'OK' if G().vivant() else 'BUG', dict(vivant=bool(G().vivant())))
    fils = sh(f'ps -T -p {pid(T)} | grep -c voixSortie').strip(); note('un-seul-son', 'Un seul haut-parleur ouvert', 'OK' if fils == '1' else 'BUG', fils)
    G().fermer(); time.sleep(4); fils = sh(f'ps -T -p {pid(T)} | grep -c voixSortie').strip(); note('son-ferme', 'Discussion coupée : le haut-parleur est rendu', 'OK' if fils == '0' or G().vivant() else 'BUG', dict(fils=fils, reprise=bool(G().vivant())))

def s_dessin():
    """Finesse imposée (petite) : on regarde le vrai dessin d'Android à chaque étape."""
    G().pcm = syllabes(); G().dit_ms = 900; m = L().m(); prete(plus={'logo': {'mode': 200}}); time.sleep(6); photo('1-repos'); b0 = bouge()
    c = discuter(); time.sleep(3); photo('2-ecoute'); G().dire('Bonjour Hajja', 9000); time.sleep(.55); photo('3-fusion'); time.sleep(1.5); photo('4-parle'); b1 = bouge(); photo('5-parle'); time.sleep(9); photo('6-apres')
    note('dessin', 'La carte graphique accepte le logo et il bouge', 'BUG' if erreurs(m) or not mesures(m) or b1 < .3 else 'OK', dict(repos=b0, parole=b1, journal=mesures(m)[-6:]))
    note('memoire', 'Mémoire', 'INFO', str(memoire(T))); G().outil('ouvrir_application', nom='TikTok'); time.sleep(7); photo('7-tiktok'); toucher(); time.sleep(5); photo('8-pause')
    accueil(); time.sleep(1); ouvrir(T); time.sleep(4); adb('emu', 'gsm', 'call', N1); attends_sonne(); time.sleep(2.5); photo('9-sonne'); toucher(); d = attendre(lambda: tel() == 'en appel', 9); time.sleep(3); photo('10-appel'); toucher(300, 1500); f = attendre(lambda: tel() == 'libre', 9); adb('emu', 'gsm', 'cancel', N1); raccrocher(); time.sleep(3)
    note('appel', 'Appel pendant que le logo est animé : toucher décroche, puis raccroche', 'OK' if d and f else 'BUG', dict(decroche=bool(d), raccroche=bool(f))); accueil(); time.sleep(1)
    for k in range(12): ouvrir(T); time.sleep(.8); accueil(); time.sleep(.6)
    ouvrir(T); time.sleep(5); photo('11-retour'); note('retours', 'Douze retours à l’écran d’accueil : le logo revient et bouge', 'OK' if not erreurs(m) and bouge() > .02 else 'BUG', mesures(m)[-3:]); note('memoire2', 'Mémoire après', 'INFO', str(memoire(T)))
    f1 = sh(f'ps -T -p {pid(T)} | grep -c logoVivant').strip(); note('un-seul-fil', 'Un seul fil de dessin', 'OK' if f1 == '1' else 'BUG', f1)
    ecran(False); time.sleep(3); u = lambda: int(sh(f'cat /proc/{pid(T)}/stat').split(')')[1].split()[11]); a = u(); time.sleep(10); b = u(); note('ecran-eteint', 'Écran éteint : le logo ne travaille plus', 'OK' if b - a < 60 else 'BUG', dict(centiemes_de_seconde_en_10_s=b - a)); ecran(True); time.sleep(3); photo('12-rallume')
    sh('cmd uimode night yes'); time.sleep(5); photo('13-mode-sombre'); f2 = sh(f'ps -T -p {pid(T)} | grep -c logoVivant').strip(); note('mode-sombre', 'Passage en mode sombre : toujours un seul logo', 'OK' if f2 == '1' and not erreurs(m) else 'BUG', dict(fils=f2, journal=mesures(m)[-2:])); sh('cmd uimode night no')
