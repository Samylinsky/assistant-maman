package fr.maman.vocal;

import android.content.Context;
import android.graphics.Bitmap;
import android.opengl.GLES20;
import android.opengl.GLUtils;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/** Dessine les lettres d'or de LettresOr : l'image des lettres, et leurs paillettes. Seulement dans le fil du moteur (LogoVue). */
final class Lettres {
    /** Leur place en bas du cercle, dans les unités du logo : gauche, haut, largeur, hauteur. */
    static final float[][] ZONES = {{-186f, 175f, 372f, 248f}, {-320f, 160f, 640f, 244.7f}};
    private static final int NB = 2600;                // des paillettes par image : léger

    private final int mot, grains, carre;
    private final int[] uMot, uGrains, images = new int[2], points = new int[2], nb = new int[2];

    /** Les programmes sont faits par le dessin qui s'en sert. */
    Lettres(int mot, int grains, int carre) {
        this.mot = mot; this.grains = grains; this.carre = carre;
        uMot = places(mot, "r", "zone", "t", "k", "o", "m", "mot");
        uGrains = places(grains, "r", "zone", "t", "k", "o");
        GLES20.glGenTextures(2, images, 0);
        GLES20.glGenBuffers(2, points, 0);
    }
    private static int[] places(int p, String... noms) {
        int[] x = new int[noms.length];
        for (int i = 0; i < x.length; i++) x[i] = GLES20.glGetUniformLocation(p, noms[i]);
        return x;
    }

    /** L'image de la famille a changé : ses lettres aussi. */
    void lire(Context app, LettresOr or) {
        or.la = Portrait.entier(app);
        charger(0, or.la ? Portrait.mots(app) : null);
        charger(1, or.la ? Avatar.dessin(app, "phrase.webp") : null);
    }
    private void charger(int i, Bitmap b) {
        nb[i] = 0;
        if (b == null) return;
        int l = b.getWidth(), h = b.getHeight();
        int[] px = new int[l * h];
        b.getPixels(px, 0, l, 0, 0, l, h);
        int plein = 0;
        for (int c : px) if (or(c)) plein++;
        float[] f = new float[NB * 6], z = ZONES[i];
        java.util.Random a = new java.util.Random(7 + i);
        int n = 0;
        float un = NB / (float) Math.max(1, plein);
        for (int j = 0; j < px.length && n < NB; j++) {
            if (!or(px[j]) || a.nextFloat() >= un) continue;
            f[6 * n] = z[0] + z[2] * (j % l + 0.5f) / l;
            f[6 * n + 1] = z[1] + z[3] * (j / l + 0.5f) / h;
            for (int q = 2; q < 6; q++) f[6 * n + q] = a.nextFloat();
            n++;
        }
        FloatBuffer d = ByteBuffer.allocateDirect(n * 24 + 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        d.put(f, 0, n * 6).position(0);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, points[i]);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, n * 24, d, GLES20.GL_STATIC_DRAW);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, images[i]);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0);
        b.recycle();
        nb[i] = n;
    }
    /** Un point d'une lettre, pas de son ombre. */
    private static boolean or(int c) { return (c >>> 24) > 200 && (c >> 16 & 255) > 110; }

    /** Après : le mélange est celui de la lumière (additif). */
    void dessiner(LettresOr e, LogoEtat s, int l, int h) {
        int i = e.quoi;
        if (nb[i] == 0 || !e.visible()) return;
        float[] z = ZONES[i];
        GLES20.glBlendFuncSeparate(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO, GLES20.GL_ONE);
        GLES20.glUseProgram(mot);
        reglages(uMot, e, s, z, l, h);
        GLES20.glUniform1f(uMot[5], s.moyenne);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, images[i]);
        GLES20.glUniform1i(uMot[6], 0);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, carre);
        GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, 0);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glBlendFuncSeparate(GLES20.GL_ONE, GLES20.GL_ONE, GLES20.GL_ZERO, GLES20.GL_ONE);
        GLES20.glUseProgram(grains);
        reglages(uGrains, e, s, z, l, h);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, points[i]);
        GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 24, 0);
        GLES20.glEnableVertexAttribArray(1);
        GLES20.glVertexAttribPointer(1, 4, GLES20.GL_FLOAT, false, 24, 8);
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, nb[i]);
        GLES20.glDisableVertexAttribArray(1);
    }
    private static void reglages(int[] u, LettresOr e, LogoEtat s, float[] z, int l, int h) {
        GLES20.glUniform2f(u[0], l, h);
        GLES20.glUniform4fv(u[1], 1, z, 0);
        GLES20.glUniform1f(u[2], s.t);
        GLES20.glUniform1f(u[3], e.k);
        GLES20.glUniform1f(u[4], e.o);
    }
}
