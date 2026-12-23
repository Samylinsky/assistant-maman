"""Version 30 : le logo vivant suit la voix, sans gêner le toucher, le micro ni les appels."""
from banc import *
from suites import G, L, prete, raccrocher
import struct, math
def syllabes():
    v = []
    for i in range(24000):
        t = i / 24000; e = abs(math.sin(math.pi * t * 4.5)) ** .7
        v.append(int(9000 * e * math.sin(2 * math.pi * 210 * t)))
    return struct.pack('<24000h', *v)
def mesures(m): return [x[1][-70:] for x in L().depuis(m, 'LogoVivant')]
def s_logo():
    G().pcm = syllabes(); G().dit_ms = 900; m = L().m(); prete(); time.sleep(6); photo('1-repos')
    c = discuter(); time.sleep(3); photo('2-ecoute')
    n = len(c['textes']); G().dire('Bonjour Hajja', 9000); time.sleep(.75); photo('3-fusion'); time.sleep(1.2); photo('4-parle'); time.sleep(1.5); photo('5-parle')
    a0 = c['audio']; time.sleep(2); note('micro', 'Le micro continue pendant l’animation', 'OK' if c['audio'] - a0 >= 14 else 'BUG', dict(morceaux_en_2_s=c['audio'] - a0))
    t = time.time(); toucher(); d = attendre(lambda: any('Oui' in y and x > t for x, y in c['textes'][n:]), 6, .02); note('toucher', 'Toucher pendant qu’elle parle : elle se tait et écoute', 'OK' if d else 'BUG', dict(secondes=round(time.time() - t, 2)))
    time.sleep(7); photo('6-apres')
    for k in range(6): G().dire('phrase', 4000); time.sleep(.5); toucher(); time.sleep(.4)
    time.sleep(3); note('coupures', 'Six coupures de parole de suite', 'OK' if G().vivant() else 'BUG', dict(vivant=bool(G().vivant())))
    er = [x for x in mesures(m) if 'erreur' in x]; note('dessin', 'La carte graphique accepte le logo', 'BUG' if er or not mesures(m) else 'OK', mesures(m)[-8:])
    note('memoire', 'Mémoire', 'INFO', str(memoire(T))); G().outil('ouvrir_application', nom='TikTok'); time.sleep(7); photo('7-tiktok'); toucher(); time.sleep(4); photo('8-pause'); accueil(); time.sleep(2)
    for k in range(12): ouvrir(T); time.sleep(.7); accueil(); time.sleep(.5)
    ouvrir(T); time.sleep(5); photo('9-retour'); note('retours', 'Douze retours à l’écran d’accueil : le logo revient', 'BUG' if [x for x in mesures(m) if 'erreur' in x] else 'OK', mesures(m)[-3:]); note('memoire2', 'Mémoire après', 'INFO', str(memoire(T)))
    ecran(False); time.sleep(3); k = L().m(); time.sleep(8); note('ecran-eteint', 'Écran éteint : le logo ne dessine plus', 'OK' if not mesures(k) else 'BUG', mesures(k)); ecran(True)
