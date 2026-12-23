package fr.maman.vocal;

/**
 * La force de la voix de l'assistante, au moment exact où on l'entend : le logo animé la suit syllabe par syllabe.
 * Aucune dépendance à Android : testé automatiquement.
 */
final class Niveau {
    private static final int PAS = 100;                 // une mesure par centième de seconde
    private static final int CASES = 1024;              // 10 secondes gardées, bien plus que la réserve du haut-parleur

    /** Donne la position de lecture du haut-parleur, en échantillons depuis le dernier vidage. */
    interface Tete { long position(); }

    private static final float[] force = new float[CASES];
    private static final long[] numero = new long[CASES];
    private static Tete tete;
    private static int parCase = 240;
    private static long ecrits;
    private static double somme;
    private static int dansCase;
    private static float crete = 2500f;

    private Niveau() { }

    static synchronized void ouvrir(int taux, Tete t) { tete = t; parCase = Math.max(1, taux / PAS); vider(); }
    static synchronized void fermer(Tete t) { if (tete == t) { tete = null; vider(); } }

    /** Le haut-parleur a été vidé : la position repart de zéro. */
    static synchronized void vider() { ecrits = 0; somme = 0; dansCase = 0; java.util.Arrays.fill(numero, -1); }

    /** Un morceau de son (16 bits, mono) qui part vers le haut-parleur. */
    static synchronized void ecrire(byte[] pcm, int debut, int longueur) {
        for (int i = debut; i + 1 < debut + longueur; i += 2) {
            int v = (short) ((pcm[i] & 0xff) | (pcm[i + 1] << 8));
            somme += (double) v * v;
            if (++dansCase < parCase) continue;
            float rms = (float) Math.sqrt(somme / parCase);
            crete = Math.max(2500f, Math.max(rms, crete * 0.9985f));       // une voix douce anime le logo autant qu'une voix forte
            long k = ecrits / parCase;
            force[(int) (k % CASES)] = rms < 90 ? 0f : (float) Math.min(1.0, Math.pow(rms / crete, 0.65));
            numero[(int) (k % CASES)] = k;
            ecrits += parCase;
            somme = 0;
            dansCase = 0;
        }
    }

    /** La voix qu'on entend maintenant, de 0 à 1. */
    static synchronized float maintenant() {
        if (tete == null) return 0f;
        long k = tete.position() / parCase;
        int c = (int) (Math.max(0, k) % CASES);
        return numero[c] == k ? force[c] : 0f;
    }
}
