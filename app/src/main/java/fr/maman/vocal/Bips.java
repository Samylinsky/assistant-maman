package fr.maman.vocal;

/** Appli de test : 3 fois « bip bip », doux, en 2 secondes. C'est tout ce qu'on entend 10 minutes avant la prière. */
class Bips {

    static final int TAUX = 44100, DUREE_MS = 2200;
    /** Un tiers de la force maximale : on l'entend dans la pièce, sans réveiller la maison. */
    static final double FORCE = 0.32;

    /** Commence par un petit silence : certains téléphones coupent le tout début d'un son. */
    static short[] son() {
        short[] s = new short[TAUX * DUREE_MS / 1000];
        int bip = TAUX * 120 / 1000, bord = TAUX * 20 / 1000;               // un bip : 0,12 seconde, qui monte et descend doucement
        for (int k = 0; k < 6; k++) {
            int debut = TAUX / 100 * (20 + k / 2 * 70 + k % 2 * 22);        // « bip bip » … « bip bip » … « bip bip »
            for (int i = 0; i < bip; i++) {
                double x = Math.min(1, Math.min(i, bip - 1 - i) / (double) bord), doux = x * x * (3 - 2 * x);
                s[debut + i] = (short) (32767 * FORCE * doux * Math.sin(2 * Math.PI * 880 * i / TAUX));
            }
        }
        return s;
    }
}
