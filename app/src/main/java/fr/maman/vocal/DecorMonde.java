package fr.maman.vocal;

import static fr.maman.vocal.Hasard.*;

/**
 * Tout ce qui vit dans un décor, et le chef d'orchestre : jamais deux grandes surprises au même endroit, jamais pendant que Nour parle,
 * et pendant la prière rien ne saute dans la mer. Aucune dépendance à Android : testé automatiquement.
 */
final class DecorMonde {
    DecorModele modele;
    final DecorLieux lieux = new DecorLieux();
    final DecorVie.Apparitions apparitions;
    final DecorArdoises ardoises;
    final DecorVie.Poissons poissons;
    final DecorVie.Voilier voilier;
    DecorTawaf tawaf;
    DecorVie.Eau eau;
    DecorVie.Muezzin muezzin;
    DecorVie.Colombes colombes;
    DecorVie.Lanternes lanternes;
    DecorVie.Nageurs nageurs;
    DecorVie.Sauteur[] sauteurs;

    private final Hasard hasard;
    private double attente;                            // avant la prochaine surprise
    private int[] sac = new int[0];
    private int reste = 0;

    DecorMonde(Hasard hasard) {
        this.hasard = hasard;
        apparitions = new DecorVie.Apparitions(hasard);
        ardoises = new DecorArdoises(hasard);
        poissons = new DecorVie.Poissons(hasard);
        voilier = new DecorVie.Voilier(hasard);
    }

    /** Un autre décor : tout ce qui vit dedans. */
    void habiter(DecorModele m) {
        modele = m;
        tawaf = new DecorTawaf(m, hasard);
        eau = new DecorVie.Eau(hasard);
        muezzin = new DecorVie.Muezzin();
        colombes = new DecorVie.Colombes(hasard);
        lanternes = new DecorVie.Lanternes(hasard);
        nageurs = new DecorVie.Nageurs(m.a("raie"), hasard);
        sauteurs = m.a("dauphin") ? new DecorVie.Sauteur[]{DecorVie.Sauteur.dauphin(hasard, 0), DecorVie.Sauteur.dauphin(hasard, 1), DecorVie.Sauteur.dauphin(hasard, 2)}
                : m.a("baleine") ? new DecorVie.Sauteur[]{DecorVie.Sauteur.baleine(hasard), DecorVie.Sauteur.petit(hasard)} : new DecorVie.Sauteur[0];
        attente = 11;
        sac = m.surprises.clone();
        reste = 0;
        apparitions.vider();
        ardoises.rentrer();
        if (m.n == 5) lanternes.lancer();
    }

    /** L'écran se rallume après une longue pause : les ardoises sont rentrées chez elles, et rien n'est resté en l'air. */
    void reveil() {
        ardoises.rentrer();
        apparitions.vider();
        for (DecorVie.Sauteur s : sauteurs) s.vivante = false;
        eau.nb = 0;
    }

    /** Quelque chose bouge vite : ça mérite un mouvement bien fluide. */
    boolean anime() {
        if (ardoises.bouge() || eau.nb > 0) return true;
        for (DecorVie.Sauteur s : sauteurs) if (s.vivante) return true;
        return false;
    }

    /** dt : secondes ; repos : depuis combien de secondes Nour ne parle pas ; calme : par-dessus une autre application ; appel : un appel est en cours, rien de nouveau ne commence. */
    void avancer(double dt, LogoScene scene, double repos, boolean calme, boolean appel) {
        dt = borne(dt, 0, 0.5);
        int pas = Math.max(1, (int) Math.ceil(dt / 0.1 - 1e-6));
        for (int i = 0; i < pas; i++) unPas(dt / pas, scene, repos, calme, appel);
    }

    private void unPas(double dt, LogoScene scene, double repos, boolean calme, boolean appel) {
        final DecorLieux L = lieux;
        final double t = scene.t;
        tawaf.avancer(dt);
        poissons.avancer(dt, t);
        muezzin.avancer(dt, tawaf);
        nageurs.avancer(dt, t);
        colombes.avancer(dt);
        lanternes.avancer(dt, L);
        voilier.avancer(dt);
        final boolean leve = scene.aube() >= 1, silence = repos > 2 && leve && !appel, message = scene.message >= 0;
        final boolean sages = appel || !calme && LogoScene.mots;       // rien ne doit être posé sur un Nom
        ardoises.centre = 0.45 * L.e;
        ardoises.efface += ((scene.message > 0.5 && scene.message < LogoScene.MESSAGE_S - 2 ? 1 : 0) - ardoises.efface) * (1 - Math.exp(-dt * 1.6));
        ardoises.avancer(dt, L.haut, silence && !message, calme, sages);
        apparitions.avancer(dt, message || ardoises.occupe() || !leve);
        for (DecorVie.Sauteur s : sauteurs) s.avancer(dt, L, eau);
        eau.avancer(dt);
        surprendre(dt, scene, silence && !message, calme);
    }

    private void surprendre(double dt, LogoScene scene, boolean libre, boolean calme) {
        if (!libre || (attente -= calme ? dt / 3 : dt) > 0) return;
        attente = 22 + 14 * hasard.x();
        int n = tirer();
        if (tawaf.calme() && saute(n)) {               // pendant la prière, rien ne saute : seulement ce qui passe doucement
            reste++;                                   // elle retourne dans le sac
            attente += 10;
            for (int x : modele.surprises) if (!saute(x)) { n = x; break; }
        }
        lancer(n, scene);
    }
    static boolean saute(int n) { return n == DecorModele.BALEINE || n == DecorModele.MAMAN || n == DecorModele.DAUPHINS || n == DecorModele.ETOILES; }

    /** Un sac de surprises : on les tire toutes avant de recommencer. */
    private int tirer() {
        if (reste == 0) {
            sac = modele.surprises.clone();
            for (int i = sac.length - 1; i > 0; i--) { int j = (int) Math.floor(hasard.x() * (i + 1)), x = sac[i]; sac[i] = sac[j]; sac[j] = x; }
            reste = sac.length;
        }
        return sac[--reste];
    }

    boolean lancer(int n, LogoScene scene) {
        final double s = hasard.x() < 0.5 ? 1 : -1;
        switch (n) {
            case DecorModele.BALEINE: return sauteurs[0].lancer(s, 0);
            case DecorModele.MAMAN: return sauteurs[0].lancer(s, 0) && sauteurs[1].lancer(s, 0.16);
            case DecorModele.DAUPHINS:
                for (DecorVie.Sauteur d : sauteurs) if (d.vivante) return false;
                for (int i = 0; i < sauteurs.length; i++) sauteurs[i].lancer(s, new double[]{0, 0.42, 0.95}[i]);
                return true;
            case DecorModele.TORTUES: case DecorModele.RAIES: return nageurs.lancer();
            case DecorModele.COLOMBES: return colombes.lancer();
            case DecorModele.LANTERNES: return lanternes.lancer();
            case DecorModele.VOILIER: return voilier.lancer();
            case DecorModele.ETOILES: scene.pluieEtoiles(9); return true;
            default: return false;
        }
    }
}
