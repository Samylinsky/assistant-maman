# La baleine à bosse : couleur, relief et creux, pour l'éclairer ensuite en direct dans la page
import sys, math; sys.path.insert(0, '/home/claude/ap/b')
import numpy as np, bpy
from scipy.interpolate import PchipInterpolator as PI
from outils import *
QUOI = sys.argv[1]; LARG = int(sys.argv[2]); SPP = int(sys.argv[3])      # couleur, relief, creux
s = vide(); s.cycles.samples = SPP; s.cycles.use_denoising = QUOI == 'creux'
rng = np.random.default_rng(3)

def lis(a, b, x): k = np.clip((x - a) / (b - a), 0, 1); return k * k * (3 - 2 * k)
S = [0, .010, .035, .070, .105, .135, .165, .21, .27, .34, .42, .50, .58, .66, .74, .82, .90, .96, 1.0]
haut = PI(S, [.000, .010, .014, .016, .020, .036, .058, .078, .091, .099, .102, .098, .088, .073, .056, .040, .027, .020, .003])
bas = PI(S, [-.006, -.013, -.017, -.021, -.028, -.040, -.053, -.068, -.082, -.092, -.095, -.090, -.079, -.064, -.048, -.034, -.024, -.018, -.003])
larg = PI(S, [.004, .012, .018, .023, .030, .044, .057, .070, .081, .088, .089, .083, .072, .057, .041, .028, .017, .011, .004])
roul = lambda x: math.radians(-14) - math.radians(30) * lis(.55, 1.0, x)
NS, NG = 620, 420
U = np.linspace(0, 1, NS) ** 1.0; G = np.linspace(0, 2 * np.pi, NG, endpoint=False)
u, g = np.meshgrid(U, G, indexing='ij')
def bruit(fx, fy, graine, o=4):
    r = np.random.default_rng(graine); z = np.zeros_like(u)
    for k in range(o):
        for _ in range(6):
            a, b, p = r.normal(0, fx * 2 ** k), int(round(r.normal(0, fy * 2 ** k))), r.uniform(0, 6.28); z += np.sin(a * u * 6.28 + b * g + p) / 2 ** k / 6
    return z
c, sn = np.cos(g), np.sin(g)                                             # sn > 0 : le dos
h, b, l = haut(u), bas(u), larg(u)
mil = (h + b) / 2; dem = (h - b) / 2
ex = .88
y = l * np.sign(c) * np.abs(c) ** ex; z = mil + dem * np.sign(sn) * np.abs(sn) ** ex
# la bouche : une ligne qui part du bout du museau, descend puis remonte vers l'oeil
gb = PI([0, .03, .08, .12, .15, .175, .19], [-.05, -.06, -.10, -.10, .02, .16, .20])(np.clip(u, 0, .19))       # la ligne du sourire
cote = np.where(c >= 0, g, np.pi - g); cote = (cote + np.pi) % (2 * np.pi) - np.pi                        # angle depuis le flanc, vers le haut
fente = np.exp(-((cote - gb) / .040) ** 2) * lis(.185, .165, u) * lis(.0, .01, u)
levre = np.exp(-((cote - gb + .12) / .08) ** 2) * lis(.185, .15, u)
# les sillons du ventre
sil = np.zeros_like(u)
n = 34; onde = np.abs(np.sin((cote + np.pi / 2) * n / 2 + .25 * np.sin(u * 14)))
creux = (1 - onde ** .55) * sil
dep = -.0062 * creux - .0045 * fente + .0035 * levre + .0011 * bruit(5, 4, 1)
# les bosses du museau
bos = np.zeros_like(u); teinte_b = np.zeros_like(u)
for (ub, gbm) in [(x, a) for a in (1.57,) for x in np.linspace(.03, .17, 8)] + [(x, a) for a in (.95, 2.19) for x in np.linspace(.035, .20, 8)] + [(x, a) for a in (-.42, 3.56) for x in np.linspace(.03, .15, 7)]:
    d2 = ((u - ub) / .0055) ** 2 + (((g - gbm + np.pi) % (2 * np.pi) - np.pi) / .075) ** 2
    bos += np.exp(-d2)
bos = np.zeros_like(u)
# la nageoire du dos et sa bosse
dep += .024 * np.exp(-((u - .118) / .020) ** 2) * np.exp(-((g - np.pi / 2) / .5) ** 2) * 0
# l'oeil
oe = np.exp(-(((u - .188) / .0055) ** 2 + ((cote - .16) / .06) ** 2)); pau = np.exp(-(((u - .188) / .013) ** 2 + ((cote - .16) / .13) ** 2))
dep += .003 * pau
# bas du pédoncule : une quille
dep += .010 * np.exp(-((np.abs(g - np.pi * 1.5)) / .3) ** 2) * lis(.74, .82, u) * lis(.96, .88, u)
nr = np.hypot(y / np.maximum(l, 1e-4) ** 2, (z - mil) / np.maximum(dem, 1e-4) ** 2) + 1e-9
ny, nz = y / np.maximum(l, 1e-4) ** 2 / nr, (z - mil) / np.maximum(dem, 1e-4) ** 2 / nr
att = lis(0, .02, u)
y = y + ny * dep * att; z = z + nz * dep * att
# couleur : dos ardoise, ventre clair et strié, taches
ven = lis(-.22, -.75, cote + .10 * bruit(3, 2, 5) - .10 * np.sin(u * 5)) * lis(.92, .62, u); flanc = lis(.75, .10, cote + .16 * np.sin(u * 7 + .6) + .08 * bruit(3, 2, 8)) * lis(.10, .22, u) * lis(.95, .60, u)
tach = bruit(9, 7, 9, 5)
ard = np.array([.055, .085, .115]); mo = np.array([.200, .270, .320]); cl = np.array([.74, .78, .78])
col = ard[None, None] * (1 - flanc[..., None]) + mo[None, None] * flanc[..., None]; col = col * (1 + .10 * tach[..., None]); col = col * (1 - ven[..., None]) + cl[None, None] * ven[..., None]
col = col * (1 - .80 * fente[..., None]) * (1 - .95 * oe[..., None]) * (1 - .35 * pau[..., None])
for _ in range(5):                                                     # quelques cicatrices claires
    u0, g0, a, lo = rng.uniform(.1, .9), rng.uniform(-.2, 3.3), rng.uniform(-1, 1), rng.uniform(.02, .07)
    du, dg = (u - u0), ((g - g0 + np.pi) % (2 * np.pi) - np.pi) * .1
    al, pe = du * math.cos(a) + dg * math.sin(a), -du * math.sin(a) + dg * math.cos(a)
    col += (np.exp(-(pe / .0011) ** 2) * lis(lo, lo * .6, np.abs(al)))[..., None] * .055
r = np.vectorize(roul)(u); yr, zr = y * np.cos(r) - (z - mil) * np.sin(r), y * np.sin(r) + (z - mil) * np.cos(r) + mil
L = 1.
P = np.dstack([-u * L, yr, zr]).reshape(-1, 3); C = np.clip(col, .004, .95).reshape(-1, 3)
i, j = np.meshgrid(np.arange(NS - 1), np.arange(NG), indexing='ij'); a = i * NG + j; a2 = i * NG + (j + 1) % NG
F = np.dstack([a, a + NG, a2 + NG, a2]).reshape(-1, 4)

def grille(nom, P, F, C):
    me = bpy.data.meshes.new(nom); me.vertices.add(len(P)); me.vertices.foreach_set('co', P.astype(np.float32).ravel())
    me.loops.add(len(F) * 4); me.loops.foreach_set('vertex_index', F.astype(np.int32).ravel()); me.polygons.add(len(F))
    me.polygons.foreach_set('loop_start', np.arange(0, len(F) * 4, 4, dtype=np.int32))
    try: me.polygons.foreach_set('loop_total', np.full(len(F), 4, dtype=np.int32))
    except Exception: pass
    me.update(calc_edges=True); me.polygons.foreach_set('use_smooth', np.ones(len(F), dtype=bool))
    at = me.color_attributes.new('teinte', 'FLOAT_COLOR', 'POINT'); at.data.foreach_set('color', np.hstack([C, np.ones((len(C), 1))]).astype(np.float32).ravel())
    me.update(); o = bpy.data.objects.new(nom, me); s.collection.objects.link(o); return o
corps = grille('corps', P, F, C)

def plaque(nom, t, le, te, ep, cam, col, rx=0., pose=None, sym=False):
    """Une nageoire plate : t le long de l'envergure, bord d'attaque le(t), bord de fuite te(t), épaisseur ep(t)"""
    n1, n2 = len(t), 64; q = np.linspace(0, 1, n2)
    X, Y, Z, K = [], [], [], []
    for cote_ in (1, -1):
        for ti in t:
            a, b_ = le(ti), te(ti); x = a + (b_ - a) * q
            e = ep(ti) * (np.sqrt(np.maximum(q, 0)) * 1.48 - .63 * q * 2 - 1.758 * q ** 2 + 1.4215 * q ** 3 - .5075 * q ** 4 + .11 * q) ; e = ep(ti) * np.sin(np.pi * np.clip(q, 0, 1) ** .62) ** .9
            X.append(x); Y.append(np.full(n2, ti)); Z.append(cote_ * e + cam(ti)); K.append(col(ti, q, cote_))
    X, Y, Z = map(np.array, (X, Y, Z)); K = np.array(K)
    P = np.dstack([X, Y, Z]).reshape(-1, 3); F = []
    for c_ in (0, 1):
        i, j = np.meshgrid(np.arange(n1 - 1), np.arange(n2 - 1), indexing='ij'); a = (c_ * n1 + i) * n2 + j
        q_ = np.dstack([a, a + n2, a + n2 + 1, a + 1]).reshape(-1, 4); F.append(q_ if c_ else q_[:, ::-1])
    P = pose(P) if pose else P
    return grille(nom, P, np.vstack(F), np.clip(K.reshape(-1, 3), .004, .95))
# la queue : deux lobes, une encoche au milieu
t = np.linspace(-1, 1, 181); env = .150
le = lambda q: -.955 - .110 * abs(q) ** 1.5 - .012 * abs(q) + .030 * math.exp(-(q / .10) ** 2); 
te = lambda q: -1.030 - .046 * np.sin(min(abs(q) * 1.9, 1.57)) * (1 - .25 * abs(q)) - .026 * abs(q) ** 3.2 + .006 * math.sin(abs(q) * 26) * (1 - abs(q)) * (abs(q) > .1)
def cq(q, qq, co_):
    m = np.sin(q * 9 + qq * 5) * .5 + np.sin(q * 23 - qq * 11) * .5
    base = np.tile(np.array([.060, .085, .100]), (len(qq), 1)); k = (lis(.25, .75, qq + .2 * m) * lis(1.05, .4, abs(q)) * (.62 if co_ < 0 else .10))[:, None]
    return base * (1 - k) + np.array([.60, .64, .64]) * k
def pq(P):
    a = roul(1.0); y, z = P[:, 1] * env, P[:, 2]
    return np.column_stack([P[:, 0], y * math.cos(a) - z * math.sin(a), y * math.sin(a) + z * math.cos(a)])
plaque('queue', t, le, te, lambda q: .0105 * (1 - abs(q) ** 1.6) + .0095 * math.exp(-(q / .11) ** 2) + .0008, lambda q: -.028 * abs(q) ** 2, cq, pose=pq)
# la grande nageoire, posée à part (en dessous du corps dans l'image)
tn = np.linspace(0, 1, 220)
def leN(q): return -.006 - .052 * q ** 1.5
def teN(q):
    ch = .066 * (1 - q ** 2.4) ** .85 + .002; return leN(q) * 1.0 - ch
def cN(q, qq, co_):
    m = np.sin(q * 13 + qq * 4) * .5 + np.sin(q * 31 - qq * 9) * .3 + np.sin(q * 5 + 1) * .3
    k = (np.clip(.10 + .05 * m, 0, 1) * np.ones_like(qq))[:, None]
    return np.array([.060, .090, .120]) * (1 - k) + np.array([.66, .70, .70]) * k
LN = .150
plaque('aile', tn, leN, teN, lambda q: .012 * (1 - q ** 2.5) + .001, lambda q: 0., cN,
       pose=lambda P: np.column_stack([-.10 - P[:, 1] * LN, P[:, 2], -.215 + P[:, 0] + .03]))

td = np.linspace(0, 1, 90); HD = .074
def leD(q): return -.415 - .120 * q ** 1.15 - .030 * q * q
def teD(q): return leD(q) - .128 * (1 - q) ** .85 - .007 + .012 * math.sin(q * math.pi)
def poD(P):
    a = roul(.48); y, z = P[:, 2], .088 + P[:, 1] * HD; return np.column_stack([P[:, 0], y * math.cos(a) - z * math.sin(a), y * math.sin(a) + z * math.cos(a)])
plaque('dos', td, leD, teD, lambda q: .0125 * (1 - q) ** .8 + .0012, lambda q: 0., lambda q, qq, co_: np.tile(np.array([.050, .078, .105]), (len(qq), 1)), pose=poD)
X0, X1 = -1.180, .020; W = X1 - X0; H0, H1 = -.315, .165
cam = bpy.data.cameras.new('c'); cam.type = 'ORTHO'; cam.ortho_scale = W; co = bpy.data.objects.new('c', cam); s.collection.objects.link(co)
co.location = ((X0 + X1) / 2, -5, (H0 + H1) / 2); co.rotation_euler = (math.pi / 2, 0, 0); s.camera = co
s.render.resolution_x = LARG; s.render.resolution_y = int(round(LARG * (H1 - H0) / W))
m = bpy.data.materials.new('m')
try: m.use_nodes = True
except Exception: pass
nt = m.node_tree; nt.nodes.clear(); e = nt.nodes.new('ShaderNodeEmission'); o = nt.nodes.new('ShaderNodeOutputMaterial'); nt.links.new(e.outputs[0], o.inputs[0])
if QUOI == 'couleur':
    a = nt.nodes.new('ShaderNodeAttribute'); a.attribute_name = 'teinte'; nt.links.new(a.outputs['Color'], e.inputs[0])
elif QUOI == 'relief':
    g_ = nt.nodes.new('ShaderNodeNewGeometry'); v = nt.nodes.new('ShaderNodeVectorMath'); v.operation = 'MULTIPLY_ADD'; v.inputs[1].default_value = (.5, .5, .5); v.inputs[2].default_value = (.5, .5, .5)
    nt.links.new(g_.outputs['Normal'], v.inputs[0]); nt.links.new(v.outputs[0], e.inputs[0])
else:
    a = nt.nodes.new('ShaderNodeAmbientOcclusion'); a.samples = 16; a.inputs['Distance'].default_value = .06; nt.links.new(a.outputs['AO'], e.inputs[0])
for ob in bpy.data.objects:
    if ob.type == 'MESH': ob.data.materials.clear(); ob.data.materials.append(m)
s.cycles.max_bounces = 0
s.render.image_settings.file_format = 'OPEN_EXR'; s.render.filepath = '/home/claude/ap/b/dau_%s.exr' % QUOI
bpy.ops.render.render(write_still=True)
