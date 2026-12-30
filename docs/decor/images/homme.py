# Le muezzin en grand : des volumes fondus ensemble, puis transformés en surface. Debout, tourné vers +y, les mains aux oreilles.
import numpy as np, math
from skimage import measure
def L(*v): return np.array(v, np.float32)
class Vol:
    def __init__(s, lo, hi, pas):
        s.lo, s.pas = np.array(lo, float), pas; n = [int(round((b - a) / pas)) + 1 for a, b in zip(lo, hi)]
        s.X, s.Y, s.Z = np.meshgrid(*[np.linspace(a, a + pas * (k - 1), k, dtype=np.float32) for a, k in zip(lo, n)], indexing='ij', sparse=False)
    def surface(s, d):
        if d.min() > 0 or d.max() < 0: return np.zeros((0, 3)), np.zeros((0, 3), int)
        v, f, _, _ = measure.marching_cubes(d, 0., spacing=(s.pas,) * 3); return v + s.lo, f[:, ::-1]
def smin(a, b, k): h = np.clip(.5 + .5 * (b - a) / k, 0, 1); return b * (1 - h) + a * h - k * h * (1 - h)
def capsule(V, a, b, ra, rb):
    a, b = L(*a), L(*b); d = b - a; x, y, z = V.X - a[0], V.Y - a[1], V.Z - a[2]; t = np.clip((x * d[0] + y * d[1] + z * d[2]) / (d @ d), 0, 1)
    return np.sqrt((x - t * d[0]) ** 2 + (y - t * d[1]) ** 2 + (z - t * d[2]) ** 2) - (ra + (rb - ra) * t)
def ellipse(V, c, r, rz=0., rx=0.):
    x, y, z = V.X - c[0], V.Y - c[1], V.Z - c[2]
    if rz: x, y = x * math.cos(rz) + y * math.sin(rz), -x * math.sin(rz) + y * math.cos(rz)
    if rx: y, z = y * math.cos(rx) + z * math.sin(rx), -y * math.sin(rx) + z * math.cos(rx)
    k = np.sqrt((x / r[0]) ** 2 + (y / r[1]) ** 2 + (z / r[2]) ** 2); return (k - 1) * min(r)
def interp(z, zs, vs): return np.interp(z, zs, vs).astype(np.float32)

def homme(tete=0., pas=.007):
    """tete : la tête tournée (radians, + vers sa gauche). Rend {matière: (sommets, faces)}."""
    ct, st = math.cos(tete), math.sin(tete); out = {}
    def T(p): x, y = p[0], p[1] - .01; return (x * ct - y * st, x * st + y * ct + .01, p[2])      # ce qui suit la tête
    # --- le manteau (bisht), large, à plis
    V = Vol((-.62, -.36, .02), (.62, .36, 1.60), pas); th = np.arctan2(V.Y + .01, V.X)
    zs = [.0, .10, .45, .90, 1.15, 1.32, 1.42, 1.485, 1.53, 1.58]; a = interp(V.Z, zs, [.345, .340, .305, .272, .268, .262, .236, .175, .098, .075]); b = interp(V.Z, zs, [.245, .240, .215, .190, .182, .170, .150, .122, .090, .075])
    bas = np.clip(1 - V.Z / 1.25, 0, 1); pl = (.55 * np.sin(9 * th + 1.2 + 1.3 * np.sin(V.Z * 2.1)) + .35 * np.sin(15 * th - .6 + V.Z * 1.6) + .22 * np.sin(23 * th + 2.)) * (.004 + .024 * bas ** 1.2)
    # plis tirés depuis les épaules vers les bras levés
    ti = .010 * np.sin(26 * (np.abs(V.X) * .8 + V.Z * .9)) * np.clip((V.Z - 1.05) / .25, 0, 1) * np.clip((1.46 - V.Z) / .06, 0, 1) * np.clip(-V.Y / .10 + .2, 0, 1)
    k = np.sqrt((V.X / a) ** 2 + ((V.Y + .01) / b) ** 2); corps = (k - 1) * np.minimum(a, b) - pl - ti
    corps = np.maximum(corps, .06 - V.Z)
    man = corps
    coude = {}
    for s in (-1, 1):
        ep, co = L(s * .205, -.005, 1.415), L(s * .455, .075, 1.505); coude[s] = co
        d = capsule(V, ep, co, .088, .078)
        # la large manche qui tombe du bras : un voile vertical, plus court vers le coude
        t = np.clip((V.X * s - .20) / .27, 0, 1); zt = 1.415 + .09 * t; ha = .52 - .20 * t; yc = -.005 + .075 * t
        ond = .014 * np.sin(30 * t + 5 * V.Z) + .008 * np.sin(55 * t - 9 * V.Z)
        dx = np.maximum(np.maximum(.17 - V.X * s, V.X * s - .485 - .02 * np.sin(V.Z * 14)), 0)
        voile = np.sqrt(dx ** 2 + (np.maximum(np.maximum(V.Z - zt, zt - ha - V.Z), 0)) ** 2 + ((V.Y - yc - ond) * .9) ** 2) - (.034 + .020 * (1 - t))
        man = smin(man, smin(d, voile, .05), .055)
        # le poignet de la manche, resserré vers l'avant-bras
        man = smin(man, capsule(V, co, co + (L(*T((s * .135, .045, 1.70))) - co) * .30, .080, .066), .04)
    out['cape'] = V.surface(man)
    # --- la robe blanche dessous : poignets, bas de robe, col
    V = Vol((-.52, -.34, .0), (.52, .34, 1.78), pas); th = np.arctan2(V.Y, V.X)
    a = interp(V.Z, [0, .12, .3], [.315, .305, .29]); b = interp(V.Z, [0, .12, .3], [.222, .215, .20])
    d = (np.sqrt((V.X / a) ** 2 + (V.Y / b) ** 2) - 1) * .2 - .010 * np.sin(11 * th + .5) - .006 * np.sin(19 * th); d = np.maximum(np.maximum(d, .012 - V.Z), V.Z - .30)
    for s in (-1, 1):
        ma = L(*T((s * .150, .050, 1.685))); co = coude[s]; d = np.minimum(d, capsule(V, co, co + (ma - co) * .80, .052, .036))
    d = np.minimum(d, np.maximum(np.sqrt(V.X ** 2 + (V.Y - .002) ** 2) - .082, np.abs(V.Z - 1.545) - .030))
    out['robe'] = V.surface(d)
    # --- la peau : tête, cou, oreilles, mains
    V = Vol((-.24, -.22, 1.48), (.24, .24, 1.90), pas * .62)
    te = ellipse(V, T((0, .012, 1.690)), (.077, .096, .112), tete); te = smin(te, ellipse(V, T((0, .055, 1.622)), (.050, .055, .050), tete), .035)
    te = smin(te, capsule(V, T((0, .104, 1.700)), T((0, .121, 1.672)), .009, .014), .012)                      # à peine un profil
    d = smin(te, capsule(V, (0, -.012, 1.48), (0, 0, 1.62), .060, .056), .03)
    for s in (-1, 1):
        d = smin(d, ellipse(V, T((s * .080, .004, 1.690)), (.012, .022, .032), tete), .008)
        m = L(*T((s * .131, .036, 1.700))); po = L(*T((s * .170, .050, 1.672)))
        paume = smin(capsule(V, po, m, .029, .026), ellipse(V, m, (.021, .034, .042), tete), .02)
        for j, (dy, dz, dx) in enumerate(((.030, .030, -.030), (.022, .058, -.010), (.004, .066, -.004), (-.014, .060, -.002), (-.026, .046, .004))):
            bout = L(*T((s * (.131 + dx), .036 + dy, 1.700 + dz))) if j else L(*T((s * .096, .022, 1.694)))      # l'index vers l'oreille
            deb = L(*T((s * .132, .040 - .013 * j + .012, 1.722 - .003 * j))); paume = smin(paume, capsule(V, deb, bout, .0105, .0088), .010)
        d = np.minimum(d, paume)
    out['peau'] = V.surface(d)
    # --- la barbe, vue seulement quand il tourne la tête
    d = smin(ellipse(V, T((0, .062, 1.598)), (.052, .046, .048), tete), ellipse(V, T((0, .076, 1.565)), (.030, .032, .046), tete), .03); d = smin(d, ellipse(V, T((0, .030, 1.640)), (.080, .050, .030), tete), .02)
    out['barbe'] = V.surface(np.maximum(d, -(te + .0)))
    # --- le turban : des tours de tissu qui se croisent, et le pan qui descend dans le dos
    V = Vol((-.20, -.26, 1.18), (.20, .22, 1.92), pas * .75); d = None
    def tore(c, R, r, inc, asym):
        x, y, z = V.X - T(c)[0], V.Y - T(c)[1], V.Z - c[2]; x, y = x * ct + y * st, -x * st + y * ct
        z = z - asym * x - inc * y; q = np.sqrt(x * x + (y * .86) ** 2); an = np.arctan2(y, x); return np.sqrt((q - R) ** 2 + (z * .78) ** 2) - r - .0022 * np.sin(17 * an + 40 * z) - .0016 * np.sin(31 * an - 25 * z)
    for c, R, r, inc, asy in (((0, .006, 1.752), .083, .031, -.10, .16), ((0, .004, 1.764), .084, .031, -.12, -.17), ((0, .0, 1.792), .079, .032, -.16, .10), ((0, -.002, 1.806), .074, .031, -.10, -.12), ((0, -.004, 1.832), .054, .031, -.06, .05)):
        q = tore(c, R, r, inc, asy); d = q if d is None else smin(d, q, .006)
    d = smin(d, ellipse(V, T((0, -.004, 1.822)), (.076, .086, .066), tete), .015)
    t = np.clip((1.78 - V.Z) / .56, 0, 1); xc = -.012 * st - .012 + .022 * np.sin(t * 5); yc = T((0, -.098, 0))[1] - .060 * np.sin(np.clip(t * 1.6, 0, 1.57)) - .052 * t
    pan = np.maximum(np.maximum(np.abs(V.X - xc - T((0, -.098, 0))[0] * (1 - t)) - (.030 + .030 * t), np.abs(V.Y - yc + .012 * np.sin((V.X - xc) * 70 + 1)) - .0085), np.maximum(V.Z - 1.80, 1.235 - V.Z)); d = smin(d, pan, .012)
    out['turban'] = V.surface(d)
    return out
if __name__ == '__main__':
    import time; t = time.time(); o = homme(0.); print({k: len(v[0]) for k, v in o.items()}, round(time.time() - t, 1), 's')
