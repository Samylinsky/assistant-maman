package fr.maman.vocal;

import java.util.Arrays;

/**
 * Ce que fait le logo à chaque instant : repos, écoute, parole, et le passage doux de l'un à l'autre.
 * Aucune dépendance à Android : testé automatiquement.
 */
final class LogoEtat {
    /** Silence avant de dire « elle a fini » : les petites pauses entre les mots ne cassent pas le prénom. */
    static final float PAUSE_S = 0.9f;

    float t, angle, phase, courant;                    // temps, anneau, onde, particules
    float voix, ecoute, parole, fusion;                // de 0 à 1
    final float[] syllabes = {9f, 9f, 9f, 9f};         // âge des 4 dernières, en secondes
    final byte[] histoire = new byte[64];              // la voix des 1,3 dernières secondes
    private float moyenne, depuisVoix = 9f, reste;

    boolean parle() { return depuisVoix < PAUSE_S; }
    /** Il se passe quelque chose : 60 images par seconde. */
    boolean vif() { return parle() || parole > 0.01f || fusion > 0.01f || ecoute > 0.05f; }

    void avancer(float dt, float niveau, boolean attentif) {
        depuisVoix = niveau > 0.12f ? 0f : Math.min(9f, depuisVoix + dt);
        boolean parle = parle();
        t += dt;
        if (t > 3600f && !vif()) t = 0f;               // les nombres restent précis même après une journée
        voix += (niveau - voix) * part(niveau > voix ? 0.42f : 0.16f, dt);
        moyenne += (niveau - moyenne) * part(0.06f, dt);
        for (int i = 0; i < 4; i++) syllabes[i] = Math.min(9f, syllabes[i] + dt);
        if (niveau > moyenne * 1.3f + 0.1f && syllabes[0] > 0.13f) {
            System.arraycopy(syllabes, 0, syllabes, 1, 3);
            syllabes[0] = 0f;
        }
        ecoute += ((attentif && !parle ? 1f : 0f) - ecoute) * part(0.07f, dt);
        parole = vers(parole, parle, dt / 0.55f, dt / 1.1f);
        fusion = vers(fusion, parle, dt / 0.9f, dt / 1.2f);
        angle += dt * (0.1f + 0.08f * ecoute + 0.22f * parole + 0.35f * voix);
        phase += dt * (1.1f + 1.2f * ecoute + 3f * voix);
        courant += dt * (0.05f + 0.08f * ecoute + 0.22f * parole + 0.4f * voix);
        reste += dt;
        while (reste > 0.02f) {
            reste -= 0.02f;
            System.arraycopy(histoire, 0, histoire, 1, 63);
            histoire[0] = (byte) Math.round(voix * 255f);
        }
    }

    private static float part(float x, float dt) { return 1f - (float) Math.pow(1f - x, dt * 60f); }
    private static float vers(float x, boolean haut, float monte, float descend) { return haut ? Math.min(1f, x + monte) : Math.max(0f, x - descend); }

    @Override public String toString() { return parole + " " + fusion + " " + Arrays.toString(syllabes); }
}
