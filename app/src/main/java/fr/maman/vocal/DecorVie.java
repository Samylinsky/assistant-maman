package fr.maman.vocal;

import static fr.maman.vocal.Hasard.*;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Ce qui vit autour de La Mecque : l'eau, la baleine et son petit, les dauphins, les poissons, les tortues, les raies, les colombes,
 * les lanternes, le voilier, les apparitions dans le ciel, et le muezzin.
 * Les places sont en largeurs d'écran, du haut vers le bas. Aucune dépendance à Android : testé automatiquement.
 */
final class DecorVie {
    private DecorVie() { }

    /** L'eau que tous partagent : les gouttes, et les deux derniers cercles sur la mer. */
    static final class Eau {
        static final int GOUTTES = 1500;
        static final int GOUTTE = 0, BRUME = 1, ETINCELLE = 2;
        static final class Goutte { double x, y, vx, vy, vie, taille, force, surf, g, age, teinte, fond; int genre; }
        /** Un cercle qui s'élargit : sa place, sa profondeur dans la mer, son âge, sa force. */
        static final class Cercle { double x = 0.5, d = 0.6, age = 99, f = 0; }

        final Goutte[] gouttes = new Goutte[GOUTTES];
        int nb = 0, tour = 0;
        final Cercle[] cercles = {new Cercle(), new Cercle()};
        private final Hasard hasard;

        Eau(Hasard hasard) { this.hasard = hasard; for (int i = 0; i < GOUTTES; i++) gouttes[i] = new Goutte(); }

        void cercle(double x, double d, double f) { Cercle c = cercles[tour = 1 - tour]; c.x = x; c.d = d; c.age = 0; c.f = f; }
        void goutte(double x, double y, double vx, double vy, double vie, double taille, double force, int genre, double surf, double g) {
            if (nb >= GOUTTES) return;
            Goutte q = gouttes[nb++];
            q.x = x; q.y = y; q.vx = vx; q.vy = vy; q.vie = vie; q.taille = taille; q.force = force; q.genre = genre; q.surf = surf; q.g = g;
            q.age = 0;
            q.teinte = hasard.x() < 0.30 ? 0.5 + 0.5 * hasard.x() : 0.15 * hasard.x();
            q.fond = 0.004 + 0.022 * hasard.x();
        }
        /** Une couronne d'eau : des gouttes fines, de la brume, quelques étincelles. */
        void gerbe(double x, double surf, double v0, double g, double n, double f, double ech) {
            for (int i = 0; i < n; i++) {
                double c = hasard.x() < 0.5 ? -1 : 1, a = c * (0.12 + 0.75 * Math.pow(hasard.x(), 1.4)), v = v0 * f * (0.25 + 1.05 * Math.pow(hasard.x(), 0.8)) * (1 - 0.35 * Math.abs(a)), u = hasard.x();
                int genre = u < 0.20 ? BRUME : u < 0.27 ? ETINCELLE : GOUTTE;
                goutte(x + (c * (0.012 + 0.030 * hasard.x()) + (hasard.x() - 0.5) * 0.03) * (0.4 + f) * ech, surf + 0.008 * hasard.x(), Math.sin(a) * v * 0.80, -Math.cos(a) * v * (genre == BRUME ? 0.75 : 1), 0.8 + 1.2 * hasard.x(),
                        (genre == BRUME ? 0.022 + 0.050 * hasard.x() * f : genre == ETINCELLE ? 0.008 + 0.008 * hasard.x() : 0.0022 + 0.0044 * hasard.x() * hasard.x()) * (0.5 + 0.5 * ech), genre == BRUME ? 0.085 : genre == ETINCELLE ? 0.8 : 0.34 + 0.32 * hasard.x(), genre, surf, g);
            }
        }
        void avancer(double dt) {
            for (Cercle c : cercles) c.age += dt;
            int n = 0;
            for (int i = 0; i < nb; i++) {
                Goutte g = gouttes[i];
                g.age += dt;
                g.vy += g.g * dt * (g.genre == BRUME ? 0.35 : 1);
                double fr = Math.exp(-dt * (g.genre == BRUME ? 1.6 : 0.35));
                g.vx *= fr;
                g.vy *= fr;
                g.x += g.vx * dt;
                g.y += g.vy * dt;
                if (g.age < g.vie && !(g.vy > 0 && g.y > g.surf + g.fond)) { gouttes[i] = gouttes[n]; gouttes[n++] = g; }
            }
            nb = n;
        }
    }

    /** Une baleine ou un dauphin : il approche sous l'eau, s'élève, se courbe au-dessus de la mer et replonge. */
    static final class Sauteur {
        static final int DOS = 30;
        String image = "baleine";
        double lon = 0.90, max = 0.40, min = 0.24, haut = 0.45, prof = 0.67, duree = 3.1, large = 1.36, ech = 1, dx = 0, eau = 1;
        double[] aile = {0.300, -0.062, 0.36, 0.062, 0.232, 0.085};                 // la nageoire : sa place sur le corps, sa hauteur, sa longueur, sa largeur, puis sa place dans l'image

        double tau = 9, sens = 1;
        boolean vivante = false, placee = false;
        final double[][] dos = new double[DOS + 1][5];                             // place, direction vers la tête (y vers le haut), place le long du corps
        double lonM, hautM, surf, D, x0;                                           // ses mesures sur cet écran
        private double nez = 1;
        private final Hasard hasard;

        Sauteur(Hasard hasard) { this.hasard = hasard; }

        static Sauteur baleine(Hasard h) { return new Sauteur(h); }
        static Sauteur petit(Hasard h) { Sauteur s = new Sauteur(h); s.ech = 0.46; s.dx = -0.10; s.prof = 0.80; s.duree = 2.1; s.eau = 0.5; s.haut = 0.36; return s; }
        static Sauteur dauphin(Hasard h, int i) {
            Sauteur s = new Sauteur(h);
            s.image = "dauphin"; s.lon = 0.42; s.min = 0.12; s.max = 0.185; s.haut = 0.36; s.duree = 1.75; s.large = 2.0; s.eau = 0.42;
            s.dx = new double[]{0.10, -0.06, 0.02}[i];
            s.prof = new double[]{0.58, 0.74, 0.66}[i];
            s.ech = new double[]{1, 0.92, 0.80}[i];
            s.aile = new double[]{0.330, -0.030, 0.175, 0.050, 0.232, 0.085};
            return s;
        }

        boolean lancer(double sens, double retard) {
            if (vivante) return false;
            this.sens = sens;
            tau = -0.62 - retard;
            vivante = true;
            placee = false;
            nez = 1;
            return true;
        }

        private double th, k, bat;
        private double angle(double q) { return th + k * (q - 0.42) * (q < 0.42 ? 0.55 : 1) + bat * doux(0.5, 1.1, q) * (q - 0.4); }

        /** La ligne du dos, de la tête (0) à la queue (1.18). */
        void corps(DecorLieux L) {
            lonM = borne(lon * L.mer, min, max) * ech;
            hautM = borne(haut * L.mer, 0.25 * lonM, 0.56 * lonM / Math.min(1, ech + 0.25));
            surf = L.hy * L.e + prof * L.mer;
            D = large * lonM;
            x0 = 0.5 + dx * sens - sens * D * 0.5 + sens * 0.02;
            final double u = tau, s = sens, pas = 1.20 / DOS, cx = x0 + s * D * u, cy = surf - 4 * hautM * u * (1 - u), pente = 4 * hautM * (1 - 2 * u) / D;
            th = Math.atan(pente) * 0.92;
            k = Math.min(0.40 * 8 * hautM / (D * D) / Math.pow(1 + pente * pente, 1.5) * lonM + 0.18, 0.95);
            bat = 0.16 * Math.sin(u * 9 + 0.6);
            final int mi = (int) Math.round((0.42 + 0.02) / 1.20 * DOS);
            dos[mi][0] = cx;
            dos[mi][1] = cy;
            for (int i = mi - 1; i >= 0; i--) { double a = angle(-0.02 + pas * (i + 0.5)); dos[i][0] = dos[i + 1][0] + s * Math.cos(a) * pas * lonM; dos[i][1] = dos[i + 1][1] - Math.sin(a) * pas * lonM; }
            for (int i = mi + 1; i <= DOS; i++) { double a = angle(-0.02 + pas * (i - 0.5)); dos[i][0] = dos[i - 1][0] - s * Math.cos(a) * pas * lonM; dos[i][1] = dos[i - 1][1] + Math.sin(a) * pas * lonM; }
            for (int i = 0; i <= DOS; i++) { double q = -0.02 + pas * i, a = angle(q); dos[i][2] = s * Math.cos(a); dos[i][3] = Math.sin(a); dos[i][4] = q; }
            placee = true;
        }

        void avancer(double dt, DecorLieux L, Eau eaux) {
            if (!vivante) return;
            tau += dt / duree * (tau < 0 ? 0.85 : 1);
            corps(L);
            final double T = duree, G = 8 * hautM / (T * T) * 1.25, v0 = Math.sqrt(2 * G * hautM), e = eau, avant = nez;
            nez = dos[0][1] - surf;
            if (tau < -0.62) return;
            if (avant > 0 && nez <= 0) { eaux.cercle(dos[0][0], prof, 0.5 * e); eaux.gerbe(dos[0][0], surf, v0, G, 120 * e, 0.50, e); }
            if (avant < 0 && nez >= 0) { eaux.cercle(dos[0][0] + sens * 0.02, prof, 0.9 * e); eaux.gerbe(dos[0][0] + sens * 0.02, surf, v0, G, 420 * e, 1.18, e); }
            // là où le corps traverse la surface, l'eau jaillit ; en l'air, elle ruisselle du ventre
            for (int i = 1; i <= DOS; i++) {
                double[] a = dos[i - 1], b = dos[i];
                double ta = a[1] - surf, tb = b[1] - surf, ep = Math.sin(Math.PI * borne(a[4] * 0.9 + 0.08));
                if (ta * tb < 0) {
                    double x = entre(a[0], b[0], ta / (ta - tb));
                    long n = Math.round(dt * 60 * ep * e * (tau > 0.5 ? 11 : 7) + hasard.x() * 0.6);
                    eaux.gerbe(x, surf, v0, G, n, tau > 0.5 ? 0.95 * ep + 0.1 : 0.42 * ep + 0.1, e);
                } else if (ta < 0 && hasard.x() < dt * 60 * 0.42 * ep * e) {
                    double vit = D / T * sens, vy = 4 * hautM * (1 - 2 * tau) / T, w = 0.05 + 0.07 * ep;
                    eaux.goutte(a[0] + (hasard.x() - 0.5) * 0.02 * e + a[3] * sens * w * lonM, a[1] + Math.abs(a[2]) * w * lonM, vit * (0.55 + 0.3 * hasard.x()) + (hasard.x() - 0.5) * 0.02, -vy * 0.55 + hasard.x() * 0.02, 0.8 + hasard.x(),
                            (0.0028 + 0.0036 * hasard.x()) * (0.5 + 0.5 * e), 0.42, hasard.x() < 0.10 ? Eau.ETINCELLE : Eau.GOUTTE, surf, G);
                }
            }
            if (tau > 1.75) vivante = false;
        }
    }

    /** Les poissons de lumière et les petits bancs. */
    static final class Poissons {
        static final class Poisson { double x, y, d, s, v, nage, h, taille, a; int teinte, i; }
        static final class Banc { double x, d, s, v, h; final double[][] petits = new double[11][3]; }
        final Poisson[] grands = new Poisson[7];
        final Banc[] bancs = new Banc[3];
        private final Hasard hasard;

        Poissons(Hasard hasard) {
            this.hasard = hasard;
            for (int i = 0; i < 7; i++) { grands[i] = new Poisson(); naitre(grands[i], i / 7.0, i); }
            for (int i = 0; i < 3; i++) {
                Banc b = bancs[i] = new Banc();
                b.x = 0.2 + 0.3 * i;
                b.d = 0.45 + 0.2 * i;
                b.s = i % 2 == 1 ? 1 : -1;
                b.v = 0.030 + 0.008 * i;
                b.h = hasard.x();
                for (double[] p : b.petits) { p[0] = hasard.x() - 0.5; p[1] = hasard.x() - 0.5; p[2] = hasard.x(); }
            }
        }
        /** x : où il commence ; NaN : au bord de l'écran. */
        private void naitre(Poisson f, double x, int i) {
            f.s = hasard.x() < 0.5 ? 1 : -1;
            f.x = Double.isNaN(x) ? f.s > 0 ? -0.18 : 1.18 : x;
            f.d = 0.20 + 0.70 * ((i * 0.618 + 0.13 + 0.2 * hasard.x()) % 1);
            f.v = 0.026 + 0.030 * hasard.x();
            f.teinte = new int[]{0, 1, 0, 2, 1, 0, 2}[i % 7];
            f.nage = hasard.x() * 6;
            f.h = hasard.x();
            f.taille = 0.95 + 0.45 * hasard.x();
            f.i = i;
            f.y = f.a = 0;
        }
        void avancer(double dt, double t) {
            for (Poisson f : grands) {
                double elan = 0.75 + 0.45 * Math.sin(t * (0.25 + 0.2 * f.h) + f.h * 30), p = 0.45 + 0.75 * f.d, g = t * (0.21 + 0.13 * f.h) + f.h * 9;
                f.x += f.s * f.v * elan * p * dt;
                f.nage += dt * (3.2 + 4.6 * elan);
                f.a = 0.20 * Math.cos(g) * f.s;
                f.y = f.d + 0.05 * Math.sin(g);
                if (f.x < -0.22 || f.x > 1.22) naitre(f, Double.NaN, f.i);
            }
            for (Banc b : bancs) { b.x += b.s * b.v * dt; if (b.x < -0.2) b.x = 1.2; if (b.x > 1.2) b.x = -0.2; }
        }
        /** Les petits bancs : une tête, un corps qui ondule. x, y, taille, force, genre, teinte. Rend le nombre de points. */
        int lueurs(float[] r, DecorLieux L, double t) {
            int n = 0;
            for (Banc b : bancs) for (double[] p : b.petits) {
                double h = p[2], d = borne(b.d + 0.035 * Math.sin(t * 0.3 + b.h * 7) + p[1] * 0.13, 0.08, 0.97), pr = 0.35 + 0.75 * d, x = b.x + p[0] * 0.17 * pr + 0.012 * Math.sin(t * 0.8 + h * 20);
                for (int k = 0; k < 4; k++) {
                    double y = L.hy * L.e + L.mer * d + 0.0022 * pr * Math.sin(t * 9 + h * 30 - k * 0.9) * (0.3 + k * 0.4);
                    r[n++] = (float) (x - b.s * k * 0.0052 * pr);
                    r[n++] = (float) y;
                    r[n++] = (float) ((0.0125 - k * 0.0022) * pr);
                    r[n++] = (float) ((0.34 - 0.06 * k) * (0.6 + 0.4 * Math.sin(t * 1.7 + h * 40)));
                    r[n++] = 0;
                    r[n++] = h < 0.3 ? 0.9f : 0;
                }
            }
            return n / 6;
        }
    }

    /** Les nageurs vus d'en haut, tortues ou raies : ils traversent lentement, tout près de nous. */
    static final class Nageurs {
        static final class Nageur { double s, x, y, d, v, nage, h, taille, a; }
        final boolean raies;
        final List<Nageur> liste = new ArrayList<>();
        private final Hasard hasard;

        Nageurs(boolean raies, Hasard hasard) { this.raies = raies; this.hasard = hasard; }

        boolean lancer() {
            double s = hasard.x() < 0.5 ? 1 : -1;
            if (!liste.isEmpty()) return false;
            for (int i = 0; i < (raies ? 2 : 3); i++) {
                Nageur f = new Nageur();
                boolean petit = !raies && i > 0;
                f.s = s;
                f.x = (s > 0 ? -0.30 : 1.30) - s * i * (raies ? 0.30 : 0.23);
                f.d = (raies ? new double[]{0.52, 0.80} : new double[]{0.66, 0.40, 0.86})[i];
                f.v = raies ? 0.085 : 0.060;
                f.nage = i * 1.7;
                f.h = hasard.x();
                f.taille = (raies ? 0.150 : 0.115) * (petit ? 0.48 : 1);
                f.y = f.d;
                liste.add(f);
            }
            return true;
        }
        void avancer(double dt, double t) {
            for (Iterator<Nageur> i = liste.iterator(); i.hasNext(); ) {
                Nageur f = i.next();
                double g = t * 0.25 + f.h * 9;
                f.x += f.s * f.v * (0.85 + 0.25 * Math.sin(f.nage)) * dt;
                f.nage += dt * (raies ? 1.5 : 1.9);
                f.a = 0.14 * Math.cos(g) * f.s;
                f.y = f.d + 0.04 * Math.sin(g);
                if (f.x <= -0.95 || f.x >= 1.95) i.remove();
            }
        }
    }

    /** Les colombes : un vol qui tourne autour de La Mecque ; elles battent des ailes, puis elles planent. */
    static final class Colombes {
        static final int NB = 15, CHAMPS = 6;
        static final double DUREE = 27;
        private static final int[][] COINS = {{0, 0}, {1, 0}, {0, 1}, {0, 1}, {1, 0}, {1, 1}};
        private static final class Colombe { double r, k, y, f, p, ph, e, pr, X, Y, b, v; }
        private final Colombe[] o = new Colombe[NB], rang = new Colombe[NB];
        final float[] table = new float[NB * 6 * CHAMPS];
        double t = 99;
        private double sens = 1;
        private final Hasard hasard;

        Colombes(Hasard hasard) { this.hasard = hasard; for (int i = 0; i < NB; i++) o[i] = new Colombe(); }

        boolean lancer() {
            if (t < DUREE) return false;
            t = 0;
            sens = hasard.x() < 0.5 ? 1 : -1;
            for (int i = 0; i < NB; i++) {
                Colombe c = o[i];
                c.r = hasard.x(); c.k = -0.060 * i - 0.10 * hasard.x(); c.y = hasard.x(); c.f = 10.5 + 4 * hasard.x(); c.p = hasard.x() * 6; c.ph = hasard.x() * TAU; c.e = 0.80 + 0.40 * hasard.x();
            }
            return true;
        }
        void avancer(double dt) {
            t += dt;
            if (t < DUREE) for (Colombe c : o) { double f = (c.ph / TAU * 8) % 8; if (!(Math.sin(t * 0.8 + c.p) < -0.30 && f >= 2.7 && f < 3.4)) c.ph += dt * c.f; }
        }
        /** Six sommets par colombe : x, y ; place dans la planche ; lumière, présence. Rend le nombre de sommets. */
        int points(DecorLieux L) {
            if (t > DUREE) return 0;
            int n = 0;
            for (Colombe c : o) {
                c.b = sens * (t * 0.30 + c.k * 1.5) - 1.9 + (sens < 0 ? 5.4 : 0);
                c.pr = 1 + 0.42 * Math.sin(c.b);
                c.X = 0.5 + (0.40 + 0.09 * c.r) * Math.cos(c.b);
                c.Y = L.yk + L.ks * (0.092 + 0.115 * Math.sin(c.b) - 0.09 * c.y - 0.035 * Math.sin(t * 0.5 + c.r * 6)) - 0.055;
                c.v = doux(0, 2.5, t + c.k * 2) * (1 - doux(23, 26.5, t));
                if (c.v <= 0.01) continue;
                int j = n++;                           // les plus loin d'abord
                while (j > 0 && rang[j - 1].pr > c.pr) { rang[j] = rang[j - 1]; j--; }
                rang[j] = c;
            }
            int q = 0;
            for (int i = 0; i < n; i++) {
                Colombe c = rang[i];
                double cote = -Math.sin(c.b) * sens, vers = Math.cos(c.b) * sens, s = 0.0310 * c.e * c.pr * L.ks, lu = 0.80 + 0.14 * c.pr;
                long rg = 2 + Math.round(Math.atan2(vers, Math.abs(cote)) / (TAU / 8));
                double im = Math.floor((c.ph / TAU * 8) % 8);
                for (int[] z : COINS) {
                    table[q++] = (float) (c.X + (z[0] * 2 - 1) * s * (cote < 0 ? -1 : 1));
                    table[q++] = (float) (c.Y + (z[1] * 2 - 1) * s);
                    table[q++] = (float) ((im + 0.01 + 0.98 * z[0]) / 8);
                    table[q++] = (float) ((rg + 0.01 + 0.98 * z[1]) / 5);
                    table[q++] = (float) lu;
                    table[q++] = (float) (c.v * (0.70 + 0.30 * doux(0.6, 1.0, c.pr)));
                }
            }
            return q / CHAMPS;
        }
    }

    /** Les lanternes : elles s'élèvent de la mer jusqu'aux étoiles, de chaque côté, jamais devant la Kaaba ni devant le muezzin. */
    static final class Lanternes {
        static final class Lanterne { double x, y, p, h, age, v; }
        final List<Lanterne> liste = new ArrayList<>();
        private int reste = 0;
        private double attente = 0;
        private final Hasard hasard;

        Lanternes(Hasard hasard) { this.hasard = hasard; }

        boolean lancer() { if (reste > 0) return false; reste = 20; return true; }
        void avancer(double dt, DecorLieux L) {
            if (reste > 0 && (attente -= dt) <= 0) {
                Lanterne l = new Lanterne();
                l.p = hasard.x();
                attente = 0.9 + 0.7 * hasard.x();
                reste--;
                do l.x = 0.04 + 0.92 * hasard.x(); while (l.x > 0.35 && l.x < 0.66 || l.x > L.homme[0] - 0.035 && l.x < L.homme[0] + L.homme[2] + 0.035);
                l.y = L.hy * L.e + L.mer * (0.25 + 0.6 * l.p);
                l.h = hasard.x();
                l.v = 0.045 + 0.030 * l.p;
                liste.add(l);
            }
            for (Iterator<Lanterne> i = liste.iterator(); i.hasNext(); ) {
                Lanterne l = i.next();
                l.age += dt;
                l.y -= l.v * dt * doux(0, 5, l.age);
                l.x += 0.010 * Math.sin(l.age * 0.5 + l.h * 20) * dt;
                if (l.y <= -0.15) i.remove();
            }
        }
    }

    /** Le voilier : une petite barque à lanterne passe à l'horizon de la mer. */
    static final class Voilier {
        static final double DUREE = 60;
        double t = 99, s = 1;
        private final Hasard hasard;
        Voilier(Hasard hasard) { this.hasard = hasard; }
        boolean lancer() { if (t < DUREE) return false; t = 0; s = hasard.x() < 0.5 ? 1 : -1; return true; }
        void avancer(double dt) { t += dt; }
    }

    /** Les apparitions dans le ciel : croissant, étoile, rosace, chacune à son tour. */
    static final class Apparitions {
        static final class Apparition { double x, y, c, vie, duree, h; int genre; }
        private static final double[][] P = {{0.150, 0.92, 0.084}, {0.850, 0.93, 0.078}, {0.330, 0.40, 0.066}, {0.655, 0.50, 0.062}, {0.710, 0.84, 0.060}, {0.290, 0.83, 0.058}, {0.500, 0.74, 0.060}};
        private static final int[] GENRES = {0, 1, 2, 0, 2, 1};
        final List<Apparition> liste = new ArrayList<>();
        private double attente = 3.5;
        private int tour = 0;
        private final Hasard hasard;

        Apparitions(Hasard hasard) { this.hasard = hasard; }

        void avancer(double dt, boolean silence) {
            for (Iterator<Apparition> i = liste.iterator(); i.hasNext(); ) { Apparition a = i.next(); a.vie += dt / a.duree; if (a.vie >= 1) i.remove(); }
            if (silence) { for (Apparition a : liste) if (a.vie > 0.25) a.vie += dt * 0.22; return; }
            if ((attente -= dt) > 0) return;
            double[] p = P[tour * 3 % P.length];
            Apparition a = new Apparition();
            a.x = p[0]; a.y = p[1]; a.c = p[2];
            a.genre = GENRES[tour % 6];
            a.duree = 12 + 3 * hasard.x();
            a.h = hasard.x();
            liste.add(a);
            tour++;
            attente = 5.5 + 2.5 * hasard.x();
        }
        void vider() { liste.clear(); }
    }

    /** Le muezzin : il paraît, lance l'appel (sans aucun son), tourne la tête à droite puis à gauche, et s'efface. Après l'appel, tous prient. */
    static final class Muezzin {
        static final double APPEL = 40;
        double la = 0, tete = 3.5;                     // de 0 à 1 : il est là ; où il regarde (la case de l'image)
        boolean present = false;
        private double attente = 3, t = 0;
        private int appels = 0;

        boolean venir() { if (present) return false; present = true; t = 0; return true; }
        void avancer(double dt, DecorTawaf tawaf) {
            if (!present) { if (tawaf.mode == DecorTawaf.TAWAF && (attente -= dt) <= 0) { attente = 14; venir(); } }
            else {
                t += dt;
                if (t - dt < APPEL - 6 && t >= APPEL - 6 && appels++ % 2 == 0) tawaf.prier();      // un appel sur deux, on voit toute la prière
                if (t > APPEL && tawaf.mode != DecorTawaf.RANGS) present = false;
            }
            la = borne(la + (present ? dt / 3.2 : -dt / 4));
            double d = doux(15, 17, t) * (1 - doux(21, 23, t)), g = doux(24, 26, t) * (1 - doux(30, 32, t));
            tete = 3.5 - 3.4 * d + 3.4 * g;            // « hayya 'ala s-salâh » à droite, « hayya 'ala l-falâh » à gauche
        }
    }
}
