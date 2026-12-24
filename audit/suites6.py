"""Version 28 : un seul passage rapide, pour voir que l'appli s'ouvre et que les nouveautés se lancent."""
from banc import *
from suites import G, L, prete, raccrocher
from suites4 import attends_sonne
import banc
N1 = '0639980001'
def route(): return re.findall(r'(?:route|Route)[: ]+([A-Z_]{5,})', sh('dumpsys telecom | grep -iE "AudioState|current route" | head -6'))[:3]
def sonner(): adb('emu', 'gsm', 'call', N1); return attends_sonne()
def finir(): adb('emu', 'gsm', 'cancel', N1); raccrocher(); time.sleep(4)
def s_apercu28():
    prete(); accueil(); time.sleep(1); m = L().m(); sonner(); time.sleep(2.2); photo('1-sonne'); micro(texte='oui', delai=500); d = attendre(lambda: tel() == 'en appel', 14)
    note('oui', '« oui » décroche', 'OK' if d else 'BUG', dict(tel=tel(), micro=[y for _, y in L().audit(m, 'MICRO')][:4])); time.sleep(5); photo('2-appel'); r0 = route(); touche_volume(115, 120); time.sleep(2.5); r1 = route(); photo('3-haut-parleur'); note('volume+', 'Volume + pendant l’appel : l’appel continue (pas d’écouteur sur ce téléphone d’essai)', 'OK' if tel() == 'en appel' else 'BUG', dict(avant=r0, apres=r1, tel=tel()))
    x = sh('wm size').split()[-1].split('x'); w = int(x[0]); toucher(int(w * .74), 230); time.sleep(2.5); r2 = route(); note('bouton', 'Gros bouton du haut-parleur : ne raccroche pas', 'OK' if tel() == 'en appel' else 'BUG', dict(apres=r2, tel=tel())); toucher(300, 1500); d = attendre(lambda: tel() == 'libre', 9); note('raccrocher', 'Toucher ailleurs raccroche', 'OK' if d else 'BUG', tel()); finir()
    accueil(); sonner(); micro(texte='non', delai=500); d = attendre(lambda: tel() == 'libre', 14); note('non', '« non » refuse', 'OK' if d else 'BUG', tel()); finir()
    ouvrir(T); time.sleep(4); c = discuter(); time.sleep(2); sonner(); time.sleep(2); photo('4-sonne-sofia'); toucher(); time.sleep(.3); toucher(); d = attendre(lambda: tel() == 'en appel', 8); time.sleep(4); note('sofia', 'Ça sonne pendant Sofia : deux touchers, ça décroche et ça reste en ligne', 'OK' if d and tel() == 'en appel' else 'BUG', dict(tel=tel(), sofia_arretee=bool(c and c['fini']))); photo('5-appel-sofia'); toucher(300, 1500); attendre(lambda: tel() == 'libre', 9); finir()
    ouvrir(T); time.sleep(4); c = discuter(); o = G().outil; a = o('appeler', nom='Samia'); b = o('appeler', nom='Bertrand'); r = o('confirmer_appel'); h = o('appeler', nom='Hocine Voisin'); note('personnes', 'Nom introuvable puis oui ; personne sans WhatsApp', 'OK' if 'Aucun appel' in (r or '') and 'Voisin' in (h or '') else 'BUG', dict(introuvable=b, puis_oui=r, sans_whatsapp=h))
