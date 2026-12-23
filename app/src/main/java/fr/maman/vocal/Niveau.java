package fr.maman.vocal;

import java.util.Arrays;

/**
 * La force de la voix de l'assistante, au moment exact où on l'entend : le logo animé la suit syllabe par syllabe.
 * Aucune dépendance à Android : testé automatiquement.
 */
final class Niveau {
    private static final int PAS = 100;                 // une mesure par centième de seconde
    private static final int CASES = 2048;              // 20 secondes gardées, plus que la phrase enregistrée la plus longue

    /** Donne la position de lecture du haut-parleur, en échantillons depuis le dernier vidage. */
    interface Tete { long position(); }

    private static final float[] force = new float[CASES];
    private static final long[] numero = new long[CASES];
    private static Tete tete;                           // le haut-parleur qui parle en ce moment
    private static int parCase = 240;
    private static long cases;
    private static double somme;
    private static int dansCase;
    private static float crete = 2500f;

    private Niveau() { }

    static synchronized void ouvrir(int taux, Tete t) { tete = t; parCase = Math.max(1, taux / PAS); zero(); }
    static synchronized void fermer(Tete t) { if (tete == t) { tete = null; zero(); } }

    /** Le haut-parleur a été vidé : la position repart de zéro. */
    static synchronized void vider(Tete t) { if (tete == t) zero(); }

    private static void zero() { cases = 0; somme = 0; dansCase = 0; Arrays.fill(numero, -1); }

    /** Un morceau de son (16 bits, mono) qui part vers le haut-parleur. */
    static synchronized void ecrire(Tete t, byte[] pcm, int debut, int longueur) {
        if (tete != t) return;                          // un autre haut-parleur a pris la suite
        for (int i = debut; i + 1 < debut + longueur; i += 2) {
            int v = (short) ((pcm[i] & 0xff) | (pcm[i + 1] << 8));
            somme += (double) v * v;
            if (++dansCase < parCase) continue;
            float rms = (float) Math.sqrt(somme / parCase);
            if (rms > 90) crete = Math.max(2500f, Math.max(rms, crete * 0.9985f));       // une voix douce anime le logo autant qu'une voix forte
            int c = (int) (cases % CASES);
            force[c] = rms < 90 ? 0f : (float) Math.min(1.0, Math.pow(rms / crete, 0.65));
            numero[c] = cases++;
            somme = 0;
            dansCase = 0;
        }
    }

    /** La voix qu'on entend maintenant, de 0 à 1. */
    static synchronized float maintenant() {
        if (tete == null) return 0f;
        long k = Math.max(0, tete.position()) / parCase;
        int c = (int) (k % CASES);
        return numero[c] == k ? force[c] : 0f;
    }
}
