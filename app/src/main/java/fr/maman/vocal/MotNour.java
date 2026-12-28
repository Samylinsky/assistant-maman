package fr.maman.vocal;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Collections;

/**
 * Reconnaît le mot « Nour », dans le téléphone, sans internet : rien n'est gardé, rien ne part.
 * Deux modèles libres d'openWakeWord (licence Apache 2.0) transforment le son en chiffres ; un petit réseau, appris rien que pour « Nour », décide.
 * Aucune dépendance à Android.
 */
final class MotNour implements AutoCloseable {
    static final int PAS = 1280;                               // 80 ms à 16 kHz
    private static final int RECOUVRE = 480, BANDES = 32, FENETRE = 76, SAUT = 8, SUITE = 8, TAILLE = 96;
    private static final int LIGNES = FENETRE + SAUT * (SUITE - 1);

    private final OrtEnvironment env = OrtEnvironment.getEnvironment();
    private final OrtSession mel, emb;
    private final String nomMel, nomEmb;
    private final float[][] poids;                             // moyenne, échelle, puis (matrice, biais) de chaque couche
    private final int[] couches;

    private final float[] son = new float[PAS + RECOUVRE];
    private final float[][] lignes = new float[LIGNES][BANDES];
    private final float[][] traits = new float[SUITE][];       // null : pas encore calculé
    private int recus = 0, actif = 0;
    private double fond = 200;
    private float avant = 0;

    MotNour(byte[] modeleMel, byte[] modeleEmb, byte[] tete) throws Exception {
        OrtSession.SessionOptions o = new OrtSession.SessionOptions();
        o.setIntraOpNumThreads(1);
        o.setInterOpNumThreads(1);
        mel = env.createSession(modeleMel, o);
        emb = env.createSession(modeleEmb, o);
        nomMel = mel.getInputNames().iterator().next();
        nomEmb = emb.getInputNames().iterator().next();
        ByteBuffer b = ByteBuffer.wrap(tete).order(ByteOrder.LITTLE_ENDIAN);
        couches = new int[b.getInt()];
        for (int i = 0; i < couches.length; i++) couches[i] = b.getInt();
        poids = new float[2 + 2 * (couches.length - 1)][];
        for (int i = 0; i < poids.length; i++) {
            int k = i < 2 ? couches[0] : (i % 2 == 0 ? couches[i / 2 - 1] : 1) * couches[(i - 2) / 2 + 1];
            poids[i] = new float[k];
            for (int j = 0; j < k; j++) poids[i][j] = b.getFloat();
        }
        vider();
    }

    /** On recommence de zéro (le micro vient de se rouvrir). */
    void vider() {
        java.util.Arrays.fill(son, 0);
        for (float[] l : lignes) java.util.Arrays.fill(l, 0);
        java.util.Arrays.fill(traits, null);
        recus = actif = 0;
        fond = 200;
        avant = 0;
        dernier = null;
    }

    /** 80 ms de son. Rend la note du mot, de 0 à 1 (moyenne des deux derniers instants). */
    float ajouter(short[] s) throws Exception {
        System.arraycopy(son, PAS, son, 0, RECOUVRE);
        double e = 0;
        for (int i = 0; i < PAS; i++) { son[RECOUVRE + i] = s[i]; e += (double) s[i] * s[i]; }
        e = Math.sqrt(e / PAS);
        fond = e < fond ? fond * 0.7 + e * 0.3 : fond * 1.01 + 0.05;
        actif = e > Math.max(25, fond * 1.5) ? 2 * SUITE + 12 : Math.max(0, actif - 1);

        try (OnnxTensor t = OnnxTensor.createTensor(env, FloatBuffer.wrap(son), new long[]{1, son.length});
             OrtSession.Result r = mel.run(Collections.singletonMap(nomMel, t))) {
            FloatBuffer f = ((OnnxTensor) r.get(0)).getFloatBuffer();
            int n = f.remaining() / BANDES;
            for (int i = 0; i < n; i++) {
                float[] l = lignes[0];
                System.arraycopy(lignes, 1, lignes, 0, LIGNES - 1);
                for (int j = 0; j < BANDES; j++) l[j] = f.get() / 10 + 2;
                lignes[LIGNES - 1] = l;
            }
        }
        System.arraycopy(traits, 1, traits, 0, SUITE - 1);
        traits[SUITE - 1] = null;
        if (++recus < LIGNES / SAUT + 1 || actif == 0) { avant = 0; dernier = null; return 0; }      // rien ne bouge dans la pièce : presque aucun calcul
        for (int i = 0; i < SUITE; i++) if (traits[i] == null) traits[i] = trait(i * SAUT);
        float[] x = instant();
        float n = note(x), m = (n + avant) / 2;
        avant = n;
        dernier = x;
        return m >= DOUTE && ressemble(x) >= proche ? Math.max(m, 0.999f) : m;      // un « Nour » hésitant, mais dit comme elle le dit : c'est elle
    }

    // ------------------------------------------------------------------ sa voix à elle : quelques « Nour » qu'elle a dits, gardés en chiffres dans le téléphone
    static final float DOUTE = 0.3f, PROCHE = 0.55f, PROCHE_STRICT = 0.65f;
    volatile float proche = PROCHE;
    private float[] dernier = null;
    private float[][] siens = new float[0][];
    /** Ce que le mot « Nour » donne quand c'est elle qui le dit. */
    void siens(float[][] v) { siens = v == null ? new float[0][] : v; }
    /** L'instant qui vient d'être jugé, pour l'apprendre. */
    float[] dernier() { return dernier; }
    private float ressemble(float[] x) {
        float mieux = 0;
        for (float[] s : siens) mieux = Math.max(mieux, cosinus(x, s));
        return mieux;
    }
    static float cosinus(float[] a, float[] b) {
        double p = 0, u = 1e-9, v = 1e-9;
        for (int i = 0; i < a.length; i++) { p += a[i] * b[i]; u += a[i] * a[i]; v += b[i] * b[i]; }
        return (float) (p / Math.sqrt(u * v));
    }

    /** Les huit derniers instants, mis à la même échelle. */
    private float[] instant() {
        float[] x = new float[SUITE * TAILLE];
        for (int i = 0; i < SUITE; i++) System.arraycopy(traits[i], 0, x, i * TAILLE, TAILLE);
        for (int i = 0; i < x.length; i++) x[i] = (x[i] - poids[0][i]) / poids[1][i];
        return x;
    }

    private float[] trait(int debut) throws Exception {
        FloatBuffer b = FloatBuffer.allocate(FENETRE * BANDES);
        for (int i = 0; i < FENETRE; i++) b.put(lignes[debut + i]);
        b.rewind();
        try (OnnxTensor t = OnnxTensor.createTensor(env, b, new long[]{1, FENETRE, BANDES, 1});
             OrtSession.Result r = emb.run(Collections.singletonMap(nomEmb, t))) {
            float[] v = new float[TAILLE];
            ((OnnxTensor) r.get(0)).getFloatBuffer().get(v);
            return v;
        }
    }

    private float note(float[] x) {
        for (int c = 1; c < couches.length; c++) {
            float[] w = poids[2 * c], b = poids[2 * c + 1], y = new float[couches[c]];
            int n = x.length;
            for (int j = 0; j < y.length; j++) {
                float a = b[j];
                for (int i = 0; i < n; i++) a += x[i] * w[j * n + i];
                y[j] = c == couches.length - 1 ? a : Math.max(0, a);
            }
            x = y;
        }
        return (float) (1 / (1 + Math.exp(-x[0])));
    }

    @Override public void close() {
        try { mel.close(); } catch (Exception ignored) { }
        try { emb.close(); } catch (Exception ignored) { }
    }
}
