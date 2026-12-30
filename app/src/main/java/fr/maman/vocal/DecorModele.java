package fr.maman.vocal;

import java.util.Locale;

/**
 * Les cinq décors de « Nour vivante » : La Mecque, la mer et le ciel, chacun à son heure (demande de son fils, 30 décembre 2026).
 * Seulement des nombres, les mêmes que dans la page « Nour vivante ». Aucune dépendance à Android : testé automatiquement.
 */
final class DecorModele {
    /** Le réglage du menu : 0 le décor suit l'heure, 1 à 5 toujours le même, 9 l'ancien décor (la mosquée sur la mer). */
    static final int SELON_HEURE = 0, ANCIEN = 9;
    /** Ce qui passe de temps en temps. */
    static final int BALEINE = 0, MAMAN = 1, DAUPHINS = 2, TORTUES = 3, RAIES = 4, COLOMBES = 5, LANTERNES = 6, VOILIER = 7, ETOILES = 8;

    final int n;                                       // de 1 à 5 : aussi le numéro de ses images
    final String nom, sous;
    final int de, a;                                   // de quelle heure à quelle heure ; -1 : jamais tout seul
    String[] images = {};                              // ses animaux et ses plantes
    int[] surprises = {};
    double D, H, F, rot;                               // l'appareil photo : distance de la Kaaba (en mètres), hauteur, focale ; la Kaaba tournée
    double plaqueL, plaqueH, plaqueY, toit, avant0, avant1, sol0, sol1, mer;       // l'image de La Mecque, le haut de la Kaaba, où la place se perd dans la brume, le marbre, le début de la mer
    int cote;                                          // le muezzin : 0 à gauche, 1 à droite
    double[] balcon, homme;                            // x, y, largeur, hauteur
    double[] palmier;                                  // seulement dans le jardin : x, y, demi-largeur, demi-hauteur
    float[] O, T, V, BC, BL, blanc, froid, chaud, loin, teinteK, or, email;
    double rayons, voiles;
    int kiosque;                                       // le petit minaret : 0 à gauche, 1 à droite, -1 aucun
    double maqamX, maqamY;                             // le Maqam Ibrahim, tourné avec la Kaaba

    /** La Kaaba (en mètres) et le Hijr, le petit mur arrondi. */
    static final double KX = 12.86, KY = 11.03, HIJR_DX = 8.33, HIJR_R = 8.45, HIJR_KX = 0.93, HIJR_KY = 0.66;

    private DecorModele(int n, String nom, String sous, int de, int a) { this.n = n; this.nom = nom; this.sous = sous; this.de = de; this.a = a; }

    private DecorModele vie(int[] surprises, String... images) { this.surprises = surprises; this.images = images; return this; }
    private DecorModele vue(double D, double H, double F, double degres) {
        this.D = D; this.H = H; this.F = F; rot = degres * Math.PI / 180;
        double x = -KX / 2 + 5.2, y = -KY / 2 - 12.2;
        maqamX = x * Math.cos(rot) - y * Math.sin(rot);
        maqamY = x * Math.sin(rot) + y * Math.cos(rot);
        return this;
    }
    private DecorModele lieu(double l, double h, double y, double toit, double av0, double av1, double s0, double s1, double mer) {
        plaqueL = l; plaqueH = h; plaqueY = y; this.toit = toit; avant0 = av0; avant1 = av1; sol0 = s0; sol1 = s1; this.mer = mer;
        return this;
    }
    private DecorModele muezzin(int cote, double[] balcon, double[] homme) { this.cote = cote; this.balcon = balcon; this.homme = homme; return this; }
    private DecorModele ciel(float[] O, float[] T, float[] V, float[] BC, float[] BL, double rayons, double voiles) {
        this.O = O; this.T = T; this.V = V; this.BC = BC; this.BL = BL; this.rayons = rayons; this.voiles = voiles;
        return this;
    }
    private DecorModele gens(float[] froid, float[] chaud, float[] loin, float[] blanc) { this.froid = froid; this.chaud = chaud; this.loin = loin; this.blanc = blanc; return this; }
    private DecorModele or(int kiosque, float[] teinteK, float[] or, float[] email) { this.kiosque = kiosque; this.teinteK = teinteK; this.or = or; this.email = email; return this; }

    private static float[] c(double r, double v, double b) { return new float[]{(float) r, (float) v, (float) b}; }
    private static double[] d(double... x) { return x; }

    static final DecorModele[] TOUS = {
            new DecorModele(1, "Nuit d'or", "la baleine et son petit", 17, 20)
                    .vie(new int[]{BALEINE, MAMAN, VOILIER, ETOILES, COLOMBES, MAMAN}, "baleine")
                    .vue(95, 21, 1.12, -33).lieu(1.30, 0.66, 0.075, 0.083, 0.315, 0.385, 0.150, 0.185, 0.352)
                    .muezzin(0, d(-0.047, -0.04, 0.33, 0.48), d(0.023, 0.012, 0.19, 0.27))
                    .ciel(c(1, 0.72, 0.32), c(0.16, 0.86, 0.84), c(0.08, 0.72, 0.44), c(1, 0.74, 0.42), c(0.100, 0.245, 0.250), 1, 1)
                    .gens(c(0.62, 0.78, 0.84), c(1.16, 1, 0.80), c(0.62, 0.52, 0.38), c(1, 0.94, 0.84))
                    .or(1, c(1, 1, 1), c(1, 0.76, 0.40), c(0.010, 0.150, 0.165)),
            new DecorModele(2, "Pleine lune", "la lune et les dauphins", 20, 5)
                    .vie(new int[]{DAUPHINS, VOILIER, ETOILES, DAUPHINS, LANTERNES}, "dauphin", "lune")
                    .vue(88, 17.5, 1.12, -13).lieu(1.30, 0.68, 0.055, 0.0455, 0.300, 0.365, 0.130, 0.160, 0.330)
                    .muezzin(0, d(-0.047, -0.207, 0.33, 0.572), d(0.023, -0.155, 0.19, 0.27))
                    .ciel(c(0.80, 0.88, 1), c(0.20, 0.62, 0.95), c(0.20, 0.78, 0.78), c(0.62, 0.74, 0.92), c(0.075, 0.140, 0.235), 0.35, 0.8)
                    .gens(c(0.58, 0.74, 0.98), c(0.98, 1, 1.06), c(0.24, 0.32, 0.44), c(0.86, 0.93, 1))
                    .or(1, c(0.62, 0.74, 0.98), c(0.94, 0.84, 0.62), c(0.016, 0.060, 0.190)),
            new DecorModele(3, "Aube de Fajr", "les colombes et les tortues", 5, 9)
                    .vie(new int[]{COLOMBES, TORTUES, MAMAN, VOILIER, COLOMBES}, "tortue", "baleine")
                    .vue(100, 33, 1.12, -41).lieu(1.30, 0.74, 0.235, 0.206, 0.500, 0.565, 0.270, 0.300, 0.540)
                    .muezzin(1, d(0.715, -0.067, 0.33, 0.622), d(0.785, -0.015, 0.19, 0.27))
                    .ciel(c(1, 0.66, 0.44), c(0.42, 0.74, 0.86), c(0.86, 0.56, 0.66), c(1, 0.74, 0.60), c(0.420, 0.320, 0.400), 0.75, 0.5)
                    .gens(c(0.80, 0.78, 0.98), c(1.14, 0.98, 0.92), c(0.70, 0.52, 0.50), c(1.04, 0.94, 0.92))
                    .or(0, c(1.05, 0.90, 0.92), c(1, 0.74, 0.50), c(0.150, 0.060, 0.130)),
            new DecorModele(4, "Jardin turquoise", "les palmiers et les raies", 9, 17)
                    .vie(new int[]{RAIES, COLOMBES, DAUPHINS, VOILIER}, "raie", "dauphin", "palmier")
                    .vue(94, 24, 1.12, 55).lieu(1.30, 0.68, 0.115, 0.1197, 0.338, 0.390, 0.190, 0.225, 0.410)
                    .muezzin(1, d(0.715, -0.04, 0.33, 0.48), d(0.785, 0.012, 0.19, 0.27))
                    .ciel(c(1, 0.88, 0.52), c(0.16, 0.92, 0.88), c(0.24, 0.90, 0.60), c(0.92, 0.98, 0.84), c(0.300, 0.620, 0.600), 0.7, 0.6)
                    .gens(c(0.78, 0.98, 0.98), c(1.12, 1.06, 0.92), c(0.52, 0.66, 0.58), c(1.04, 1.05, 1.02))
                    .or(-1, c(1, 1, 1), c(1, 0.84, 0.46), c(0.008, 0.200, 0.200)),
            new DecorModele(5, "Nuit du Destin", "les lanternes et la lumière", -1, -1)
                    .vie(new int[]{LANTERNES, ETOILES, RAIES, LANTERNES, MAMAN}, "raie", "baleine")
                    .vue(86, 50, 0.80, -33).lieu(1.30, 0.80, 0.385, 0.314, 0.650, 0.715, 0.390, 0.430, 0.690)
                    .muezzin(0, d(-0.045, 0.06, 0.33, 0.592), d(0.025, 0.112, 0.19, 0.27))
                    .ciel(c(1, 0.86, 0.50), c(0.12, 0.86, 0.58), c(0.10, 0.78, 0.42), c(0.70, 0.90, 0.62), c(0.045, 0.190, 0.140), 0.45, 0.9)
                    .gens(c(0.60, 0.90, 0.78), c(1.02, 1.06, 0.92), c(0.24, 0.38, 0.30), c(0.92, 1, 0.92))
                    .or(-1, c(1, 1, 1), c(1, 0.82, 0.44), c(0.006, 0.140, 0.085)),
    };
    static { TOUS[3].palmier = new double[]{0.095, 0.092, 0.243, 0.373}; }

    boolean a(String image) { for (String i : images) if (i.equals(image)) return true; return false; }

    /** Le décor qui va avec l'heure : l'aube le matin, le jardin dans la journée, l'or au couchant, la lune la nuit. */
    static DecorModele selonHeure(int h) {
        for (DecorModele m : TOUS) if (m.de >= 0 && (m.de < m.a ? h >= m.de && h < m.a : h >= m.de || h < m.a)) return m;
        return TOUS[0];
    }
    /** reglage : celui du menu ; h : l'heure du téléphone, de 0 à 23. */
    static DecorModele choisir(int reglage, int h) { return reglage >= 1 && reglage <= TOUS.length ? TOUS[reglage - 1] : selonHeure(h); }

    /** Ses couleurs et ses mesures, écrites au début de ses dessins. */
    String entete() {
        return "#define MODELE " + n + "\n" + def("O", O) + def("T", T) + def("V", V) + def("BC", BC) + def("BL", BL)
                + def("PLAQUE", c(plaqueL, plaqueH, plaqueY)) + "#define TOIT " + x(toit) + "\n#define AVANT vec2(" + x(avant0) + ", " + x(avant1) + ")\n#define SOLH vec2(" + x(sol0) + ", " + x(sol1) + ")\n"
                + "#define RAYONS " + x(rayons) + "\n#define VOILES " + x(voiles) + "\n" + def("FROID", froid) + def("CHAUD", chaud) + def("LOIN", loin) + def("KIOSQUE", teinteK) + def("ORT", or);
    }
    private static String x(double v) { return String.format(Locale.ROOT, "%.4f", v); }
    private static String def(String nom, float[] c) { return "#define " + nom + " vec3(" + x(c[0]) + ", " + x(c[1]) + ", " + x(c[2]) + ")\n"; }
}
