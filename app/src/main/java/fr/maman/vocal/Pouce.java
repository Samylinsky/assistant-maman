package fr.maman.vocal;

/**
 * Le pouce devant la télé : suivre chaque doigt posé, et dire ce qu'il a voulu faire quand il se lève.
 * Un scroll lent compte autant qu'un rapide, et la main qui tient le téléphone ne le gêne pas.
 * Aucune dépendance à Android : testé automatiquement.
 */
final class Pouce {
    /** De combien le doigt doit bouger pour que ce ne soit plus un appui long, en dp. */
    static final float BOUGE = 24;

    private final java.util.Map<Integer, float[]> doigts = new java.util.HashMap<>();      // x, y, le plus loin en x et en y
    private final java.util.Map<Integer, Long> poses = new java.util.HashMap<>();
    private boolean glisse = false;                            // cette main a déjà fait défiler : le doigt qui reste ne compte plus comme un toucher

    void debut() { doigts.clear(); poses.clear(); glisse = false; }
    void pose(int id, float x, float y, long t) { doigts.put(id, new float[]{x, y, 0, 0}); poses.put(id, t); }
    boolean aGlisse() { return glisse; }

    /** Vrai : ce doigt a vraiment bougé. */
    boolean bouge(int id, float x, float y, float densite) {
        final float[] p = doigts.get(id);
        if (p == null) return false;
        if (Math.abs(x - p[0]) > Math.abs(p[2])) p[2] = x - p[0];
        if (Math.abs(y - p[1]) > Math.abs(p[3])) p[3] = y - p[1];
        return Math.max(Math.abs(p[2]), Math.abs(p[3])) > BOUGE * densite;
    }

    /** Doigt.HAUT, BAS, TOUCHER ou RIEN. quart : de combien de quarts de tour l'écran est tourné (0 à 3, comme dans Android). */
    int leve(int id, float x, float y, long t, float densite, int quart, float largeur) {
        bouge(id, x, y, densite);
        final float[] p = doigts.remove(id);
        final Long depuis = poses.remove(id);
        if (p == null || depuis == null) return Doigt.RIEN;
        final int quoi = tourne(p[2] / densite, p[3] / densite, t - depuis, quart);
        if (quoi == Doigt.TOUCHER) return glisse || Doigt.auBord(p[0], largeur, densite) ? Doigt.RIEN : Doigt.TOUCHER;
        glisse = true;
        return quoi;
    }

    /** L'écran peut être couché alors que le téléphone est tenu droit : « vers le haut » reste vers le haut du téléphone. De côté, on prend quand même le plus grand mouvement. */
    static int tourne(float dx, float dy, long ms, int quart) {
        final float y = quart == 1 ? dx : quart == 3 ? -dx : quart == 2 ? -dy : dy;
        final float x = quart == 1 || quart == 3 ? dy : dx;
        final int quoi = Doigt.juger(x, y, ms);
        if (quoi != Doigt.RIEN) return quoi;
        final float haut = Math.abs(dy) >= Math.abs(dx) ? -dy : quart == 3 ? dx : -dx;
        return haut > 0 ? Doigt.HAUT : Doigt.BAS;
    }
}
