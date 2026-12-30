package fr.maman.vocal;

import static fr.maman.vocal.Hasard.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Le tawaf : tous tournent autour de la Kaaba, la Kaaba à leur gauche, en passant toujours à l'extérieur du Hijr.
 * À l'appel, chacun rejoint son rang : tous prient ensemble, tournés vers la Kaaba, puis le tawaf reprend.
 * Les places sont en mètres. Aucune dépendance à Android : testé automatiquement.
 */
final class DecorTawaf {
    static final int TAWAF = 0, RANGS = 1, PRIERE = 2, RETOUR = 3;
    static final int CHAMPS = 8, DEBOUT = 7;
    private static final int N = 180;                  // la distance du bord, connue dans 180 directions
    /** La suite des gestes de deux unités de prière : le geste, sa durée en secondes. */
    private static final double[][] GESTES;
    static final double DUREE;
    static {
        double[][] u = {{2, 0.5}, {3, 4.6}, {2, 0.5}, {7, 2.4}, {4, 0.6}, {5, 4.6}, {6, 2.6}, {5, 4.4}};
        List<double[]> g = new ArrayList<>(Arrays.asList(new double[][]{{7, 1.5}, {1, 1.8}, {0, 9}}));
        g.addAll(Arrays.asList(u));
        g.addAll(Arrays.asList(new double[][]{{4, 0.6}, {0, 7}}));
        g.addAll(Arrays.asList(u));
        g.addAll(Arrays.asList(new double[][]{{6, 8}, {4, 0.7}, {7, 2}}));
        GESTES = g.toArray(new double[0][]);
        double s = 0;
        for (double[] x : GESTES) s += x[1];
        DUREE = s;
    }

    static final class Gens {
        double a, o, v, pas, h;                        // angle, distance du bord, vitesse, le pas en cours, un nombre au hasard
        int tenue, pose = -1;                          // 0 et 1 : les hommes, 2 et 3 : les femmes ; pose : -1 il marche, sinon le geste
        double pa, po, a0, o0, da, ret;                // sa place dans les rangs, et d'où il vient
        double x, y, p, dir;                           // où il est, sa distance de l'appareil photo, où il regarde
    }

    final DecorModele m;
    final double cx, cy;                               // le centre du tour
    int mode = TAWAF;
    double t = 0;
    final Gens[] gens;
    final float[] table;
    private final float[] bord = new float[N];
    private final double moy, mR, mA;

    DecorTawaf(DecorModele m, Hasard hasard) {
        this.m = m;
        double c = Math.cos(m.rot), s = Math.sin(m.rot);
        List<double[]> P = new ArrayList<>();
        for (int[] k : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) P.add(tourne(k[0] * (DecorModele.KX / 2 + 0.6), k[1] * (DecorModele.KY / 2 + 0.6), c, s));
        for (int i = 0; i <= 24; i++) {
            double a = -Math.PI / 2 + Math.PI * i / 24;
            P.add(tourne(DecorModele.HIJR_DX + DecorModele.HIJR_R * DecorModele.HIJR_KX * Math.cos(a), DecorModele.HIJR_R * DecorModele.HIJR_KY * Math.sin(a), c, s));
        }
        double[] C = tourne(4.4, 0, c, s);
        cx = C[0];
        cy = C[1];
        // la distance du bord, dans chaque direction, adoucie
        float[] D = new float[N];
        double[][] env = enveloppe(P);
        for (int i = 0; i < N; i++) D[i] = (float) rayon(env, C, TAU * i / N);
        double mo = 0;
        for (int i = 0; i < N; i++) {
            double som = 0, q = 0;
            for (int j = -9; j <= 9; j++) { double w = 1 - Math.abs(j) / 10.0; som += w * Math.max(D[(i + j + N) % N], D[i]); q += w; }
            bord[i] = (float) Math.max(som / q, D[i]);
            mo += bord[i] / (double) N;
        }
        moy = mo;
        double mx = m.maqamX - cx, my = m.maqamY - cy;
        mR = Math.hypot(mx, my);
        mA = Math.atan2(my, mx);
        // les files : serrées près de la Kaaba, plus libres au bord
        List<Gens> G = new ArrayList<>();
        for (double o = 0.75; o < 27; o += entre(0.95, 1.65, borne(o / 22))) {
            double R = moy + o, esp = entre(1.02, 3.6, Math.pow(borne(o / 27), 0.9)), v = entre(0.98, 1.42, borne(o / 20)) * 1.12;
            long n = Math.round(TAU * R / esp);
            for (int i = 0; i < n; i++) {
                if (hasard.x() < 0.10 + 0.16 * o / 27) continue;
                double u = hasard.x();
                Gens g = new Gens();
                g.tenue = u < 0.36 ? 0 : u < 0.60 ? 1 : u < 0.86 ? 2 : 3;
                g.a = TAU * (i + 0.55 * (hasard.x() - 0.5)) / n;
                g.o = o + 0.34 * (hasard.x() - 0.5);
                g.v = v;
                g.pas = hasard.x();
                g.h = hasard.x();
                G.add(g);
            }
        }
        gens = G.toArray(new Gens[0]);
        table = new float[gens.length * CHAMPS];
        places();
        avancer(0);                                    // chacun est déjà à sa place sur la première image
    }

    private static double[] tourne(double x, double y, double c, double s) { return new double[]{x * c - y * s, x * s + y * c}; }

    /** La prière en commun : des rangées en cercle autour de la Kaaba ; les hommes devant, les femmes derrière. */
    private void places() {
        double o = 2.6;
        for (int femmes = 0; femmes < 2; femmes++) {   // des rangs pleins : personne ne reste seul sur un rang à moitié vide
            List<Gens> G = new ArrayList<>();
            for (Gens g : gens) if (g.tenue >= 2 == (femmes == 1)) G.add(g);
            G.sort((p, q) -> Double.compare(p.o, q.o));
            List<Integer> C = new ArrayList<>();
            int som = 0;
            for (int j = 0; som < G.size(); j++) { int c = (int) Math.floor(TAU * (moy + o + 1.42 * j) / 0.86); C.add(c); som += c; }
            int i = 0, reste = G.size(), cap = som;
            for (int c : C) {
                int n = (int) Math.min(c, Math.round(reste * (double) c / cap));
                List<Gens> R = new ArrayList<>(G.subList(i, Math.min(G.size(), i + n)));
                R.sort((p, q) -> Double.compare(p.a, q.a));
                cap -= c;
                reste -= n;
                for (int j = 0; j < R.size(); j++) { R.get(j).pa = TAU * (j + 0.5) / n; R.get(j).po = o; }
                i += n;
                o += 1.42;
            }
            o += 1.6;                                  // un espace entre les hommes et les femmes
        }
    }

    /** Ils prient, ou ils rejoignent leur rang : rien ne saute dans la mer à ce moment-là. */
    boolean calme() { return mode == RANGS || mode == PRIERE; }

    boolean prier() {
        if (mode != TAWAF) return false;
        mode = RANGS;
        t = 0;
        // chacun rejoint la place la plus proche dans sa rangée
        Gens[] G = gens.clone();
        Arrays.sort(G, (p, q) -> p.po != q.po ? Double.compare(p.po, q.po) : Double.compare(p.a, q.a));
        for (int de = 0, a; de < G.length; de = a) {
            for (a = de; a < G.length && G[a].po == G[de].po; a++) ;
            int n = a - de, dec = 0;
            double[] P = new double[n];
            for (int i = 0; i < n; i++) P[i] = G[de + i].pa;
            Arrays.sort(P);
            double mieux = 1e9;
            for (int d = 0; d < n; d += Math.max(1, n / 24)) {
                double s = 0;
                for (int i = 0; i < n; i += 3) s += Math.abs(ecart(P[(i + d) % n] - G[de + i].a));
                if (s < mieux) { mieux = s; dec = d; }
            }
            for (int i = 0; i < n; i++) G[de + i].pa = P[(i + dec) % n];
        }
        for (Gens g : gens) { g.a0 = g.a; g.o0 = g.o; g.da = ecart(g.pa - g.a); g.ret = 0.15 + 0.55 * g.h; }
        return true;
    }

    /** À quelle distance du centre, dans la direction a, à o mètres du bord. */
    private double loin(double a, double o) {
        double x = ((a / TAU) % 1 + 1) % 1 * N;
        int i = (int) Math.floor(x);
        double f = x - i, b = bord[i % N] * (1 - f) + bord[(i + 1) % N] * f, R = entre(b, moy, doux(1, 20, o)) + o;
        // le Maqam Ibrahim : on passe à côté
        double dR = R - mR;
        if (Math.abs(dR) < 2.4) {
            double da = ecart(a - mA) * R;
            if (Math.abs(da) < 9) R += (dR >= 0 ? 1 : -1) * (2.4 - Math.abs(dR)) * 0.85 * Math.exp(-(da * da) / 14);
        }
        return R;
    }

    private static int geste(double t) {
        if (t < 0) return DEBOUT;
        for (double[] g : GESTES) { if (t < g[1]) return (int) g[0]; t -= g[1]; }
        return DEBOUT;
    }

    void avancer(double dt) {
        final double D = m.D, T = 12;
        t += dt;
        if (mode == RANGS && t > T + 2.5) { mode = PRIERE; t = 0; }
        if (mode == PRIERE && t > DUREE + 1.2) { mode = RETOUR; t = 0; }
        if (mode == RETOUR && t > T + 1) mode = TAWAF;
        for (Gens g : gens) {
            double ox = g.x, oy = g.y, a, o;
            if (mode == RANGS) { double k = doux(0, 1, (t - g.h * 1.6) / T); a = g.a0 + g.da * k; o = entre(g.o0, g.po, k); }
            else if (mode == PRIERE) { a = g.pa; o = g.po; }
            else {
                double k = mode == RETOUR ? doux(0, 1, (t - g.h * 1.6) / T) : 1;
                o = entre(g.po, g.o, k);
                if (mode == RETOUR && t <= dt + 1e-6) g.a = g.pa;
                g.a += g.v * k * dt / loin(g.a, o);
                if (g.a > TAU) g.a -= TAU;
                a = g.a;
            }
            double R = loin(a, o);
            g.x = cx + R * Math.cos(a);
            g.y = cy + R * Math.sin(a);
            g.p = g.y + D;
            if (mode == TAWAF) {
                double R2 = loin(a + 0.04, o);
                g.dir = Math.atan2(cy + R2 * Math.sin(a + 0.04) - g.y, cx + R2 * Math.cos(a + 0.04) - g.x);
                g.pas += g.v * dt / 1.34;
                g.pose = -1;
            } else {
                double dx = g.x - ox, dy = g.y - oy, d = Math.hypot(dx, dy), vit = d / Math.max(dt, 1e-4), vers = Math.atan2(-g.y, -g.x);
                boolean marche = mode != PRIERE && vit > 0.22;
                double but = marche ? Math.atan2(dy, dx) : vers;
                g.dir += ecart(but - g.dir) * (1 - Math.exp(-dt * 5));
                g.pas += Math.min(d, 0.2) / 1.34;
                g.pose = marche ? -1 : mode == PRIERE ? geste(t - g.ret) : DEBOUT;
            }
            if (g.pas > 1024) g.pas -= 1024;
        }
        // du plus loin au plus près (presque déjà rangés : quelques échanges suffisent)
        for (int i = 1; i < gens.length; i++) {
            Gens g = gens[i];
            int j = i - 1;
            while (j >= 0 && gens[j].p < g.p) { gens[j + 1] = gens[j]; j--; }
            gens[j + 1] = g;
        }
    }

    /** Pour la carte graphique : x, y (0 à 1), taille, distance ; case de la planche, lumière, présence. Rend le nombre de personnes visibles. */
    int points(DecorLieux L, double inclX, double inclY) {
        final double F = m.F, H = m.H, pen = 0.707 * Math.cos(Math.atan2(H, m.D)), om = m.n == 1 ? 1 : 0.35;
        final float[] r = table;
        int n = 0;
        for (Gens g : gens) {
            double ech = L.ks * F / g.p, X = 0.5 + ech * g.x - inclX * 0.006, yy = F * H / g.p;
            if (X < -0.03 || X > 1.03 || yy > m.avant1 - 0.013) continue;
            double Y = L.yk + ech * H - inclY * 0.0015, vu = g.dir + Math.atan2(g.x, g.p);
            int d = (int) ((Math.round(vu / (TAU / 8)) % 8 + 8) % 8);
            boolean pri = g.pose >= 0;
            int f = pri ? g.pose : (int) Math.floor((g.pas % 1) * 8) % 8;
            // l'ombre de la Kaaba s'allonge vers nous ; autour, la lumière
            double dansOmbre = doux(9.2, 6.6, Math.abs(g.x - 0.6)) * doux(-4, -8, g.y) * doux(-46, -30, g.y) * om, u = (g.x + 11) / 6;
            double lum = borne(0.62 - 0.42 * dansOmbre + 0.24 * Math.exp(-u * u) + 0.16 * (g.h - 0.5) - 0.18 * doux(24, 44, Math.abs(g.x)));
            r[n] = (float) X;
            r[n + 1] = (float) ((Y - pen * ech) / L.e);
            r[n + 2] = (float) (2.44 * ech);
            r[n + 3] = (float) ((g.p - 50) / 100);
            r[n + 4] = f + 8 * (g.tenue % 2);
            r[n + 5] = d + 8 * (g.tenue >> 1) + (pri ? 16 : 0);
            r[n + 6] = (float) lum;
            r[n + 7] = (float) (1 - doux(m.avant0 + 0.010, m.avant1 - 0.013, yy));
            n += CHAMPS;
        }
        return n / CHAMPS;
    }

    /** Le contour qui entoure tous ces points. */
    private static double[][] enveloppe(List<double[]> P) {
        List<double[]> S = new ArrayList<>(P);
        S.sort((a, b) -> a[0] != b[0] ? Double.compare(a[0], b[0]) : Double.compare(a[1], b[1]));
        List<double[]> R = new ArrayList<>(moitie(S));
        java.util.Collections.reverse(S);
        R.addAll(moitie(S));
        return R.toArray(new double[0][]);
    }
    private static List<double[]> moitie(List<double[]> Q) {
        List<double[]> h = new ArrayList<>();
        for (double[] p : Q) {
            while (h.size() > 1 && croix(h.get(h.size() - 2), h.get(h.size() - 1), p) <= 0) h.remove(h.size() - 1);
            h.add(p);
        }
        h.remove(h.size() - 1);
        return h;
    }
    private static double croix(double[] o, double[] a, double[] b) { return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0]); }

    /** Du point C, dans la direction a : à quelle distance est le contour. */
    private static double rayon(double[][] E, double[] C, double a) {
        double dx = Math.cos(a), dy = Math.sin(a), m = 0;
        for (int i = 0; i < E.length; i++) {
            double[] p = E[i], q = E[(i + 1) % E.length];
            double ex = q[0] - p[0], ey = q[1] - p[1], de = dx * ey - dy * ex;
            if (Math.abs(de) < 1e-9) continue;
            double wx = p[0] - C[0], wy = p[1] - C[1], k = (wx * ey - wy * ex) / de, u = (wx * dy - wy * dx) / de;
            if (k > 0 && u >= 0 && u <= 1) m = Math.max(m, k);
        }
        return m;
    }
}
