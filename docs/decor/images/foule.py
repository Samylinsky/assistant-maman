# La planche des pèlerins : 4 tenues x 8 directions x 8 pas, avec leur ombre
import sys, math; sys.path.insert(0, '/home/claude/ap/b')
import bpy; from mathutils import Vector
from outils import *; from gens import *
# usage : foule.py taille echantillons modele quoi(marche|priere)
N = int(sys.argv[1]); SPP = int(sys.argv[2]); MOD = int(sys.argv[3]); QUOI = sys.argv[4]
from plans import PLANS; PM = PLANS[MOD]; EC = PM['foule']
s = vide(); s.cycles.samples = SPP
s.render.resolution_x = s.render.resolution_y = N
peau = matiere('peau', (.36, .20, .12), .6); peau2 = matiere('peau2', (.20, .11, .07), .6); chev = matiere('chev', (.02, .016, .014), .7); ras = matiere('ras', (.12, .075, .05), .6)
bl = matiere('bl', (.88, .87, .84), .8, sheen=.2); bl2 = matiere('bl2', (.82, .80, .75), .8, sheen=.2); no = matiere('no', (.018, .018, .024), .75, sheen=.5); cr = matiere('cr', (.62, .58, .50), .8); tq = matiere('tq', (.10, .30, .30), .8)
M = {'ihram1': (peau, bl, bl, chev), 'ihram2': (peau2, bl2, bl2, ras), 'noire': (peau, no, no, no), 'claire': (peau, cr, cr, bl), 'pied': chev}
G = ['ihram1', 'ihram2', 'noire', 'claire']
T = 2.44; pas = math.degrees(math.atan2(PM['HC'], PM['D'])); pi_ = math.radians(pas); prof = T / math.sin(pi_)           # une case ; angle de vue ; écart au sol entre deux rangées
modeles = {}
for g in G:
    for f in range(8):
        modeles[g, f] = joindre('%s%d' % (g, f), marcheur(g, f / 8, M) if QUOI == 'marche' else priant(g, f, M))
# case (colonne, ligne) : colonne = pas + 8 * (tenue paire/impaire), ligne = direction + 8 * (tenue // 2)
for gi, g in enumerate(G):
    for d in range(8):
        for f in range(8):
            c = f + 8 * (gi % 2); l = d + 8 * (gi // 2)
            copie(modeles[g, f], ((c - 7.5) * T, -(l - 7.5) * prof, 0), d * math.pi / 4 - math.pi / 2)
for m in modeles.values(): m.location = (0, 0, -500)
sol = objet('sol', [(-60, -160, 0), (60, -160, 0), (60, 160, 0), (-60, 160, 0)], [(0, 1, 2, 3)], matiere('sol', (.5, .5, .5), .8)); sol.is_shadow_catcher = True
cam = bpy.data.cameras.new('c'); cam.type = 'ORTHO'; cam.ortho_scale = 16 * T; cam.clip_end = 2000
co = bpy.data.objects.new('c', cam); s.collection.objects.link(co)
# les pieds à 0,60 m du bas de la case
hz = (T / 2 - .53) / math.cos(pi_)
co.location = (0, -500 * math.cos(pi_), 500 * math.sin(pi_) + hz); co.rotation_euler = (math.pi / 2 - pi_, 0, 0); s.camera = co
w = bpy.data.worlds.new('w'); s.world = w
try: w.use_nodes = True
except Exception: pass
bg = w.node_tree.nodes['Background']; bg.inputs[0].default_value = (*EC['ciel'], 1); bg.inputs[1].default_value = 1.
l0 = lampe('SUN', EC['dos'][0], (0, 0, 0), EC['dos'][1], EC['dos'][2], angle=7)
for d, f, c in EC['app']:
    l = lampe('SUN', d, (0, 0, 0), f, c, angle=20); l.data.use_shadow = False
    try: l.data.cycles.cast_shadow = False
    except Exception: pass
s.render.image_settings.file_format = 'OPEN_EXR'; s.render.filepath = '/home/claude/ap/b/foule%d_%s.exr' % (MOD, QUOI)
bpy.ops.render.render(write_still=True)
