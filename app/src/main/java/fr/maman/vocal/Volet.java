package fr.maman.vocal;

/**
 * Le doigt posé tout en haut de l'écran et qui descend : quelqu'un veut ses notifications, même si Nour est devant.
 * Un toucher simple tout en haut ne change rien : il compte comme ailleurs.
 * Aucune dépendance à Android : testé automatiquement.
 */
final class Volet {
    static final int RIEN = 0, OUVRIR = 1, PRIS = 2;
    /** Le haut de l'écran (la barre de l'heure), et de combien il faut descendre, en dp. */
    static final float HAUT = 34, DESCENDRE = 45;

    private float x0, y0;
    private boolean depuisLeHaut = false, ouvert = false;

    /** action : 0 posé, 1 levé, 2 bouge, 3 annulé (comme dans Android). OUVRIR : une seule fois ; PRIS : la suite de ce geste ne sert à rien d'autre. */
    int doigt(int action, float x, float y, float densite) {
        if (action == 0) {
            x0 = x;
            y0 = y;
            depuisLeHaut = y < HAUT * densite;
            ouvert = false;
            return RIEN;
        }
        if (ouvert) return PRIS;
        if (!depuisLeHaut || action != 2 && action != 1 && action != 3) return RIEN;
        float dy = y - y0, assez = action == 3 ? DESCENDRE / 3 : DESCENDRE;      // annulé : Android a pris le geste pour montrer sa barre
        if (dy < assez * densite || dy < 1.2f * Math.abs(x - x0)) return RIEN;
        ouvert = true;
        return OUVRIR;
    }
}
