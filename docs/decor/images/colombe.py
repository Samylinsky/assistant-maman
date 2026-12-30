# La colombe : huit battements d'ailes, cinq directions. usage : colombe.py case echantillons
import sys, math, numpy as np; sys.path.insert(0, '/home/claude/ap/b')
import bpy; from mathutils import Vector, Matrix
from outils import *; from gens import membre, boule
N, SPP = int(sys.argv[1]), int(sys.argv[2]); s = vide(); s.cycles.samples = SPP
bl = matiere('blanc', (.90, .89, .86), .7, sheen=.2); pl = matiere('plume', (.93, .92, .89), .65); be = matiere('bec', (.62, .33, .26), .5); oe = matiere('oeil', (.02, .015, .01), .2)
def corps(M):
    P = [(-.30, .000, .030, .022), (-.24, .004, .052, .036), (-.14, .006, .088, .070), (-.02, .002, .112, .100), (.10, .006, .104, .102), (.19, .030, .076, .080), (.255, .060, .054, .056), (.31, .078, .050, .052), (.355, .078, .036, .036), (.385, .070, .012, .012)]
    V, F, n = [], [], 20
    from scipy.interpolate import PchipInterpolator as PI
    X = [p[0] for p in P]; f = [PI(X, [p[i] for p in P]) for i in (1, 2, 3)]; xs = np.linspace(X[0], X[-1], 34)
    for x in xs:
        for k in range(n): a = 2 * math.pi * k / n; V.append(M @ Vector((x, float(f[1](x)) * math.cos(a), float(f[0](x)) + float(f[2](x)) * math.sin(a))))
    for i in range(33):
        for k in range(n): a, b = i * n + k, i * n + (k + 1) % n; F.append((a, b, b + n, a + n))
    F += [tuple(range(n))[::-1], tuple(33 * n + k for k in range(n))]; G = [objet('corps', [v[:] for v in V], F, bl, True)]
    G.append(boule('bec', (M @ Vector((.402, 0, .064)))[:], (.030, .010, .009), be))
    for c in (-1, 1): G.append(boule('oeil', (M @ Vector((.335, c * .040, .090)))[:], (.008, .008, .008), oe))
    for i in range(9):                                     # la queue en éventail
        a = (i - 4) * .105; u, w = Vector((-math.cos(a), math.sin(a), -.03 + .012 * abs(i - 4))), Vector((math.sin(a), math.cos(a), 0)) * .026; p = Vector((-.24, 0, .004 + .001 * (i % 2))); q = p + u * (.30 - .010 * abs(i - 4))
        G.append(objet('q', [(M @ v)[:] for v in (p - w * .5, p + w * .5, q + w, q + u * .014, q - w)], [(0, 1, 2, 3, 4)], pl))
    return G
def aile(M, c, a1, a2, tor, pli):
    """une aile en deux parties : bras (a1) puis main (a2) ; pli : la main se replie quand l'aile remonte ; des plumes au bord"""
    G = []; ep = Vector((.115, c * .070, .055)); L1, L2 = .235, .300
    d1 = Vector((.05, c * math.cos(a1), math.sin(a1))).normalized(); co = ep + d1 * L1; d2 = Vector((-.10 - pli * .9, c * math.cos(a2), math.sin(a2))).normalized(); bo = co + d2 * L2
    G.append(membre('b', [(M @ v)[:] for v in (ep, ep + d1 * L1 * .5, co, co + d2 * L2 * .5, bo)], [.026, .024, .019, .013, .005], bl, 8))
    ar = Vector((-1, 0, tor)).normalized()
    def plume(p, d, l, w):
        d = d.normalized(); n = d.cross(Vector((0, c * math.cos((a1 + a2) / 2), math.sin((a1 + a2) / 2)))).normalized(); t = n.cross(d).normalized() * w
        V = [p - t * .45, p + t * .45, p + d * l * .55 + t, p + d * l * .92 + t * .62, p + d * l, p + d * l * .92 - t * .62, p + d * l * .55 - t]; V = [v + n * .0015 * (len(G) % 3) for v in V]; G.append(objet('pl', [(M @ v)[:] for v in V], [tuple(range(7))], pl))
    for i in range(11): t = i / 10; plume(ep.lerp(co, t), ar + d1 * .10 * t, .205 + .012 * math.sin(t * 3), .031)
    for i in range(10): t = i / 9; p = co.lerp(bo, t); k = t ** 1.25; plume(p, ar * (1 - k) + d2 * (k * 1.5 + .10), .215 + .075 * math.sin(math.pi * (.25 + .60 * t)), .0330 - .009 * t)
    for i in range(16): t = i / 15; p = ep.lerp(co, t * 2) if t < .5 else co.lerp(bo, t * 2 - 1); plume(p + Vector((0, 0, .006)), ar * (1 - .6 * t) + d2 * .55 * t, .105, .017)       # les couvertures
    return G
c = bpy.data.cameras.new('c'); c.type = 'ORTHO'; c.ortho_scale = 1.40; o = bpy.data.objects.new('c', c); s.collection.objects.link(o); el = math.radians(16); o.location = (0, -20 * math.cos(el), 20 * math.sin(el)); o.rotation_euler = (math.pi / 2 - el, 0, 0); s.camera = o; s.render.resolution_x = s.render.resolution_y = N
lampe('SUN', (30, -40, 90), (0, 0, 0), 2.6, (1., .96, .90), angle=20); lampe('SUN', (-50, 30, 40), (0, 0, 0), 1.6, (.80, .90, 1.), angle=30)
w = bpy.data.worlds.new('w'); s.world = w
try: w.use_nodes = True
except Exception: pass
w.node_tree.nodes['Background'].inputs[0].default_value = (.46, .50, .56, 1); w.node_tree.nodes['Background'].inputs[1].default_value = .55
s.render.image_settings.file_format = 'OPEN_EXR'; pl_ = []
from exr import lire
Z = np.zeros((5 * N, 8 * N, 4), np.float32)
for r, cap in enumerate((90, 45, 0, -45, -90)):           # rangée 0 : s'éloigne ; 2 : de profil vers la droite ; 4 : vient vers nous
    for f in range(8):
        t = f / 8 * 2 * math.pi; b1 = .20 + .78 * math.cos(t); b2 = .10 + .92 * math.cos(t - .75); pli = max(0, -math.sin(t - .2)) * .85 if f else 0.; up = -.030 * math.cos(t)
        if False: pass
        M = Matrix.Rotation(math.radians(cap), 4, 'Z') @ Matrix.Translation((0, 0, up)) @ Matrix.Rotation(math.radians(-7), 4, 'Y')
        G = corps(M) + aile(M, 1, b1, b2, -.10 - .25 * math.sin(t), pli) + aile(M, -1, b1, b2, -.10 - .25 * math.sin(t), pli)
        s.render.filepath = '/tmp/col.exr'; bpy.ops.render.render(write_still=True); Z[r * N:(r + 1) * N, f * N:(f + 1) * N] = lire('/tmp/col.exr')
        for g in G: me = g.data; bpy.data.objects.remove(g, do_unlink=True)
np.save('/home/claude/ap/b/colombe.npy', Z)
