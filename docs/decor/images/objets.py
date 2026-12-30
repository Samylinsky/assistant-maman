# La lanterne, le voilier, les palmiers. usage : objets.py lanterne|voilier|palmier largeur echantillons
import sys, math, numpy as np; sys.path.insert(0, '/home/claude/ap/b')
import bpy; from mathutils import Vector
from outils import *; from gens import membre, boyau, boule
Q, LA, SPP = sys.argv[1], int(sys.argv[2]), int(sys.argv[3]); s = vide(); s.cycles.samples = SPP; rng = np.random.default_rng(6)
OR = (1., .66, .24); or_ = matiere('or', OR, .28, 1., OR, .10)
def ortho(l, h, cx, cz, dy=-30, pente=0.):
    c = bpy.data.cameras.new('c'); c.type = 'ORTHO'; c.ortho_scale = max(l, h); c.clip_end = 200; c.sensor_fit = 'HORIZONTAL' if l >= h else 'VERTICAL'; o = bpy.data.objects.new('c', c); s.collection.objects.link(o)
    o.location = (cx, dy * math.cos(pente), cz + dy * math.sin(pente) * -1 * -1); o.rotation_euler = (math.pi / 2 + pente, 0, 0); s.camera = o; s.render.resolution_x = LA; s.render.resolution_y = int(round(LA * h / l))
def monde(haut, bas, f=1.):
    w = bpy.data.worlds.new('w'); s.world = w
    try: w.use_nodes = True
    except Exception: pass
    n = w.node_tree; b = n.nodes['Background']; t = n.nodes.new('ShaderNodeTexCoord'); x = n.nodes.new('ShaderNodeSeparateXYZ'); n.links.new(t.outputs['Generated'], x.inputs[0]); m = n.nodes.new('ShaderNodeMapRange'); m.inputs[1].default_value = -1; n.links.new(x.outputs[2], m.inputs[0])
    r = n.nodes.new('ShaderNodeValToRGB'); n.links.new(m.outputs[0], r.inputs[0]); r.color_ramp.elements[0].color = (*bas, 1); r.color_ramp.elements[1].color = (*haut, 1); n.links.new(r.outputs[0], b.inputs[0]); b.inputs[1].default_value = f
if Q == 'lanterne':
    verre = matiere('v', (1., .5, .2), .4, emi=(1., .50, .15), force=3.4); vif = matiere('vif', (1, .8, .5), .4, emi=(1., .74, .38), force=11.)
    def T(p, m, l=False, ph=0.): return tour('t', p, 8, m, l, ph)
    T([(.30, .0), (.44, .34), (.46, .62), (.40, .98), (.26, 1.16)], verre); T([(.11, .2), (.15, .5), (.11, .85)], vif)
    T([(.20, -.10), (.36, -.06), (.36, .02), (.30, .05)], or_); T([(.05, -.42), (.02, -.36), (.08, -.30), (.03, -.24), (.10, -.18), (.22, -.10)], or_)
    T([(.30, 1.14), (.38, 1.18), (.38, 1.25), (.30, 1.27), (.27, 1.40), (.18, 1.58), (.07, 1.70), (.03, 1.80), (.06, 1.85), (.02, 1.92)], or_); an = tour('a', [(.085, -.012), (.10, 0), (.085, .012), (.07, 0)], 24, or_, True, bouche=False); an.rotation_euler = (math.pi / 2, 0, 0); an.location = (0, 0, 2.0)
    for i in range(8):
        a = i * math.pi / 4; P = [(r * math.cos(a), r * math.sin(a), z) for r, z in ((.305, .0), (.447, .34), (.467, .62), (.407, .98), (.265, 1.16))]; membre('ar', P, [.018] * 5, or_)
        for z, r in ((.34, .447), (.62, .467), (.98, .407)): b = a + math.pi / 4; membre('t', [(r * math.cos(a), r * math.sin(a), z), (r * math.cos(b), r * math.sin(b), z)], [.012, .012], or_)
        m = a + math.pi / 8; r0 = .455 * math.cos(math.pi / 8) + .006                                    # une étoile ajourée sur chaque vitre
        for k in range(8):
            t0, t1 = k * math.pi / 4, (k + 3) * math.pi / 4; q = lambda t: (r0 * math.cos(m) - .105 * math.cos(t) * math.sin(m), r0 * math.sin(m) + .105 * math.cos(t) * math.cos(m), .48 + .105 * math.sin(t)); membre('e', [q(t0), q(t1)], [.006, .006], or_)
    lampe('POINT', (0, 0, -.6), (0, 0, -1), 14, (1., .6, .25), .1); lampe('SUN', (30, -40, 50), (0, 0, 0), 1.2, (.6, .9, 1.), angle=20); monde((.05, .10, .12), (.10, .07, .04)); ortho(1.35, 2.80, 0, .80, pente=math.radians(8))
if Q == 'voilier':
    bois = matiere('bois', (.17, .085, .040), .5); bord = matiere('bord', (.42, .24, .10), .45); toile_ = matiere('toile', (.93, .85, .70), .8, emi=(1., .72, .40), force=.05); feu = matiere('feu', (1, .6, .3), .5, emi=(1., .60, .22), force=26.); corde = matiere('corde', (.10, .07, .05), .8)
    V, F, n = [], [], 40; pr = [0, .35, .7, .9, 1.]
    for i in range(n + 1):
        t = i / n * 2 - 1; l = (1 - abs(t) ** 2.6) ** .75 * .62 + .012; q = -.55 + .62 * abs(t) ** 2.4; h = .42 + .62 * max(t, 0) ** 2.6 + .52 * max(-t, 0) ** 2.8; x = t * 3.1 + .30 * max(t, 0) ** 3 - .16 * max(-t, 0) ** 3
        for k in range(-4, 5): u = abs(k) / 4; V.append((x, math.copysign(l * math.sin(u * math.pi / 2) ** .8, k) if k else 0, q + (h - q) * (1 - math.cos(u * math.pi / 2)) ** 1.15))
    for i in range(n):
        for k in range(8): a = i * 9 + k; F.append((a, a + 1, a + 10, a + 9))
    o = objet('coque', V, F, bois, True); m = o.modifiers.new('e', 'SOLIDIFY'); m.thickness = .05
    for c in (0, 8): membre('lisse', [V[i * 9 + c] for i in range(n + 1)], [.050] * (n + 1), bord)
    membre('lisse2', [(V[i * 9][0], V[i * 9][1] * 1.02 - .01, V[i * 9][2] - .20) for i in range(2, n - 1)], [.022] * (n - 3), or_)
    objet('pont', [V[i * 9 + c] for i in range(3, n - 2) for c in (0, 8)], [(2 * i, 2 * i + 1, 2 * i + 3, 2 * i + 2) for i in range(n - 6)], bord).location.z = -.16
    membre('mat', [(.25, 0, -.2), (.38, 0, 3.6)], [.060, .040], bois); A, B = Vector((-2.35, -.05, 5.15)), Vector((2.75, -.05, .95)); membre('vergue', [A[:], ((A + B) / 2 + Vector((0, 0, .05)))[:], B[:]], [.020, .045, .022], bois); C = Vector((-2.55, -.42, .72))
    V, F, n = [], [], 26                                       # la voile latine, gonflée
    for i in range(n + 1):
        for j in range(n + 1):
            u, v = i / n, j / n; P = A.lerp(B, u); q = P.lerp(C, v * .985); q.y -= .95 * math.sin(math.pi * min(u, 1)) ** .8 * math.sin(math.pi * v) * .9 * (1 - .3 * v); V.append(q[:])
    for i in range(n):
        for j in range(n): a = i * (n + 1) + j; F.append((a, a + 1, a + n + 2, a + n + 1))
    objet('voile', V, F, toile_, True)
    for p, q in ((A, (2.9, 0, .9)), (C, (-2.9, 0, .8)), ((.38, 0, 3.6), (3.0, 0, 1.0)), ((.38, 0, 3.6), (-2.6, 0, .8))): membre('c', [tuple(p), tuple(q)], [.010, .010], corde)
    for x, z in ((3.18, 1.55), (-2.75, 1.45)): membre('p', [(x, 0, z - .65), (x, 0, z)], [.018, .018], bois); boule('l', (x, 0, z + .08), (.10, .10, .14), feu); lampe('POINT', (x, -.25, z + .1), (0, 0, -1), 46, (1., .62, .26), .1)
    boyau('h', [(0, .1, .20, .16), (0, .6, .19, .15), (0, 1.0, .19, .13), (0, 1.12, .07, .07)], 16, matiere('h', (.75, .74, .70), .8)).location = (-1.75, 0, .22); boule('t', (-1.75, 0, 1.48), (.10, .11, .13), matiere('tu', (.85, .84, .80), .8))
    lampe('SUN', (-30, 50, 26), (0, 0, 0), 4.2, (1., .66, .32), angle=6); lampe('SUN', (30, -60, 40), (0, 0, 0), .55, (.55, .85, 1.), angle=20); monde((.05, .10, .13), (.14, .10, .06)); ortho(7.6, 7.6, .1, 2.35)
if Q == 'palmier':
    tr = matiere('tronc', (.20, .125, .070), .85); fe = [matiere('f%d' % i, c, .42, sheen=.1) for i, c in enumerate(((.045, .170, .060), (.070, .230, .080), (.120, .270, .085)))]; da = matiere('dattes', (.62, .24, .05), .4); fl = [matiere('fl%d' % i, c, .5, emi=c, force=.12) for i, c in enumerate(((.95, .30, .45), (1., .85, .75), (1., .62, .20)))]
    def palme(base, az, el, lon, mat):
        P, n = [], 22; p = Vector(base); a = el
        for i in range(n + 1): P.append(p.copy()); a -= (.022 + .050 * i / n) * (1.12 - .25 * math.sin(max(el, 0))); p = p + Vector((math.cos(az) * math.cos(a), math.sin(az) * math.cos(a), math.sin(a))) * lon / n
        membre('n', [q[:] for q in P], [.045 * (1 - .8 * i / n) for i in range(n + 1)], fe[1], 5); V, F = [], []; co = Vector((-math.sin(az), math.cos(az), 0))
        for i in range(2, n * 4):
            t = i / (n * 4); k = t * n; j = min(int(k), n - 1); q = P[j].lerp(P[j + 1], k - j); d = (P[j + 1] - P[j]).normalized(); up = co.cross(d).normalized(); lf = lon * .30 * math.sin(math.pi * min(1, t * .92 + .10)) ** .7 * (1 - .35 * t)
            for sg in (-1, 1):
                di = (co * sg * .80 + d * .58 + up * (.16 - .50 * t) + Vector((0, 0, -.22 - .25 * rng.random()))).normalized(); w = d * .020; e = q + di * lf; m = q + di * lf * .55 + Vector((0, 0, .03)); b = len(V); V += [(q - w)[:], (q + w)[:], (m + w * 1.3)[:], e[:], (m - w * 1.3)[:]]; F += [(b, b + 1, b + 2, b + 4), (b + 4, b + 2, b + 3)]
        objet('p', V, F, mat)
    def arbre(x, y, h, pen, n, g):
        P = [(x + pen * (t * t), y + .1 * math.sin(t * 3), h * t) for t in np.linspace(0, 1, 26)]; membre('t', P, [.27 - .09 * t + .022 * (i % 2) for i, t in enumerate(np.linspace(0, 1, 26))], tr, 14); so = P[-1]
        for i in range(n): u = (i + .5) / n; palme(so, i * 2.39996 + g, math.radians(76 - 104 * u ** .85), 3.3 * (.82 + .3 * rng.random()), fe[int(rng.integers(0, 3))])
        for i in range(5):
            a = i * 1.3 + g; q = Vector(so) + Vector((.42 * math.cos(a), .42 * math.sin(a) - .15, -.45)); membre('r', [so, (q + Vector((0, 0, .3)))[:], q[:]], [.03, .03, .02], tr, 5)
            for _ in range(26): r = rng.normal(0, .11, 3); boule('d', (q.x + r[0], q.y + r[1], q.z - .20 + r[2] * 1.7), .050, da, 6)
    arbre(-1.0, 1.2, 8.4, -.5, 30, .3); arbre(.75, 0., 6.4, .75, 30, 1.7); arbre(-2.1, -1.0, 4.6, -.7, 26, 2.9)
    for _ in range(330):                                         # les buissons et les fleurs au pied
        x, y = rng.normal(-.3, 1.5), rng.uniform(-2.4, .6); z = abs(rng.normal(0, .55)) * (1.6 - .3 * abs(x)); a, e, l = rng.uniform(0, 6.28), rng.uniform(.1, 1.2), rng.uniform(.35, .85); d = Vector((math.cos(a) * math.cos(e), math.sin(a) * math.cos(e), math.sin(e))) * l; w = Vector((-math.sin(a), math.cos(a), 0)) * l * .16; p = Vector((x, y, max(z, 0)))
        objet('b', [p[:], (p + d * .5 + w)[:], (p + d)[:], (p + d * .5 - w)[:]], [(0, 1, 2, 3)], fe[int(rng.integers(0, 3))])
        if rng.random() < .30:
            c = p + d
            for k in range(5): b = k * 1.2566; boule('fl', (c.x + .075 * math.cos(b), c.y - .06, c.z + .075 * math.sin(b)), (.060, .03, .060), fl[int(rng.integers(0, 3))] if k else fl[2], 8)
    lampe('SUN', (-40, 60, 60), (0, 0, 0), 5.2, (1., .86, .56), angle=5); lampe('SUN', (40, -60, 60), (0, 0, 0), 2.6, (.90, 1., .90), angle=25); monde((.22, .54, .48), (.16, .26, .18), 1.5); ortho(8.6, 13.2, -.2, 5.3)
s.render.image_settings.file_format = 'OPEN_EXR'; s.render.filepath = '/home/claude/ap/b/o_%s.exr' % Q; bpy.ops.render.render(write_still=True)
