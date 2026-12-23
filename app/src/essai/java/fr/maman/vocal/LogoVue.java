package fr.maman.vocal;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.view.TextureView;
import android.view.View;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Le logo vivant, dessiné par la carte graphique dans un fil à part : l'écran, le micro et les appels ne l'attendent jamais.
 * Repos : 30 images par seconde. Écoute et parole : 60. Si le téléphone n'y arrive pas, l'image devient un peu moins fine.
 */
class LogoVue extends TextureView implements TextureView.SurfaceTextureListener {

    interface Ecoute { boolean oui(); }

    static volatile String mesure = "pas encore dessiné";
    private static final int GRAINS = 650, FORT = 1080, FAIBLE = 480;

    private final boolean calme;                       // par-dessus une vidéo ou un appel : 30 images par seconde au maximum
    private final Ecoute ecoute;
    private final Runnable echec;
    private Fil fil;
    private volatile boolean montre = true;
    private static volatile int finesse = FORT;        // gardé d'un écran à l'autre

    LogoVue(Context c, boolean calme, Ecoute ecoute, Runnable echec) {
        super(c);
        this.calme = calme;
        this.ecoute = ecoute;
        this.echec = echec;
        setSurfaceTextureListener(this);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        montre = v == View.VISIBLE;
        Fil f = fil;
        if (f != null) synchronized (f) { f.notifyAll(); }
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture s, int l, int h) { fil = new Fil(s, l, h); fil.start(); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int l, int h) { if (fil != null) fil.taille(l, h); }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture s) { }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) {
        Fil f = fil;
        fil = null;
        if (f == null) return true;
        f.finir();
        return false;                                  // le fil rend la surface quand il a fini son image
    }

    private class Fil extends Thread {
        private final SurfaceTexture surface;
        private volatile int vueL, vueH;
        private volatile boolean marche = true, retaille = false;
        private EGLDisplay ecran = EGL14.EGL_NO_DISPLAY;
        private EGLContext contexte = EGL14.EGL_NO_CONTEXT;
        private EGLSurface cible = EGL14.EGL_NO_SURFACE;
        private EGLConfig config;
        private int l, h, progLogo, progGrains, tampon1, tampon2;
        private final int[] textures = new int[3];
        private int[] uLogo, uGrains;
        private final LogoEtat etat = new LogoEtat();
        private final ByteBuffer histoire = ByteBuffer.allocateDirect(64);

        Fil(SurfaceTexture s, int l, int h) { super("logoVivant"); surface = s; vueL = l; vueH = h; }

        void taille(int nl, int nh) { vueL = nl; vueH = nh; retaille = true; }
        void finir() { marche = false; synchronized (this) { notifyAll(); } }

        @Override public void run() {
            try {
                ouvrir();
                dessiner();
            } catch (Throwable e) {
                mesure = "erreur : " + e.getMessage();
                android.util.Log.w("LogoVivant", mesure);
                if (marche) post(echec);               // l'image fixe du logo reste à l'écran
            } finally {
                fermer();
                surface.release();
            }
        }

        private void dessiner() throws Exception {
            long avant = System.nanoTime(), depuis = avant;
            int images = 0, lentes = 0;
            while (marche) {
                if (!montre) {
                    synchronized (this) { while (marche && !montre) wait(1000); }
                    avant = depuis = System.nanoTime();
                    images = 0;
                    continue;
                }
                if (retaille) { retaille = false; surfaceNeuve(); }
                long debut = System.nanoTime();
                float dt = Math.min(0.05f, (debut - avant) / 1e9f);
                avant = debut;
                boolean attentif = ecoute.oui();
                etat.avancer(dt, attentif || etat.parle() ? Niveau.maintenant() : 0f, attentif);
                boolean vite = !calme && etat.vif();
                image();
                if (!EGL14.eglSwapBuffers(ecran, cible)) {
                    if (!marche) return;
                    surfaceNeuve();
                }
                images++;
                long reste = (vite ? 15_600_000L : 32_000_000L) - (System.nanoTime() - debut);
                if (reste > 1_000_000L) Thread.sleep(reste / 1_000_000L);
                if (images >= 90) {
                    long now = System.nanoTime();
                    float ips = images * 1e9f / (now - depuis);
                    String m = Math.round(ips) + " images par seconde, " + l + " x " + h;
                    if (BuildConfig.DEBUG && !m.equals(mesure)) android.util.Log.i("LogoVivant", m);
                    mesure = m;
                    lentes = ips < (vite ? 50 : 26) ? lentes + 1 : 0;
                    if (lentes >= 2 && finesse > FAIBLE) { lentes = 0; finesse = Math.max(FAIBLE, finesse * 3 / 4); surfaceNeuve(); }
                    depuis = now;
                    images = 0;
                }
            }
        }

        // -------------------------------------------------------------- une image
        private void image() {
            GLES20.glViewport(0, 0, l, h);
            GLES20.glDisable(GLES20.GL_BLEND);
            GLES20.glUseProgram(progLogo);
            histoire.position(0);
            histoire.put(etat.histoire).position(0);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE2);
            GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, 64, 1, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, histoire);
            GLES20.glUniform2f(uLogo[0], l, h);
            float[] v = {etat.t, etat.angle, etat.phase, etat.voix, etat.ecoute, etat.parole, etat.fusion};
            for (int i = 0; i < v.length; i++) GLES20.glUniform1f(uLogo[1 + i], v[i]);
            GLES20.glUniform4fv(uLogo[8], 1, etat.syllabes, 0);
            for (int i = 0; i < 3; i++) GLES20.glUniform1i(uLogo[9 + i], i);
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, tampon1);
            GLES20.glEnableVertexAttribArray(0);
            GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, 0);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3);

            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glBlendFuncSeparate(GLES20.GL_ONE, GLES20.GL_ONE, GLES20.GL_ZERO, GLES20.GL_ONE);
            GLES20.glUseProgram(progGrains);
            GLES20.glUniform2f(uGrains[0], l, h);
            float[] w = {etat.t, etat.courant, etat.voix, etat.ecoute, etat.parole, etat.fusion};
            for (int i = 0; i < w.length; i++) GLES20.glUniform1f(uGrains[1 + i], w[i]);
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, tampon2);
            GLES20.glVertexAttribPointer(0, 4, GLES20.GL_FLOAT, false, 0, 0);
            GLES20.glDrawArrays(GLES20.GL_POINTS, 0, GRAINS);
        }

        // -------------------------------------------------------------- préparation
        private void ouvrir() throws Exception {
            ecran = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            int[] ver = new int[2], nb = new int[1];
            if (!EGL14.eglInitialize(ecran, ver, 0, ver, 1)) throw new Exception("affichage");
            EGLConfig[] cs = new EGLConfig[1];
            EGL14.eglChooseConfig(ecran, new int[]{EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_NONE}, 0, cs, 0, 1, nb, 0);
            if (nb[0] < 1) throw new Exception("configuration");
            config = cs[0];
            contexte = EGL14.eglCreateContext(ecran, config, EGL14.EGL_NO_CONTEXT, new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
            if (contexte == null || contexte == EGL14.EGL_NO_CONTEXT) throw new Exception("contexte");
            surfaceNeuve();

            progLogo = programme("logo.vert", "logo.frag", "p");
            progGrains = programme("points.vert", "points.frag", "s");
            uLogo = places(progLogo, "r", "t", "rot", "hp", "a", "l", "p", "f", "ond", "m", "nom", "hist");
            uGrains = places(progGrains, "r", "t", "fl", "a", "l", "p", "f");
            tampon1 = tampon(new float[]{-1, -1, 3, -1, -1, 3});
            float[] g = new float[GRAINS * 4];
            java.util.Random hasard = new java.util.Random(7);
            for (int i = 0; i < g.length; i++) g[i] = hasard.nextFloat();
            tampon2 = tampon(g);
            GLES20.glGenTextures(3, textures, 0);
            texture(0, "logo.jpg", true);
            texture(1, "nom.png", false);
            texture(2, null, false);
            int er = GLES20.glGetError();
            if (er != GLES20.GL_NO_ERROR) throw new Exception("dessin " + er);
        }

        private void surfaceNeuve() throws Exception {
            float k = Math.min(1f, finesse / (float) Math.max(1, Math.min(vueL, vueH)));
            l = Math.max(2, Math.round(vueL * k));
            h = Math.max(2, Math.round(vueH * k));
            if (cible != EGL14.EGL_NO_SURFACE) {
                EGL14.eglMakeCurrent(ecran, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                EGL14.eglDestroySurface(ecran, cible);
            }
            surface.setDefaultBufferSize(l, h);
            cible = EGL14.eglCreateWindowSurface(ecran, config, surface, new int[]{EGL14.EGL_NONE}, 0);
            if (cible == null || cible == EGL14.EGL_NO_SURFACE || !EGL14.eglMakeCurrent(ecran, cible, cible, contexte)) throw new Exception("surface");
        }

        private void fermer() {
            if (ecran == EGL14.EGL_NO_DISPLAY) return;
            EGL14.eglMakeCurrent(ecran, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            if (cible != null && cible != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(ecran, cible);
            if (contexte != null && contexte != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(ecran, contexte);
            EGL14.eglReleaseThread();                  // l'affichage est partagé avec Android : on ne le ferme pas
        }

        private int tampon(float[] f) {
            int[] b = new int[1];
            GLES20.glGenBuffers(1, b, 0);
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, b[0]);
            FloatBuffer d = ByteBuffer.allocateDirect(f.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            d.put(f).position(0);
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, f.length * 4, d, GLES20.GL_STATIC_DRAW);
            return b[0];
        }

        private void texture(int n, String fichier, boolean fine) throws Exception {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + n);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[n]);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, fine ? GLES20.GL_LINEAR_MIPMAP_LINEAR : GLES20.GL_LINEAR);
            if (fichier == null) {
                GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, 64, 1, 0, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, ByteBuffer.allocateDirect(64));
                return;
            }
            Bitmap b = Avatar.dessin(getContext(), fichier);
            if (b == null) throw new Exception(fichier);
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0);
            if (fine) GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D);
            b.recycle();
        }

        private int programme(String v, String f, String attribut) throws Exception {
            int p = GLES20.glCreateProgram();
            GLES20.glAttachShader(p, code(GLES20.GL_VERTEX_SHADER, v));
            GLES20.glAttachShader(p, code(GLES20.GL_FRAGMENT_SHADER, f));
            GLES20.glBindAttribLocation(p, 0, attribut);
            GLES20.glLinkProgram(p);
            int[] ok = new int[1];
            GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
            if (ok[0] == 0) throw new Exception(f + " " + GLES20.glGetProgramInfoLog(p));
            return p;
        }

        private int code(int genre, String fichier) throws Exception {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            try (InputStream i = getContext().getAssets().open("logo/" + fichier)) {
                byte[] b = new byte[8192];
                for (int n; (n = i.read(b)) > 0; ) o.write(b, 0, n);
            }
            int s = GLES20.glCreateShader(genre);
            GLES20.glShaderSource(s, sansAccents(o.toString("UTF-8")));
            GLES20.glCompileShader(s);
            int[] ok = new int[1];
            GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
            if (ok[0] == 0) throw new Exception(fichier + " " + GLES20.glGetShaderInfoLog(s));
            return s;
        }

        /** Certaines cartes graphiques refusent les accents, même dans les commentaires. */
        private String sansAccents(String s) { return s.replaceAll("//[^\n]*", "").replaceAll("[^\\x00-\\x7F]", ""); }

        private int[] places(int p, String... noms) {
            int[] u = new int[noms.length];
            for (int i = 0; i < u.length; i++) u[i] = GLES20.glGetUniformLocation(p, noms[i]);
            return u;
        }
    }
}
