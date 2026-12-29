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

    /** Casque, écouteurs, voiture, appareil auditif (types d'AudioDeviceInfo). L'enceinte Bluetooth de musique (8) ne prend pas les appels. */
    static boolean accessoire(int type) {
        switch (type) {
            case 3: case 4: case 7: case 22: case 23: case 26: return true;      // casque avec micro, casque, Bluetooth d'appel, USB, appareil auditif, Bluetooth LE
            default: return false;
        }
    }
}
