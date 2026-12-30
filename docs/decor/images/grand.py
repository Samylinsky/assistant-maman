# Le grand muezzin sur son balcon, au premier plan. usage : grand.py modele quoi(balcon|homme|essai) pixels_par_largeur echantillons
import sys, math, json, numpy as np; sys.path.insert(0, '/home/claude/ap/b')
import bpy; from mathutils import Vector
from outils import *; from homme import homme
MOD, QUOI, PX, SPP = int(sys.argv[1]), sys.argv[2], int(sys.argv[3]), int(sys.argv[4])
F, P = 1.12, 10.
# côté, place, hauteur du plancher sous l'horizon, taille ; couleurs ; lumière de derrière (direction, force, couleur), d'appoint, du ciel
R = {
 1: dict(cote=0, x0=.118, sol=.262, ech=1.16, cape=(.012, .170, .110), pierre=(.62, .58, .50), dos=((.75, 1., .38), 5.0, (1., .62, .26)), app=((-.55, -.9, .75), .95, (1., .86, .66)), froid=((.9, -.5, .5), .55, (.45, .92, 1.)), ciel=((.035, .060, .062), (.62, .34, .13)), lan=260),
 2: dict(cote=0, x0=.118, sol=.095, bas=.270, ech=1.08, cape=(.020, .045, .120), pierre=(.42, .50, .60), dos=((-.10, 1., .55), 4.6, (.70, .86, 1.)), app=((.6, -.9, .6), .42, (.62, .82, 1.)), froid=((.95, .1, .35), 1.2, (1., .66, .34)), ciel=((.020, .040, .070), (.20, .28, .40)), lan=120),
 3: dict(cote=1, x0=.880, sol=.235, bas=.32, ech=1.10, cape=(.012, .120, .150), pierre=(.74, .62, .56), dos=((-.45, 1., .30), 4.6, (1., .60, .42)), app=((.6, -.9, .8), .9, (.95, .82, .90)), froid=((-.9, -.5, .6), .5, (.62, .80, 1.)), ciel=((.090, .075, .105), (.95, .46, .30)), lan=150),
 4: dict(cote=1, x0=.880, sol=.262, ech=1.16, cape=(.235, .018, .034), pierre=(.66, .70, .64), dos=((-.6, 1., .8), 4.2, (1., .86, .56)), app=((.5, -.9, 1.), .9, (.85, 1., .95)), froid=((-.9, -.5, .5), .6, (.35, .95, .85)), ciel=((.040, .130, .120), (.42, .52, .32)), lan=140),
 5: dict(cote=0, x0=.120, sol=.362, bas=.29, ech=1.18, cape=(.80, .80, .76), pierre=(.34, .46, .40), dos=((.25, .7, 1.), 4.4, (.62, 1., .80)), app=((-.5, -.9, .7), .5, (1., .84, .56)), froid=((.9, .2, .4), .8, (1., .74, .36)), ciel=((.010, .055, .045), (.10, .36, .26)), lan=230),
}[MOD]
sg = 1 if R['cote'] == 0 else -1
s = vide(); s.cycles.samples = SPP
SO = R['sol']; L0, L1, H0, H1 = R['x0'] - .5 - .165, R['x0'] - .5 + .165, SO - .302, SO + R.get('bas', .178)
M0, M1, K0, K1 = R['x0'] - .5 - .095, R['x0'] - .5 + .095, SO - .250, SO + .020              # le cadre de l'homme seul
def cadre(a, b, c, d):
    s.render.resolution_x = int(round((b - a) * PX)); s.render.resolution_y = int(round((d - c) * PX))
    cam.sensor_fit = 'HORIZONTAL'; cam.sensor_width = 36; cam.lens = 36 * F / (b - a); cam.shift_x = ((a + b) / 2) / (b - a); cam.shift_y = -((c + d) / 2) / (b - a)
cam = bpy.data.cameras.new('c'); cam.clip_end = 500; co = bpy.data.objects.new('c', cam); s.collection.objects.link(co); co.rotation_euler = (math.pi / 2, 0, 0); s.camera = co
C = Vector(((R['x0'] - .5) * P / F, P, -R['sol'] * P / F))
OR = (1., .66, .24)
pi_ = matiere('pierre', R['pierre'], .5); ci = matiere('ciselé', tuple(v * .82 for v in R['pierre']), .6); or_ = matiere('or', OR, .26, 1., OR, .10); orv = matiere('orv', OR, .3, .9, OR, .25)
verre = matiere('verre', (1, .6, .25), .5, emi=(1., .58, .20), force=9.); teint = matiere('teint', (.1, .9, .8), .4, emi=(.12, .90, .80) if MOD != 5 else (.2, 1., .5), force=1.1)
B = []
def pose(o, dx=0, dy=0, dz=0): o.location = (C.x + dx, C.y + dy, C.z + dz); B.append(o); return o
T8 = math.pi / 8; RB = 1.34
pose(tour('sol', [(RB + .02, -.10), (RB + .10, -.06), (RB + .10, -.01), (RB + .02, 0.)], 64, pi_)); pose(tour('fil', [(RB + .10, -.055), (RB + .125, -.035), (RB + .10, -.015)], 64, orv, bouche=False))
pose(tour('dessous', [(RB - .10, -.26), (RB + .02, -.20), (RB + .06, -.10)], 64, ci)); pose(tour('fil2', [(RB + .040, -.172), (RB + .052, -.163), (RB + .047, -.154)], 64, teint, bouche=False))
for k, (r, z, n) in enumerate(((RB - .16, -.60, 26), (RB - .34, -.94, 22), (RB - .50, -1.28, 18), (RB - .64, -1.62, 14))):         # les niches qui portent le balcon
    pose(tour('cone', [(r - .10, z), (r - .03, z + .10), (r + .10, z + .30), (r + .11, z + .36)], 48, ci))
    ni = travee('ni', 2 * math.pi * (r + .10) / n * 1.012, .35, math.pi * r / n * .74, .10, .30, .13, pi_)
    for i in range(n):
        a = 2 * math.pi * (i + .5 * (k % 2)) / n; pose(copie(ni, (0, 0, 0), a + math.pi / 2), (r + .10) * math.cos(a), (r + .10) * math.sin(a), z)
    ni.location = (0, 0, -900)
pose(tour('bague', [(.72, -1.78), (.80, -1.72), (.80, -1.62), (.72, -1.56)], 8, or_, False, T8)); pose(tour('fut', [(.70, -9), (.70, -1.7)], 8, pi_, False, T8))
for k in range(8):
    a = k * math.pi / 4; pose(tour('nerv', [(.062, -9), (.062, -1.80)], 8, ci), .66 * math.cos(a + T8), .66 * math.sin(a + T8))
pose(tour('bague2', [(.72, -2.72), (.78, -2.68), (.78, -2.60), (.72, -2.56)], 8, or_, False, T8))
# la balustrade : des étoiles ajourées, basse, pour bien voir l'homme
nb = 14; hb = .56; wb = 2 * math.pi * RB / nb
def panneau(w, h, ep, mat):
    V, F_ = [], []; cx, cz = 0, h * .52; ro, n = min(w, h) * .36, 16
    et = [((ro if i % 2 == 0 else ro * .765) * math.cos(math.pi * i / 8 + math.pi / 8), (ro if i % 2 == 0 else ro * .765) * math.sin(math.pi * i / 8 + math.pi / 8)) for i in range(16)]
    def bord(a):
        c, s_ = math.cos(a), math.sin(a); k = min((w / 2) / max(abs(c), 1e-6), ((h - cz) if s_ > 0 else cz) / max(abs(s_), 1e-6)); return (c * k, s_ * k)
    N = 64
    for y in (0, ep):
        for i in range(N):
            a = 2 * math.pi * i / N; j = (a - math.pi / 8) / (math.pi / 8); i0 = int(math.floor(j)) % 16; f = j - math.floor(j); p, q = et[i0], et[(i0 + 1) % 16]
            V += [(p[0] * (1 - f) + q[0] * f, y, cz + p[1] * (1 - f) + q[1] * f), (bord(a)[0], y, cz + bord(a)[1])]
    for i in range(N):
        a, b = 2 * i, 2 * ((i + 1) % N); F_ += [(a, a + 1, b + 1, b), (2 * N + a, 2 * N + b, 2 * N + b + 1, 2 * N + a + 1), (a, b, 2 * N + b, 2 * N + a)]
    return objet('pan', V, F_, mat)
pa = panneau(wb, hb - .06, .045, pi_)
rosa = tour('rosa', [(.03, 0), (.075, .012), (.075, .030), (.03, .042)], 8, orv, False)
for i in range(nb):
    a = 2 * math.pi * (i + .5) / nb; pose(copie(pa, (0, 0, 0), a + math.pi / 2), RB * math.cos(a), RB * math.sin(a), .02)
    b = a + math.pi / nb; pose(tour('pot', [(.052, 0), (.052, hb + .03), (.075, hb + .05), (.075, hb + .08), (.030, hb + .10), (.060, hb + .15), (.055, hb + .19), (.012, hb + .25)], 12, pi_), RB * math.cos(b), RB * math.sin(b))
pa.location = (0, 0, -900); rosa.location = (0, 0, -900)
pose(tour('main', [(RB - .045, hb - .035), (RB - .055, hb), (RB - .040, hb + .025), (RB + .040, hb + .025), (RB + .055, hb), (RB + .045, hb - .035)], 72, or_, bouche=False))
# la lanterne, sur sa crosse d'or
gx, gy = -sg * (RB - .30), .34; crosse = []
for i in range(26):
    t = i / 25; crosse.append((gx + (0 if t < .72 else sg * .20 * math.sin((t - .72) / .28 * math.pi / 2)), gy, 2.02 * min(t / .72, 1) + (0 if t < .72 else .16 * math.sin((t - .72) / .28 * math.pi))))
from gens import membre
pose(membre('crosse', crosse, [.024] * 26, or_)); lx = gx + sg * .20; lz = 1.98
pose(tour('chaine', [(.006, lz - .10), (.006, lz + .02)], 6, or_), lx, gy)
pose(tour('chap', [(.012, lz - .09), (.03, lz - .12), (.055, lz - .17), (.115, lz - .235), (.135, lz - .245), (.12, lz - .26)], 6, or_, False), lx, gy)
pose(tour('corps', [(.098, lz - .26), (.118, lz - .36), (.108, lz - .47), (.070, lz - .53)], 6, verre, False), lx, gy)
for i in range(6):
    a = i * math.pi / 3; pose(membre('ar', [((.102) * math.cos(a), (.102) * math.sin(a), lz - .255), (.124 * math.cos(a), .124 * math.sin(a), lz - .36), (.114 * math.cos(a), .114 * math.sin(a), lz - .47), (.074 * math.cos(a), .074 * math.sin(a), lz - .535)], [.0085] * 4, or_), lx, gy)
pose(tour('fond', [(.085, lz - .52), (.095, lz - .54), (.05, lz - .575), (.015, lz - .62), (.022, lz - .645), (.004, lz - .67)], 6, or_, False), lx, gy)
la = lampe('POINT', (0, 0, 0), (0, 0, -1), R['lan'], (1., .62, .28), .10); la.location = (C.x + lx + sg * .10, C.y + gy - .16, C.z + lz - .40)
# les lumières
def soleil(d, f, c, an):
    d = Vector(d); return lampe('SUN', d * 100, (0, 0, 0), f, c, angle=an)
soleil(*R['dos'], 5); soleil(*R['app'], 30); soleil(*R['froid'], 25)
w = bpy.data.worlds.new('w'); s.world = w
try: w.use_nodes = True
except Exception: pass
nt = w.node_tree; bg = nt.nodes['Background']; tc = nt.nodes.new('ShaderNodeTexCoord'); sx = nt.nodes.new('ShaderNodeSeparateXYZ'); nt.links.new(tc.outputs['Generated'], sx.inputs[0])
mr = nt.nodes.new('ShaderNodeMapRange'); mr.inputs[1].default_value = -1; mr.inputs[2].default_value = 1; nt.links.new(sx.outputs[1], mr.inputs[0]); r = nt.nodes.new('ShaderNodeValToRGB'); nt.links.new(mr.outputs[0], r.inputs[0])
r.color_ramp.elements[0].color = (*R['ciel'][0], 1); r.color_ramp.elements[0].position = .45; r.color_ramp.elements[1].color = (*R['ciel'][1], 1); nt.links.new(r.outputs[0], bg.inputs[0])

def tissu(nom, col, sheen=.4, rug=.75):
    m = matiere(nom, col, rug, sheen=sheen); t, N, L_, Bs = noeuds(m)
    at = N.new('ShaderNodeAttribute'); at.attribute_name = 'or'; mi = N.new('ShaderNodeMix'); mi.data_type = 'RGBA'; mi.inputs[6].default_value = (*col, 1); mi.inputs[7].default_value = (1., .62, .20, 1)
    L_.new(at.outputs['Fac'], mi.inputs[0]); L_.new(mi.outputs[2], Bs.inputs['Base Color'])
    e = N.new('ShaderNodeMath'); e.operation = 'MULTIPLY'; e.inputs[1].default_value = .85; L_.new(at.outputs['Fac'], e.inputs[0]); L_.new(e.outputs[0], Bs.inputs['Metallic'])
    Bs.inputs['Emission Color'].default_value = (1., .56, .17, 1); g = N.new('ShaderNodeMath'); g.operation = 'MULTIPLY'; g.inputs[1].default_value = .22; L_.new(at.outputs['Fac'], g.inputs[0]); L_.new(g.outputs[0], Bs.inputs['Emission Strength'])
    return m
def quads(nom, V, F_, mat, oro=None):
    me = bpy.data.meshes.new(nom); me.from_pydata(V.tolist(), [], F_.tolist()); me.update(); me.polygons.foreach_set('use_smooth', np.ones(len(F_), bool)); me.materials.append(mat)
    if oro is not None: a = me.attributes.new('or', 'FLOAT', 'POINT'); a.data.foreach_set('value', oro.astype(np.float32))
    o = bpy.data.objects.new(nom, me); s.collection.objects.link(o); m = o.modifiers.new('l', 'SMOOTH'); m.factor = .5; m.iterations = 4; return o
MA = dict(cape=tissu('cape', R['cape']), robe=tissu('robe', (.82, .81, .77)), peau=matiere('peau', (.34, .185, .115), .5), barbe=matiere('barbe', (.055, .045, .040), .8), turban=tissu('turban', (.88, .87, .83), .3))
cap = math.atan2(1., .42 * sg) - math.pi / 2                            # tourné vers la Kaaba
def dresser(an):
    G = []
    for k, (V, F_) in homme(an, .0062).items():
        if not len(V): continue
        oro = np.zeros(len(V))
        if k == 'cape':
            x, y, z = V.T; b = lambda a, b_, x_: ((x_ > a) & (x_ < b_)).astype(float)
            oro = np.maximum.reduce([b(.095, .150, z), b(.170, .182, z), b(1.487, 1.60, z) * (np.hypot(x, y) < .135), (np.abs(x) < .0075) * (y < 0) * (z > .18) * (z < 1.50)])
        if k == 'turban': oro = ((V[:, 2] < 1.262) & (V[:, 2] > 1.246)).astype(float)
        o = quads(k, V, F_, MA[k], oro); o.scale = (R['ech'],) * 3; o.rotation_euler.z = cap; o.location = (C.x + .06 * sg, C.y + .10, C.z); G.append(o)
    return G
s.render.image_settings.file_format = 'OPEN_EXR'
def rendre(f): s.render.filepath = f; bpy.ops.render.render(write_still=True)
if QUOI in ('essai', 'essai2'):
    cadre(L0, L1, H0, H1); dresser(.0 if QUOI == 'essai' else .6); rendre('/home/claude/ap/b/g_essai.exr')
elif QUOI == 'balcon': cadre(L0, L1, H0, H1); rendre('/home/claude/ap/b/g%d_balcon.exr' % MOD)
else:
    cadre(M0, M1, K0, K1)
    for o in B: o.is_holdout = True
    for i in range(8):
        G = dresser(-.70 + .20 * i); rendre('/home/claude/ap/b/g%d_h%d.exr' % (MOD, i))
        for o in G: me = o.data; bpy.data.objects.remove(o, do_unlink=True); bpy.data.meshes.remove(me)
json.dump(dict(cote=R['cote'], x0=R['x0'], balcon=[R['x0'] - .165, H0, .33, H1 - H0], homme=[R['x0'] - .095, K0, .19, K1 - K0], sol=SO), open('/home/claude/ap/b/g%d.json' % MOD, 'w'))
