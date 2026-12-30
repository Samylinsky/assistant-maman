# Petits outils communs pour fabriquer les décors en 3D
import bpy, bmesh, math, numpy as np
from mathutils import Vector, Matrix

def vide():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    try: bpy.ops.preferences.addon_enable(module='cycles')
    except Exception: pass
    s = bpy.context.scene
    s.render.engine = 'CYCLES'
    s.cycles.device = 'CPU'
    s.render.threads_mode = 'AUTO'
    s.cycles.use_denoising = True
    try: s.cycles.denoiser = 'OPENIMAGEDENOISE'
    except Exception: pass
    s.cycles.max_bounces = 6; s.cycles.diffuse_bounces = 3; s.cycles.glossy_bounces = 4; s.cycles.transparent_max_bounces = 8
    s.cycles.caustics_reflective = False; s.cycles.caustics_refractive = False
    s.render.film_transparent = True
    s.render.image_settings.file_format = 'PNG'
    s.render.image_settings.color_mode = 'RGBA'
    s.render.image_settings.color_depth = '16'
    return s

def matiere(nom, col=(.8, .8, .8), rug=.5, metal=0., emi=None, force=0., sheen=0., spec=.5, coat=0.):
    m = bpy.data.materials.new(nom)
    try: m.use_nodes = True
    except Exception: pass
    b = m.node_tree.nodes.get('Principled BSDF')
    if b is None:
        m.node_tree.nodes.clear()
        b = m.node_tree.nodes.new('ShaderNodeBsdfPrincipled'); o = m.node_tree.nodes.new('ShaderNodeOutputMaterial')
        m.node_tree.links.new(b.outputs[0], o.inputs[0])
    def met(k, v):
        if k in b.inputs: b.inputs[k].default_value = v
    met('Base Color', (*col, 1)); met('Roughness', rug); met('Metallic', metal)
    met('Specular IOR Level', spec); met('Sheen Weight', sheen); met('Coat Weight', coat)
    if emi is not None: met('Emission Color', (*emi, 1)); met('Emission Strength', force)
    return m

def noeuds(m):
    t = m.node_tree
    return t, t.nodes, t.links, t.nodes.get('Principled BSDF')

def objet(nom, V, F, mat=None, lisse=False, uv=None, coll=None):
    me = bpy.data.meshes.new(nom)
    me.from_pydata([tuple(map(float, v)) for v in V], [], [tuple(map(int, f)) for f in F])
    me.validate(); me.update()
    if uv is not None:
        l = me.uv_layers.new(name='uv')
        for p in me.polygons:
            for li in p.loop_indices: l.data[li].uv = uv[me.loops[li].vertex_index]
    if lisse:
        for p in me.polygons: p.use_smooth = True
    o = bpy.data.objects.new(nom, me)
    bpy.context.scene.collection.objects.link(o)
    if mat: me.materials.append(mat)
    return o

def copie(o, loc=(0, 0, 0), rz=0., ech=1.):
    n = bpy.data.objects.new(o.name + '_c', o.data)
    bpy.context.scene.collection.objects.link(n)
    n.location = loc; n.rotation_euler = (0, 0, rz)
    n.scale = (ech, ech, ech) if np.isscalar(ech) else ech
    return n

def boite(nom, x0, x1, y0, y1, z0, z1, mat=None):
    V = [(x, y, z) for z in (z0, z1) for y in (y0, y1) for x in (x0, x1)]
    F = [(0, 2, 3, 1), (4, 5, 7, 6), (0, 1, 5, 4), (2, 6, 7, 3), (0, 4, 6, 2), (1, 3, 7, 5)]
    return objet(nom, V, F, mat)

def tour(nom, prof, n=32, mat=None, lisse=True, phase=0., carre=0., bouche=True):
    """Tourne un profil [(rayon, z)...] autour de l'axe. carre : 0 rond, 1 carré."""
    V, F = [], []
    for r, z in prof:
        for i in range(n):
            a = 2 * math.pi * i / n + phase
            c, s = math.cos(a), math.sin(a)
            k = 1. if carre == 0 else 1. / max(abs(c), abs(s))
            V.append((r * c * k, r * s * k, z))
    m = len(prof)
    for j in range(m - 1):
        for i in range(n):
            a, b = j * n + i, j * n + (i + 1) % n
            F.append((a, b, b + n, a + n))
    if bouche:
        V.append((0, 0, prof[0][1])); V.append((0, 0, prof[-1][1]))
        for i in range(n):
            F.append((len(V) - 2, (i + 1) % n, i)); F.append((len(V) - 1, (m - 1) * n + i, (m - 1) * n + (i + 1) % n))
    o = objet(nom, V, F, mat, lisse)
    if lisse:
        try:
            for p in o.data.polygons: p.use_smooth = True
            o.data.set_sharp_from_angle(angle=math.radians(38))
        except Exception: pass
    return o

def ogive(a, hs, hc, n=10):
    """Contour d'une ouverture en arc brisé : demi-largeur a, naissance hs, sommet hc (du bas gauche au bas droit)."""
    # deux arcs de cercle ; centre sur la ligne de naissance
    H = hc - hs; c = (H * H - a * a) / (2 * a)          # centre à droite de l'axe pour l'arc de gauche
    R = a + c
    g = []
    t1 = math.atan2(H, -c) if c > -a else math.pi / 2
    for i in range(n + 1):
        t = math.pi - (math.pi - t1) * i / n
        g.append((c + R * math.cos(t), hs + R * math.sin(t)))
    g[-1] = (0., hc)
    return [(-a, 0.)] + g + [(-x, z) for x, z in reversed(g[:-1])] + [(a, 0.)]

def travee(nom, w, h, a, hs, hc, ep, mat, base=0., n=10):
    """Un pan de mur (largeur w, hauteur h, épaisseur ep) percé d'un arc brisé. Face avant en y = 0, vers -y."""
    C = ogive(a, hs - base, hc - base, n); C = [(x, z + base) for x, z in C]
    V, F = [], []
    def pt(x, y, z): V.append((x, y, z)); return len(V) - 1
    for y, sens in ((0., 1), (ep, -1)):
        q = [pt(-w / 2, y, 0), pt(-a, y, 0), pt(-a, y, h), pt(-w / 2, y, h)]
        F.append(tuple(q) if sens > 0 else tuple(reversed(q)))
        q = [pt(a, y, 0), pt(w / 2, y, 0), pt(w / 2, y, h), pt(a, y, h)]
        F.append(tuple(q) if sens > 0 else tuple(reversed(q)))
        for (x0, z0), (x1, z1) in zip(C[1:-2], C[2:-1]):
            q = [pt(x0, y, z0), pt(x1, y, z1), pt(x1, y, h), pt(x0, y, h)]
            F.append(tuple(q) if sens > 0 else tuple(reversed(q)))
        if base > 0:
            q = [pt(-a, y, 0), pt(a, y, 0), pt(a, y, base), pt(-a, y, base)]
            F.append(tuple(q) if sens > 0 else tuple(reversed(q)))
    for (x0, z0), (x1, z1) in zip(C[:-1], C[1:]):
        F.append((pt(x0, 0, z0), pt(x0, ep, z0), pt(x1, ep, z1), pt(x1, 0, z1)))
    F.append((pt(-w / 2, 0, h), pt(w / 2, 0, h), pt(w / 2, ep, h), pt(-w / 2, ep, h)))
    return objet(nom, V, F, mat)

def joindre(nom, objs):
    """Réunit plusieurs objets en un seul (pour le recopier ensuite)."""
    bm = bmesh.new(); mats = []
    for o in objs:
        me = o.data
        idx = []
        for m in me.materials:
            if m not in mats: mats.append(m)
            idx.append(mats.index(m))
        t = bmesh.new(); t.from_mesh(me); t.transform(o.matrix_basis)
        lis = {f.index: (f.smooth, f.material_index) for f in t.faces}
        tmp = bpy.data.meshes.new('t'); t.to_mesh(tmp); t.free()
        avant = len(bm.faces)
        bm.from_mesh(tmp); bm.faces.ensure_lookup_table()
        for k in range(avant, len(bm.faces)):
            f = bm.faces[k]
            f.material_index = idx[f.material_index] if idx else 0
        bpy.data.meshes.remove(tmp)
    me = bpy.data.meshes.new(nom); bm.to_mesh(me); bm.free()
    for m in mats: me.materials.append(m)
    n = bpy.data.objects.new(nom, me)
    bpy.context.scene.collection.objects.link(n)
    for o in objs: bpy.data.objects.remove(o, do_unlink=True)
    return n

def lampe(genre, loc, vise, force, col, taille=5., angle=None):
    l = bpy.data.lights.new(genre, genre); l.energy = force; l.color = col
    if genre == 'AREA': l.size = taille
    if genre == 'SUN': l.angle = math.radians(angle or 3)
    if genre in ('POINT', 'SPOT'): l.shadow_soft_size = taille
    o = bpy.data.objects.new(genre, l); bpy.context.scene.collection.objects.link(o)
    o.location = loc
    o.rotation_euler = (Vector(vise) - Vector(loc)).to_track_quat('-Z', 'Y').to_euler()
    return o

def image(nom, a):
    """Une image de tableau numpy (h, l, 3 ou 4), rangée du haut vers le bas, valeurs linéaires affichées telles quelles."""
    h, l = a.shape[:2]
    if a.shape[2] == 3: a = np.dstack([a, np.ones((h, l))])
    i = bpy.data.images.new(nom, l, h, alpha=True, float_buffer=True)
    i.colorspace_settings.name = 'Non-Color'
    i.pixels.foreach_set(np.flipud(a).astype(np.float32).ravel()); i.update()
    return i
