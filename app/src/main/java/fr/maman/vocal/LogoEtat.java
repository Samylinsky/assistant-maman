package fr.maman.vocal;

/**
 * Ce que fait le logo à chaque instant : repos, écoute, parole, et le passage doux de l'un à l'autre.
 * Aucune dépendance à Android : testé automatiquement.
 */
final class LogoEtat {
    /** Silence avant de dire « elle a fini » : les petites pauses entre les mots ne cassent pas le prénom. */
    static final float PAUSE_S = 2f;
    /** Les angles repartent de zéro après un nombre entier de tours : ça ne se voit pas, et les nombres restent précis. */
    static final float TOUR_ANGLE = (float) (2 * Math.PI), TOUR_PHASE = (float) (20 * Math.PI), TOUR_COURANT = (float) (16 * Math.PI);

    float t, angle, phase, courant;                    // temps, anneau, onde, particules
    float halo;                                        // comme l'anneau, mais sans repartir de zéro à chaque tour : les rubans du halo ne font pas des tours entiers
    float voix, moyenne, ecoute, parole, fusion;       // de 0 à 1 ; moyenne : la voix de la phrase, sans les à-coups des syllabes
    final float[] syllabes = {9f, 9f, 9f, 9f};         // âge des 4 dernières, en secondes
    final byte[] histoire = new byte[64];              // la voix des 1,3 dernières secondes
    private float depuisVoix = 9f, reste, repos = 0f;

    boolean parle() { return depuisVoix < PAUSE_S; }
    /** Il se passe quelque chose, ou il vient de se passer quelque chose. */
    boolean vif() { return parle() || parole > 0f || fusion > 0f || ecoute > 0.05f; }
    /** Depuis combien de secondes il ne se passe rien. */
    float repos() { return repos; }

    /** Le temps qui passe. Si le téléphone a pris du retard, le logo le rattrape : il reste calé sur la voix. */
    void avancer(float dt, float niveau, boolean attentif) {
        float d = Math.max(0f, Math.min(0.5f, dt));
        int pas = Math.max(1, (int) Math.ceil(d / 0.034f));
        for (int i = 0; i < pas; i++) unPas(d / pas, niveau, attentif);
    }

    private void unPas(float dt, float niveau, boolean attentif) {
        depuisVoix = niveau > 0.12f ? 0f : Math.min(9f, depuisVoix + dt);
        boolean parle = parle();
        t += dt;
        repos = vif() ? 0f : repos + dt;
        voix += (niveau - voix) * part(niveau > voix ? 0.42f : 0.16f, dt);
        if (voix < 0.0005f) voix = 0f;
        moyenne += (niveau - moyenne) * part(0.045f, dt);
        if (moyenne < 0.0005f) moyenne = 0f;
        for (int i = 0; i < 4; i++) syllabes[i] = Math.min(9f, syllabes[i] + dt);
        if (niveau > moyenne * 1.3f + 0.1f && syllabes[0] > 0.13f) {
            System.arraycopy(syllabes, 0, syllabes, 1, 3);
            syllabes[0] = 0f;
        }
        ecoute += ((attentif && !parle ? 1f : 0f) - ecoute) * part(0.07f, dt);
        if (ecoute < 0.0005f) ecoute = 0f;
        parole = vers(parole, parle, dt / 0.55f, dt / 1.1f);
        fusion = vers(fusion, parle, dt / 0.9f, dt / 1.2f);
        float tourne = dt * (0.1f + 0.08f * ecoute + 0.22f * parole + 0.35f * voix);
        angle += tourne;
        halo += tourne;
        phase += dt * (1.1f + 1.2f * ecoute + 3f * voix);
        courant += dt * (0.05f + 0.08f * ecoute + 0.22f * parole + 0.4f * voix);
        if (phase > TOUR_PHASE) phase -= TOUR_PHASE;
        if (courant > TOUR_COURANT) courant -= TOUR_COURANT;
        if (parole == 0f && fusion == 0f) {            // au repos seulement : là, un tour entier de l'anneau ne change rien au dessin
            if (angle > TOUR_ANGLE) angle -= TOUR_ANGLE;
            if (halo > 100 * TOUR_ANGLE) halo = 0f;    // une fois toutes les deux heures
            if (t > 3600f && repos > 5f) t = 0f;
        }
        reste += dt;
        while (reste > 0.02f) {
            reste -= 0.02f;
            System.arraycopy(histoire, 0, histoire, 1, 63);
            histoire[0] = (byte) Math.round(voix * 255f);
        }
    }

    private static float part(float x, float dt) { return 1f - (float) Math.pow(1f - x, dt * 60f); }
    private static float vers(float x, boolean haut, float monte, float descend) { return haut ? Math.min(1f, x + monte) : Math.max(0f, x - descend); }
}
