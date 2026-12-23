package fr.maman.vocal;

/**
 * Le logo ne doit jamais ralentir le téléphone : on mesure le temps de chaque image, et on allège tout de suite si c'est trop long.
 * D'abord une image moins fine, puis deux fois moins d'images, et à la fin le logo sans mouvement.
 * Aucune dépendance à Android : testé automatiquement.
 */
final class LogoRythme {
    /** Petit côté de l'image dessinée, en points. */
    static final int[] FINESSES = {1440, 1080, 810, 600, 450, 340};
    /** Temps permis pour une image, en millisecondes : il en reste toujours pour le reste du téléphone. */
    static final float PERMIS = 10f, PERMIS_LENT = 20f;
    private static final int PREPARATION = 3;          // les premières images préparent la carte graphique : elles ne comptent pas
    private static final long REPOS_MS = 3 * 60_000L;  // après un arrêt, on réessaie au plus tôt 3 minutes plus tard
    private static final int ESSAIS_MAX = 3;

    private int premier = 0;                           // le plus fin utile sur cet écran
    private int niveau = 0, passer = PREPARATION, images = 0, bons = 0, montees = 0, trop = 0, arrets = 0;
    private float somme = 0f, moyenne = 0f;
    private boolean lent = false, arrete = false;
    private long arreteA = 0;

    synchronized int finesse() { return FINESSES[niveau]; }
    synchronized boolean lent() { return lent; }
    synchronized boolean arrete() { return arrete; }
    synchronized float moyenne() { return moyenne; }

    /** Petit côté de l'écran : inutile de dessiner plus fin que lui. */
    synchronized void ecran(int cote) {
        premier = 0;
        while (premier < FINESSES.length - 1 && FINESSES[premier + 1] >= cote) premier++;
        niveau = Math.max(niveau, premier);
    }

    /** Une nouvelle surface : ses premières images sont plus longues, on ne les compte pas. */
    synchronized void surfaceNeuve() { passer = PREPARATION; images = 0; somme = 0f; }

    /** Le logo est arrêté : peut-on réessayer maintenant ? (le téléphone était peut-être seulement occupé) */
    synchronized boolean reessayer(long maintenantMs) {
        if (!arrete) return true;
        if (arrets >= ESSAIS_MAX || maintenantMs - arreteA < REPOS_MS) return false;
        arrete = false;
        trop = 0;
        surfaceNeuve();
        return true;
    }

    /** Une image vient d'être dessinée en ms millisecondes. Vrai si la finesse a changé. */
    synchronized boolean image(float ms, long maintenantMs) {
        if (passer > 0 && ms < 400f) { passer--; return false; }
        passer = 0;
        images++;
        somme += ms;
        if (images < 20 && somme < 200f) return false;
        float m = somme / images;
        moyenne = m;
        images = 0;
        somme = 0f;

        int avant = niveau, dernier = FINESSES.length - 1;
        if (m > (lent ? PERMIS_LENT : PERMIS)) {
            bons = 0;
            if (niveau < dernier) {
                float voulu = FINESSES[niveau] * (float) Math.sqrt(PERMIS / m);
                do niveau++; while (niveau < dernier && FINESSES[niveau] > voulu);
            } else if (!lent && m <= PERMIS_LENT) {
                lent = true;
            } else if (++trop >= 2 || m > 3 * PERMIS_LENT) {       // beaucoup trop lent : on n'insiste pas
                arrete = true;
                arrets++;
                arreteA = maintenantMs;
            }
        } else {
            trop = 0;
            boolean large = lent ? m < PERMIS * 0.6f : niveau > premier && m * carre(FINESSES[Math.max(0, niveau - 1)] / (float) FINESSES[niveau]) < PERMIS * 0.7f;
            bons = large ? bons + 1 : 0;
            if (bons >= 15 && montees < 4) {           // au moins 5 secondes très à l'aise : on remonte d'un cran
                bons = 0;
                montees++;
                if (lent) lent = false; else niveau--;
            }
        }
        if (niveau == avant) return false;
        surfaceNeuve();
        return true;
    }

    private static float carre(float x) { return x * x; }
}
