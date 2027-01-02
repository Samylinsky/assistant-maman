package fr.maman.vocal;

/**
 * Quand les lettres d'or arrivent et repartent en paillettes, en bas de l'image complète (demande de son fils, 2 janvier 2027).
 * « نور », « Nour » et le prénom ; une fois sur quatre, la phrase à leur place. Aucune dépendance à Android : testé automatiquement.
 */
final class LettresOr {
    static final int NOM = 0, PHRASE = 1, TOUS_LES = 4;
    static final float ARRIVE = 3.2f, RESTE = 14f, PART = 3.0f, VIDE = 2.5f, FIN = 1.05f;      // FIN : même la dernière paillette est posée

    boolean la = false;                                // une image complète est montrée
    int quoi = NOM;
    float k = FIN, o = 0f;                             // arrivée, départ ; au début elles sont déjà là, comme sur l'image fixe
    private float reste = 5f;
    private int tours = 0;

    boolean bouge() { return la && (k > 0f && k < FIN || o > 0f && o < FIN); }
    boolean visible() { return k > 0f && o < FIN; }

    /** Pendant que Nour parle, rien de nouveau ne commence. Un appel : elles laissent vite la place au nom de la personne. */
    void avancer(float dt, boolean parle, boolean appel) {
        dt = Math.max(0f, Math.min(0.1f, dt));
        if (o > 0f || appel && k > 0f) {               // elles repartent
            o = Math.min(FIN, o + dt * FIN / (appel ? 0.5f : PART));
            if (o < FIN) return;
            k = o = 0f;
            reste = VIDE;
            tours++;
            quoi = tours % TOUS_LES == TOUS_LES - 1 ? PHRASE : NOM;
            return;
        }
        if (appel) { reste = VIDE; return; }
        if (k > 0f && k < FIN) {                       // elles arrivent
            k = Math.min(FIN, k + dt * FIN / ARRIVE);
            if (k >= FIN) reste = RESTE;
            return;
        }
        reste -= dt;
        if (reste > 0f || parle) return;
        if (k == 0f) k = 0.001f; else o = 0.001f;
    }
}
