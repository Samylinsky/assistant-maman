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
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import android.view.Choreographer;
import android.view.TextureView;
import android.view.View;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Le logo vivant, dessiné par la carte graphique dans un fil à part, au rythme de l'écran.
 * L'écran, le toucher, le micro et les appels ne l'attendent jamais : chaque image est terminée avant d'être montrée,
 * et LogoRythme l'allège, ou l'arrête, si le téléphone n'est pas assez rapide.
 */
class LogoVue extends TextureView implements TextureView.SurfaceTextureListener {

    interface Ecoute { boolean oui(); }
    interface Suite {
        /** L'animation tourne et a trouvé sa finesse : on peut la montrer. */
        void vivant();
        /** Pas possible, ou trop lent : on garde le logo sans mouvement. */
        void fixe();
    }

    static final LogoRythme rythme = new LogoRythme();     // gardé d'un écran à l'autre
    static volatile String mesure = "pas encore dessiné";
    private static final int GRAINS = 650;
    private static final long RETARD_MS = 900;
    private static final String[] CALQUES = {"anneau.jpg", "centre.jpg", "relief.png", "zones.png", "nom.png", "onde.jpg"};
    private static final int HISTOIRE = CALQUES.length;     // après les calques : la voix des dernières secondes
    private static final Handler main = new Handler(Looper.getMainLooper());

    private final boolean calme;                       // par-dessus une vidéo ou un appel : 30 images par seconde au maximum
    private final int mode, impose;                    // finesse imposée (essais) ; 0 = automatique
    private final Ecoute ecoute;
    private final Suite suite;
    private Fil fil;
    private volatile boolean fenetre = true, allume = true;

    LogoVue(Context c, boolean calme, int mode, Ecoute ecoute, Suite suite) {
        super(c);
        this.calme = calme;
        this.mode = mode;
        this.impose = mode >= 100 ? mode : 0;
        this.ecoute = ecoute;
        this.suite = suite;
        setSurfaceTextureListener(this);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Départs de l'animation jamais arrivés à la première image : si la carte graphique fait planter l'appli, on n'insiste pas. */
    static int departs(Context c) { return c.getSharedPreferences("logo", Context.MODE_PRIVATE).getInt("departs", 0); }
    static void departs(Context c, int n) {
        android.content.SharedPreferences.Editor e = c.getSharedPreferences("logo", Context.MODE_PRIVATE).edit().putInt("departs", n);
        if (n > 0) e.commit(); else e.apply();         // écrit avant de commencer : un plantage ne laisse pas le temps
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        android.view.Display e = getDisplay();
        allume = e == null || e.getState() != android.view.Display.STATE_OFF;
    }

    // Écran éteint (ou téléphone à l'oreille) et fenêtre cachée : on ne dessine rien
    @Override protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        fenetre = v == View.VISIBLE;
        if (fil != null) fil.reveiller();
    }
    @Override public void onScreenStateChanged(int etat) {
        super.onScreenStateChanged(etat);
        allume = etat != View.SCREEN_STATE_OFF;
        if (fil != null) fil.reveiller();
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture s, int l, int h) { fil = new Fil(s, l, h); fil.lancer(); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int l, int h) { if (fil != null) fil.taille(l, h); }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture s) { }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) {
        Fil f = fil;
        fil = null;
        if (f == null) return true;
        f.finir();
        main.postDelayed(s::release, 1500);            // le fil la rend lui-même ; sinon, au plus tard maintenant
        return false;
    }

    private final class Fil implements Choreographer.FrameCallback {
        private final HandlerThread boucle = new HandlerThread("logoVivant");
        private final SurfaceTexture surface;
        private Handler poste;
        private volatile boolean marche = true;
        private int vueL, vueH, vouluL, vouluH, l, h;  // la vue, l'image demandée, l'image vraiment dessinée
        private int finesse = 0, decale = 0, faites = 0;
        private EGLDisplay ecran = EGL14.EGL_NO_DISPLAY;
        private EGLContext contexte = EGL14.EGL_NO_CONTEXT;
        private EGLSurface cible = EGL14.EGL_NO_SURFACE;
        private EGLConfig config;
        private int progLogo, progGrains, tampon1, tampon2;
        private final int[] textures = new int[HISTOIRE + 1], cote = new int[1];
        private int[] uLogo, uGrains;
        private final LogoEtat etat = new LogoEtat();
        private final ByteBuffer histoire = ByteBuffer.allocateDirect(64);
        private final float[] v = new float[7];
        private long avant = 0, depuis = 0, energieVue = 0;
        private int images = 0;
        private boolean dort = false, montree = false, economie = false;
        private String carte = "";                    // le nom de la carte graphique, pour le dépannage

        Fil(SurfaceTexture s, int l, int h) { surface = s; vueL = l; vueH = h; }

        // -------------------------------------------------------------- appelés par l'écran
        void lancer() {
            boucle.start();
            poste = new Handler(boucle.getLooper());
            poste.postDelayed(() -> {                  // d'abord l'écran et le toucher ; le logo vivant se prépare ensuite, derrière le logo fixe
                try {
                    departs(getContext(), departs(getContext()) + 1);
                    ouvrir();
                    Choreographer.getInstance().postFrameCallback(this);
                } catch (Throwable e) { echec(e); }
            }, RETARD_MS);
        }
        void taille(int nl, int nh) {
            poste.post(() -> {
                if (!marche || (nl == vueL && nh == vueH)) return;
                vueL = nl;
                vueH = nh;
                if (cible == EGL14.EGL_NO_SURFACE) return;         // pas encore ouvert
                try { surfaceNeuve(); } catch (Throwable e) { echec(e); }
            });
        }
        void reveiller() {
            poste.post(() -> {
                if (!marche || !dort || !visible()) return;
                dort = false;
                avant = depuis = 0;
                images = 0;
                rythme.surfaceNeuve();                 // les premières images du réveil sont plus longues
                Choreographer.getInstance().postFrameCallback(this);
            });
        }
        void finir() {
            marche = false;
            poste.post(() -> { if (ecran != EGL14.EGL_NO_DISPLAY && !montree) departs(getContext(), 0); fermer(); surface.release(); });
            boucle.quitSafely();
        }

        private boolean visible() { return fenetre && allume; }

        private void echec(Throwable e) {
            if (!marche) return;
            marche = false;
            departs(getContext(), 0);                  // un arrêt propre, pas un plantage
            mesure = "sans mouvement (" + e.getMessage() + ")" + carte;
            Log.w("LogoVivant", mesure);
            main.post(suite::fixe);
        }

        // -------------------------------------------------------------- une image, au rythme de l'écran
        @Override public void doFrame(long ns) {
            if (!marche) return;
            if (!visible()) { dort = true; return; }
            Choreographer.getInstance().postFrameCallback(this);
            boolean attentif = ecoute.oui();
            boolean vite = !calme && !economie && !rythme.lent() && (attentif || etat.vif() || etat.repos() < 20f);
            if (avant != 0 && ns - avant < (vite ? 14_000_000L : 30_000_000L)) return;
            float dt = avant == 0 ? 1 / 60f : (ns - avant) / 1e9f;
            avant = ns;
            etat.avancer(dt, Niveau.maintenant(), attentif);
            try {
                if (impose == 0 && rythme.finesse() != finesse) surfaceNeuve();
                long debut = System.nanoTime();
                image();
                GLES20.glFinish();                     // l'image est finie avant d'être donnée à l'écran : lui n'attend jamais
                float ms = (System.nanoTime() - debut) / 1e6f;
                if (!EGL14.eglSwapBuffers(ecran, cible)) surfaceNeuve();
                // Android remet parfois l'image à la taille de l'écran (retour dans l'appli) : on redemande la nôtre
                boolean juste = Math.abs(l - vouluL) < 9 && Math.abs(h - vouluH) < 9;
                decale = juste ? 0 : decale + 1;
                if (decale == 3 || decale % 120 == 119) surfaceNeuve();
                faites++;
                if (impose == 0 && juste && faites > 1) {          // la toute première image prépare la carte graphique : elle ne compte pas
                    if (rythme.image(ms, SystemClock.elapsedRealtime())) Log.i("LogoVivant", "finesse " + rythme.finesse() + " (avant : " + Math.round(rythme.moyenne() * 10) / 10f + " ms par image)");
                    if (rythme.arrete()) throw new Exception("téléphone trop lent : " + Math.round(rythme.moyenne()) + " ms par image");
                }
                if (!montree && faites > 3 && (impose > 0 || rythme.pret())) { montree = true; departs(getContext(), 0); main.postDelayed(suite::vivant, 60); }
                compter(ns, ms);
            } catch (Throwable e) { echec(e); }
        }

        private void compter(long ns, float ms) {
            images++;
            if (depuis == 0) { depuis = ns; images = 0; }
            if (ns - depuis >= 3_000_000_000L) {
                String m = Math.round(images * 1e9f / (ns - depuis)) + " images par seconde, " + l + " x " + h + ", " + Math.round((impose == 0 ? rythme.moyenne() : ms) * 10) / 10f + " ms par image";
                if (depuisJournal++ % 10 == 0) Log.i("LogoVivant", m);
                mesure = m + carte;
                depuis = ns;
                images = 0;
            }
            if (ns - energieVue > 10_000_000_000L) {   // batterie économisée, ou téléphone chaud : deux fois moins d'images
                energieVue = ns;
                PowerManager p = (PowerManager) getContext().getSystemService(Context.POWER_SERVICE);
                economie = p != null && (p.isPowerSaveMode() || Build.VERSION.SDK_INT >= 29 && p.getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_MODERATE);
            }
        }
        private int depuisJournal = 0;

        private void image() {
            // la vraie taille de l'image en cours (elle change un instant après la demande)
            if (EGL14.eglQuerySurface(ecran, cible, EGL14.EGL_WIDTH, cote, 0) && cote[0] > 0) l = cote[0];
            if (EGL14.eglQuerySurface(ecran, cible, EGL14.EGL_HEIGHT, cote, 0) && cote[0] > 0) h = cote[0];
            GLES20.glViewport(0, 0, l, h);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
            GLES20.glDisable(GLES20.GL_BLEND);
            GLES20.glUseProgram(progLogo);
            histoire.clear();
            histoire.put(etat.histoire).position(0);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + HISTOIRE);
            GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, 64, 1, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, histoire);
            GLES20.glUniform2f(uLogo[0], l, h);
            v[0] = etat.t; v[1] = etat.angle; v[2] = etat.phase; v[3] = etat.voix; v[4] = etat.ecoute; v[5] = etat.parole; v[6] = etat.fusion;
            for (int i = 0; i < 7; i++) GLES20.glUniform1f(uLogo[1 + i], v[i]);
            GLES20.glUniform4fv(uLogo[8], 1, etat.syllabes, 0);
            GLES20.glUniform1f(uLogo[10 + HISTOIRE], etat.moyenne);
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, tampon1);
            GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, 0);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3);

            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glUseProgram(progGrains);
            GLES20.glUniform2f(uGrains[0], l, h);
            v[1] = etat.courant; v[2] = etat.voix; v[3] = etat.ecoute; v[4] = etat.parole;
            for (int i = 0; i < 5; i++) GLES20.glUniform1f(uGrains[1 + i], v[i]);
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
            EGL14.eglChooseConfig(ecran, new int[]{EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_NONE}, 0, cs, 0, 1, nb, 0);
            if (nb[0] < 1) throw new Exception("configuration");
            config = cs[0];
            contexte = EGL14.eglCreateContext(ecran, config, EGL14.EGL_NO_CONTEXT, new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
            if (contexte == null || contexte == EGL14.EGL_NO_CONTEXT) throw new Exception("contexte");
            surfaceNeuve();
            String nom = String.valueOf(GLES20.glGetString(GLES20.GL_RENDERER)), n = nom.toLowerCase(java.util.Locale.ROOT);
            carte = ", " + nom;
            if (mode == Avatar.VIVANT && (n.contains("swiftshader") || n.contains("llvmpipe") || n.contains("software"))) {
                rythme.jamais();                       // le processeur ferait tout le dessin : il doit rester libre pour la voix
                throw new Exception("pas de carte graphique");
            }

            progLogo = programme("logo.vert", "logo.frag", "p");
            progGrains = programme("points.vert", "points.frag", "s");
            uLogo = places(progLogo, "r", "t", "rot", "hp", "a", "l", "p", "f", "ond", "anneau", "centre", "relief", "zones", "nom", "onde", "hist", "m");
            uGrains = places(progGrains, "r", "t", "fl", "a", "l", "p");
            tampon1 = tampon(new float[]{-1, -1, 3, -1, -1, 3});
            float[] g = new float[GRAINS * 4];
            java.util.Random hasard = new java.util.Random(7);
            for (int i = 0; i < g.length; i++) g[i] = hasard.nextFloat();
            tampon2 = tampon(g);
            GLES20.glEnableVertexAttribArray(0);
            GLES20.glBlendFuncSeparate(GLES20.GL_ONE, GLES20.GL_ONE, GLES20.GL_ZERO, GLES20.GL_ONE);
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1);
            GLES20.glGenTextures(textures.length, textures, 0);
            for (int i = 0; i < textures.length; i++) texture(i, i < HISTOIRE ? CALQUES[i] : null);
            GLES20.glUseProgram(progLogo);
            for (int i = 0; i < textures.length; i++) GLES20.glUniform1i(uLogo[9 + i], i);
            int er = GLES20.glGetError();
            if (er != GLES20.GL_NO_ERROR) throw new Exception("dessin " + er);
        }

        private void surfaceNeuve() throws Exception {
            if (!marche) return;
            rythme.ecran(Math.min(vueL, vueH));
            finesse = impose > 0 ? impose : rythme.finesse();
            float k = Math.min(1f, finesse / (float) Math.max(1, Math.min(vueL, vueH)));
            l = vouluL = Math.max(2, Math.round(vueL * k));
            h = vouluH = Math.max(2, Math.round(vueH * k));
            if (cible != EGL14.EGL_NO_SURFACE) {
                EGL14.eglMakeCurrent(ecran, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                EGL14.eglDestroySurface(ecran, cible);
                cible = EGL14.EGL_NO_SURFACE;
            }
            surface.setDefaultBufferSize(l, h);
            cible = EGL14.eglCreateWindowSurface(ecran, config, surface, new int[]{EGL14.EGL_NONE}, 0);
            if (cible == null || cible == EGL14.EGL_NO_SURFACE || !EGL14.eglMakeCurrent(ecran, cible, cible, contexte)) {
                cible = EGL14.EGL_NO_SURFACE;
                throw new Exception("surface");
            }
            rythme.surfaceNeuve();
        }

        private void fermer() {
            if (ecran == EGL14.EGL_NO_DISPLAY) return;
            EGL14.eglMakeCurrent(ecran, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            if (cible != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(ecran, cible);
            if (contexte != null && contexte != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(ecran, contexte);
            EGL14.eglReleaseThread();                  // l'affichage est partagé avec Android : on ne le ferme pas
            ecran = EGL14.EGL_NO_DISPLAY;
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

        private void texture(int n, String fichier) throws Exception {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + n);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[n]);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            if (fichier == null) {
                GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, 64, 1, 0, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, ByteBuffer.allocateDirect(64));
                return;
            }
            Bitmap b = Avatar.dessin(getContext(), fichier);
            if (b == null) throw new Exception(fichier);
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0);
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
