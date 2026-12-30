package fr.maman.vocal;

import static fr.maman.vocal.Hasard.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Les ardoises d'or dans les deux coins du ciel et, à leur dos, les 99 noms d'Allah.
 * Les règles : un Nom est toujours droit, entier et à l'endroit ; une ardoise ne tombe jamais et ne touche jamais l'eau ;
 * rien n'est jamais posé sur un Nom : ni les mots du haut de l'écran, ni la croix, ni l'image d'un appel.
 * Les places sont en largeurs d'écran, du haut vers le bas. Aucune dépendance à Android : testé automatiquement.
 */
final class DecorArdoises {
    /** Demi-taille d'une ardoise chez elle ; l'écart entre deux ardoises ; jusqu'où vont les pointes de l'étoile ; les secondes de chaque Nom du chapelet. */
    static final double PETITE = 0.0285, GRILLE = 0.0759, POINTE = 1.27, PAR_NOM = 4.6;
    /** Sur un écran trop court (deux applications à la fois, tablette couchée), un Nom ne serait pas lisible : elles restent chez elles. */
    static final double HAUT_MIN = 0.21;
    static final int NOMS = 99, CHAMPS = 10, SOMMETS = 6;
    static final int NOM = 0, VAGUE = 1, TABLEAU = 2, CHAPELET = 3, ARCHE = 4, ROSACE = 5, MUR = 6;
    private static final int[] SUITE = {NOM, VAGUE, NOM, TABLEAU, NOM, CHAPELET, NOM, ARCHE, NOM, ROSACE, NOM, MUR};
    private static final int[] COEUR = {0, 92, 5, 47, 1, 30, 42, 93, 2, 38};       // au centre de l'arche et de la rosace

    static final class Ardoise {
        int s, nom;                                    // le coin : 0 à gauche, 1 à droite, 2 cachée dans la galaxie
        double hx, hy, d, ec, h, h2;                   // chez elle ; son rang depuis le coin ; détachée de la mosaïque ; deux nombres au hasard
        double x, y, z = 1, rx, ry, rz, pres = 1, luit, ordre;
        double sage = 0;                               // de 0 à 1 : elle reste du côté de l'étoile
    }
    /** La place d'une ardoise dans un tableau. */
    private static final class Place {
        Ardoise a;
        double x, y, z, delai = -1, an, top;
        int k, sens, i;
    }
    private static final class Acte {
        int genre, debut, total;
        double t = 0, haut, aller = 1.9, ecart = 0.055, garde = 9, retour = 1.9, fin, t0, b;
        boolean tourne = false, muet = false, croix = false;
        double[] ovale = null;
        final List<Place> places = new ArrayList<>();
        final List<Ardoise> grands = new ArrayList<>();
    }
    /** Un Nom en grand, avec sa lumière derrière. */
    static final class Grand { double x, y, z, o; int nom; }
    /** Ce qui s'écrit sous le Nom : la prononciation et le sens. nom2 : l'autre Nom de la paire, ou -1. */
    static final class Texte { int nom, nom2; double o = 0, y, w, h; boolean seul, court; }

    final Ardoise[] L = new Ardoise[NOMS];
    final int chez;                                    // combien ont leur place dans les coins ; les autres sortent de la galaxie
    final Grand[] grands = {new Grand(), new Grand()};
    int nbGrands = 0;
    final Texte texte = new Texte();
    boolean ecrit = false;
    final float[] table = new float[NOMS * SOMMETS * CHAMPS];
    /** Le milieu du halo ; de 0 à 1 : elles s'effacent (pendant « Maman je t'aime »), et la grande étoile baisse (un Nom s'écrit sur elle). */
    double centre, efface = 0, tait = 0;

    private final Hasard hasard;
    private Acte acte = null;
    private double t = 0, repos = 6;
    private int tour = 0, nom = 0, suite = 1, coeur = 0;
    private final Integer[] ordre = new Integer[NOMS];

    DecorArdoises(Hasard hasard) {
        this.hasard = hasard;
        // chez elles : une mosaïque dans chaque coin, qui se défait en s'éloignant
        List<double[]> P = new ArrayList<>();
        for (int l = 0; l < 6; l++) for (int c = 0; c < 6; c++) {
            double d = Math.hypot(c + 0.3, (l + 0.3) * 0.86) + 1.5 * hasard.x();
            if (d < 4.6) P.add(new double[]{c, l, d});
        }
        int n = 0;
        for (int s = 0; s < 2; s++) for (double[] p : P) {
            Ardoise a = new Ardoise();
            double x = (p[0] + 0.5) * GRILLE - 0.0222;
            a.s = s;
            a.hx = s == 1 ? 1 - x : x;
            a.hy = (p[1] + 0.5) * GRILLE - 0.0167;
            a.d = p[2];
            a.ec = doux(1.8, 4.2, p[2]);
            a.h = hasard.x();
            a.h2 = hasard.x();
            L[n++] = a;
        }
        chez = n;
        while (n < NOMS) {
            Ardoise a = new Ardoise();
            a.s = 2;
            a.hx = 0.504 + 0.03 * (hasard.x() - 0.5);
            a.hy = 0.118;
            a.d = 9;
            a.h = hasard.x();
            a.h2 = hasard.x();
            a.pres = 0;
            L[n++] = a;
        }
        for (int i = 0; i < NOMS; i++) { L[i].nom = (i * 7 + 1) % NOMS; ordre[i] = i; }
    }

    private int prochain() { int n = suite; suite = (suite + 1) % NOMS; return n; }        // pour les tableaux
    private int grand() { int n = nom; nom = (nom + 1) % NOMS; return n; }                 // en grand : un par un, dans l'ordre
    private int central() { return COEUR[coeur++ % COEUR.length]; }

    /** Un tableau est en cours. */
    boolean occupe() { return acte != null; }
    /** Elles volent, ou elles tournent autour du halo : ça mérite un mouvement bien fluide. */
    boolean bouge() { Acte A = acte; return A != null && (A.tourne || A.genre == VAGUE || A.t < A.fin - A.garde || A.t > A.fin); }
    /** Le tableau s'arrête : elles rentrent chez elles, en douceur. */
    void finir() { Acte A = acte; if (A != null) A.fin = Math.min(A.fin, Math.max(A.t, 0.1)); }

    /** La croix (en haut à droite, par-dessus une autre application) : ces tableaux passeraient dessous. */
    private static boolean sousLaCroix(int genre) { return genre == VAGUE || genre == TABLEAU || genre == ROSACE || genre == MUR; }
    static final double CROIX_X = 0.908, CROIX_Y = 0.180;
    /** Après une longue pause : tout le monde est rentré. */
    void rentrer() { acte = null; repos = 5; nbGrands = 0; ecrit = false; }

    /** Les n premières à partir : les plus détachées d'abord, puis celles de la galaxie. Avec la croix, celles du coin droit restent chez elles. */
    private List<Ardoise> prendre(int n) {
        Ardoise[] A = Arrays.copyOf(L, chez);
        Arrays.sort(A, (a, b) -> Double.compare(b.d + b.h * 0.6, a.d + a.h * 0.6));
        List<Ardoise> r = new ArrayList<>(Arrays.asList(A));
        if (acte.croix) r.removeIf(a -> a.s == 1);
        r.addAll(Arrays.asList(L).subList(chez, NOMS));
        return new ArrayList<>(r.subList(0, n));
    }
    private Place poser(Acte A, Ardoise a, double x, double y, double z) {
        Place p = new Place();
        p.a = a;
        p.x = x;
        p.y = y;
        p.z = z / PETITE;
        p.k = A.places.size();
        p.sens = hasard.x() < 0.5 ? 1 : -1;
        A.places.add(p);
        return p;
    }

    /** Un tableau commence. haut : la place libre au-dessus du halo (en largeurs d'écran). */
    boolean jouer(int genre, double haut) { return jouer(genre, haut, false); }
    private boolean jouer(int genre, double haut, boolean croix) {
        if (acte != null) return false;
        if (croix && sousLaCroix(genre)) genre = genre == VAGUE ? NOM : ARCHE;
        Acte A = acte = new Acte();
        A.genre = genre;
        A.haut = haut;
        A.croix = croix;
        if (genre == VAGUE) {
            A.garde = 7;
            A.aller = A.ecart = 0;
            for (int i = 0; i < chez; i++) {
                Ardoise a = L[i];
                a.nom = prochain();
                poser(A, a, a.hx, a.hy, PETITE).delai = (a.hx > 0.5 ? 1 - a.hx : a.hx) * 3.2 + a.hy * 3.0 + (a.s == 1 ? 0.5 : 0);
            }
        }
        if (genre == NOM) {                            // un Nom en grand, ou les deux Noms d'une paire
            List<Ardoise> S = prendre(8);
            for (int i = S.size() - 1; i > 0; i--) java.util.Collections.swap(S, i, (int) Math.floor(hasard.x() * (i + 1)));
            int n = grand();
            Ardoise a = S.remove(S.size() - 1);
            A.aller = 2.6;
            a.nom = n;
            A.grands.add(a);
            if (NomsAllah.paire(n)) {
                Ardoise b = null;
                for (Ardoise q : S) if (b == null && (q.hx > 0.5) != (a.hx > 0.5)) b = q;
                if (b == null) b = S.get(0);
                double z = Math.min(croix ? 0.098 : 0.108, haut * 0.225), y = z * POINTE + 0.007;
                b.nom = grand();
                A.grands.add(b);
                A.garde = 11;
                poser(A, a, croix ? 0.705 : 0.745, y, z);              // de droite à gauche, comme l'arabe
                poser(A, b, 0.255, y, z).delai = 0.4;
            } else {
                double z = Math.min(0.135, haut * 0.278);
                A.garde = 8.5;
                poser(A, a, 0.5, z * POINTE + 0.007, z);
            }
        }
        if (genre == TABLEAU) {
            int col = 5, lig = haut > 0.42 ? 3 : 2;
            double c = Math.min(0.96 / col, (haut - 0.02) / lig);
            List<Ardoise> S = prendre(col * lig);
            A.garde = 11;
            A.ecart = 0.13;
            for (int i = 0; i < S.size(); i++) {
                S.get(i).nom = prochain();
                poser(A, S.get(i), 0.5 + ((col - 1) / 2.0 - i % col) * c, 0.012 + c * (i / col + 0.5) + (haut - 0.02 - c * lig) / 2, c * 0.41);
            }
        }
        if (genre == CHAPELET) {                       // trente-trois ardoises tournent autour du halo ; celle du haut s'écrit en grand
            List<Ardoise> S = prendre(33);
            A.total = 11;
            A.debut = suite;
            suite = (suite + 11) % NOMS;
            A.ecart = 0.05;
            A.tourne = true;
            A.t0 = 32 * 0.05 + 1.9 + 0.9;
            A.garde = (A.total - 0.62) * PAR_NOM + 0.8;
            for (int i = 0; i < 33; i++) {
                S.get(i).nom = (A.debut + (i > 16 ? i - 33 : i) + NOMS) % NOMS;
                poser(A, S.get(i), 0, 0, 0.0305).i = i;
            }
        }
        if (genre == ARCHE) {                          // une arche de mosquée, un Nom au centre : les ardoises montent à pas égaux le long de l'arc
            final int N = 19;
            double H = haut * 0.93, w = 0.31;
            double[][] C = new double[401][];
            double[] D = new double[401];
            C[0] = new double[]{0.5 + w, H * 0.985};
            for (int i = 1; i <= 400; i++) {
                double u = 1 - i / 200.0, q = Math.abs(u);
                C[i] = new double[]{0.5 + Math.signum(u) * w * (q > 0.60 ? 1 : Math.pow(Math.sin(q / 0.60 * Math.PI / 2), 0.94)), H * (q > 0.60 ? 0.52 + (q - 0.60) / 0.40 * 0.465 : 0.52 - 0.44 * Math.pow(1 - q / 0.60, 0.74)) + 0.006};
                D[i] = D[i - 1] + Math.hypot(C[i][0] - C[i - 1][0], C[i][1] - C[i - 1][1]);
            }
            List<Ardoise> S = prendre(N + 1);
            Ardoise g = S.remove(0);
            double pas = D[400] / (N - 1), z = Math.min(0.031, pas / 2 / POINTE);
            A.garde = 11;
            A.ecart = 0.07;
            g.nom = central();
            A.grands.add(g);
            poser(A, g, 0.5, haut * 0.475, Math.min(0.098, haut * 0.205)).delai = 1.6;
            for (int i = 0; i < N; i++) {
                int j = 0;
                while (j < 400 && D[j] < pas * i - 1e-6) j++;
                S.get(i).nom = prochain();
                poser(A, S.get(i), C[j][0], C[j][1], z);
            }
        }
        if (genre == ROSACE) {                         // une couronne ovale qui tourne doucement autour d'un Nom
            List<Ardoise> S = prendre(25);
            Ardoise g = S.remove(0);
            double l = haut * 0.418;
            double[] D = A.ovale = new double[241];
            A.garde = 14;
            A.ecart = 0.05;
            A.b = l;
            g.nom = central();
            A.grands.add(g);
            A.muet = haut < 0.42;
            poser(A, g, 0.5, haut * (A.muet ? 0.52 : 0.39), A.muet ? haut * 0.20 : 0.080).delai = 1.2;
            for (int i = 1; i <= 240; i++) { double q = TAU * (i - 0.5) / 240; D[i] = D[i - 1] + Math.hypot(0.405 * Math.sin(q), l * Math.cos(q)) * TAU / 240; }
            for (int i = 0; i < 24; i++) {
                S.get(i).nom = prochain();
                Place p = poser(A, S.get(i), 0, 0, 0.0300);
                p.an = i / 24.0;
                p.i = 1;                               // sur l'ovale
            }
        }
        if (genre == MUR) {                            // les 99 Noms, tous ensemble
            int col = 11;
            for (int q = 12; q < 26; q++) if (taille(q, haut) > taille(col, haut) + 1e-6) col = q;
            int lig = (int) Math.ceil(NOMS / (double) col);
            double c = taille(col, haut);
            A.garde = 16;
            A.ecart = 0.028;
            A.aller = 2.2;
            for (int i = 0; i < NOMS; i++) {
                int l = i / col, n = l == lig - 1 ? NOMS - l * col : col;
                L[i].nom = i;
                poser(A, L[i], 0.5 + ((n - 1) / 2.0 - i % col) * c, 0.006 + c * (l + 0.5) + (haut - 0.01 - c * lig) / 2, c * 0.405);
            }
        }
        double f = 0;
        for (Place p : A.places) { if (p.delai < 0) p.delai = p.k * A.ecart; f = Math.max(f, p.delai + A.aller); }
        A.fin = f + 0.9 + A.garde;
        return true;
    }
    private static double taille(int q, double haut) { return Math.min(0.985 / q, (haut - 0.01) / Math.ceil(NOMS / (double) q)); }

    private static double arc(double a, double b, double c, double k) { double v = 1 - k; return v * v * a + 2 * v * k * c + k * k * b; }
    private static double plus(double v) { double w = (v % TAU + TAU) % TAU; return w > Math.PI ? w - TAU : w; }

    /**
     * haut : la place libre au-dessus du halo ; libre : rien d'autre ne se passe, un nouveau tableau peut commencer ;
     * calme : par-dessus une autre application, avec sa croix : elles se reposent plus longtemps ;
     * sages : quelque chose est écrit ou posé par-dessus le ciel (les mots du haut, un appel) : elles rentrent, et ne montrent que l'étoile.
     */
    void avancer(double dt, double haut, boolean libre, boolean calme, boolean sages) {
        t += dt;
        if (acte != null && (sages || calme && sousLaCroix(acte.genre))) finir();
        if (acte == null && libre && !sages && haut >= HAUT_MIN && (repos -= calme ? dt / 3 : dt) <= 0) jouer(SUITE[tour++ % SUITE.length], haut, calme);
        final double vite = 1 - Math.exp(-dt * 4);
        // chez elles : elles respirent, et de temps en temps une vague les fait tourner sur elles-mêmes
        for (Ardoise a : L) {
            a.sage += ((sages || calme && Math.hypot(a.hx - CROIX_X, a.hy - CROIX_Y) < 0.112 ? 1 : 0) - a.sage) * vite;
            double e = a.ec, f = ((t * 0.045 - a.d * 0.055 + a.h * 0.06 + a.s * 0.41) % 1 + 1) % 1, r = (0.5 * doux(0, 0.10, f) + 0.5 * doux(0.20, 0.30, f)) * TAU * (1 - a.sage);
            a.x = a.hx + e * 0.0076 * Math.sin(t * 0.5 + a.h * 40);
            a.y = a.hy + e * 0.0076 * Math.cos(t * 0.43 + a.h2 * 23);
            a.z = 1 - 0.18 * e * a.h2;
            a.rz = e * (0.5 * Math.sin(t * 0.21 + a.h * 19) + 0.7 * (a.h2 - 0.5)) * (1 - doux(0.02, 0.22, r / TAU) * (1 - doux(0.78, 0.98, r / TAU)));
            a.ry = a.h2 < 0.5 ? r : 0;
            a.rx = a.h2 < 0.5 ? 0 : r;
            a.luit = 0;
            a.pres = a.s == 2 ? 0 : 1;
            a.ordre = 0;
        }
        nbGrands = 0;
        ecrit = false;
        final Acte A = acte;
        tait += ((A != null && A.tourne && A.t > 1 && A.t < A.fin + 0.5 ? 1 : 0) - tait) * (1 - Math.exp(-dt * 1.3));
        if (A == null) return;
        A.t += dt;
        final double part = A.fin;                     // l'heure du retour
        double loin = (A.genre == VAGUE ? 0 : 0.72) * doux(0.2, 2.2, A.t) * (1 - doux(0, 2, A.t - part)), s = 0, tete = 0;
        for (Ardoise a : L) if (a.s < 2) a.pres = 1 - loin;
        int vives = 0;
        if (A.tourne) { double x = Math.min(A.t, part + 0.2) - A.t0; s = x <= 0 ? 0 : (x - 0.8 * (1 - Math.exp(-x / 0.8))) / PAR_NOM; }
        for (Place p : A.places) {
            final Ardoise a = p.a;
            double x = A.t - p.delai, re = doux(0, 1, (A.t - part - 1.0 - p.k * A.ecart * 0.45) / A.retour), k = (A.aller > 0 ? doux(0, 1, x / A.aller) : 1) * (1 - re);
            double X = p.x, Y = p.y, Z = p.z, cache = 0;
            if (A.tourne) {
                long j = p.i + 33 * Math.round((s - p.i) / 33);
                double an = TAU * (p.i - s) / 33;
                p.top = Math.pow(Math.max(0, Math.cos(an)), 90);
                X = 0.5 + 0.465 * Math.sin(an);
                Y = centre - 0.465 * Math.cos(an);
                Z *= 1 + 0.18 * p.top;
                cache = doux(15.5, 16.3, Math.abs(s - j));
                a.nom = (int) (((A.debut + j) % NOMS + NOMS) % NOMS);      // tout en bas, elle se retourne et prend un autre Nom
            }
            if (A.ovale != null && p.i == 1) {         // à pas égaux sur l'ovale
                double[] O = A.ovale;
                double l = ((p.an + 0.0105 * A.t) % 1) * O[240];
                int i = 0, j = 240;
                while (j - i > 1) { int m = (i + j) >> 1; if (O[m] <= l) i = m; else j = m; }
                double an = TAU * (i + (l - O[i]) / (O[i + 1] - O[i])) / 240;
                X = 0.5 + 0.405 * Math.cos(an);
                Y = A.haut * 0.5 + 0.006 + A.b * Math.sin(an);
            }
            // l'aller : une grande courbe ; une ardoise part toujours de face
            double vx = (a.hx + X) / 2 + (a.hx < 0.5 ? 0.10 : -0.10) * p.sens, vy = Math.min(a.hy, Y) - 0.02 + 0.10 * (p.k % 3) / 3, flot = k >= 1 && !A.tourne ? 1 : 0;
            if (A.genre != VAGUE) {
                a.x = arc(a.x, X, vx, k) + flot * 0.0016 * Math.sin(t * 0.9 + p.k * 1.7);
                a.y = arc(a.y, Y, vy, k) + flot * 0.0022 * Math.sin(t * 1.1 + p.k);
                a.z = entre(a.z, Z, k) * (1 + 0.10 * Math.sin(Math.PI * k));
            }
            a.pres = a.s == 2 ? doux(0.02, 0.35, k) : 1;
            // le retournement : le Nom paraît, puis l'étoile revient avant le départ
            double ouvre = doux(0, 1.15, x - A.aller - 0.15), ferme = doux(0, 1.0, A.t - part + 0.15 - p.k * A.ecart * 0.25), o = ouvre * (1 - ferme) * (1 - cache);
            double pose = A.genre == VAGUE ? doux(-0.8, 0, x) * (1 - doux(0.6, 1.6, A.t - part)) : doux(0, 0.22, k);
            a.rx = plus(a.rx) * (1 - pose);
            a.ry = plus(a.ry) * (1 - pose) + (A.genre == VAGUE || A.croix ? 0 : p.sens * TAU * Math.max(0, (k - 0.22) / 0.78)) + Math.PI * o * p.sens;
            a.rz *= 1 - pose;
            boolean central = A.grands.contains(a);
            if (k >= 1 || A.genre == VAGUE) a.ry += 0.10 * Math.sin(t * 0.8 + p.k * 0.9) * o * (central ? 0.6 : 1);
            a.luit = o * (central ? 1 : A.tourne ? 0.25 + 0.75 * p.top : 0.35 + 0.35 * Math.pow(Math.max(0, Math.sin(t * 0.9 - p.k * 0.45)), 6));
            a.ordre = 1 + a.z * k;
            if (central && nbGrands < 2) {
                Grand g = grands[nbGrands++];
                g.x = a.x;
                g.y = a.y;
                g.z = a.z * PETITE;
                g.o = o;
                g.nom = a.nom;
            }
            if (A.tourne && p.top > 0.6) tete = Math.max(tete, o);
            if (re < 1) vives++;
        }
        // ce qui s'écrit : la prononciation et le sens
        texte.court = A.haut < 0.40;
        texte.seul = false;
        if (nbGrands > 0 && !A.muet) {
            Grand g = grands[0], g2 = grands[1];
            boolean deux = nbGrands > 1;
            ecrit = true;
            texte.nom = g.nom;
            texte.nom2 = deux ? g2.nom : -1;
            texte.o = doux(0.55, 1, deux ? Math.min(g.o, g2.o) : g.o);
            texte.y = g.y + g.z * POINTE + (deux ? 0.083 : A.genre == NOM ? 0.070 : 0.053);
            texte.w = deux ? 0.48 : A.genre == NOM ? 0.35 : 0.27;
        }
        if (A.tourne && A.t > A.t0 - 0.9) {            // le chapelet : le Nom du haut s'écrit en grand au milieu du ciel
            long j = Math.round(s);
            ecrit = true;
            texte.nom = (int) ((A.debut + j) % NOMS);
            texte.nom2 = -1;
            texte.o = doux(0.5, 0.37, Math.abs(s - j)) * doux(0.6, 1, tete);
            texte.y = A.haut * 0.56;
            texte.w = 0.33;
            texte.h = Math.min(0.165, A.haut * 0.36);
            texte.seul = true;
        }
        if (A.t > part + 1.0 + (A.places.size() - 1) * A.ecart * 0.45 + A.retour + 0.1 || vives == 0) { acte = null; repos = A.genre == NOM ? 3.5 : 6; }
    }

    private static final double[][] COINS = {{-1, -1}, {1, -1}, {-1, 1}, {-1, 1}, {1, -1}, {1, 1}};

    /** Chaque ardoise en relief : six sommets de dix nombres (x, y ; place sur l'ardoise ; face, Nom, éclat, présence ; taille, lumière). Rend le nombre de sommets. */
    int points() {
        // les grandes devant : presque toujours déjà rangées
        for (int i = 1; i < NOMS; i++) {
            Integer q = ordre[i];
            int j = i - 1;
            while (j >= 0 && (L[ordre[j]].ordre > L[q].ordre || L[ordre[j]].ordre == L[q].ordre && ordre[j] > q)) { ordre[j + 1] = ordre[j]; j--; }
            ordre[j + 1] = q;
        }
        int n = 0;
        for (Integer q : ordre) {
            Ardoise a = L[q];
            double pres = a.pres * (1 - 0.86 * efface);
            if (pres <= 0.003) continue;
            double cx = Math.cos(a.rx), sx = Math.sin(a.rx), cy = Math.cos(a.ry), sy = Math.sin(a.ry), cz = Math.cos(a.rz), sz = Math.sin(a.rz), T = a.z * PETITE;
            double nz = cx * cy, mince = Math.max(Math.abs(nz), 0.05) / Math.max(Math.abs(nz), 1e-3), eclat = Math.sin(a.ry * 0.5 + a.rx * 0.5) + 0.35 * Math.sin(t * 0.4 + a.h * 9) - 0.3 * (a.x - 0.5);
            int retX = cy < 0 ? -1 : 1, retY = cx < 0 ? -1 : 1;
            for (double[] c : COINS) {
                double u = c[0] * POINTE, v = c[1] * POINTE, X = u * cy * (Math.abs(cy) < 0.05 ? mince : 1), Z = -u * sy, Y2 = v * cx * (Math.abs(cx) < 0.05 ? mince : 1) - Z * sx, Z2 = v * sx + Z * cx;
                double p = 1 / (1 - Z2 * T * 1.1), x = (X * cz - Y2 * sz) * p, y = (X * sz + Y2 * cz) * p;
                table[n] = (float) (a.x + x * T);
                table[n + 1] = (float) (a.y + y * T);
                table[n + 2] = (float) (u * retX);
                table[n + 3] = (float) (v * retY);
                table[n + 4] = nz < 0 ? 1 : 0;
                table[n + 5] = a.nom;
                table[n + 6] = (float) eclat;
                table[n + 7] = (float) pres;
                table[n + 8] = (float) T;
                table[n + 9] = (float) a.luit;
                n += CHAMPS;
            }
        }
        return n / CHAMPS;
    }
}
