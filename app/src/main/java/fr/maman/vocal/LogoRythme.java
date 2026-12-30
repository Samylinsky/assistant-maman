package fr.maman.vocal;

/**
 * Le logo ne doit jamais ralentir le téléphone : on mesure le temps de chaque image.
 * Il commence par une petite image et monte en finesse tant que c'est facile. Si un jour c'est trop long, il s'allège tout de suite :
 * d'abord une image moins fine, puis deux fois moins d'images, et à la fin le logo sans mouvement.
 * Aucune dépendance à Android : testé automatiquement.
 */
final class LogoRythme {
    /** Petit côté de l'image dessinée, en points. */
    static final int[] FINESSES = {1440, 1080, 810, 600, 450, 340};
    /** Temps permis pour une image, en millisecondes : il en reste toujours pour le reste du téléphone. */
    static final float PERMIS = 10f, PERMIS_LENT = 20f;
    private static final int DERNIER = FINESSES.length - 1;
    private static final int PREPARATION = 2;          // les premières images d'une nouvelle taille sont plus longues : elles ne comptent pas
    private static final long REPOS_MS = 3 * 60_000L;  // après un arrêt, on réessaie au plus tôt 3 minutes plus tard
    private static final int ESSAIS_MAX = 3;

    private int premier = 0;                           // le plus fin utile sur cet écran
    private int niveau = DERNIER, passer = PREPARATION, images = 0, bons = 0, montees = 0, trop = 0, arrets = 0;
    private float somme = 0f, moyenne = 0f;
    private boolean chauffe = true, lent = false, arrete = false;
    private long arreteA = 0, monteeA = 0;

    synchronized int finesse() { return FINESSES[niveau]; }
    /** Il a trouvé sa finesse : on peut le montrer. */
    synchronized boolean pret() { return !chauffe; }
    synchronized boolean lent() { return lent; }
    synchronized boolean arrete() { return arrete; }
    synchronized float moyenne() { return moyenne; }
    /** La carte graphique est à l'aise : l'image va bientôt devenir plus fine. */
    synchronized boolean aise() { return !lent && plusFin(moyenne); }
    private boolean plusFin(float m) { return niveau > premier && m * carre(FINESSES[niveau - 1] / (float) FINESSES[niveau]) < PERMIS * 0.7f; }

    /** Petit côté de l'écran : inutile de dessiner plus fin que lui. */
    synchronized void ecran(int cote) {
        premier = 0;
        while (premier < DERNIER && FINESSES[premier + 1] >= cote) premier++;
        niveau = Math.max(niveau, premier);
    }

    /** Une nouvelle surface : ses premières images sont plus longues, on ne les compte pas. */
    synchronized void surfaceNeuve() { passer = PREPARATION; images = 0; somme = 0f; }

    /** Pas de carte graphique : jamais d'animation sur ce téléphone. */
    synchronized void jamais() { arrete = true; arrets = ESSAIS_MAX; }

    /** Le logo est arrêté : peut-on réessayer maintenant ? (le téléphone était peut-être seulement occupé) */
    synchronized boolean reessayer(long maintenantMs) {
        if (!arrete) return true;
        if (arrets >= ESSAIS_MAX || maintenantMs - arreteA < REPOS_MS) return false;
        repartir();
        return true;
    }

    /** Le fils l'a rallumé dans le menu : on oublie les arrêts d'avant. */
    synchronized void recommencer() { arrets = montees = 0; lent = false; repartir(); }

    private void repartir() {
        arrete = false;
        chauffe = true;
        trop = 0;
        niveau = DERNIER;
        surfaceNeuve();
    }

    /** Une image vient d'être dessinée en ms millisecondes. Vrai si la finesse a changé. */
    synchronized boolean image(float ms, long maintenantMs) {
        if (arrete) return false;
        if (passer > 0 && ms < 400f) { passer--; return false; }
        passer = 0;
        images++;
        somme += ms;
        if (images < (chauffe ? 3 : 20) && somme < 200f) return false;
        float m = somme / images;
        moyenne = m;
        images = 0;
        somme = 0f;
        int avant = niveau;
        if (chauffe && m < PERMIS * 0.55f && niveau > premier) niveau--;       // facile : un cran plus fin
        else if (chauffe && m > PERMIS && niveau < DERNIER) { niveau++; chauffe = false; }
        else { chauffe = false; juger(m, maintenantMs); }
        if (niveau == avant) return false;
        surfaceNeuve();
        return true;
    }

    private void juger(float m, long maintenantMs) {
        if (m > (lent ? PERMIS_LENT : PERMIS)) {
            bons = 0;
            if (niveau < DERNIER) {
                float voulu = FINESSES[niveau] * (float) Math.sqrt(PERMIS / m);
                do niveau++; while (niveau < DERNIER && FINESSES[niveau] > voulu);
            } else if (!lent && m <= PERMIS_LENT) {
                lent = true;
            } else if (++trop >= 2 || m > 3 * PERMIS_LENT) {
                arrete = true;
                arreteA = maintenantMs;
                arrets = m > 3 * PERMIS_LENT ? ESSAIS_MAX : arrets + 1;        // beaucoup trop lent : ce téléphone ne peut pas, on n'insiste pas
            }
            return;
        }
        trop = 0;
        boolean large = lent ? m < PERMIS * 0.6f : plusFin(m);
        bons = large ? bons + 1 : 0;
        if (maintenantMs - monteeA > 10 * 60_000L) montees = 0;        // un mauvais moment est vite oublié : l'image redevient fine
        if (bons >= 15 && montees < 4) {               // au moins 5 secondes très à l'aise : on remonte d'un cran
            bons = 0;
            montees++;
            monteeA = maintenantMs;
            if (lent) lent = false; else niveau--;
        }
    }

    private static float carre(float x) { return x * x; }
}
