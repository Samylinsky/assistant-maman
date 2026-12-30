# Des silhouettes de pèlerins, sans visage, et le muezzin
import math, random, numpy as np
import bpy
from mathutils import Vector, Matrix
from outils import *

def loft(nom, S, n, mat, plis=0., graine=0, ferme=(True, True)):
    """S : liste de (z, demi-largeur, demi-profondeur, décalage x, décalage y, pli)"""
    V, F = [], []
    for z, a, b, dx, dy, pl in S:
        for i in range(n):
            g = 2 * math.pi * i / n
            k = 1 + pl * (.6 * math.sin(7 * g + graine + z * 2.2) + .4 * math.sin(13 * g + graine * 1.7 - z * 3.1))
            V.append((dx + a * k * math.cos(g), dy + b * k * math.sin(g), z))
    m = len(S)
    for j in range(m - 1):
        for i in range(n):
            p, q = j * n + i, j * n + (i + 1) % n
            F.append((p, q, q + n, p + n))
    if ferme[0]: F.append(tuple(reversed(range(n))))
    if ferme[1]: F.append(tuple(range((m - 1) * n, m * n)))
    return objet(nom, V, F, mat, True)

def membre(nom, P, R, mat, n=10):
    """Un tube qui suit les points P avec les rayons R"""
    V, F = [], []
    P = [Vector(p) for p in P]
    for i, p in enumerate(P):
        d = (P[min(i + 1, len(P) - 1)] - P[max(i - 1, 0)]).normalized()
        u = d.orthogonal().normalized() if abs(d.x) > .9 else d.cross(Vector((1, 0, 0))).normalized(); v = d.cross(u)
        for k in range(n):
            g = 2 * math.pi * k / n; q = p + (u * math.cos(g) + v * math.sin(g)) * R[i]; V.append(q[:])
    m = len(P)
    for j in range(m - 1):
        for k in range(n):
            a, b = j * n + k, j * n + (k + 1) % n; F.append((a, b, b + n, a + n))
    F.append(tuple(reversed(range(n)))); F.append(tuple(range((m - 1) * n, m * n)))
    return objet(nom, V, F, mat, True)

def boule(nom, c, r, mat, n=16):
    V, F = [], []; r = (r, r, r) if np.isscalar(r) else r; m = 10
    for j in range(m + 1):
        t = math.pi * j / m
        for i in range(n):
            g = 2 * math.pi * i / n; V.append((c[0] + r[0] * math.sin(t) * math.cos(g), c[1] + r[1] * math.sin(t) * math.sin(g), c[2] + r[2] * math.cos(t)))
    for j in range(m):
        for i in range(n):
            a, b = j * n + i, j * n + (i + 1) % n; F.append((a, a + n, b + n, b))
    return objet(nom, V, F, mat, True)

def marcheur(genre, ph, M):
    """Un marcheur tourné vers +y. ph : le pas, de 0 à 1."""
    o = []; w = 2 * math.pi * ph; foul = .20 * math.sin(w); haut = .018 * abs(math.cos(w)); gr = 1.3 * hash(genre) % 7
    peau, tissu, bas, tete = M[genre]
    for sg in (-1, 1):                                       # les pieds
        y = foul * sg; lev = max(0., math.cos(w) * sg) * .07
        o.append(membre('j', [(sg * .085, y * .45, .55), (sg * .085, y * .9 - .02, .10 + lev), (sg * .085, y + .02, .045 + lev), (sg * .09, y + .15, .03 + lev)], [.075, .05, .045, .035], peau if genre.startswith('ihram') else M['pied']))
    if genre.startswith('ihram'):
        o.append(loft('izar', [(.20, .20 + .02 * abs(foul), .15 + abs(foul) * .55, 0, 0, .05), (.45, .20, .155 + abs(foul) * .33, 0, 0, .045), (.75, .195, .16 + abs(foul) * .12, 0, 0, .03), (.98 + haut, .178, .135, 0, 0, .015), (1.04 + haut, .172, .128, 0, 0, .01)], 28, bas))
        o.append(loft('torse', [(.98 + haut, .165, .118, 0, 0, 0), (1.18 + haut, .175, .125, 0, 0, 0), (1.36 + haut, .20, .12, 0, 0, 0), (1.45 + haut, .165, .095, 0, 0, 0), (1.50 + haut, .06, .06, 0, 0, 0)], 20, peau))
        # le tissu du haut : sur l'épaule gauche (idtiba) ou sur les deux épaules
        if genre == 'ihram1':
            V, F = [], []; n = 30
            for j, (z, a, b, pl) in enumerate(((.92, .205, .155, .05), (1.12, .205, .15, .045), (1.30, .222, .148, .04), (1.44, .19, .125, .03), (1.51, .10, .08, .01))):
                for i in range(n):
                    g = 2 * math.pi * i / n; k = 1 + pl * math.sin(6 * g + 3 * z)
                    cote = math.cos(g)                          # +x : l'épaule droite, découverte
                    zz = z - max(0., cote) * (.30 if j >= 3 else .20 if j == 2 else .05)
                    V.append((a * k * math.cos(g), b * k * math.sin(g), zz + haut))
            for j in range(4):
                for i in range(n):
                    a, b = j * n + i, j * n + (i + 1) % n; F.append((a, b, b + n, a + n))
            o.append(objet('rida', V, F, tissu, True))
        else:
            o.append(loft('rida', [(.86 + haut, .235, .17, 0, -.01, .055), (1.10 + haut, .245, .165, 0, 0, .05), (1.32 + haut, .25, .15, 0, 0, .035), (1.44 + haut, .205, .125, 0, 0, .02), (1.53 + haut, .085, .08, 0, 0, .0)], 28, tissu))
        for sg in (-1, 1):                                   # les bras
            sw = -.16 * math.sin(w) * sg
            if genre == 'ihram1' and sg > 0 or genre == 'ihram2':
                o.append(membre('b', [(sg * .205, 0, 1.41 + haut), (sg * .245, sw * .5, 1.16 + haut), (sg * .235, sw + .06, .93 + haut), (sg * .23, sw + .10, .86 + haut)], [.05, .042, .034, .03], peau))
        o.append(membre('cou', [(0, 0, 1.46 + haut), (0, .01, 1.58 + haut)], [.055, .05], peau))
        o.append(boule('t', (0, .015, 1.665 + haut), (.082, .098, .115), peau)); o.append(boule('c', (0, -.004, 1.685 + haut), (.087, .100, .108), tete))
    else:                                                    # robe longue et voile
        o.append(loft('robe', [(.05, .25 + .03 * abs(foul), .19 + abs(foul) * .62, 0, 0, .06), (.35, .235, .185 + abs(foul) * .40, 0, 0, .055), (.75, .215, .175 + abs(foul) * .15, 0, 0, .04), (1.05 + haut, .20, .155, 0, 0, .03), (1.32 + haut, .215, .145, 0, 0, .02), (1.43 + haut, .165, .115, 0, 0, .01), (1.50 + haut, .07, .07, 0, 0, 0)], 28, bas))
        for sg in (-1, 1):
            sw = -.10 * math.sin(w) * sg
            o.append(membre('b', [(sg * .18, 0, 1.40 + haut), (sg * .25, sw * .5, 1.15 + haut), (sg * .235, sw + .05, .90 + haut)], [.065, .07, .075], bas))
        o.append(loft('voile', [(1.22 + haut, .20, .15, 0, -.015, .05), (1.36 + haut, .195, .14, 0, -.01, .04), (1.47 + haut, .13, .12, 0, 0, .02), (1.56 + haut, .098, .112, 0, .004, 0), (1.66 + haut, .102, .118, 0, .006, 0), (1.74 + haut, .085, .10, 0, 0, 0), (1.785 + haut, .03, .04, 0, -.005, 0)], 22, tete))
        o.append(boule('v', (0, .078, 1.655 + haut), (.064, .052, .080), peau))
    return o

def muezzin(mats):
    """Debout, vu de dos ou de trois quarts, les mains portées aux oreilles. Tourné vers +y."""
    robe, cape, peau, turban, or_ = mats; o = []
    o.append(loft('robe', [(.03, .27, .20, 0, 0, .06), (.30, .25, .19, 0, 0, .055), (.70, .23, .175, 0, 0, .04), (1.05, .215, .16, 0, 0, .03), (1.32, .225, .145, 0, 0, .015), (1.44, .18, .115, 0, 0, .0), (1.51, .07, .07, 0, 0, 0)], 48, robe))
    o.append(loft('cape', [(.16, .315, .235, 0, -.03, .075), (.50, .29, .215, 0, -.03, .07), (.95, .265, .19, 0, -.025, .055), (1.25, .265, .172, 0, -.015, .035), (1.42, .222, .135, 0, -.005, .015), (1.53, .085, .085, 0, 0, 0)], 48, cape))
    for sg in (-1, 1):
        ep, co, ma = (sg * .20, 0, 1.41), (sg * .47, .06, 1.47), (sg * .145, .035, 1.70)
        o.append(membre('manche', [ep, (sg * .33, .02, 1.43), co, (sg * .40, .06, 1.545), (sg * .30, .05, 1.61)], [.085, .088, .080, .078, .082], cape))
        o.append(membre('avant', [(sg * .33, .05, 1.59), (sg * .20, .04, 1.675), ma], [.04, .034, .030], peau))
        o.append(boule('main', (sg * .128, .035, 1.715), (.026, .036, .058), peau))
    o.append(membre('cou', [(0, 0, 1.47), (0, .01, 1.60)], [.06, .055], peau))
    o.append(boule('t', (0, .02, 1.69), (.085, .10, .118), peau))
    o.append(loft('turban', [(1.70, .098, .112, 0, .004, .02), (1.735, .118, .132, 0, .0, .05), (1.775, .124, .137, 0, -.004, .06), (1.815, .108, .12, 0, -.006, .05), (1.845, .07, .08, 0, -.006, .02), (1.86, .02, .02, 0, -.006, 0)], 32, turban))
    return o

def boyau(nom, S, n, mat, plis=0., graine=0):
    """Un corps souple le long d'une ligne (y, z), demi-largeur a, demi-épaisseur b."""
    V, F = [], []; m = len(S)
    for j, (y, z, a, b) in enumerate(S):
        y0, z0 = S[max(j - 1, 0)][:2]; y1, z1 = S[min(j + 1, m - 1)][:2]; l = math.hypot(y1 - y0, z1 - z0) or 1; ty, tz = (y1 - y0) / l, (z1 - z0) / l
        for i in range(n):
            g = 2 * math.pi * i / n; k = 1 + plis * math.sin(7 * g + graine + j)
            V.append((a * k * math.cos(g), y + b * k * math.sin(g) * tz, max(.012, z - b * k * math.sin(g) * ty)))
    for j in range(m - 1):
        for i in range(n):
            p, q = j * n + i, j * n + (i + 1) % n; F.append((p, q, q + n, p + n))
    F.append(tuple(reversed(range(n)))); F.append(tuple(range((m - 1) * n, m * n)))
    return objet(nom, V, F, mat, True)

def priant(genre, pose, M):
    """Un fidèle en prière, tourné vers +y. pose : 0 debout mains croisées, 1 takbir, 2 et 3 il s'incline, 4 il descend, 5 prosterné, 6 assis, 7 debout bras le long du corps."""
    peau, tissu, bas, tete = M[genre]; o = []; ih = genre.startswith('ihram'); hx = [.0, .0, -.06, -.13, -.04, -.20, -.20, .0][pose]; hz = [.97, .97, .94, .92, .52, .44, .24, .97][pose]
    ep = {0: (0, 1.42), 1: (0, 1.42), 2: (.29, 1.29), 3: (.37, 1.00), 4: (.10, 1.00), 5: (.30, .22), 6: (-.13, .72), 7: (0, 1.42)}[pose]
    te = {0: (.02, 1.655), 1: (.02, 1.665), 2: (.46, 1.44), 3: (.60, .99), 4: (.17, 1.22), 5: (.49, .13), 6: (-.10, .96), 7: (.02, 1.665)}[pose]
    lw = .20 if ih else .225
    if pose in (0, 1, 2, 3, 7):
        o.append(boyau('jambes', [(0, .16 if ih else .04, lw, .155), (hx * .25, .45, lw * .97, .155), (hx * .7, .75, lw * .95, .155), (hx, hz, .178, .14)], 24, bas, .05))
        for sg in (-1, 1): o.append(membre('p', [(sg * .09, -.02, .16), (sg * .09, .0, .05), (sg * .095, .16, .03)], [.045, .045, .035], peau if ih else M['pied']))
    elif pose == 4:
        o.append(boyau('cuisses', [(.12, .07, .19, .10), (.08, .22, .19, .12), (hx, hz, .185, .14)], 24, bas, .04)); o.append(boyau('mollets', [(.16, .07, .18, .075), (-.10, .08, .17, .08), (-.36, .06, .12, .05)], 20, bas, .03))
    elif pose == 5:
        o.append(boyau('cuisses', [(-.02, .06, .18, .09), (-.10, .24, .19, .11), (hx, hz, .19, .13)], 24, bas, .04)); o.append(boyau('mollets', [(.02, .07, .17, .075), (-.22, .08, .17, .08), (-.47, .06, .12, .05)], 20, bas, .03))
    else:
        o.append(boyau('cuisses', [(.26, .09, .19, .09), (.02, .16, .21, .12), (-.22, .20, .20, .13)], 24, bas, .04)); o.append(boyau('mollets', [(.20, .06, .18, .06), (-.16, .06, .18, .07), (-.42, .05, .12, .05)], 20, bas, .03))
    my, mz = (hx + ep[0]) / 2, (hz + ep[1]) / 2
    if pose == 5: my, mz = .05, .42
    if pose in (2, 3): mz += .035
    tr = tissu if ih else bas
    o.append(boyau('torse', [(hx, hz - .03 if pose != 5 else hz, .182, .140), (my, mz, .200, .142), (ep[0], ep[1], .205, .125), (ep[0] + (te[0] - ep[0]) * .35, ep[1] + (te[1] - ep[1]) * .35, .10, .085)], 26, tr, .03, 2))
    nu = False                                                 # pendant la prière, les deux épaules sont couvertes
    for sg in (-1, 1):
        e = (sg * .205, ep[0], ep[1] - .02)
        if pose == 0: P = [e, (sg * .255, ep[0] + .03, 1.17), (sg * .02, .175, 1.17)]
        elif pose == 1: P = [e, (sg * .33, .10, 1.36), (sg * .15, .09, 1.64)]
        elif pose == 2: P = [e, (sg * .25, .22, 1.02), (sg * .15, .10, .74)]
        elif pose == 3: P = [e, (sg * .24, .24, .74), (sg * .11, .05, .50)]
        elif pose == 4: P = [e, (sg * .25, .16, .74), (sg * .13, .20, .50)]
        elif pose == 5: P = [e, (sg * .31, .20, .15), (sg * .22, .43, .035)]
        elif pose == 6: P = [e, (sg * .25, -.06, .46), (sg * .11, .13, .29)]
        else: P = [e, (sg * .245, .0, 1.15), (sg * .235, .04, .86)]
        if ih and (nu and sg > 0 or not nu): o.append(membre('b', P, [.048, .040, .032], peau))
        elif ih: o.append(membre('b', P, [.075, .068, .040], tissu))
        else: o.append(membre('b', P, [.072, .070, .052], bas))
    y, z = te
    if ih: o.append(boule('t', (0, y + .012, z), (.082, .098, .112), peau)); o.append(boule('c', (0, y - .006, z + .020), (.087, .100, .104), tete))
    else:
        o.append(boule('v', (0, y - .004, z + .005), (.103, .117, .128), tete)); o.append(boule('f', (0, y + .080, z - .005), (.062, .050, .078), peau))
        o.append(boyau('voile', [(y - .02, z - .05, .105, .11), ((y + ep[0]) / 2 - .01, (z + ep[1]) / 2, .15, .13), (ep[0] - .01, ep[1] - .04, .215, .145)], 22, tete, .03, 1))
    return o
