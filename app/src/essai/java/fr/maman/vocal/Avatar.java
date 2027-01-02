package fr.maman.vocal;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;
import android.widget.FrameLayout;

import java.io.File;
import java.io.InputStream;

/** Appli de test : le logo Nour vivant, à la place du visage. Il suit la vraie voix de l'assistante (Niveau). */
final class Avatar {
    private Avatar() { }

    static final int VIVANT = 0, FIXE = 1;              // pour les essais : 2 = même sans carte graphique, 100 et plus = finesse imposée
    static final int PLANTAGES_MAX = 2;

    private static int mode(Context c) { return c.getSharedPreferences("logo", Context.MODE_PRIVATE).getInt("mode", VIVANT); }
    /** Sans mouvement : choisi dans le menu, ou parce que le préparer a déjà fait planter l'appli. */
    static boolean fixe(Context c) { return mode(c) == FIXE || LogoVue.departs(c) >= PLANTAGES_MAX; }

    /** Menu du fils : le logo bouge, ou reste sans mouvement. */
    static void changer(Context c, View logo) {
        boolean rallume = fixe(c);
        c.getSharedPreferences("logo", Context.MODE_PRIVATE).edit().putInt("mode", rallume ? VIVANT : FIXE).putInt("departs", 0).apply();
        if (rallume) LogoVue.rythme.recommencer();
        if (logo instanceof Cadre) ((Cadre) logo).appliquer();
    }

    /** Le décor autour du logo (DecorModele) : 0 selon l'heure, 1 à 5 toujours le même, 9 l'ancien. */
    static int decor(Context c) { return c.getSharedPreferences("ecran", Context.MODE_PRIVATE).getInt("decor", DecorModele.SELON_HEURE); }
    static void decor(Context c, int choix) {
        c.getSharedPreferences("ecran", Context.MODE_PRIVATE).edit().putInt("decor", choix).apply();
        LogoVue.decorChoisi(c);
    }

    /** Le logo en plein écran. calme : par-dessus une vidéo ou un appel, il travaille moins. */
    static View creer(Context c, boolean calme) { menage(c.getApplicationContext()); return new Cadre(c, calme); }

    static Bitmap dessin(Context c, String fichier) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        o.inPremultiplied = false;
        try (InputStream i = c.getAssets().open("logo/" + fichier)) { return BitmapFactory.decodeStream(i, null, o); }
        catch (Exception e) { return null; }
    }

    /** Une photo vient d'être choisie, recadrée ou enlevée : le logo la montre tout de suite. */
    static void portrait(Context c, View logo) {
        LogoVue.reveiller();
        if (logo instanceof Cadre) ((Cadre) logo).fixe.invalidate();
    }

    static String diagnostic() { return "Logo : " + LogoVue.mesure; }

    /** Fait r dès que l'image du logo est vraiment à l'écran (à peine le temps d'une image si le logo vivant tourne déjà). */
    static void quandPret(View logo, Runnable r) {
        if (logo instanceof Cadre && ((Cadre) logo).attendre(r)) return;
        logo.postOnAnimation(() -> logo.postOnAnimation(r));
    }

    /** Un appel est en cours ou sonne : pas de message caché dans le ciel. */
    static void appel(boolean oui) { LogoScene.appel = oui; }
    /** Les deux mots du haut de la page sont visibles : aucun Nom ne passe dessous. */
    static void mots(boolean oui) { LogoScene.mots = oui; }

    /** Le logo sans mouvement est devant au début : pas d'écran vide, et il reste là si l'animation ne peut pas marcher. */
    private static final class Cadre extends FrameLayout implements LogoVue.Suite {
        private final boolean calme;
        private final Fixe fixe;
        private LogoVue vivant;

        Cadre(Context c, boolean calme) {
            super(c);
            this.calme = calme;
            setBackgroundColor(Color.BLACK);
            fixe = new Fixe(c);
            addView(fixe);
            appliquer();
        }

        void appliquer() {
            int m = mode(getContext());
            boolean plante = vivant == null && !LogoVue.chaud() && LogoVue.departs(getContext()) >= PLANTAGES_MAX;
            boolean veut = m != FIXE && !plante && (m >= 100 || LogoVue.rythme.reessayer(SystemClock.elapsedRealtime()));
            if (veut && vivant == null) {
                fixe.montrer(!LogoVue.chaud(), false);  // le moteur tourne déjà : l'image vivante arrive tout de suite, sans passer par l'image fixe
                vivant = new LogoVue(getContext(), calme, m, () -> MainActivity.ecran != null && MainActivity.ecran.entend(), this);
                addView(vivant, 0);                    // derrière le logo fixe, jusqu'à ce qu'il soit prêt
            } else if (!veut) {
                if (m == FIXE) LogoVue.mesure = "sans mouvement (choisi dans le menu)";
                else if (plante) LogoVue.mesure = "sans mouvement (l'appli s'est arrêtée deux fois en le préparant)";
                fixe();
            }
        }

        boolean attendre(Runnable r) {
            if (vivant == null || !LogoVue.chaud()) return false;
            vivant.quandPremiere(r);
            return true;
        }

        @Override public void vivant() {
            if (vivant != null && fixe.getVisibility() == VISIBLE) fixe.animate().alpha(0f).setDuration(350).withEndAction(() -> { if (vivant != null) fixe.montrer(false, false); }).start();
        }
        @Override public void fixe() {
            fixe.animate().cancel();
            fixe.setAlpha(1f);
            fixe.montrer(true, true);
            LogoVue v = vivant;
            vivant = null;
            if (v != null) removeView(v);
        }

        @Override protected void onWindowVisibilityChanged(int v) {
            super.onWindowVisibilityChanged(v);
            if (v == VISIBLE && vivant == null && fixe != null) post(this::appliquer);     // le téléphone était trop occupé : on réessaie plus tard
        }
    }

    /** Le dessin d'origine, à la même place et à la même taille que le logo vivant. Sans carte graphique : avec son décor, sans mouvement. */
    private static final class Fixe extends View {
        private static Bitmap logo, fond;              // partagés : le logo posé devant une autre application arrive tout de suite
        private static int utilisent = 0;
        private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG), clair = new Paint(Paint.FILTER_BITMAP_FLAG), noir = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Rect de = new Rect();
        private final RectF place = new RectF();
        private boolean montre = false, decor = false, attache = false;

        Fixe(Context c) {
            super(c);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            setVisibility(GONE);
            clair.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
        }

        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); attache = true; compter(); }
        @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); attache = false; compter(); }
        private boolean compte = false;
        private void compter() {
            boolean sert = montre && attache;
            if (sert == compte) return;
            compte = sert;
            utilisent += sert ? 1 : -1;
            if (utilisent > 0 || decor) return;        // plus personne ne les montre : la mémoire est rendue (sauf si ce téléphone n'a que l'image fixe)
            logo = fond = rond = mots = null;
            rondVu = 0;
        }

        void montrer(boolean oui, boolean avecDecor) {
            montre = oui;
            decor = avecDecor;
            compter();
            if (oui) {
                if (logo == null) logo = dessin(getContext(), "fixe.jpg");
                if (decor && fond == null) fond = dessin(getContext(), "fond.jpg");
            }
            setVisibility(oui ? VISIBLE : GONE);
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            if (logo == null) return;
            float l = getWidth(), h = getHeight(), z = Math.min(l, h * 0.8f) / 1335f, x = l / 2f, y = h * LogoScene.CENTRE;
            boolean complet = decor && fond != null;
            if (complet) {                             // le ciel puis la mer : l'horizon au même endroit que dans le décor vivant
                int hz = Math.round(fond.getHeight() * 0.7188f);
                de.set(0, 0, fond.getWidth(), hz);
                place.set(0, 0, l, h * 0.735f);
                c.drawBitmap(fond, de, place, p);
                de.set(0, hz, fond.getWidth(), fond.getHeight());
                place.set(0, h * 0.735f, l, h);
                c.drawBitmap(fond, de, place, p);
                if (noir.getShader() == null || rayon != 566 * z) {
                    rayon = 566 * z;
                    noir.setShader(new RadialGradient(x, y, rayon, new int[]{0xFF000000, 0xFF000000, 0}, new float[]{0f, 486f / 566f, 1f}, Shader.TileMode.CLAMP));
                }
                c.drawCircle(x, y, rayon, noir);
            }
            place.set(x - 625 * z, y - 625 * z, x + 625 * z, y + 625 * z);
            c.drawBitmap(logo, null, place, complet ? clair : p);
            int v = Portrait.version(getContext());
            if (v != rondVu) { rondVu = v; rond = Portrait.rond(getContext()); mots = rond != null && Portrait.entier(getContext()) ? Portrait.mots(getContext()) : null; entier = rond != null && Portrait.entier(getContext()); }
            if (rond == null) return;                  // la photo choisie par la famille, à la place de la dame
            c.save();
            coupe.reset();
            if (entier) {                              // l'image complète, telle quelle, et ses lettres d'or
                coupe.addCircle(x, y, 505 * z, android.graphics.Path.Direction.CW);
                c.clipPath(coupe);
                place.set(x - 509 * z, y - 509 * z, x + 509 * z, y + 509 * z);
                c.drawColor(0xFF000000);
                c.drawBitmap(rond, null, place, p);    // ses traits tout autour : nets
                coupe.reset();
                coupe.addCircle(x, y, 444 * z, android.graphics.Path.Direction.CW);
                c.clipPath(coupe);                     // dedans : elle est transparente, le ciel se voit à travers
                c.drawColor(0xFF000000);
                if (complet) {
                    de.set(0, 0, fond.getWidth(), Math.round(fond.getHeight() * 0.7188f));
                    ciel.set(0, 0, l, h * 0.735f);
                    c.drawBitmap(fond, de, ciel, p);
                }
                voile.setAlpha(150);
                c.drawBitmap(rond, null, place, voile);
                c.restore();
                float[] o = Lettres.ZONES[0];
                place.set(x + o[0] * z, y + o[1] * z, x + (o[0] + o[2]) * z, y + (o[1] + o[3]) * z);
                if (mots != null && !LogoScene.appel) c.drawBitmap(mots, null, place, p);
                return;
            }
            coupe.addCircle(x, y, 430 * z, android.graphics.Path.Direction.CW);
            c.clipPath(coupe);
            place.set(x - 430 * z, y - 446 * z, x + 430 * z, y + 414 * z);
            c.drawColor(0xFF000000);
            c.drawBitmap(rond, null, place, p);
            c.restore();
        }
        private static Bitmap rond, mots;
        private static boolean entier = false;
        private final Paint voile = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final android.graphics.RectF ciel = new android.graphics.RectF();
        private static int rondVu = 0;
        private final android.graphics.Path coupe = new android.graphics.Path();
        private float rayon = 0;
    }

    private static boolean range = false;

    /** L'ancien visage (Duix) ne sert plus : ses fichiers téléchargés et son petit film rendent leur place. */
    private static void menage(Context c) {
        if (range) return;
        range = true;
        Thread t = new Thread(() -> {
            File ext = c.getExternalFilesDir(null);
            if (ext != null) effacer(new File(ext, "duix"));
            effacer(new File(c.getFilesDir(), "sofia_attente_1"));
            effacer(new File(c.getFilesDir(), "sofia_attente_2"));
        }, "menage");
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private static void effacer(File f) {
        File[] l = f.listFiles();
        if (l != null) for (File x : l) effacer(x);
        f.delete();
    }
}
