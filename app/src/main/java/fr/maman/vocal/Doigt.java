package fr.maman.vocal;

/**
 * Ce que le doigt a voulu faire devant une vidéo : un toucher, ou un glissement (même tout petit, même de travers).
 * Avant, il fallait glisser de plus d'un centimètre : un petit coup de pouce comptait comme un toucher, et la vidéo s'arrêtait.
 * Aucune dépendance à Android : testé automatiquement.
 */
final class Doigt {
    private Doigt() { }

    static final int TOUCHER = 0, HAUT = 1, BAS = -1, RIEN = 2;

    /** dx, dy : le plus loin où le doigt est allé, en dp (160 dp = 2,5 cm) ; ms : combien de temps il est resté posé. */
    static int juger(float dx, float dy, long ms) {
        float ax = Math.abs(dx), ay = Math.abs(dy), loin = Math.max(ax, ay);
        boolean coup = loin >= 22 && loin / Math.max(1, ms) >= 0.2f;      // un petit coup de pouce rapide, comme on fait sur TikTok
        if (!coup && loin < 48) return TOUCHER;                          // un doigt qui tremble ou qui roule un peu reste un toucher
        if (ay < 0.55f * ax) return RIEN;                                // de côté : ni l'un ni l'autre
        return dy < 0 ? HAUT : BAS;
    }

    /** Ouvrir Nour demande un vrai appui : le doigt reste un dixième de seconde (un toucher normal), ou deux petits touchers de suite. Une main qui frôle l'écran ne compte pas.
     *  avant : depuis combien de temps date le petit toucher d'avant (négatif : aucun). */
    static final int EXPRES_MS = 120, DEUXIEME_MS = 1500;
    static boolean expres(long ms, long avant) { return ms >= EXPRES_MS || avant >= 0 && avant < DEUXIEME_MS; }

    /** Un doigt posé tout au bord de l'écran et qui n'a pas bougé : c'est la main qui tient le téléphone. */
    static boolean auBord(float x, float largeur, float densite) { return x < 9 * densite || x > largeur - 9 * densite; }
}
