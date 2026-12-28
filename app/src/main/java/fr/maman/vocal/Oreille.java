package fr.maman.vocal;

import java.util.Arrays;

/**
 * L'oreille du téléphone : elle sait, sans Google, si quelqu'un vient de parler, et elle garde ce qui a été dit.
 * Depuis fin novembre 2026, Google rate souvent les mots courts (« TikTok ») : il ne répond rien du tout. Grâce à elle,
 * l'application s'en rend compte et lui renvoie le mot, sans que Hajja ait à répéter.
 * Aucune dépendance à Android : testée automatiquement.
 */
final class Oreille {
    static final int TAUX = 16000;
    private static final int TRAME = 640;                       // 20 ms, en octets
    private static final int GARDE = TAUX * 2 * 12;             // les 12 dernières secondes
    /** Moins de 140 ms de voix : un bruit (un doigt sur l'écran, une porte). Plus de 8 secondes : ce n'est pas un ordre. */
    static final int MOT_MIN = 7, MOT_MAX_MS = 8000;
    private static final int SILENCE = 30;                      // 600 ms sans voix : elle a fini
    private static final int AVANT = 12;                        // on garde aussi les 240 ms d'avant, pour ne pas couper le début du mot

    static final int RIEN = 0, COMMENCE = 1, FINI = 2, BRUIT = 3;

    private final byte[] anneau = new byte[GARDE];
    private long ecrit = 0;                                     // octets reçus depuis le début
    private final byte[] reste = new byte[TRAME];
    private int nReste = 0;
    private double fond = 60, avantX = 0, avantY = 0;           // le bruit de la pièce ; filtre qui enlève les grondements
    private final double[] forces = new double[90];             // les 1,8 dernières secondes : le plus calme de ces instants, c'est le bruit de la pièce
    private int nForces = 0;
    private int suite = 0, calme = 0, voisees = 0;
    private boolean parle = false, commence = false;
    private double somme = 0, sommeCalme = 0;                   // la force pendant le mot, et après lui
    private int comptees = 0;
    private static final short EFFACE = 1;                      // ce que laisse sansBip : presque zéro, mais reconnaissable
    private long debut = 0, fin = 0;                            // du dernier mot, en octets

    boolean parle() { return parle; }
    /** Depuis combien de temps elle se tait, au milieu de sa phrase. */
    synchronized int calmeMs() { return parle ? calme * 20 : 0; }
    /** Combien de temps ont duré le dernier mot, et la voix dedans. */
    int dureeMs() { return (int) ((fin - debut) / 32); }
    int voixMs() { return voisees * 20; }

    /** Un morceau du micro (16 kHz, 16 bits). Rend ce qui vient de se passer ; FINI : un vrai mot est complet, il est dans dernier(). */
    synchronized int ajouter(byte[] b, int n) {
        int quoi = RIEN;
        for (int i = 0; i < n; ) {
            int k = Math.min(TRAME - nReste, n - i);
            System.arraycopy(b, i, reste, nReste, k);
            nReste += k;
            i += k;
            if (nReste < TRAME) break;
            nReste = 0;
            int q = trame(reste);
            if (q != RIEN) quoi = q;
        }
        return quoi;
    }

    private int trame(byte[] t) {
        int p = (int) (ecrit % GARDE);
        System.arraycopy(t, 0, anneau, p, TRAME);
        ecrit += TRAME;
        double s = 0;
        for (int i = 0; i < TRAME; i += 2) {
            double x = (short) ((t[i] & 0xff) | (t[i + 1] << 8)), y = x - avantX + 0.95 * avantY;       // sans les sons très graves (vent, vibreur)
            avantX = x;
            avantY = y;
            s += y * y;
        }
        double force = Math.sqrt(s / (TRAME / 2));
        // Un bip effacé n'est pas du silence, et avant son premier son le micro n'est pas encore vraiment ouvert. Tout le reste compte, même un silence parfait :
        // beaucoup de téléphones nettoient le bruit, et une pièce calme y donne presque zéro.
        int effaces = 0;
        boolean rien = true;
        for (int i = 0; i < TRAME; i += 2) { int v = (short) ((t[i] & 0xff) | (t[i + 1] << 8)); if (v == EFFACE) effaces++; if (v != 0) rien = false; }
        if (!rien) commence = true;
        if (commence && effaces < TRAME / 4) forces[nForces++ % forces.length] = force;
        int m = Math.min(nForces, forces.length);
        double bas = Double.MAX_VALUE;                          // le plus calme, mesuré sur 60 ms pour ne pas tomber sur un trou
        for (int i = 0; i + 2 < m; i++) bas = Math.min(bas, Math.max(forces[i], Math.max(forces[i + 1], forces[i + 2])));
        fond = m < 15 ? Math.min(60, Math.max(12, bas)) : Math.max(12, Math.min(1500, bas));      // elle peut parler dès que le micro s'ouvre : on n'a pas encore entendu la pièce
        double seuil = Math.max(180, fond * 2.6);
        boolean voix = force > (parle ? seuil * 0.65 : seuil);
        if (!parle) {
            suite = voix ? suite + 1 : 0;
            if (suite < 3) return RIEN;
            parle = true;
            voisees = suite;
            calme = 0;
            somme = sommeCalme = 0;
            comptees = 0;
            debut = Math.max(0, ecrit - (long) (suite + AVANT) * TRAME);
            return COMMENCE;
        }
        if (voix) { voisees++; calme = 0; sommeCalme = 0; somme += force; comptees++; } else { calme++; sommeCalme += force; }
        if (calme < SILENCE && (ecrit - debut) / 32 < MOT_MAX_MS + 1500) return RIEN;
        parle = false;
        suite = 0;
        fin = ecrit - (long) Math.max(0, calme - 10) * TRAME;             // avec 200 ms de silence derrière
        return voisees < MOT_MIN || continu() || dureeMs() > MOT_MAX_MS ? BRUIT : FINI;
    }

    /** Un ventilateur, un moteur : après le « mot », le même bruit continue. Après une voix, c'est calme. */
    private boolean continu() { return comptees > 0 && calme > 5 && sommeCalme / calme > 0.6 * somme / comptees; }

    /** Le dernier mot entendu, en entier. */
    synchronized byte[] dernier() { return morceau(debut, fin); }
    /** Tout ce qui a été dit depuis ce moment (rendu par ici()), au plus 12 secondes. */
    synchronized byte[] depuis(long a) { return morceau(a, ecrit); }
    synchronized long ici() { return ecrit; }
    synchronized long debut() { return debut; }

    private byte[] morceau(long a, long z) {
        a = Math.max(a, Math.max(0, ecrit - GARDE));
        a -= a % 2;
        if (z <= a) return new byte[0];
        byte[] r = new byte[(int) (z - a)];
        for (int i = 0; i < r.length; ) {
            int p = (int) ((a + i) % GARDE), k = Math.min(r.length - i, GARDE - p);
            System.arraycopy(anneau, p, r, i, k);
            i += k;
        }
        return r;
    }

    // ------------------------------------------------------------------ le petit « bip » ne doit pas être pris pour une voix, et ne doit pas effacer la voix
    /** Pendant le bip : on efface seulement les instants où le micro n'entend que lui. Avant, on effaçait presque une demi-seconde, et le début du mot avec. */
    static void sansBip(byte[] b, int n) { sansBip(b, n, Sons.PARLE); }
    static void sansBip(byte[] b, int n, double[] note) {
        for (int i = 0; i + TRAME <= n; i += TRAME) if (part(b, i, TRAME, note) > 0.5) for (int k = i; k < i + TRAME; k += 2) { b[k] = (byte) EFFACE; b[k + 1] = 0; }
    }

    /** Quelle part du son est faite de ces notes (et de leur octave) : 1 = seulement elles, 0 = autre chose. */
    static double part(byte[] b, int o, int n, double[] notes) {
        int m = n / 2;
        double tout = 0, elles = 0;
        for (int i = 0; i < m; i++) { double x = (short) ((b[o + 2 * i] & 0xff) | (b[o + 2 * i + 1] << 8)); tout += x * x; }
        if (tout < 400.0 * m) return 0;                         // presque rien : on laisse
        for (double f : notes) for (int k = 1; k <= 2; k++) {
            double c = 2 * Math.cos(2 * Math.PI * f * k / TAUX), s1 = 0, s2 = 0;
            for (int i = 0; i < m; i++) { double x = (short) ((b[o + 2 * i] & 0xff) | (b[o + 2 * i + 1] << 8)), s0 = x + c * s1 - s2; s2 = s1; s1 = s0; }
            elles += (s1 * s1 + s2 * s2 - c * s1 * s2) * 2 / m;
        }
        return Math.min(1, elles / tout);
    }
}
