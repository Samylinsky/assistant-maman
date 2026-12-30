package fr.maman.vocal;

import java.util.Random;

/**
 * Ce qui se passe dans le décor autour du logo : la lumière qui se lève, les comètes, et de temps en temps
 * le message caché écrit par les étoiles, « Maman je t'aime ».
 * Les places : x de 0 à 1 dans la largeur ; y en largeurs d'écran ; e : hauteur de l'écran divisée par sa largeur.
 * Aucune dépendance à Android : testé automatiquement.
 */
final class LogoScene {
    /** Le centre du logo (part de la hauteur), et le rayon du tour que font les comètes. */
    static final float CENTRE = 0.45f, RAYON = 0.475f;
    /** En secondes : le lever, le message entier, l'attente avant le premier message, et entre deux messages. */
    static final float LEVER_S = 2.7f, MESSAGE_S = 17f, PREMIER_S = 13f, ENTRE_S = 100f;
    static final int COMETES_MAX = 8, PAS = 44, POUSSIERES = 90, CHAMPS = 5;
    static final int RUBAN_MAX = COMETES_MAX * (2 * PAS + 4), POUDRE_MAX = COMETES_MAX * (POUSSIERES + 1);

    float t = 3f, jour = 1f, inclX = 0f, inclY = 0f;
    /** Secondes depuis le début du message, ou -1. */
    float message = -1f;
    /** Un appel : pas de message caché par-dessus. */
    static volatile boolean appel = false;
    /** Les deux mots du haut de la page (« Réglages », « Écran normal ») sont visibles. */
    static volatile boolean mots = false;

    private final Random hasard;
    private final Comete[] cometes = new Comete[COMETES_MAX];
    private final float[] grains = new float[POUSSIERES * 4], p = new float[2], points = new float[(PAS + 1) * 2];
    private boolean leve = false;
    private float lever = 0f, attenteMessage = PREMIER_S, attenteComete = 1.2f, pluieEtoiles = 0f, filante = 0f;

    LogoScene(long graine) {
        hasard = new Random(graine);
        for (int i = 0; i < grains.length; i++) grains[i] = hasard.nextFloat();
    }

    /** Une comète : elle traverse le ciel (courbe à trois points), ou elle fait le tour de Nour. */
    static final class Comete {
        boolean tour;
        float age, duree, teinte, taille;
        float x0, y0, x1, y1, x2, y2;              // traversée : y en part de la hauteur
        float debut, sens, avant, arc, apres;      // tour : angle de départ, sens, ligne droite, arc, ligne droite

        void place(float u, float e, float[] r) {
            if (!tour) {
                float v = 1 - u;
                r[0] = v * v * x0 + 2 * v * u * x1 + u * u * x2;
                r[1] = (v * v * y0 + 2 * v * u * y1 + u * u * y2) * e;
                return;
            }
            float x = u * (avant + RAYON * arc + apres), an, k = 0;
            if (x < avant) { an = debut; k = x - avant; }
            else if (x < avant + RAYON * arc) an = debut + sens * (x - avant) / RAYON;
            else { an = debut + sens * arc; k = x - avant - RAYON * arc; }
            float c = (float) Math.cos(an), s = (float) Math.sin(an);
            r[0] = 0.5f + RAYON * c - sens * s * k;
            r[1] = CENTRE * e + RAYON * s + sens * c * k;
        }

        float longueur(float e) {
            if (tour) return avant + RAYON * arc + apres;
            float[] m = new float[2];
            place(0, e, m);
            float x = m[0], y = m[1], l = 0;
            for (int i = 1; i <= 12; i++) {
                place(i / 12f, e, m);
                l += (float) Math.hypot(m[0] - x, m[1] - y);
                x = m[0];
                y = m[1];
            }
            return l;
        }

        /** Longueur de la queue, en part du trajet. */
        float queue(float e) { return (tour ? 0.52f : 0.46f) * taille / longueur(e); }
    }

    static Comete traversee(float duree, float x0, float y0, float x1, float y1, float x2, float y2, float teinte, float taille) {
        Comete c = new Comete();
        c.duree = duree; c.x0 = x0; c.y0 = y0; c.x1 = x1; c.y1 = y1; c.x2 = x2; c.y2 = y2; c.teinte = teinte; c.taille = taille;
        return c;
    }

    /** Elle descend le long de l'anneau, tourne autour de Nour, puis remonte dans le ciel. sens : -1 par la gauche, 1 par la droite. */
    static Comete tour(int sens, int tours, float teinte, float taille) {
        Comete c = new Comete();
        c.tour = true;
        c.sens = sens;
        c.debut = (float) (sens < 0 ? Math.PI * 1.18 : -Math.PI * 0.18);
        c.avant = 0.75f;
        c.apres = 1.5f;
        c.arc = (float) (Math.PI * 1.18 + 0.22 + 2 * Math.PI * tours);
        c.duree = (c.avant + RAYON * c.arc + c.apres) / 1.28f;
        c.teinte = teinte;
        c.taille = taille;
        return c;
    }

    /** Le logo est à l'écran : une onde de lumière part de lui et allume le ciel, puis la mer. */
    void lever() { leve = true; }
    /** Sans le lever (l'écran avait déjà son décor). */
    void toutDeSuite() { leve = true; lever = LEVER_S; }

    /** La lumière se retire dans le logo (avant un autre décor), dt secondes de plus. Vrai quand tout est éteint. */
    boolean coucher(float dt) { leve = false; lever = Math.max(0f, lever - Math.max(0f, dt) * 2.4f); return lever == 0f; }

    /** Le message caché attend encore au moins s secondes : les ardoises sont en train d'écrire un Nom. */
    void patienter(float s) { attenteMessage = Math.max(attenteMessage, s); }
    /** Une pluie d'étoiles filantes, pendant s secondes : fines, toutes dans le même sens, derrière Nour. */
    void pluieEtoiles(float s) { pluieEtoiles = s; }

    /** Où en est la lumière, de 0 (noir) à 1 (tout est allumé). */
    float aube() {
        float x = Math.min(1f, lever / LEVER_S);
        return x >= 1f ? 1f : Math.min(1f, x * (1.6f - 0.6f * x));
    }

    /** L'écran se rallume : la lumière revient doucement, et le message n'est pas loin. */
    void reveil(float dormi) {
        if (dormi < 2f) return;
        jour = 0.12f;
        message = -1f;
        pluieEtoiles = 0f;
        for (int i = 0; i < cometes.length; i++) cometes[i] = null;
        attenteComete = 1.5f;
        if (dormi > 20f) attenteMessage = Math.min(attenteMessage, PREMIER_S);
        if (t > 3000f) t = 3f;
    }

    /** Une comète ou le message : ça mérite un mouvement bien fluide. */
    boolean anime() {
        if (message >= 0f || aube() < 1f) return true;
        for (Comete c : cometes) if (c != null) return true;
        return false;
    }

    /** repos : depuis combien de secondes Nour ne parle pas et n'écoute pas. calme : par-dessus une autre application. */
    void avancer(float dt, float repos, boolean calme, float e) {
        dt = Math.max(0f, Math.min(0.5f, dt));
        t += dt;
        jour = Math.min(1f, jour + dt / 1.1f);
        if (leve) lever = Math.min(LEVER_S, lever + dt);
        for (int i = 0; i < cometes.length; i++) {
            Comete c = cometes[i];
            if (c == null) continue;
            c.age += dt / c.duree;
            if (c.age > 1f + c.queue(e)) cometes[i] = null;
        }
        if (aube() < 0.75f) return;
        if (message >= 0f) {
            float avant = message;
            message += dt;
            if (avant < 6f && message >= 6f) lancer(traversee(1.7f, -0.12f, 0.238f, 0.5f, 0.226f, 1.2f, 0.212f, 0f, 0.9f));       // elle souligne les mots
            if (avant < 7.7f && message >= 7.7f) lancer(tour(hasard.nextBoolean() ? 1 : -1, 0, 0f, 1.05f));
            if (message > MESSAGE_S) { message = -1f; attenteMessage = ENTRE_S; attenteComete = 3f; }
            return;
        }
        if (repos > 1f) attenteMessage -= dt;
        if (attenteMessage <= 0f && repos > 3f && !appel) { message = 0f; return; }
        if (pluieEtoiles > 0f) {
            pluieEtoiles -= dt;
            if ((filante -= dt) <= 0f) {
                filante = 0.30f + 0.55f * hasard.nextFloat();
                float x = 0.20f + 1.05f * hasard.nextFloat(), y = -0.02f + 0.11f * hasard.nextFloat(), l = 0.45f + 0.35f * hasard.nextFloat();
                lancer(traversee(1.1f + 0.5f * hasard.nextFloat(), x, y, x - l * 0.5f, y + l * 0.10f, x - l, y + l * 0.23f, hasard.nextFloat() < 0.7f ? 0f : 1f, 0.34f + 0.22f * hasard.nextFloat()));
            }
            return;
        }
        attenteComete -= dt;
        if (attenteComete > 0f || attenteMessage < 2.5f && repos > 1f) return;
        attenteComete = (calme ? 9f : 4f) + hasard.nextFloat() * (calme ? 8f : 5f);
        lancer(auHasard());
    }

    private void lancer(Comete c) {
        for (int i = 0; i < cometes.length; i++) if (cometes[i] == null) { cometes[i] = c; return; }
    }

    private Comete auHasard() {
        float teinte = hasard.nextInt(2), taille = 0.75f + 0.35f * hasard.nextFloat(), k = hasard.nextFloat();
        if (k < 0.34f) return tour(hasard.nextBoolean() ? 1 : -1, k < 0.08f ? 1 : 0, teinte, taille);
        float y0 = 0.03f + 0.20f * hasard.nextFloat(), y2 = 0.05f + 0.22f * hasard.nextFloat(), y1 = Math.min(y0, y2) - 0.02f - 0.08f * hasard.nextFloat();
        boolean gauche = hasard.nextBoolean();
        return traversee(2.0f + 0.9f * hasard.nextFloat(), gauche ? -0.12f : 1.12f, y0, 0.35f + 0.3f * hasard.nextFloat(), y1, gauche ? 1.15f : -0.15f, y2, teinte, taille);
    }

    // ------------------------------------------------------------------ ce que la carte graphique dessine
    /** Le ciel se tait un peu pendant que les étoiles écrivent. */
    float mot() { return message < 0f ? 0f : borne((message - 1.5f) / 2.5f) * (1f - borne((message - 11.5f) / 2.2f)); }
    /** La pluie d'or touche la mer. */
    float pluie() { return message < 0f ? 0f : borne((message - 12.6f) / 0.9f) * (1f - borne((message - 14.2f) / 2.6f)); }
    /** Les étoiles s'allument derrière l'onde de lumière. */
    float etoiles() { return borne((aube() - 0.35f) / 0.5f) * jour; }

    private static float borne(float x) { return Math.max(0f, Math.min(1f, x)); }

    /** Les queues des comètes, en ruban : x, y (part de la hauteur), travers, force, teinte. Rend le nombre de points. */
    int ruban(float[] r, boolean devant, float e) {
        int n = 0;
        for (Comete c : cometes) {
            if (c == null || c.tour != devant) continue;
            float q = c.queue(e), f = Math.min(1f, c.age * 6f), lar = 0.0105f * c.taille;
            for (int i = 0; i <= PAS; i++) { c.place(Math.max(-0.2f, c.age - q * i / PAS), e, p); points[2 * i] = p[0]; points[2 * i + 1] = p[1]; }
            for (int i = 0; i <= PAS; i++) {
                int i0 = 2 * Math.max(0, i - 1), i1 = 2 * Math.min(PAS, i + 1);
                float tx = points[i0] - points[i1], ty = points[i0 + 1] - points[i1 + 1], l = (float) Math.hypot(tx, ty);
                if (l < 1e-6f) l = 1f;
                float reste = 1f - i / (float) PAS, w = lar * (float) Math.pow(reste, 0.8) * (0.35f + 0.65f * Math.min(1f, i / 2f)), force = (float) Math.pow(reste, 1.15) * f;
                for (int z = -1; z <= 1; z += 2) {
                    float x = points[2 * i] - ty / l * w * z, y = (points[2 * i + 1] + tx / l * w * z) / e;
                    if (i == 0 && z == -1 && n > 0) {      // on relie au ruban d'avant sans rien dessiner
                        System.arraycopy(r, (n - 1) * CHAMPS, r, n * CHAMPS, CHAMPS);
                        n = point(r, n + 1, x, y, z, force, c.teinte);
                    }
                    n = point(r, n, x, y, z, force, c.teinte);
                }
            }
        }
        return n;
    }

    /** La poussière et la tête des comètes : x, y (part de la hauteur), taille, force, teinte (2 de plus pour la tête). */
    int poudre(float[] r, boolean devant, float e) {
        int n = 0;
        for (Comete c : cometes) {
            if (c == null || c.tour != devant) continue;
            float q = c.queue(e), f = Math.min(1f, c.age * 6f);
            for (int i = 0; i < POUSSIERES; i++) {
                float g0 = grains[4 * i], g3 = grains[4 * i + 3], la = (float) Math.pow(g0, 1.4) * 1.5f, v = c.age - q * la, ec = 0.05f * la * c.taille;
                if (v < -0.1f) continue;
                c.place(v, e, p);
                n = point(r, n, p[0] + (grains[4 * i + 1] - 0.5f) * ec, (p[1] + (grains[4 * i + 2] - 0.5f) * ec + 0.014f * la * la) / e, 3f + 4f * g3,
                        Math.max(0f, 1f - la / 1.5f) * (0.35f + 0.65f * Math.abs((float) Math.sin(t * 9f + g3 * 40f))) * f * 0.8f, c.teinte);
            }
            if (c.age <= 1f) { c.place(c.age, e, p); n = point(r, n, p[0], p[1] / e, 150f * c.taille, 0.9f * f, 2f + c.teinte * 0.999f); }
        }
        return n;
    }

    private static int point(float[] r, int n, float x, float y, float z, float w, float g) {
        int k = n * CHAMPS;
        r[k] = x; r[k + 1] = y; r[k + 2] = z; r[k + 3] = w; r[k + 4] = g;
        return n + 1;
    }

    /** Les deux comètes les plus fortes, pour leur reflet sur la mer : x, y, force, teinte. */
    void reflets(float[] r, float e) {
        java.util.Arrays.fill(r, 0f);
        for (Comete c : cometes) {
            if (c == null) continue;
            float f = c.taille * Math.min(1f, c.age * 6f) * borne((1.1f - c.age) * 5f);
            int k = f > r[2] ? 0 : f > r[6] ? 4 : -1;
            if (k < 0) continue;
            if (k == 0) System.arraycopy(r, 0, r, 4, 4);
            c.place(c.age, e, p);
            r[k] = p[0]; r[k + 1] = p[1] / e; r[k + 2] = f; r[k + 3] = c.teinte;
        }
    }

    // ------------------------------------------------------------------ le téléphone penche : les plans glissent un peu
    private float moyX, moyY;
    private boolean mesure = false;
    private volatile float penX = 0f, penY = 0f;

    /** Une mesure du capteur (pesanteur, en m/s²), dt secondes après la précédente. */
    void penche(float x, float y, float dt) {
        if (!mesure) { moyX = x; moyY = y; mesure = true; }
        float k = 1f - (float) Math.exp(-Math.max(0f, Math.min(1f, dt)) / 2.5f);
        moyX += (x - moyX) * k;
        moyY += (y - moyY) * k;
        penX = Math.max(-1f, Math.min(1f, (x - moyX) / 3f));
        penY = Math.max(-1f, Math.min(1f, (y - moyY) / 3f));
    }
    void plusDeCapteur() { mesure = false; penX = penY = 0f; }

    void glisser(float dt) {
        float k = 1f - (float) Math.exp(-Math.max(0f, dt) / 0.12f);
        inclX += (penX - inclX) * k;
        inclY += (penY - inclY) * k;
    }
}
