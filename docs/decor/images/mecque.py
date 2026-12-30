# La Kaaba et Masjid al-Haram, vues d'un étage de la mosquée, au crépuscule. Unités : mètres.
import sys, math, random, numpy as np
sys.path.insert(0, '/home/claude/ap/b')
import bpy
from mathutils import Vector
from outils import *
from PIL import Image, ImageDraw, ImageFilter

MODE = sys.argv[1] if len(sys.argv) > 1 else 'beau'      # beau, masque
LARG = int(sys.argv[2]) if len(sys.argv) > 2 else 832
SPP = int(sys.argv[3]) if len(sys.argv) > 3 else 64
MOD = int(sys.argv[4]) if len(sys.argv) > 4 else 1
OUT = '/home/claude/ap/b/m%d_%s.exr' % (MOD, MODE)
from plans import PLANS; PM = PLANS[MOD]
random.seed(4)

# ---- la prise de vue : partagée avec la page (voir plan.json)
D, HC, FOC, PL, PH, PC = (PM[k] for k in ('D', 'HC', 'FOC', 'PL', 'PH', 'PC'))     # distance, hauteur, focale (en largeurs d'écran), largeur et hauteur de l'image, centre sous l'horizon
ROT = math.radians(PM['ROT'])                          # comment la Kaaba est tournée vers nous
KX, KY, KZ = 12.86, 11.03, 13.1

s = vide()
s.render.resolution_x = LARG; s.render.resolution_y = int(round(LARG * PH / PL)); s.render.resolution_percentage = 100
s.cycles.samples = SPP
cam = bpy.data.cameras.new('c'); cam.sensor_fit = 'HORIZONTAL'; cam.sensor_width = 36; cam.lens = 36 * FOC / PL
cam.shift_y = -PC / PL; cam.clip_end = 3000
co = bpy.data.objects.new('c', cam); s.collection.objects.link(co)
co.location = (0, -D, HC); co.rotation_euler = (math.pi / 2, 0, 0); s.camera = co

# ---- couleurs
OR, ORP = (1.0, .66, .24), (1.0, .78, .42)
marbre = matiere('marbre', (.80, .80, .78), .30, spec=.5)
pierre = matiere('pierre', (.74, .70, .63), .62)
blanc = matiere('blanc', (.86, .84, .80), .5)
or_ = matiere('or', OR, .28, 1.0, OR, .10)
orv = matiere('orvif', OR, .35, .8, OR, .55)
noir = matiere('kiswa', (.010, .010, .012), .62, sheen=.35, spec=.35)
argent = matiere('argent', (.85, .87, .9), .22, 1., (.8, .9, 1), .3)
chaud = matiere('chaud', (1, .6, .25), .6, emi=(1., .56, .20), force=5.)
chaud2 = matiere('chaud2', (1, .6, .25), .6, emi=(1., .50, .17), force=1.6)
def lueur_arc(nom, force, zl, et, col=(1., .50, .16)):
    force = force * PM['arcs']; m = matiere(nom, (.3, .18, .08), .8, emi=col, force=force)
    t, N, L, B = noeuds(m)
    tc = N.new('ShaderNodeTexCoord'); sp = N.new('ShaderNodeSeparateXYZ'); L.new(tc.outputs['Object'], sp.inputs[0])
    def mm(op, a, b=None):
        n = N.new('ShaderNodeMath'); n.operation = op
        for i, v in enumerate((a, b)):
            if v is None: continue
            if isinstance(v, (int, float)): n.inputs[i].default_value = v
            else: L.new(v, n.inputs[i])
        return n.outputs[0]
    d = mm('DIVIDE', mm('SUBTRACT', sp.outputs[2], zl), et); x = mm('DIVIDE', sp.outputs[0], et * 1.1)
    g = mm('EXPONENT', mm('MULTIPLY', mm('ADD', mm('MULTIPLY', d, d), mm('MULTIPLY', x, x)), -1.))
    L.new(mm('MULTIPLY', mm('ADD', mm('MULTIPLY', g, 1.), .10), force), B.inputs['Emission Strength'])
    return m
vert = matiere('vert', (.2, 1, .6), .5, emi=(.10, .95, .50), force=5.)
laiton = matiere('laiton', (.8, .5, .2), .3, 1.)
loin = matiere('loin', (.55, .52, .50), .8)

# ---- le sol : marbre blanc, cercles des rangées de prière autour de la Kaaba
t, N, L, B = noeuds(marbre)
geo = N.new('ShaderNodeNewGeometry'); sep = N.new('ShaderNodeSeparateXYZ'); L.new(geo.outputs['Position'], sep.inputs[0])
def math_(op, a, b=None, c=None):
    n = N.new('ShaderNodeMath'); n.operation = op
    for i, v in enumerate((a, b, c)):
        if v is None: continue
        if isinstance(v, (int, float)): n.inputs[i].default_value = v
        else: L.new(v, n.inputs[i])
    return n.outputs[0]
x2 = math_('MULTIPLY', sep.outputs[0], sep.outputs[0]); y2 = math_('MULTIPLY', sep.outputs[1], sep.outputs[1])
ray = math_('SQRT', math_('ADD', x2, y2)); ang = math_('ARCTAN2', sep.outputs[1], sep.outputs[0])
fr = math_('ABSOLUTE', math_('SUBTRACT', math_('FRACT', math_('DIVIDE', ray, 2.6)), .5))
ligne = math_('LESS_THAN', fr, .035)
fa = math_('ABSOLUTE', math_('SUBTRACT', math_('FRACT', math_('MULTIPLY', ang, 72 / (2 * math.pi))), .5))
lig2 = math_('LESS_THAN', math_('MULTIPLY', fa, math_('DIVIDE', ray, 11.5)), .022)
gl = math_('MULTIPLY', math_('MAXIMUM', ligne, math_('MULTIPLY', lig2, .6)), .55)
no = N.new('ShaderNodeTexNoise'); no.inputs['Scale'].default_value = .35; no.inputs['Detail'].default_value = 6; L.new(geo.outputs['Position'], no.inputs['Vector'])
mx = N.new('ShaderNodeMix'); mx.data_type = 'RGBA'; mx.inputs[6].default_value = (*PM['marbre'][0], 1); mx.inputs[7].default_value = (*PM['marbre'][1], 1); L.new(gl, mx.inputs[0])
mx2 = N.new('ShaderNodeMix'); mx2.data_type = 'RGBA'; mx2.blend_type = 'MULTIPLY'; mx2.inputs[0].default_value = .28
L.new(mx.outputs[2], mx2.inputs[6]); L.new(no.outputs[0], mx2.inputs[7]); L.new(mx2.outputs[2], B.inputs['Base Color'])
rg = math_('ADD', math_('MULTIPLY', no.outputs[0], .20), .16); L.new(rg, B.inputs['Roughness'])
sol = objet('sol', [(74 * math.cos(i * math.pi / 80), 74 * math.sin(i * math.pi / 80), 0) for i in range(160)], [tuple(range(160))], marbre)

# ---- la Kaaba
def tissu_ceinture():
    l, h = 2048, 150; k = 3; im = Image.new('L', (l * k, h * k), 0); d = ImageDraw.Draw(im)
    def li(p, w): d.line([(x * k, y * k) for x, y in p], fill=255, width=int(w * k), joint='curve')
    for y, w in ((6, 6), (18, 3), (132, 3), (144, 6)): li([(0, y), (l, y)], w)
    n = 8; w = l / n                                            # des cartouches, remplis de rinceaux
    for i in range(n):
        x0 = i * w + 10; x1 = (i + 1) * w - 10
        d.rounded_rectangle([x0 * k, 27 * k, x1 * k, 123 * k], radius=46 * k, outline=255, width=4 * k)
        for ph in (0, math.pi):
            li([(x, 75 + 30 * math.sin((x - x0) / (x1 - x0) * 6 * math.pi + ph)) for x in np.linspace(x0 + 22, x1 - 22, 120)], 6)
        for j in range(6):
            cx = x0 + 22 + (x1 - x0 - 44) * (j + .5) / 6
            d.ellipse([(cx - 9) * k, 66 * k, (cx + 9) * k, 84 * k], fill=255)
            for sg in (-1, 1): li([(cx, 75), (cx + 12, 75 + sg * 26)], 5)
    return np.asarray(im.resize((l, h), Image.LANCZOS), np.float32) / 255
def tissu_porte():
    l, h = 560, 1100; k = 2; im = Image.new('L', (l * k, h * k), 0); d = ImageDraw.Draw(im)
    def re(a, b, c, e, w, r=0): d.rounded_rectangle([a * k, b * k, c * k, e * k], radius=r * k, outline=255, width=int(w * k))
    re(6, 6, l - 6, h - 6, 12); re(26, 26, l - 26, h - 26, 4); re(60, 60, l - 60, h - 60, 5)
    for i in range(24):                                         # bordure de fleurons
        y = 60 + (h - 120) * (i + .5) / 24
        for x in (43, l - 43): d.regular_polygon((x * k, y * k, 13 * k), 4, fill=255)
    for i in range(10):
        x = 60 + (l - 120) * (i + .5) / 10
        for y in (43, h - 43): d.regular_polygon((x * k, y * k, 13 * k), 4, fill=255)
    for j, (y0, y1) in enumerate(((78, 190), (205, 300), (315, 590), (605, 700))):
        re(78, y0, l - 78, y1, 6, 18)
        cy = (y0 + y1) / 2; hh = (y1 - y0) / 2 - 16
        for ph in (0, math.pi):
            d.line([(x * k, (cy + hh * .8 * math.sin((x - 98) / 60 + ph)) * k) for x in np.linspace(98, l - 98, 160)], fill=255, width=7 * k, joint='curve')
        for x in np.arange(98 + 47, l - 98, 94.2): d.ellipse([(x - 13) * k, (cy - 13) * k, (x + 13) * k, (cy + 13) * k], fill=255)
    cx, cy = l / 2, 452
    for r, w in ((112, 8), (94, 4), (50, 6)): d.ellipse([(cx - r) * k, (cy - r) * k, (cx + r) * k, (cy + r) * k], outline=255, fill=0 if r == 112 else None, width=w * k)
    for a in range(16):
        an = a * math.pi / 8
        d.ellipse([(cx + 72 * math.cos(an) - 11) * k, (cy + 72 * math.sin(an) - 11) * k, (cx + 72 * math.cos(an) + 11) * k, (cy + 72 * math.sin(an) + 11) * k], fill=255)
    return np.asarray(im.resize((l, h), Image.LANCZOS), np.float32) / 255

def brode(nom, motif, fond=(.012, .010, .010), force=.35):
    m = matiere(nom, fond, .5)
    t, N, L, B = noeuds(m)
    im = N.new('ShaderNodeTexImage'); im.image = image(nom, np.dstack([motif] * 3)); uv = N.new('ShaderNodeUVMap'); uv.uv_map = 'uv'; L.new(uv.outputs[0], im.inputs[0])
    mi = N.new('ShaderNodeMix'); mi.data_type = 'RGBA'; mi.inputs[6].default_value = (*fond, 1); mi.inputs[7].default_value = (1.0, .62, .20, 1)
    L.new(im.outputs[0], mi.inputs[0]); L.new(mi.outputs[2], B.inputs['Base Color'])
    me = N.new('ShaderNodeMath'); me.operation = 'MULTIPLY'; me.inputs[1].default_value = .75; L.new(im.outputs[0], me.inputs[0]); L.new(me.outputs[0], B.inputs['Metallic'])
    B.inputs['Emission Color'].default_value = (1., .56, .17, 1)
    em = N.new('ShaderNodeMath'); em.operation = 'MULTIPLY'; em.inputs[1].default_value = force; L.new(im.outputs[0], em.inputs[0]); L.new(em.outputs[0], B.inputs['Emission Strength'])
    B.inputs['Roughness'].default_value = .36
    return m
ceint = brode('ceinture', tissu_ceinture()); rideau = brode('rideau', tissu_porte())

kaaba = []                                                     # tout ce qui tourne avec elle
def garde(o): kaaba.append(o); return o
def face(cote, u0, u1, z0, z1, e=.03, plis=0, mat=None, nu=2, nz=2, uvx=1.):
    """Un pan posé sur une face : cote 0 = la porte (vers -y), 1 = le Hijr (vers +x), 2 = derrière, 3 = à gauche."""
    V, F, U = [], [], []
    ln = KX if cote % 2 == 0 else KY
    for j in range(nz):
        for i in range(nu):
            u = u0 + (u1 - u0) * i / (nu - 1); z = z0 + (z1 - z0) * j / (nz - 1)
            pl = 0.
            if plis:                                           # le tissu tombe en plis légers
                q = u / ln
                pl = plis * (math.sin(q * 61 + 1.3 * math.sin(z * .4)) * .5 + math.sin(q * 23 + 2 + .15 * z) * .5) * (1 - z / KZ * .75)
                pl += .10 * (1 - z / KZ) ** 3
            d = (KY / 2 if cote % 2 == 0 else KX / 2) + e + pl
            x, y = ((u, -d), (d, u), (-u, d), (-d, -u))[cote]
            V.append((x, y, z)); U.append(((u - u0) / (u1 - u0) * uvx, (z - z0) / (z1 - z0)))
    for j in range(nz - 1):
        for i in range(nu - 1):
            a = j * nu + i; F.append((a, a + 1, a + nu + 1, a + nu))
    return garde(objet('pan', V, F, mat or noir, nu > 2, U))
garde(boite('coeur', -KX / 2 + .02, KX / 2 - .02, -KY / 2 + .02, KY / 2 - .02, 0, KZ - .25, noir))
for c in range(4):
    ln = (KX if c % 2 == 0 else KY) / 2 + .03
    face(c, -ln, ln, .45, KZ, .0, .055, noir, 120, 40)
    face(c, -ln - .06, ln + .06, 8.75, 9.75, .10, 0, ceint, uvx=1.0 if c % 2 == 0 else .86)
    for k in range(-2, 3):                                     # sous la ceinture : petits panneaux et lampes brodés
        if c == 0 and k < 0: continue
        u = k * ln / 2.75
        face(c, u - .62, u + .62, 7.75, 8.25, .10, 0, ceint, uvx=.125)
    for u in (-ln + .75, ln - .75): face(c, u - .42, u + .42, 7.45, 8.3, .10, 0, ceint, uvx=.09)
    # le socle de marbre incliné
    V = [(-ln - .55, -(KY if c % 2 == 0 else KX) / 2 - .55, 0), (ln + .55, -(KY if c % 2 == 0 else KX) / 2 - .55, 0), (ln + .05, -(KY if c % 2 == 0 else KX) / 2 - .05, .55), (-ln - .05, -(KY if c % 2 == 0 else KX) / 2 - .05, .55)]
    o = garde(objet('socle', V, [(0, 1, 2, 3)], blanc)); o.rotation_euler = (0, 0, c * math.pi / 2)
# le toit : marbre clair, bordé
garde(boite('toit', -KX / 2 + .5, KX / 2 - .5, -KY / 2 + .5, KY / 2 - .5, KZ - .3, KZ - .22, blanc))
for c in range(4):
    ln = (KX if c % 2 == 0 else KY) / 2
    q = (KY if c % 2 == 0 else KX) / 2
    o = garde(boite('bord', -ln - .04, ln + .04, -q - .04, -q + .42, KZ - .3, KZ + .02, noir)); o.rotation_euler = (0, 0, c * math.pi / 2)
# la porte d'or et son rideau brodé, près du coin de la Pierre noire (à gauche)
pu = -KX / 2 + 3.6
face(0, pu - 1.75, pu + 1.75, 5.35, 8.62, .13, 0, rideau)
face(0, pu - 1.28, pu + 1.28, 2.0, 5.35, .12, 0, orv)
face(0, pu - .95, pu + .95, 2.2, 5.05, .17, 0, or_)
face(0, pu - .03, pu + .03, 2.2, 5.05, .20, 0, noir)
for zz in (2.9, 3.65, 4.4):
    for du in (-.48, .48): face(0, pu + du - .33, pu + du + .33, zz - .28, zz + .28, .20, 0, orv)
# la Pierre noire dans son cadre d'argent, au coin
o = garde(tour('pierre_noire', [(.10, 0), (.30, .12), (.34, .3), (.30, .48), (.10, .6)], 20, argent)); o.location = (-KX / 2 - .05, -KY / 2 - .05, 1.25)
# la gouttière d'or, du côté du Hijr
o = garde(boite('mizab', 0, 1.9, -.16, .16, 0, .24, orv)); o.location = (KX / 2 - .05, 0, KZ - .55)
# le Hijr : le muret en demi-cercle
V, F = [], []; n = 60; r0, r1, hm = 7.0, 8.45, 1.32; dx = KX / 2 + 1.9
for i in range(n + 1):
    a = -math.pi / 2 + math.pi * i / n
    c_, s_ = math.cos(a), math.sin(a)
    for r, z in ((r0, 0), (r0, hm), (r0 + .1, hm + .12), (r1 - .1, hm + .12), (r1, hm), (r1, 0)): V.append((dx + r * c_ * .93, r * s_ * .66, z))
for i in range(n):
    for j in range(5): F.append((i * 6 + j, i * 6 + 6 + j, i * 6 + 7 + j, i * 6 + 1 + j))
F += [tuple(range(6)), tuple(reversed([n * 6 + j for j in range(6)]))]
garde(objet('hijr', V, F, blanc))
for a in (-80, -40, 0, 40, 80):                                # ses lampes
    a = math.radians(a); r = (r0 + r1) / 2
    o = garde(tour('lampe', [(.22, 0), (.07, .1), (.07, .9), (.20, 1.0), (.24, 1.25), (.12, 1.55), (.02, 1.75)], 12, orv)); o.location = (dx + r * math.cos(a) * .93, r * math.sin(a) * .66, hm + .1)
for o in kaaba:
    r = Vector(o.location); r.rotate(Vector((0, 0, 1)).rotation_difference(Vector((0, 0, 1))))
    c_, s_ = math.cos(ROT), math.sin(ROT)
    o.location = (r.x * c_ - r.y * s_, r.x * s_ + r.y * c_, r.z); o.rotation_euler.z += ROT
# Maqam Ibrahim : le petit dôme d'or, devant la porte
mq = Vector((-KX / 2 + 5.2, -KY / 2 - 12.2, 0)); c_, s_ = math.cos(ROT), math.sin(ROT); mq = (mq.x * c_ - mq.y * s_, mq.x * s_ + mq.y * c_)
maqam = [tour('mq1', [(1.0, 0), (1.0, .35), (.82, .4), (.82, .95)], 8, blanc, False), tour('mq2', [(.72, .95), (.72, 2.35)], 8, matiere('verre', (1, .7, .3), .2, .3, (1, .62, .22), 1.1), False),
         tour('mq3', [(.86, 2.35), (.88, 2.5), (.80, 2.6), (.80, 2.9), (.62, 3.3), (.30, 3.62), (.07, 3.8), (.05, 4.0), (.11, 4.1), (.02, 4.35)], 16, orv)]
for o in maqam: o.location = (mq[0], mq[1], 0)

# ---- autour : les galeries, en deux étages d'arcs, avec leurs lampes et leurs petits dômes
def galerie(R, w, h1, h2, prof, dome, mat):
    a = w * .36
    bas = travee('bas', w, h1, a, h1 * .52, h1 * .80, .9, mat)
    haut = travee('haut', w, h2, a * .92, h2 * .42, h2 * .76, .7, mat, base=.9); haut.location = (0, .15, h1 + .35)
    ens = [bas, haut, boite('b1', -w / 2, w / 2, -.35, 1.3, h1, h1 + .38, blanc), boite('b2', -w / 2, w / 2, -.30, 1.3, h1 + .35 + h2, h1 + .85 + h2, blanc)]
    for sg in (-1, 1):                                          # colonnes
        o = tour('col', [(.42, 0), (.42, .3), (.27, .45), (.24, h1 * .45), (.30, h1 * .48), (.44, h1 * .52)], 10, blanc); o.location = (sg * w / 2, -.18, 0); ens.append(o)
    ens += [boite('f1', -w * .56, w * .56, 3.6, 3.7, 0, h1, lueur_arc('feu1', 4.2, h1 * .62, 2.3)), boite('f2', -w * .56, w * .56, 2.6, 2.7, h1 + .4, h1 + h2, lueur_arc('feu2', 1.5, h1 + h2 * .62, 1.7)), boite('p1', -w / 2, w / 2, .5, 3.6, h1 - .1, h1, blanc)]
    zc = h1 + .85 + h2
    for i in range(3):                                          # créneaux
        x = -w / 2 + w * (i + .5) / 3
        ens.append(objet('cr', [(x - .38, 0, zc), (x + .38, 0, zc), (x + .38, 0, zc + .45), (x, 0, zc + 1.0), (x - .38, 0, zc + .45), (x - .38, .3, zc), (x + .38, .3, zc), (x + .38, .3, zc + .45), (x, .3, zc + 1.0), (x - .38, .3, zc + .45)],
                         [(0, 1, 2, 3, 4), (9, 8, 7, 6, 5), (1, 6, 7, 2), (2, 7, 8, 3), (3, 8, 9, 4), (4, 9, 5, 0)], mat))
    o = tour('lant', [(.05, 0), (.22, .2), (.26, .6), (.12, .95), (.02, 1.1)], 8, chaud); o.location = (0, .4, h1 * .62); ens.append(o)
    b = joindre('travee', ens)
    n = int(round(2 * math.pi * R / w)); first = True
    if dome:
        do = tour('dome', [(dome * 1.04, 0), (dome * 1.04, .5), (dome, .55), (dome * .97, dome * .32), (dome * .84, dome * .62), (dome * .60, dome * .88), (dome * .30, dome * 1.04), (.10, dome * 1.13), (.07, dome * 1.35), (.16, dome * 1.42), (.05, dome * 1.55), (.02, dome * 1.8)], 24, blanc)
    for i in range(n):
        an = 2 * math.pi * i / n
        y = R * math.cos(an)
        if y < (8 if MOD != 5 else -56): continue
        copie(b, (R * math.sin(an), y, 0), -an)
        if dome and i % 2 == 0: copie(do, ((R + 3.4) * math.sin(an), (R + 3.4) * math.cos(an), zc - .1), -an)
    b.location = (0, 0, -900)
    if dome: do.location = (0, 0, -900)
galerie(66, 5.2, 6.4, 4.6, 4, 2.1, pierre)

if MOD in (3, 5):                                               # vu de haut : les terrasses entre la galerie et le grand bâtiment
    V, F, n = [], [], 120
    for i in range(n):
        a = 2 * math.pi * i / n
        for r in (67.2, 132): V.append((r * math.cos(a), r * math.sin(a), 11.4))
    for i in range(n): q = 2 * i; w = (2 * i + 2) % (2 * n); F.append((q, q + 1, w + 1, w))
    objet('terrasse', V, F, matiere('terrasse', (.34, .36, .34), .8))
# ---- plus loin : le grand bâtiment, ses portes, ses dômes, et les minarets
def minaret(h, mat=blanc, feu=True):
    k = h / 89.
    ens = [boite('ba', -4.2 * k, 4.2 * k, -4.2 * k, 4.2 * k, 0, 26 * k, mat), boite('ba2', -4.8 * k, 4.8 * k, -4.8 * k, 4.8 * k, 25.2 * k, 27.2 * k, mat),
           tour('f1', [(3.5 * k, 27 * k), (3.4 * k, 44 * k), (4.0 * k, 45.2 * k), (5.0 * k, 46.6 * k), (5.2 * k, 47 * k), (5.2 * k, 48.4 * k), (4.9 * k, 48.4 * k), (4.9 * k, 47.4 * k)], 8, mat, False, math.pi / 8),
           tour('f2', [(3.0 * k, 47 * k), (2.8 * k, 62 * k), (3.3 * k, 63 * k), (4.2 * k, 64.4 * k), (4.4 * k, 64.8 * k), (4.4 * k, 66 * k), (4.1 * k, 66 * k), (4.1 * k, 65 * k)], 16, mat),
           tour('f3', [(1.3 * k, 65 * k), (1.3 * k, 72 * k)], 12, mat),
           tour('f4', [(3.1 * k, 72 * k), (3.2 * k, 73 * k), (2.5 * k, 73.6 * k), (2.5 * k, 75.0 * k), (2.75 * k, 76.3 * k), (2.5 * k, 78.2 * k), (1.7 * k, 80.2 * k), (.8 * k, 81.8 * k), (.35 * k, 83.2 * k)], 20, mat),
           tour('fl', [(.32 * k, 83 * k), (.32 * k, 84 * k), (.8 * k, 84.7 * k), (.3 * k, 85.5 * k), (.22 * k, 86.2 * k)], 10, orv)]
    for i in range(8):
        a = i * math.pi / 4; o = tour('c', [(.34 * k, 65 * k), (.30 * k, 72 * k)], 6, mat); o.location = (2.3 * k * math.cos(a), 2.3 * k * math.sin(a), 0); ens.append(o)
    if feu:
        ens += [tour('g1', [(4.95 * k, 48.5 * k), (4.95 * k, 48.9 * k)], 24, vert), tour('g2', [(4.15 * k, 66.1 * k), (4.15 * k, 66.5 * k)], 24, vert), tour('g3', [(1.5 * k, 66 * k), (1.5 * k, 71.6 * k)], 12, chaud),
                tour('g4', [(3.62 * k, 27.4 * k), (3.62 * k, 28 * k)], 24, chaud)]
    V = []                                                      # le croissant
    n = 22
    for i in range(n + 1):
        a = math.radians(-50 + 280 * i / n) ; ep = math.sin(math.pi * i / n) * .55 * k + .03 * k
        cx, cz = 1.35 * k * math.cos(a), 87.7 * k + 1.35 * k * math.sin(a)
        for r in (0, 1): V += [(cx * (1 - r * ep / (1.35 * k)), y, 87.7 * k + (cz - 87.7 * k) * (1 - r * ep / (1.35 * k))) for y in (-.12 * k, .12 * k)]
    F = []
    for i in range(n):
        q = i * 4; F += [(q, q + 4, q + 5, q + 1), (q + 2, q + 3, q + 7, q + 6), (q, q + 2, q + 6, q + 4), (q + 1, q + 5, q + 7, q + 3)]
    ens.append(objet('cr', V, F, orv))
    return joindre('minaret', ens)
fac = travee('fac', 9., 21, 2.9, 10.5, 16.2, 2.4, loin); fb = boite('fb', -4.5, 4.5, -.6, 2.6, 21, 22.4, loin); fl = boite('fl', -4.7, 4.7, 2.2, 2.5, 0, 21, lueur_arc('feu3', .9, 12, 6.))
fp = travee('fp', 4.5, 7, 1.3, 3.0, 5.4, .8, loin); fp.location = (-2.25, 0, 22.2); fp2 = copie(fp, (2.25, 0, 22.2)); fpl = boite('fpl', -4.7, 4.7, .9, 1.0, 22, 28.8, lueur_arc('feu4', .6, 26, 4.))
fa_ = joindre('facade', [fac, fb, fl, fp, fp2, fpl])
for i in range(-22, 23):
    an = i * 9. / 128
    copie(fa_, (128 * math.sin(an), 128 * math.cos(an) - 4, 0), -an)
fa_.location = (0, 0, -900)
gd = tour('gd', [(9.6, 0), (9.6, 3), (9.1, 3.2), (9.0, 5.5), (9.4, 8.0), (8.8, 11.2), (7.0, 14.8), (4.4, 17.4), (1.8, 19.0), (.35, 19.8), (.3, 21), (.7, 21.6), (.2, 22.4), (.05, 24)], 40, blanc)
for x, y, z, e in ((-62, 128, 28, .8), (62, 128, 28, .8), (0, 138, 28, 1.1)): copie(gd, (x, y, z), 0, e)
gd.location = (0, 0, -900)
mi = minaret(89)
for x, y, h in ((-92, 118, 62), (92, 118, 62), (-118, 100, 70), (118, 100, 70), (-52, 150, 56), (52, 150, 56), (-74, 165, 64), (74, 165, 64)): copie(mi, (x, y, 0), .3, h / 89.)
mi.location = (0, 0, -900)

# ---- la lumière : le soleil couchant derrière, les projecteurs doux devant, le ciel turquoise
w = bpy.data.worlds.new('w'); s.world = w
try: w.use_nodes = True
except Exception: pass
nt = w.node_tree; bg = nt.nodes.get('Background') or nt.nodes.new('ShaderNodeBackground')
tc = nt.nodes.new('ShaderNodeTexCoord'); sx = nt.nodes.new('ShaderNodeSeparateXYZ'); nt.links.new(tc.outputs['Generated'], sx.inputs[0])
def rampe(src, pts):
    r = nt.nodes.new('ShaderNodeValToRGB'); nt.links.new(src, r.inputs[0]); e = r.color_ramp.elements
    while len(e) < len(pts): e.new(.5)
    for q, (p, c) in zip(e, pts): q.position = p; q.color = (*c, 1)
    return r.outputs[0]
haut = rampe(sx.outputs[2], PM['haut'])
mm = nt.nodes.new('ShaderNodeMath'); mm.operation = 'MULTIPLY'; nt.links.new(sx.outputs[1], mm.inputs[0])
zz = nt.nodes.new('ShaderNodeMapRange'); zz.inputs[1].default_value = .42; zz.inputs[2].default_value = 0.; nt.links.new(sx.outputs[2], zz.inputs[0]); nt.links.new(zz.outputs[0], mm.inputs[1])
gol = rampe(mm.outputs[0], PM['horizon'])
ad = nt.nodes.new('ShaderNodeMix'); ad.data_type = 'RGBA'; ad.blend_type = 'ADD'; ad.inputs[0].default_value = 1.; nt.links.new(haut, ad.inputs[6]); nt.links.new(gol, ad.inputs[7])
nt.links.new(ad.outputs[2], bg.inputs[0]); bg.inputs[1].default_value = 1.0
_s = PM['soleil']; lampe('SUN', _s[0], (0, 0, 0), _s[1], _s[2], angle=_s[3])
for _l in PM['lampes']: lampe('AREA', *_l)
for _l, _an in PM.get('spots', []):
    _o = lampe('SPOT', *_l); _o.data.spot_size = math.radians(_an); _o.data.spot_blend = 1.
for x in (-46, 46): lampe('AREA', (x, 36, 30), (x * .8, 66, 6), 2600 * PM['arcs'], (1., .66, .34), 12)

s.view_settings.view_transform = 'AgX'
try: s.view_settings.look = 'AgX - Medium High Contrast'
except Exception as e: print(e)
s.view_settings.exposure = .0
s.view_layers[0].use_pass_mist = True

if MODE == 'masque':                                            # rouge : distance de ce qui peut cacher un pèlerin ; vert : l'or ; bleu : les lampes
    devant = set(o.name for o in kaaba) | set(o.name for o in maqam)
    m2 = {}
    def masq(cat, occ):
        if (cat, occ) in m2: return m2[cat, occ]
        m = bpy.data.materials.new('k%s%d' % (cat, occ))
        try: m.use_nodes = True
        except Exception: pass
        n = m.node_tree; n.nodes.clear(); e = n.nodes.new('ShaderNodeEmission'); o = n.nodes.new('ShaderNodeOutputMaterial'); n.links.new(e.outputs[0], o.inputs[0])
        cb = n.nodes.new('ShaderNodeCombineColor')
        if occ:
            c = n.nodes.new('ShaderNodeCameraData'); r = n.nodes.new('ShaderNodeMapRange'); r.inputs[1].default_value = 50; r.inputs[2].default_value = 150
            n.links.new(c.outputs['View Z Depth'], r.inputs[0]); n.links.new(r.outputs[0], cb.inputs[0])
        else: cb.inputs[0].default_value = 1.
        cb.inputs[1].default_value = 1. if cat == 'or' else 0.; cb.inputs[2].default_value = 1. if cat == 'feu' else 0.
        n.links.new(cb.outputs[0], e.inputs[0]); m2[cat, occ] = m; return m
    for o in bpy.data.objects:
        if o.type != 'MESH': continue
        me = o.data
        if me.users > 1: pass
        for i, m in enumerate(me.materials):
            n = m.name if m else ''
            if n.startswith('k') and n[1:3] in ('or', 'fe', 'ri'): continue
            cat = 'or' if n in ('or', 'orvif', 'ceinture', 'rideau', 'argent', 'verre') else 'feu' if (n.startswith('feu') or n in ('chaud', 'chaud2', 'vert')) else 'rien'
            me.materials[i] = masq(cat, o.name in devant)
    s.view_settings.view_transform = 'Raw'; s.view_settings.look = 'None'
    s.cycles.use_denoising = False; s.cycles.max_bounces = 0
    s.world.node_tree.nodes.clear()
if MODE == 'distance':
    m = bpy.data.materials.new('dist')
    try: m.use_nodes = True
    except Exception: pass
    n = m.node_tree; n.nodes.clear(); e = n.nodes.new('ShaderNodeEmission'); o = n.nodes.new('ShaderNodeOutputMaterial'); c = n.nodes.new('ShaderNodeCameraData')
    n.links.new(c.outputs['View Z Depth'], e.inputs[1]); e.inputs[0].default_value = (1, 1, 1, 1); n.links.new(e.outputs[0], o.inputs[0])
    for o in bpy.data.objects:
        if o.type == 'MESH':
            for i in range(len(o.data.materials)): o.data.materials[i] = m
    s.cycles.use_denoising = False; s.cycles.max_bounces = 0; s.world.node_tree.nodes.clear()
if MODE == 'brume':                                             # la distance, pour poser l'air doré
    pass
import json
json.dump(dict(D=D, HC=HC, FOC=FOC, PL=PL, PH=PH, PC=PC, ROT=ROT, KX=KX, KY=KY, maqam=mq, hijr=dict(dx=dx, r0=r0, r1=r1, kx=.93, ky=.66)), open('/home/claude/ap/b/plan%d.json' % MOD, 'w'))
if MODE != 'rien':
    if MODE == 'beau':
        vl = s.view_layers[0]; vl.use_pass_z = True
    s.render.image_settings.file_format = 'OPEN_EXR'; s.render.image_settings.color_depth = '16' if MODE != 'distance' else '32'
    s.render.filepath = OUT
    bpy.ops.render.render(write_still=True)
