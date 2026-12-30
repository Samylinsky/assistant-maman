package fr.maman.vocal;

/**
 * Ouvrir Nour avec le doigt (demande de son fils, 30 décembre 2026) : un doigt posé sans bouger, une ou deux secondes.
 * Un toucher court, deux petits touchers, une paume, la main qui tient le téléphone : rien ne s'ouvre.
 * Aucune dépendance à Android : testé automatiquement.
 */
final class Appui {
    /** En dp (160 dp = 2,5 cm) : de combien le doigt peut trembler, et la bande du bord où c'est la main qui tient le téléphone. En millimètres : la largeur d'une paume. */
    static final float BOUGE = 48, BORD = 20, PAUME = 30;
    /** Quand le dernier doigt se lève. AVANT : quelque chose est en cours, ce toucher fait comme d'habitude. COURT : pas assez longtemps. RIEN : il n'y a rien à faire. */
    static final int AVANT = 0, COURT = 1, RIEN = 2;

    interface Ecran {
        /** Seulement la page de Nour : ni discussion, ni appel, ni rappel, ni télé, ni Coran. */
        boolean rienEnCours();
        void dans(Runnable r, long ms);
        void annuler(Runnable r);
        void ouvrir();
    }

    private final Ecran ecran;
    private final Runnable tenu = this::assez;
    private int doigt = -1;                                    // celui qui compte : un seul à la fois ; -1 : aucun
    private float x0, y0;
    private boolean repos = false;                             // rien n'était en cours quand le premier doigt s'est posé
    private boolean ouverte = false;                           // Nour s'est ouverte sous ce doigt : le lever ne doit rien faire

    Appui(Ecran e) { ecran = e; }

    /** Le premier doigt se pose. Faux : quelque chose est en cours, les touchers font comme d'habitude. */
    boolean premier(int id, float x, float y, float mm, float largeur, float densite, long ms) {
        annule();
        repos = ecran.rienEnCours();
        pose(id, x, y, mm, largeur, densite, ms);
        return repos;
    }

    /** Un doigt de plus : une main tient le téléphone, l'autre appuie. Le temps commence quand le doigt qui compte se pose. */
    void pose(int id, float x, float y, float mm, float largeur, float densite, long ms) {
        if (!repos || ouverte || doigt >= 0 || mm > PAUME || x < BORD * densite || x > largeur - BORD * densite) return;
        doigt = id;
        x0 = x;
        y0 = y;
        ecran.dans(tenu, ms);
    }

    /** Le doigt qui compte ne compte plus s'il glisse, ou si c'est toute la main qui se pose. */
    void bouge(int id, float x, float y, float mm, float densite) {
        if (doigt >= 0 && id == doigt && (mm > PAUME || Math.max(Math.abs(x - x0), Math.abs(y - y0)) > BOUGE * densite)) lacher();
    }

    void leve(int id) { if (id == doigt) lacher(); }

    /** Le dernier doigt se lève. Si ce qui était en cours s'est arrêté tout seul sous le doigt, ce toucher n'ouvre pas Nour non plus. */
    int fini() {
        final int quoi = repos || ouverte ? (doigt >= 0 ? COURT : RIEN) : ecran.rienEnCours() ? RIEN : AVANT;
        annule();
        return quoi;
    }

    /** Android a repris le geste, ou il sert à autre chose (les notifications). */
    void annule() { lacher(); repos = ouverte = false; }

    boolean ouverte() { return ouverte; }

    private void lacher() { doigt = -1; ecran.annuler(tenu); }

    private void assez() {
        if (doigt < 0) return;
        doigt = -1;
        if (!ecran.rienEnCours()) return;                      // un appel ou un rappel vient d'arriver : il passe avant
        ouverte = true;
        ecran.ouvrir();
    }
}
