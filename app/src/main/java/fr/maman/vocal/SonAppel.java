package fr.maman.vocal;

/**
 * Pendant un appel, par où doit sortir le son : loin de l'oreille, le haut-parleur ; à l'oreille, l'écouteur.
 * Il faut que ça dure un peu : une main qui passe devant le capteur ne change rien. Aucune dépendance aux capteurs : testé automatiquement.
 */
final class SonAppel {
    private SonAppel() { }
    static final int ATTENDRE = -1, OREILLE = 0, HAUT_PARLEUR = 1;
    static final long PRES_MS = 700, LOIN_MS = 700;

    static int voulu(boolean proche, long procheMs, long loinMs) {
        if (proche) return procheMs >= PRES_MS ? OREILLE : ATTENDRE;
        return loinMs >= LOIN_MS ? HAUT_PARLEUR : ATTENDRE;
    }

    /** Sur l'écran d'appel de Samsung, le bouton du haut-parleur s'appelle « HP » : « Désactivé, HP, Touche ». t : sans accents ni majuscules. */
    static boolean hp(String t) { return t.length() < 60 && java.util.Arrays.asList(t.split("[^a-z0-9]+")).contains("hp"); }
    /** Ce que le bouton dit de lui-même : allumé, éteint, ou null s'il ne dit rien. */
    static Boolean etatBouton(String t) {
        final java.util.List<String> m = java.util.Arrays.asList(t.split("[^a-z0-9]+"));
        if (m.contains("desactive") || m.contains("off")) return false;
        if (m.contains("active") || m.contains("on")) return true;
        return null;
    }

    /** Casque, écouteurs, voiture, appareil auditif (types d'AudioDeviceInfo). L'enceinte Bluetooth de musique (8) ne prend pas les appels. */
    static boolean accessoire(int type) {
        switch (type) {
            case 3: case 4: case 7: case 22: case 23: case 26: return true;      // casque avec micro, casque, Bluetooth d'appel, USB, appareil auditif, Bluetooth LE
            default: return false;
        }
    }
}
