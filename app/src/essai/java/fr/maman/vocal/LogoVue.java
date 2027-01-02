package fr.maman.vocal;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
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
import java.util.ArrayList;

/**
 * Le logo vivant et son décor (ciel, comètes, mer, message caché), dessinés par la carte graphique dans un seul fil à part, au rythme de l'écran.
 * L'écran, le toucher, le micro et les appels ne l'attendent jamais : chaque image est terminée avant d'être montrée,
 * et LogoRythme l'allège, ou l'arrête, si le téléphone n'est pas assez rapide.
 * Un seul moteur dessine pour toutes les vues : l'écran de Nour et le logo posé devant une autre application montrent toujours la même image.
 * Le décor autour du logo : « Nour vivante » (DecorPeintre : La Mecque, la mer, les 99 noms), ou l'ancien si ce téléphone ne peut pas, ou si le fils l'a choisi.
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
    private static final Handler main = new Handler(Looper.getMainLooper());

    private final boolean calme;                       // par-dessus une autre application : 30 images par seconde au maximum
    private final int mode;
    private final Ecoute ecoute;
    private final Suite suite;
    private Cible cible;
    private boolean fenetre = true, allume = true;
    private Runnable premiere;                         // à faire quand la première image est vraiment à l'écran

    LogoVue(Context c, boolean calme, int mode, Ecoute ecoute, Suite suite) {
        super(c);
        this.calme = calme;
        this.mode = mode;
        this.ecoute = ecoute;
        this.suite = suite;
        setSurfaceTextureListener(this);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Départs de l'animation jamais arrivés à la première image : si la carte graphique fait planter l'appli, on n'insiste pas. */
    static int departs(Context c) { return departs(c, false); }
    private static int departs(Context c, boolean vivant) { return c.getSharedPreferences("logo", Context.MODE_PRIVATE).getInt(vivant ? "departsVivant" : "departs", 0); }
    private static void departs(Context c, boolean vivant, int n) {
        android.content.SharedPreferences.Editor e = c.getSharedPreferences("logo", Context.MODE_PRIVATE).edit().putInt(vivant ? "departsVivant" : "departs", n);
        if (n > 0) e.commit(); else e.apply();         // écrit avant de commencer : un plantage ne laisse pas le temps
    }

    /** Le fils vient de choisir un décor dans le menu : on l'essaie tout de suite, même si ce téléphone n'y arrivait pas avant. */
    static void decorChoisi(Context c) {
        departs(c, true, 0);
        renonces = 0;
        presse = true;
        Moteur m = actuel;
        if (m != null) m.reveiller();
    }
    static void reveiller() { Moteur m = actuel; if (m != null) m.reveiller(); }
    /** L'intérieur du cercle : la photo choisie et ses lettres, ou la dame d'avant. textures : centre, relief, zones. Rend 2 avec une image déjà complète, 1 avec la photo, 0 sans. */
    static float interieur(Context app, int centre, int relief, int zones) {
        Bitmap b = Portrait.rond(app), r = b == null ? null : Avatar.dessin(app, "relief_photo.png"), z = r == null ? null : Avatar.dessin(app, "zones_photo.png");
        boolean photo = z != null, entier = photo && Portrait.entier(app);
        if (!photo) { b = Avatar.dessin(app, "centre.jpg"); r = Avatar.dessin(app, "relief.png"); z = Avatar.dessin(app, "zones.png"); }
        int[] t = {centre, relief, zones};
        Bitmap[] x = {b, r, z};
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        for (int i = 0; i < 3; i++) {
            if (x[i] == null) continue;
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t[i]);
            android.opengl.GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, x[i], 0);
            x[i].recycle();
        }
        return entier ? 2f : photo ? 1f : 0f;
    }
    private static volatile boolean presse = false;
    /** Le nouveau décor était trop lourd pour ce téléphone : combien de fois, et depuis quand (on réessaie de plus en plus tard). */
    private static volatile int renonces = 0;
    private static volatile long renonceA = 0;
    private static final long REESSAYER_MS = 10 * 60_000L;
    /** « Nour vivante », ou l'ancien décor ? */
    private static boolean vivantVoulu(Context c) {
        if (Avatar.decor(c) == DecorModele.ANCIEN || departs(c, true) >= Avatar.PLANTAGES_MAX) return false;
        int n = renonces;
        return n == 0 || SystemClock.elapsedRealtime() - renonceA > REESSAYER_MS * (1L << 2 * Math.min(4, n - 1));
    }

    /** Le moteur tourne déjà : une nouvelle vue montre l'image vivante presque tout de suite. */
    static boolean chaud() { Moteur m = actuel; return m != null && m.marche && m.leve; }

    void quandPremiere(Runnable r) { premiere = r; }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        android.view.Display e = getDisplay();
        allume = e == null || e.getState() != android.view.Display.STATE_OFF;
        dire();
    }

    // Écran éteint (ou téléphone à l'oreille) et fenêtre cachée : on ne dessine rien
    @Override protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        fenetre = v == View.VISIBLE;
        dire();
    }
    @Override public void onScreenStateChanged(int etat) {
        super.onScreenStateChanged(etat);
        allume = etat != View.SCREEN_STATE_OFF;
        dire();
    }
    private void dire() {
        Cible c = cible;
        if (c == null) return;
        c.visible = fenetre && allume;
        c.moteur.reveiller();
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture s, int l, int h) {
        cible = ajouter(new Cible(s, l, h, calme, ecoute, suite, fenetre && allume), getContext().getApplicationContext(), mode);
    }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int l, int h) { if (cible != null) cible.moteur.taille(cible, l, h); }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture s) {
        if (premiere == null || cible == null || !cible.dessinee) return;
        Runnable r = premiere;
        premiere = null;
        r.run();
    }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) {
        Cible c = cible;
        cible = null;
        if (c == null) return true;
        c.moteur.finir(c);
        main.postDelayed(s::release, 1500);            // le moteur la rend lui-même ; sinon, au plus tard maintenant
        return false;
    }

    /** Une vue qui montre le logo. */
    private static final class Cible {
        final SurfaceTexture surface;
        final boolean calme;
        final Ecoute ecoute;
        final Suite suite;
        Moteur moteur;
        volatile boolean visible, finie = false, dessinee = false;
        int vueL, vueH, vouluL, vouluH, l, h;          // la vue, l'image demandée, l'image vraiment dessinée
        int decale = 0;
        boolean montree = false;
        EGLSurface egl = EGL14.EGL_NO_SURFACE;

        Cible(SurfaceTexture s, int l, int h, boolean calme, Ecoute ecoute, Suite suite, boolean visible) {
            surface = s; vueL = l; vueH = h; this.calme = calme; this.ecoute = ecoute; this.suite = suite; this.visible = visible;
        }
    }

    private static volatile Moteur actuel;             // changé seulement dans le fil principal ou sous le verrou

    private static Cible ajouter(Cible c, Context app, int mode) {
        synchronized (LogoVue.class) {
            if (actuel == null || !actuel.marche || actuel.mode != mode) actuel = new Moteur(app, mode);
            c.moteur = actuel;
        }
        c.moteur.accueillir(c);
        return c;
    }

    private static final class Moteur implements Choreographer.FrameCallback, SensorEventListener {
        private static final int GRAINS = 650, ETOILES = 1100;
        private static final long RETARD_MS = 900;
        private static final String[] CALQUES = {"anneau.jpg", "centre.jpg", "relief.png", "zones.png", "nom.png", "onde.jpg"}, DECOR = {"fond.jpg", "details.png", "vagues.png", "mots.png"};
        private static final int HISTOIRE = CALQUES.length, FOND = HISTOIRE + 1, MOTS = FOND + 3, TOILE = FOND + 4;     // les calques, la voix des dernières secondes, le décor, le décor dessiné

        final Context app;
        final int mode, impose;                        // finesse imposée (essais) ; 0 = automatique
        private final HandlerThread boucle = new HandlerThread("logoVivant");
        private final Handler poste;
        volatile boolean marche = true, leve = false;
        // ------------------------ tout le reste : seulement dans le fil du moteur
        private final ArrayList<Cible> cibles = new ArrayList<>();
        private boolean mur = false, ouvert = false, compte = false;
        private int finesse = 0, faites = 0;
        private EGLDisplay ecran = EGL14.EGL_NO_DISPLAY;
        private EGLContext contexte = EGL14.EGL_NO_CONTEXT;
        private EGLConfig config;
        private int progLogo, progGrains, progDecor, progPose, progCiel, progMessage, progLueur, progRuban, progPoudre;
        private int triangle, carre, grains, etoiles, lettres, hasards, meches, nbLettres;
        private int toile = 0, toileL = 0, toileH = 0; // le décor, dessiné 30 fois par seconde au plus
        private long toileA = 0;
        private final int[] textures = new int[TOILE + 1], cote = new int[1];
        private int portraitVu = 0;                    // la photo montrée en ce moment (Portrait.version)
        private float photo = 0;                       // 2 : une image déjà complète
        private float[] visage = new float[4];
        private Lettres lettresOr;
        private final LettresOr or = new LettresOr();
        private int[] uLogo, uGrains, uDecor, uPose, uCiel, uMessage, uLueur, uPoudre;
        private final LogoEtat etat = new LogoEtat();
        private final LogoScene scene = new LogoScene(System.nanoTime());
        private final ByteBuffer histoire = ByteBuffer.allocateDirect(64);
        private final float[] v = new float[7], reflets = new float[8];
        private final float[] points = new float[Math.max(LogoScene.RUBAN_MAX, LogoScene.POUDRE_MAX) * LogoScene.CHAMPS];
        private final FloatBuffer envoi = ByteBuffer.allocateDirect(points.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        private long avant = 0, depuis = 0, energieVue = 0, endormiA = 0, capteurA = 0;
        private int images = 0, depuisJournal = 0, mesures = 0;
        private boolean dort = true, economie = false, capteur = false;
        private String carte = "";                    // le nom de la carte graphique, pour le dépannage
        private DecorPeintre peintre = null;          // « Nour vivante » ; null : l'ancien décor
        private DecorMonde monde = null;
        private long decorVuA = 0, petitA = 0;
        private boolean couche = false, compteVivant = false;     // la lumière se retire avant un autre décor ; quel décor est en train de démarrer

        Moteur(Context app, int mode) {
            this.app = app;
            this.mode = mode;
            impose = mode >= 100 ? mode : 0;
            boucle.start();
            poste = new Handler(boucle.getLooper());
            poste.postDelayed(() -> { mur = true; commencer(); }, RETARD_MS);        // d'abord l'écran et le toucher ; le logo vivant se prépare ensuite, derrière le logo fixe
        }

        // -------------------------------------------------------------- appelés par l'écran
        void accueillir(Cible c) {
            poste.post(() -> {
                if (!marche) { main.post(c.suite::fixe); return; }
                if (c.finie) return;
                cibles.add(c);
                if (!ouvert) { commencer(); return; }
                try { surfaceNeuve(c); } catch (Throwable e) { perdue(c, e); return; }
                repartir();
            });
        }
        void taille(Cible c, int l, int h) {
            poste.post(() -> {
                if (!marche || c.finie || (l == c.vueL && h == c.vueH)) return;
                c.vueL = l;
                c.vueH = h;
                if (!ouvert || !cibles.contains(c)) return;
                try { surfaceNeuve(c); } catch (Throwable e) { perdue(c, e); }
            });
        }
        void reveiller() { poste.post(this::repartir); }
        void finir(Cible c) {
            c.finie = true;
            poste.post(() -> {
                boolean la = cibles.remove(c);
                rendre(c);
                c.surface.release();
                if (la && cibles.isEmpty() && compte && !leve) { compte = false; departs(app, compteVivant, 0); }     // fermé proprement avant la première image
            });
        }

        private void repartir() {
            if (!marche || !ouvert || !dort || !unVisible()) return;
            dort = false;
            float dormi = endormiA == 0 ? 0f : (SystemClock.elapsedRealtime() - endormiA) / 1000f;
            if (leve) scene.reveil(dormi);
            if (peintre != null && leve && dormi > 20f) {
                monde.reveil();
                decorVuA = 0;
                if (dormi > 60f && !couche && DecorModele.choisir(Avatar.decor(app), heure()) != peintre.modele()) { scene.coucher(9f); couche = true; }      // l'heure a changé pendant le sommeil : l'autre décor se lève directement
            }
            avant = depuis = 0;
            images = 0;
            rythme.surfaceNeuve();                     // les premières images du réveil sont plus longues
            Choreographer.getInstance().postFrameCallback(this);
        }
        private boolean unVisible() { for (Cible c : cibles) if (c.visible && !c.finie) return true; return false; }

        private void commencer() {
            if (!marche || !mur || ouvert || cibles.isEmpty()) return;
            try {
                compte = true;
                compteVivant = vivantVoulu(app);
                departs(app, compteVivant, departs(app, compteVivant) + 1);
                ouvrir();
                ouvert = true;
                repartir();
            } catch (Throwable e) { echec(e); }
        }

        /** Une seule vue ne marche plus (elle vient peut-être de disparaître) : les autres continuent. */
        private void perdue(Cible c, Throwable e) {
            cibles.remove(c);
            rendre(c);
            if (c.finie) return;
            if (cibles.isEmpty()) { cibles.add(c); echec(e); return; }
            Log.w("LogoVivant", "une vue perdue : " + e.getMessage());
            main.post(c.suite::fixe);
        }

        private void echec(Throwable e) {
            if (!marche) return;
            marche = false;
            departs(app, compteVivant, 0);             // un arrêt propre, pas un plantage
            mesure = "sans mouvement (" + e.getMessage() + ")" + carte;
            Log.w("LogoVivant", mesure);
            for (Cible c : cibles) main.post(c.suite::fixe);
            ecouterCapteur(false);
            fermer();
            boucle.quitSafely();
        }

        // -------------------------------------------------------------- une image, au rythme de l'écran
        @Override public void doFrame(long ns) {
            if (!marche || dort) return;
            if (!unVisible()) { dort = true; endormiA = SystemClock.elapsedRealtime(); ecouterCapteur(false); return; }
            Choreographer.getInstance().postFrameCallback(this);
            boolean attentif = false, calme = true;
            Cible premiere = null;
            for (Cible c : cibles) if (c.visible) { attentif |= c.ecoute.oui(); calme &= c.calme; if (premiere == null) premiere = c; }
            boolean anime = etat.repos() < 300f && (scene.anime() || monde != null && monde.anime() || or.bouge());      // cinq minutes sans un mot : moins d'images, pour la batterie
            boolean vite = !calme && !economie && !rythme.lent() && (attentif || etat.vif() || etat.repos() < 20f || anime);
            long pause = vite ? 14_000_000L : calme && etat.repos() > 30f && !anime ? 62_000_000L : 30_000_000L;      // longue écoute de la télé : on économise la batterie
            if (avant != 0 && ns - avant < pause) return;
            float dt = avant == 0 ? 1 / 60f : (ns - avant) / 1e9f;
            avant = ns;
            etat.avancer(dt, Niveau.maintenant(), attentif);
            if (monde != null && monde.ardoises.occupe()) scene.patienter(4f);         // les ardoises écrivent un Nom : le message attend
            scene.avancer(dt, etat.repos(), calme, premiere.vueH / (float) Math.max(1, premiere.vueL));
            scene.glisser(dt);
            or.avancer(dt, etat.parle(), LogoScene.appel);
            if (monde != null) {
                monde.lieux.placer(premiere.vueH / (double) Math.max(1, premiere.vueL), monde.modele);
                monde.avancer(dt, scene, etat.repos(), calme, LogoScene.appel);
            }
            ecouterCapteur(!calme && !economie && leve);
            try {
                // peu d'images par seconde parce que rien ne presse : la carte graphique se met au ralenti, chaque image prend plus de temps sans rien gêner
                final boolean presses = vite || rythme.lent();
                final float part = presses ? 1f : pause > 40_000_000L ? 0.4f : 0.6f;
                if (peintre != null) peintre.part = part;
                if (leve) suivreDecor(ns, dt, premiere, presses);
                if (impose == 0 && rythme.finesse() != finesse) for (Cible c : new ArrayList<>(cibles)) surfaceNeuve(c);
                boolean juste = true;
                long debut = System.nanoTime();
                float ms = 0;
                for (Cible c : new ArrayList<>(cibles)) {
                    if (!c.visible || c.finie) continue;
                    try {
                        if (!EGL14.eglMakeCurrent(ecran, c.egl, c.egl, contexte)) surfaceNeuve(c);
                        image(c, ns);
                        GLES20.glFinish();             // l'image est finie avant d'être donnée à l'écran : lui n'attend jamais
                        if (ms == 0) ms = (System.nanoTime() - debut) / 1e6f;
                        if (!EGL14.eglSwapBuffers(ecran, c.egl) && !c.finie) surfaceNeuve(c);
                    } catch (Throwable e) {
                        if (c.finie) continue;         // elle vient de disparaître
                        perdue(c, e);
                        if (!marche) return;
                        continue;
                    }
                    c.dessinee = true;
                    // Android remet parfois l'image à la taille de l'écran (retour dans l'appli) : on redemande la nôtre
                    boolean bonne = Math.abs(c.l - c.vouluL) < 9 && Math.abs(c.h - c.vouluH) < 9;
                    juste &= bonne;
                    c.decale = bonne ? 0 : c.decale + 1;
                    if (c.decale == 3 || c.decale % 120 == 119) surfaceNeuve(c);
                    if (leve && !c.montree) { c.montree = true; main.post(c.suite::vivant); }
                }
                faites++;
                if (impose == 0 && juste && faites > 1) {          // la toute première image prépare la carte graphique : elle ne compte pas
                    if (rythme.image(ms * part, SystemClock.elapsedRealtime())) Log.i("LogoVivant", "finesse " + rythme.finesse() + " (avant : " + Math.round(rythme.moyenne() * 10) / 10f + " ms par image)");
                    if (rythme.arrete() && peintre != null) { renoncer("trop lent, " + Math.round(rythme.moyenne()) + " ms par image"); return; }
                    if (rythme.arrete()) throw new Exception("téléphone trop lent : " + Math.round(rythme.moyenne()) + " ms par image");
                }
                if (!leve && faites > 3 && (impose > 0 || rythme.pret())) {
                    leve = true;
                    compte = false;
                    departs(app, compteVivant, 0);
                    scene.lever();                     // la lumière se lève au moment où le logo vivant apparaît
                    for (Cible c : cibles) if (!c.montree) { c.montree = true; main.postDelayed(c.suite::vivant, 60); }
                }
                compter(ns, ms, premiere);
            } catch (Throwable e) { echec(e); }
        }

        // -------------------------------------------------------------- quel décor ?
        private static int heure() { return java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY); }

        /** Le décor suit l'heure ou le choix du menu : ses images arrivent, la lumière se retire dans le logo, puis l'autre décor se lève. */
        private void suivreDecor(long ns, float dt, Cible c, boolean presses) throws Exception {
            boolean choisi = presse;
            if (choisi || ns - decorVuA > 5_000_000_000L) {
                decorVuA = ns;
                presse = false;
                if (choisi) rate = null;
                boolean vivant = vivantVoulu(app);
                if (vivant != (peintre != null)) { recommencer(); return; }      // de l'ancien décor au nouveau, ou l'inverse
                if (vivant) {
                    DecorModele voulu = DecorModele.choisir(Avatar.decor(app), heure());
                    if (voulu != rate && voulu != (peintre.prochain() == null ? peintre.modele() : peintre.prochain())) { peintre.demander(voulu == peintre.modele() ? null : voulu); direct = choisi; }
                }
            }
            if (peintre == null) return;
            // une image vraiment trop petite, et qui ne grandira plus : l'ancien décor sera plus beau sur ce téléphone
            if (!presses || impose > 0 || rythme.finesse() >= Math.min(600, Math.min(c.vueL, c.vueH))) petitA = 0;
            else if (petitA == 0) petitA = ns;
            else if (ns - petitA > (rythme.aise() ? 30_000_000_000L : 6_000_000_000L)) { renoncer("l'image devient trop petite, " + rythme.finesse()); return; }
            if (peintre.prochain() == null) { if (couche) { couche = false; scene.lever(); } return; }
            try { if (!peintre.pret()) return; } catch (Throwable e) {          // une de ses images manque : on garde celui-ci
                rate = peintre.prochain();
                Journal.note(app, "décor « " + rate.nom + " » impossible : " + e.getMessage());
                peintre.demander(null);
                return;
            }
            if (!couche && !direct && (etat.repos() < 15f || monde.ardoises.occupe() || scene.message >= 0f)) return;      // jamais pendant que Nour parle ou qu'un Nom s'écrit
            couche = true;
            if (!scene.coucher(dt)) return;
            compteVivant = true;
            departs(app, true, departs(app, true) + 1);
            try { peintre.installer(); } catch (Throwable e) { renoncer("un dessin refusé, " + e.getMessage()); return; }
            departs(app, true, 0);
            monde.habiter(peintre.modele());
            monde.lieux.placer(c.vueH / (double) Math.max(1, c.vueL), monde.modele);
            rythme.surfaceNeuve();
            couche = direct = false;
            scene.lever();
            Log.i("LogoVivant", "décor : " + peintre.modele().nom);
        }
        private boolean direct = false;                // choisi dans le menu : sans attendre
        private DecorModele rate = null;               // ses images ne se lisent pas : on ne le redemande pas sans arrêt

        /** Ce téléphone n'y arrive pas : l'ancien décor revient, et on réessaiera plus tard. */
        private void renoncer(String pourquoi) throws Exception {
            renonces++;
            renonceA = SystemClock.elapsedRealtime();
            departs(app, true, 0);                     // un arrêt propre, pas un plantage
            Journal.note(app, "décor « Nour vivante » : " + pourquoi + carte + ". L'ancien décor revient");
            rythme.recommencer();
            recommencer();
        }

        /** Tout le dessin repart de zéro, avec l'autre décor. Les vues ne changent pas. */
        private void recommencer() throws Exception {
            fermer();
            compte = true;
            compteVivant = vivantVoulu(app);
            departs(app, compteVivant, departs(app, compteVivant) + 1);
            leve = false;
            faites = 0;
            petitA = 0;
            couche = direct = false;
            scene.coucher(9f);
            ouvrir();
            avant = depuis = 0;
            images = 0;
        }

        private void compter(long ns, float ms, Cible c) {
            images++;
            if (depuis == 0) { depuis = ns; images = 0; }
            if (ns - depuis >= 3_000_000_000L) {
                String m = Math.round(images * 1e9f / (ns - depuis)) + " images par seconde, " + c.l + " x " + c.h + " (" + (peintre == null ? "ancien décor " + toileL : peintre.modele().nom + " " + peintre.largeur() + ", " + Math.round(peintre.moyenne() * 10) / 10f + " ms") + "), "
                        + Math.round((impose == 0 ? rythme.moyenne() : ms) * 10) / 10f + " ms par image";
                if (depuisJournal++ % 10 == 0) Log.i("LogoVivant", m);
                mesure = m + carte;
                if (leve && ++mesures == 6) Journal.note(app, "logo : " + mesure);        // une fois par démarrage : pour comprendre, si un jour ça rame
                depuis = ns;
                images = 0;
            }
            if (ns - energieVue > 10_000_000_000L) {   // batterie économisée, ou téléphone chaud : deux fois moins d'images
                energieVue = ns;
                PowerManager p = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
                economie = p != null && (p.isPowerSaveMode() || Build.VERSION.SDK_INT >= 29 && p.getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_MODERATE);
            }
        }

        private void image(Cible c, long ns) throws Exception {
            // la vraie taille de l'image en cours (elle change un instant après la demande)
            if (EGL14.eglQuerySurface(ecran, c.egl, EGL14.EGL_WIDTH, cote, 0) && cote[0] > 0) c.l = cote[0];
            if (EGL14.eglQuerySurface(ecran, c.egl, EGL14.EGL_HEIGHT, cote, 0) && cote[0] > 0) c.h = cote[0];
            int l = c.l, h = c.h;
            if (peintre != null) { peintre.image(etat, scene, monde, or, l, h, ns); return; }
            float e = h / (float) Math.max(1, l), vue = scene.etoiles();
            v[0] = etat.t; v[1] = etat.angle; v[2] = etat.phase; v[3] = etat.voix; v[4] = etat.ecoute; v[5] = etat.parole; v[6] = etat.fusion;

            decor(l, h, e, ns);
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
            GLES20.glViewport(0, 0, l, h);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
            GLES20.glDisable(GLES20.GL_BLEND);
            GLES20.glUseProgram(progPose);
            lier(0, TOILE);
            GLES20.glUniform2f(uPose[0], l, h);
            GLES20.glUniform1i(uPose[1], 0);
            triangle();

            GLES20.glEnable(GLES20.GL_BLEND);
            lumiere();
            if (vue > 0f) {                            // les étoiles, la lueur des mots, les comètes qui passent derrière Nour
                GLES20.glUseProgram(progCiel);
                GLES20.glUniform2f(uCiel[0], l, h);
                GLES20.glUniform2f(uCiel[1], scene.inclX, scene.inclY);
                GLES20.glUniform1f(uCiel[2], scene.t);
                GLES20.glUniform1f(uCiel[3], etat.moyenne);
                GLES20.glUniform1f(uCiel[4], vue);
                GLES20.glUniform1f(uCiel[5], scene.mot());
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, etoiles);
                GLES20.glVertexAttribPointer(0, 4, GLES20.GL_FLOAT, false, 0, 0);
                GLES20.glDrawArrays(GLES20.GL_POINTS, 0, ETOILES);
                if (scene.message >= 0f) {
                    GLES20.glUseProgram(progLueur);
                    lier(0, MOTS);
                    GLES20.glUniform2f(uLueur[0], l, h);
                    GLES20.glUniform2f(uLueur[1], scene.inclX, scene.inclY);
                    GLES20.glUniform1f(uLueur[2], scene.message);
                    GLES20.glUniform1f(uLueur[3], vue);
                    GLES20.glUniform1i(uLueur[4], 0);
                    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, carre);
                    GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, 0);
                    GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
                }
                cometes(false, l, h, e);
            }

            GLES20.glBlendFuncSeparate(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO, GLES20.GL_ONE);
            if (Portrait.version(app) != portraitVu) { portraitVu = Portrait.version(app); photo = interieur(app, textures[1], textures[2], textures[3]); visage = Portrait.visage(app); lettresOr.lire(app, or); }
            GLES20.glUseProgram(progLogo);
            GLES20.glUniform1f(uLogo[11 + HISTOIRE], Math.min(1f, photo));
            GLES20.glUniform1f(uLogo[12 + HISTOIRE], photo > 1.5f ? 1f : 0f);
            GLES20.glUniform4fv(uLogo[13 + HISTOIRE], 1, visage, 0);
            for (int i = 0; i <= HISTOIRE; i++) lier(i, i);            // la dernière : l'unité de la voix reste active
            histoire.clear();
            histoire.put(etat.histoire).position(0);
            GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, 64, 1, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, histoire);
            GLES20.glUniform2f(uLogo[0], l, h);
            for (int i = 0; i < 7; i++) GLES20.glUniform1f(uLogo[1 + i], v[i]);
            GLES20.glUniform4fv(uLogo[8], 1, etat.syllabes, 0);
            GLES20.glUniform1f(uLogo[10 + HISTOIRE], etat.moyenne);
            triangle();

            lumiere();
            GLES20.glUseProgram(progGrains);
            GLES20.glUniform2f(uGrains[0], l, h);
            v[1] = etat.courant; v[2] = etat.voix; v[3] = etat.ecoute; v[4] = etat.parole;
            for (int i = 0; i < 5; i++) GLES20.glUniform1f(uGrains[1 + i], v[i]);
            GLES20.glUniform1f(uGrains[6], photo > 1.5f ? 1f : 0f);
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, grains);
            GLES20.glVertexAttribPointer(0, 4, GLES20.GL_FLOAT, false, 0, 0);
            GLES20.glDrawArrays(GLES20.GL_POINTS, 0, GRAINS);
            if (photo > 1.5f) lettresOr.dessiner(or, etat, l, h);

            if (vue > 0f) {                            // les étoiles du message et les comètes qui tournent autour de Nour : devant
                GLES20.glUseProgram(progMessage);
                GLES20.glUniform2f(uMessage[0], l, h);
                GLES20.glUniform2f(uMessage[1], scene.inclX, scene.inclY);
                GLES20.glUniform1f(uMessage[2], scene.t);
                GLES20.glUniform1f(uMessage[3], scene.message >= 0f ? scene.message : -9f);
                GLES20.glUniform1f(uMessage[4], vue);
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, lettres);
                GLES20.glVertexAttribPointer(0, 4, GLES20.GL_FLOAT, false, 0, 0);
                GLES20.glEnableVertexAttribArray(1);
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, hasards);
                GLES20.glVertexAttribPointer(1, 4, GLES20.GL_FLOAT, false, 0, 0);
                GLES20.glDrawArrays(GLES20.GL_POINTS, 0, nbLettres);
                GLES20.glDisableVertexAttribArray(1);
                cometes(true, l, h, e);
            }
        }

        /** Le ciel et la mer, dans une image à part : 30 fois par seconde suffisent. */
        private void decor(int l, int h, float e, long ns) throws Exception {
            float k = Math.min(1f, 1080f / Math.min(l, h));
            if (Math.min(l, h) <= 1080) k = 0.85f;
            int dl = Math.max(2, Math.round(l * k)), dh = Math.max(2, Math.round(h * k));
            boolean neuve = Math.abs(dl - toileL) > 2 || Math.abs(dh - toileH) > 2;
            if (!neuve && toileA != 0 && ns - toileA < 28_000_000L && scene.aube() >= 1f) return;
            if (neuve) {
                if (toile == 0) { int[] b = new int[1]; GLES20.glGenFramebuffers(1, b, 0); toile = b[0]; }
                lier(0, TOILE);
                GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, dl, dh, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, toile);
                GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, textures[TOILE], 0);
                int et = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER);
                if (et != GLES20.GL_FRAMEBUFFER_COMPLETE) throw new Exception("toile " + et);
                toileL = dl;
                toileH = dh;
            }
            toileA = ns;
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, toile);
            GLES20.glViewport(0, 0, toileL, toileH);
            GLES20.glDisable(GLES20.GL_BLEND);
            GLES20.glUseProgram(progDecor);
            for (int i = 0; i < 3; i++) { lier(i, FOND + i); GLES20.glUniform1i(uDecor[14 + i], i); }
            scene.reflets(reflets, e);
            GLES20.glUniform2f(uDecor[0], toileL, toileH);
            GLES20.glUniform1f(uDecor[1], scene.t);
            GLES20.glUniform1f(uDecor[2], etat.voix);
            GLES20.glUniform1f(uDecor[3], etat.ecoute);
            GLES20.glUniform1f(uDecor[4], etat.parole);
            GLES20.glUniform1f(uDecor[5], etat.moyenne);
            GLES20.glUniform4fv(uDecor[6], 1, etat.syllabes, 0);
            GLES20.glUniform2f(uDecor[7], scene.inclX, scene.inclY);
            GLES20.glUniform4fv(uDecor[8], 1, reflets, 0);
            GLES20.glUniform4fv(uDecor[9], 1, reflets, 4);
            GLES20.glUniform1f(uDecor[10], scene.aube());
            GLES20.glUniform1f(uDecor[11], scene.jour);
            GLES20.glUniform1f(uDecor[12], scene.pluie());
            GLES20.glUniform1f(uDecor[13], scene.mot());
            triangle();
        }

        private void cometes(boolean devant, int l, int h, float e) {
            int n = scene.ruban(points, devant, e);
            if (n == 0) return;
            GLES20.glUseProgram(progRuban);
            meches(n);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, n);
            n = scene.poudre(points, devant, e);
            GLES20.glUseProgram(progPoudre);
            GLES20.glUniform2f(uPoudre[0], l, h);
            meches(n);
            GLES20.glDrawArrays(GLES20.GL_POINTS, 0, n);
            GLES20.glDisableVertexAttribArray(1);
        }
        private void meches(int n) {
            envoi.clear();
            envoi.put(points, 0, n * LogoScene.CHAMPS).position(0);
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, meches);
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, n * LogoScene.CHAMPS * 4, envoi, GLES20.GL_STREAM_DRAW);
            GLES20.glVertexAttribPointer(0, 4, GLES20.GL_FLOAT, false, LogoScene.CHAMPS * 4, 0);
            GLES20.glEnableVertexAttribArray(1);
            GLES20.glVertexAttribPointer(1, 1, GLES20.GL_FLOAT, false, LogoScene.CHAMPS * 4, 16);
        }

        private void triangle() {
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, triangle);
            GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, 0);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3);
        }
        private void lumiere() { GLES20.glBlendFuncSeparate(GLES20.GL_ONE, GLES20.GL_ONE, GLES20.GL_ZERO, GLES20.GL_ONE); }
        private void lier(int unite, int n) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unite);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[n]);
        }

        // -------------------------------------------------------------- le téléphone penche : le décor a de la profondeur
        private void ecouterCapteur(boolean oui) {
            if (oui == capteur) return;
            capteur = oui;
            SensorManager m = (SensorManager) app.getSystemService(Context.SENSOR_SERVICE);
            if (m == null) return;
            if (!oui) { m.unregisterListener(this); scene.plusDeCapteur(); return; }
            Sensor s = m.getDefaultSensor(Sensor.TYPE_GRAVITY);
            if (s == null) s = m.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (s != null) m.registerListener(this, s, SensorManager.SENSOR_DELAY_UI, poste);
        }
        @Override public void onSensorChanged(SensorEvent ev) {
            float dt = capteurA == 0 ? 0.06f : (ev.timestamp - capteurA) / 1e9f;
            capteurA = ev.timestamp;
            if (capteur) scene.penche(ev.values[0], ev.values[1], dt);
        }
        @Override public void onAccuracyChanged(Sensor s, int a) { }

        // -------------------------------------------------------------- préparation
        private void ouvrir() throws Exception {
            if (compteVivant) {
                try {
                    ouvrirEcran();
                    DecorModele m = DecorModele.choisir(Avatar.decor(app), heure());
                    Hasard hasard = new Hasard(System.nanoTime());
                    monde = new DecorMonde(hasard);
                    monde.habiter(m);
                    peintre = new DecorPeintre(app, m, hasard);
                    presse = false;
                    return;
                } catch (SansCarte | SansSurface e) { throw e; }      // l'ancien décor ne marcherait pas mieux
                catch (Throwable e) {                  // cette carte graphique ne veut pas de ce décor-là : l'ancien, tout de suite
                    renonces++;
                    renonceA = SystemClock.elapsedRealtime();
                    Journal.note(app, "décor « Nour vivante » impossible : " + e.getMessage() + carte + ". L'ancien décor revient");
                    fermer();
                    departs(app, true, 0);
                    compteVivant = false;
                    departs(app, false, departs(app, false) + 1);
                }
            }
            ouvrirEcran();
            ouvrirAncien();
        }
        private static final class SansCarte extends Exception { SansCarte() { super("pas de carte graphique"); } }
        private static final class SansSurface extends Exception { SansSurface() { super("surface"); } }

        private void ouvrirEcran() throws Exception {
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
            boolean une = false;
            for (Cible c : new ArrayList<>(cibles)) {
                try { surfaceNeuve(c); } catch (Throwable e) { if (cibles.size() > 1) perdue(c, e); }      // l'une d'elles vient peut-être de disparaître
                une |= c.egl != EGL14.EGL_NO_SURFACE;
            }
            if (!une) throw new SansSurface();
            String nom = String.valueOf(GLES20.glGetString(GLES20.GL_RENDERER)), n = nom.toLowerCase(java.util.Locale.ROOT);
            carte = ", " + nom;
            if (mode == Avatar.VIVANT && (n.contains("swiftshader") || n.contains("llvmpipe") || n.contains("software"))) {
                rythme.jamais();                       // le processeur ferait tout le dessin : il doit rester libre pour la voix
                throw new SansCarte();
            }
        }

        private void ouvrirAncien() throws Exception {
            toile = toileL = toileH = 0;
            toileA = 0;
            portraitVu = 0;                            // des images neuves : celles d'avant
            photo = 0;
            progLogo = programme("logo.vert", "logo.frag", "p");
            progGrains = programme("points.vert", "points.frag", "s");
            progDecor = programme("logo.vert", "decor.frag", "p");
            progPose = programme("logo.vert", "pose.frag", "p");
            progCiel = programme("ciel.vert", "ciel.frag", "s");
            progMessage = programme("message.vert", "ciel.frag", "c", "s");
            progLueur = programme("lueur.vert", "lueur.frag", "p");
            progRuban = programme("ruban.vert", "ruban.frag", "q", "g");
            progPoudre = programme("poudre.vert", "poudre.frag", "q", "g");
            uLogo = places(progLogo, "r", "t", "rot", "hp", "a", "l", "p", "f", "ond", "anneau", "centre", "relief", "zones", "nom", "onde", "hist", "m", "photo", "entier", "face");
            uGrains = places(progGrains, "r", "t", "fl", "a", "l", "p", "entier");
            uDecor = places(progDecor, "r", "t", "a", "l", "p", "m", "ond", "incl", "c1", "c2", "aube", "jour", "or_", "mot", "fond", "details", "vagues");
            uPose = places(progPose, "r", "decor");
            uCiel = places(progCiel, "r", "incl", "t", "m", "vue", "mot");
            uMessage = places(progMessage, "r", "incl", "t", "tm", "vue");
            uLueur = places(progLueur, "r", "incl", "tm", "vue", "mots");
            uPoudre = places(progPoudre, "r");
            triangle = tampon(new float[]{-1, -1, 3, -1, -1, 3});
            carre = tampon(new float[]{0, 0, 1, 0, 0, 1, 1, 1});
            lettresOr = new Lettres(programme("mot.vert", "mot.frag", "p"), programme("paillettes.vert", "paillettes.frag", "c", "g"), carre);
            java.util.Random hasard = new java.util.Random(7);
            grains = tampon(auHasard(hasard, GRAINS));
            float[] g = auHasard(hasard, ETOILES);
            g[0] = -1f;                                // la première : la grande étoile
            etoiles = tampon(g);
            float[] m = message();
            nbLettres = m.length / 4;
            lettres = tampon(m);
            hasards = tampon(auHasard(hasard, nbLettres));
            int[] b = new int[1];
            GLES20.glGenBuffers(1, b, 0);
            meches = b[0];
            GLES20.glEnableVertexAttribArray(0);
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1);
            GLES20.glGenTextures(textures.length, textures, 0);
            for (int i = 0; i < textures.length; i++) texture(i, i < HISTOIRE ? CALQUES[i] : i >= FOND && i < TOILE ? DECOR[i - FOND] : null);
            GLES20.glUseProgram(progLogo);
            for (int i = 0; i <= HISTOIRE; i++) GLES20.glUniform1i(uLogo[9 + i], i);
            int er = GLES20.glGetError();
            if (er != GLES20.GL_NO_ERROR) throw new Exception("dessin " + er);
        }

        private void surfaceNeuve(Cible c) throws Exception {
            if (!marche || c.finie) return;
            rythme.ecran(Math.min(c.vueL, c.vueH));
            finesse = impose > 0 ? impose : rythme.finesse();
            float k = Math.min(1f, finesse / (float) Math.max(1, Math.min(c.vueL, c.vueH)));
            c.l = c.vouluL = Math.max(2, Math.round(c.vueL * k));
            c.h = c.vouluH = Math.max(2, Math.round(c.vueH * k));
            rendre(c);
            c.surface.setDefaultBufferSize(c.l, c.h);
            c.egl = EGL14.eglCreateWindowSurface(ecran, config, c.surface, new int[]{EGL14.EGL_NONE}, 0);
            if (c.egl == null || c.egl == EGL14.EGL_NO_SURFACE || !EGL14.eglMakeCurrent(ecran, c.egl, c.egl, contexte)) {
                c.egl = EGL14.EGL_NO_SURFACE;
                throw new Exception("surface");
            }
            rythme.surfaceNeuve();
        }

        private void rendre(Cible c) {
            if (ecran == EGL14.EGL_NO_DISPLAY || c.egl == EGL14.EGL_NO_SURFACE) return;
            EGL14.eglMakeCurrent(ecran, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            EGL14.eglDestroySurface(ecran, c.egl);
            c.egl = EGL14.EGL_NO_SURFACE;
        }

        private void fermer() {
            if (peintre != null) peintre.fermer();
            peintre = null;
            monde = null;
            if (ecran == EGL14.EGL_NO_DISPLAY) return;
            for (Cible c : cibles) rendre(c);
            EGL14.eglMakeCurrent(ecran, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            if (contexte != null && contexte != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(ecran, contexte);
            EGL14.eglReleaseThread();                  // l'affichage est partagé avec Android : on ne le ferme pas
            ecran = EGL14.EGL_NO_DISPLAY;
        }

        private static float[] auHasard(java.util.Random r, int n) {
            float[] g = new float[n * 4];
            for (int i = 0; i < g.length; i++) g[i] = r.nextFloat();
            return g;
        }

        /** La place de chaque étoile dans les mots « Maman je t'aime » : x, y, force, coeur. */
        private float[] message() throws Exception {
            byte[] o = lire("message.bin");
            float[] f = new float[o.length / 2];
            for (int i = 0; i < f.length; i++) f[i] = ((o[2 * i] & 0xff) << 8 | o[2 * i + 1] & 0xff) / 65535f * (i % 4 == 1 ? 0.25f : 1f);
            return f;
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
            lier(0, n);
            boolean vagues = "vagues.png".equals(fichier);         // la houle se répète sans fin
            int bord = vagues ? GLES20.GL_REPEAT : GLES20.GL_CLAMP_TO_EDGE;
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, bord);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, bord);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, vagues ? GLES20.GL_LINEAR_MIPMAP_LINEAR : GLES20.GL_LINEAR);
            if (n == TOILE) return;
            if (fichier == null) {
                GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, 64, 1, 0, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, ByteBuffer.allocateDirect(64));
                return;
            }
            Bitmap b = Avatar.dessin(app, fichier);
            if (b == null) throw new Exception(fichier);
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0);
            b.recycle();
            if (vagues) GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D);
        }

        private int programme(String v, String f, String... attributs) throws Exception {
            int p = GLES20.glCreateProgram();
            GLES20.glAttachShader(p, code(GLES20.GL_VERTEX_SHADER, v));
            GLES20.glAttachShader(p, code(GLES20.GL_FRAGMENT_SHADER, f));
            for (int i = 0; i < attributs.length; i++) GLES20.glBindAttribLocation(p, i, attributs[i]);
            GLES20.glLinkProgram(p);
            int[] ok = new int[1];
            GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
            if (ok[0] == 0) throw new Exception(v + " " + f + " " + GLES20.glGetProgramInfoLog(p));
            return p;
        }

        private byte[] lire(String fichier) throws Exception {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            try (InputStream i = app.getAssets().open("logo/" + fichier)) {
                byte[] b = new byte[8192];
                for (int n; (n = i.read(b)) > 0; ) o.write(b, 0, n);
            }
            return o.toByteArray();
        }

        private int code(int genre, String fichier) throws Exception {
            int s = GLES20.glCreateShader(genre);
            GLES20.glShaderSource(s, sansAccents(new String(lire(fichier), "UTF-8")));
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
