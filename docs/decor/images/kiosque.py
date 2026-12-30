# Le balcon du muezzin : le haut d'un minaret, au premier plan. Même appareil photo que mecque.py
import sys, math, json; sys.path.insert(0, '/home/claude/ap/b')
import bpy; from mathutils import Vector
from outils import *; from gens import *
QUI = int(sys.argv[1]); PX = int(sys.argv[2]); SPP = int(sys.argv[3])      # avec ou sans le muezzin ; pixels par largeur d'écran
P = json.load(open('/home/claude/ap/b/plan.json')); D, HC, FOC = P['D'], P['HC'], P['FOC']
PROF = 45.; X = -.375 / FOC * PROF; ZS = 13.6                          # distance, place, hauteur du plancher
L0, L1, H0, H1 = -.5, -.24, -.115, .435                                 # le cadre, en largeurs d'écran autour de l'horizon (y vers le bas)
s = vide(); s.cycles.samples = SPP
s.render.resolution_x = int(round((L1 - L0) * PX)); s.render.resolution_y = int(round((H1 - H0) * PX))
cam = bpy.data.cameras.new('c'); cam.sensor_fit = 'HORIZONTAL'; cam.sensor_width = 36; cam.lens = 36 * FOC / (L1 - L0)
cam.shift_x = ((L0 + L1) / 2) / (L1 - L0); cam.shift_y = -((H0 + H1) / 2) / (L1 - L0); cam.clip_end = 3000
co = bpy.data.objects.new('c', cam); s.collection.objects.link(co); co.location = (0, -D, HC); co.rotation_euler = (math.pi / 2, 0, 0); s.camera = co

OR = (1.0, .66, .24)
mar = matiere('mar', (.70, .69, .66), .45); cis = matiere('cis', (.60, .57, .52), .6); or_ = matiere('or', OR, .28, 1., OR, .10); orv = matiere('orv', OR, .3, .9, OR, .22)
feu = matiere('feu', (1, .6, .25), .6, emi=(1., .60, .24), force=16.); vert = matiere('vert', (.2, 1, .6), .5, emi=(.10, .95, .55), force=2.2)
bois = matiere('bois', (.12, .06, .03), .5)
o = []
T8 = math.pi / 8
def pose(ob, dx=0, dy=0, dz=0): ob.location = (X + dx, -D + PROF + dy, ZS + dz); return ob
# le fût, cannelé, avec ses bandeaux
pose(tour('fut', [(1.50, -30), (1.42, -9), (1.42, -8.7), (1.56, -8.55), (1.56, -8.3), (1.40, -8.15), (1.34, -4.2)], 8, mar, False, T8))
for i in range(8):
    a = i * math.pi / 4
    c = tour('col', [(.13, -22), (.13, -4.4)], 8, cis); pose(c, 1.36 * math.cos(a + T8), 1.36 * math.sin(a + T8))
pose(tour('band', [(1.40, -4.4), (1.62, -4.25), (1.62, -4.0), (1.45, -3.85), (1.45, -3.6)], 8, or_, False, T8))
# les muqarnas : trois rangs de petites niches qui portent le balcon
for k, (r, z, n) in enumerate(((1.62, -3.55, 16), (1.92, -2.65, 20), (2.24, -1.75, 24))):
    pose(tour('cone%d' % k, [(r - .22, z), (r - .10, z + .25), (r + .12, z + .80), (r + .14, z + .92)], 32, cis))
    ni = travee('ni', 2 * math.pi * (r + .17) / n * 1.012, .92, math.pi * r / n * .72, .30, .78, .30, mar)
    for i in range(n):
        a = 2 * math.pi * (i + .5 * (k % 2)) / n; c = copie(ni, (0, 0, 0), a + math.pi / 2); pose(c, (r + .16) * math.cos(a), (r + .16) * math.sin(a), z)
    ni.location = (0, 0, -900)
pose(tour('dalle', [(2.45, -.86), (2.62, -.70), (2.62, -.42), (2.50, -.32), (2.50, -.02)], 32, mar)); pose(tour('filet', [(2.63, -.62), (2.68, -.56), (2.63, -.50)], 32, orv))
pose(tour('vert', [(2.53, -.40), (2.55, -.37), (2.53, -.34)], 32, vert))
# la balustrade ajourée
nb = 16; R = 2.36; wb = 2 * math.pi * R / nb
ba = travee('ba', wb, .92, wb * .30, .34, .72, .07, mar, base=.14)
for i in range(nb):
    a = 2 * math.pi * i / nb; c = copie(ba, (0, 0, 0), a + math.pi / 2); pose(c, R * math.cos(a), R * math.sin(a))
    if i % 2 == 0:
        q = tour('pot', [(.09, 0), (.09, 1.02), (.12, 1.06), (.05, 1.16), (.09, 1.24), (.02, 1.36)], 10, mar); a += math.pi / nb; pose(q, R * math.cos(a), R * math.sin(a))
ba.location = (0, 0, -900)
pose(tour('main', [(R - .07, .92), (R - .09, .96), (R - .07, 1.0), (R + .07, 1.0), (R + .09, .96), (R + .07, .92)], 64, or_, bouche=False))
# le kiosque : huit colonnes fines, des arcs, le dôme d'or, le croissant
Rk = 1.72; hk = 3.05; TK = math.atan2(-PROF, -X) + math.pi / 2          # une arche s'ouvre face à nous
for i in range(8):
    a = i * math.pi / 4 + T8 + TK
    pose(tour('c', [(.16, 0), (.16, .18), (.10, .26), (.085, hk * .72), (.11, hk * .74), (.17, hk * .80), (.17, hk * .84)], 12, mar), Rk * math.cos(a), Rk * math.sin(a))
wa = 2 * Rk * math.sin(T8)
ar = travee('ar', wa * 1.04, hk * .42, wa * .40, .02, hk * .29, .22, mar); arr = copie(ar)
for i in range(8):
    a = i * math.pi / 4 + TK; c = copie(ar, (0, 0, 0), a + math.pi / 2); q = Rk * math.cos(T8) + .10; pose(c, q * math.cos(a), q * math.sin(a), hk * .82)
ar.location = arr.location = (0, 0, -900)
zt = hk * 1.24
pose(tour('corn', [(1.78, zt), (2.10, zt + .14), (2.16, zt + .22), (2.16, zt + .36), (1.86, zt + .42)], 8, mar, False, T8 + TK)); pose(tour('cornf', [(2.13, zt + .20), (2.20, zt + .26), (2.13, zt + .32)], 8, orv, False, T8 + TK))
pose(tour('tam', [(1.60, zt + .40), (1.60, zt + .85), (1.68, zt + .90)], 32, cis))
pose(tour('plaf', [(1.9, zt + .02), (.02, zt + .03)], 8, bois, False, T8))
zd = zt + .88; V, F = [], []; n = 96                                     # dôme à côtes
pr = [(1.66, 0), (1.74, .20), (1.78, .48), (1.70, .86), (1.48, 1.26), (1.14, 1.64), (.76, 1.96), (.42, 2.20), (.18, 2.40), (.08, 2.56)]
from scipy.interpolate import PchipInterpolator
import numpy as np
_t = np.linspace(0, 1, len(pr)); _q = np.linspace(0, 1, 44); from scipy.interpolate import CubicSpline
pr = list(zip(CubicSpline(_t, [p[0] for p in pr])(_q), CubicSpline(_t, [p[1] for p in pr])(_q)))
for r, z in pr:
    for i in range(n):
        g = 2 * math.pi * i / n; k = r * (1 + .035 * abs(math.cos(8 * g)) ** .6 - .02); V.append((k * math.cos(g), k * math.sin(g), z))
for j in range(len(pr) - 1):
    for i in range(n): F.append((j * n + i, j * n + (i + 1) % n, (j + 1) * n + (i + 1) % n, (j + 1) * n + i))
F.append(tuple(range((len(pr) - 1) * n, len(pr) * n)))
pose(objet('dome', V, F, or_, True), 0, 0, zd)
pose(tour('fle', [(.07, zd + 2.5), (.06, zd + 2.7), (.17, zd + 2.86), (.06, zd + 3.02), (.05, zd + 3.12), (.11, zd + 3.22), (.04, zd + 3.32), (.03, zd + 3.42)], 12, orv))
V, F = [], []; n = 28; rc = .30; zc = zd + 3.74
for i in range(n + 1):
    a = math.radians(-52 + 284 * i / n); e = .11 * math.sin(math.pi * i / n) + .008
    for r in (rc, rc - e): V += [(r * math.cos(a) , y, zc + r * math.sin(a) + (rc - r) * .3) for y in (-.03, .03)]
for i in range(n):
    q = i * 4; F += [(q, q + 4, q + 5, q + 1), (q + 2, q + 3, q + 7, q + 6), (q, q + 2, q + 6, q + 4), (q + 1, q + 5, q + 7, q + 3)]
pose(objet('cro', V, F, orv))
# la lanterne
pose(tour('chaine', [(.012, zt - .55), (.012, zt)], 6, or_)); pose(tour('lan', [(.02, zt - 1.05), (.10, zt - .98), (.13, zt - .80), (.09, zt - .62), (.02, zt - .55)], 8, feu))
l = lampe('POINT', (0, 0, 0), (0, 0, -1), 420, (1., .62, .28), .14); pose(l, 0, 0, zt - 1.15)
if QUI:
    M = (matiere('robe', (.80, .77, .70), .8, sheen=.2), matiere('cape', (.62, .52, .38), .75, sheen=.3), matiere('peau', (.33, .19, .12), .6), matiere('turban', (.90, .89, .86), .8), or_)
    cap = math.atan2(D - PROF, -X) - math.pi / 2                        # il regarde la Kaaba
    m = joindre('muezzin', muezzin(M)); m.rotation_euler.z = cap + math.radians(20); m.scale = (1.26, 1.26, 1.26); pose(m, .12, -.36)
w = bpy.data.worlds.new('w'); s.world = w
try: w.use_nodes = True
except Exception: pass
nt = w.node_tree; bg = nt.nodes['Background']
tc = nt.nodes.new('ShaderNodeTexCoord'); sx = nt.nodes.new('ShaderNodeSeparateXYZ'); nt.links.new(tc.outputs['Generated'], sx.inputs[0])
r = nt.nodes.new('ShaderNodeValToRGB'); nt.links.new(sx.outputs[1], r.inputs[0]); e = r.color_ramp.elements       # doré derrière, turquoise devant
mr = nt.nodes.new('ShaderNodeMapRange'); mr.inputs[1].default_value = -1; mr.inputs[2].default_value = 1; nt.links.new(sx.outputs[1], mr.inputs[0]); nt.links.new(mr.outputs[0], r.inputs[0])
e.new(.62); e[0].color = (.03, .085, .10, 1); e[1].color = (.10, .08, .05, 1); e[2].color = (1.3, .60, .18, 1); e[1].position = .62; e[2].position = 1.
nt.links.new(r.outputs[0], bg.inputs[0])
lampe('SUN', (30, 200, 74), (0, 0, 0), 2.6, (1., .56, .20), angle=6)
lampe('AREA', (X - 14, -D + PROF - 26, ZS + 14), (X, -D + PROF, ZS), 2600, (1., .84, .62), 8)
lampe('AREA', (X + 24, -D + PROF - 16, ZS + 6), (X, -D + PROF, ZS), 2300, (.40, .92, 1.), 8)
s.render.image_settings.file_format = 'OPEN_EXR'; s.render.filepath = '/home/claude/ap/b/kiosque%d.exr' % QUI
bpy.ops.render.render(write_still=True)
