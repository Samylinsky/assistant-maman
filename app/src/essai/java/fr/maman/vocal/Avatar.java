package fr.maman.vocal;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;
import android.widget.FrameLayout;

import java.io.File;
import java.io.InputStream;

/** Appli de test : le logo Nour vivant, à la place du visage. Il suit la vraie voix de l'assistante (Niveau). */
final class Avatar {
    private Avatar() { }

    static final int VIVANT = 0, FIXE = 1;              // pour les essais : 2 = même sans carte graphique, 100 et plus = finesse imposée
    private static final int PLANTAGES_MAX = 2;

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

    /** Le logo en plein écran. calme : par-dessus une vidéo ou un appel, il travaille moins. */
    static View creer(Context c, boolean calme) { menage(c.getApplicationContext()); return new Cadre(c, calme); }

    static Bitmap dessin(Context c, String fichier) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        o.inPremultiplied = false;
        try (InputStream i = c.getAssets().open("logo/" + fichier)) { return BitmapFactory.decodeStream(i, null, o); }
        catch (Exception e) { return null; }
    }

    static String diagnostic() { return "Logo : " + LogoVue.mesure; }

    /** Le logo sans mouvement est devant au début : pas d'écran noir, et il reste là si l'animation ne peut pas marcher. */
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
            boolean plante = vivant == null && LogoVue.departs(getContext()) >= PLANTAGES_MAX;
            boolean veut = m != FIXE && !plante && (m >= 100 || LogoVue.rythme.reessayer(SystemClock.elapsedRealtime()));
            if (veut && vivant == null) {
                vivant = new LogoVue(getContext(), calme, m, () -> MainActivity.ecran != null && MainActivity.ecran.entend(), this);
                addView(vivant, 0);                    // derrière le logo fixe, jusqu'à ce qu'il soit prêt
            } else if (!veut) {
                if (m == FIXE) LogoVue.mesure = "sans mouvement (choisi dans le menu)";
                else if (plante) LogoVue.mesure = "sans mouvement (l'appli s'est arrêtée deux fois en le préparant)";
                fixe();
            }
        }

        @Override public void vivant() {
            if (vivant != null) fixe.animate().alpha(0f).setDuration(350).withEndAction(() -> { if (vivant != null) fixe.montrer(false); }).start();
        }
        @Override public void fixe() {
            fixe.animate().cancel();
            fixe.setAlpha(1f);
            fixe.montrer(true);
            LogoVue v = vivant;
            vivant = null;
            if (v != null) removeView(v);
        }

        @Override protected void onWindowVisibilityChanged(int v) {
            super.onWindowVisibilityChanged(v);
            if (v == VISIBLE && vivant == null && fixe != null) post(this::appliquer);     // le téléphone était trop occupé : on réessaie plus tard
        }
    }

    /** Le dessin d'origine, à la même place et à la même taille que le logo vivant. */
    private static final class Fixe extends View {
        private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final RectF place = new RectF();
        private Bitmap image;

        Fixe(Context c) { super(c); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); montrer(true); }

        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); if (getVisibility() == VISIBLE) montrer(true); }
        @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); image = null; }      // un ancien écran ne garde pas l'image en mémoire

        void montrer(boolean oui) {
            if (oui && image == null) image = dessin(getContext(), "fixe.jpg");
            if (!oui) image = null;                    // 4 Mo rendus tant que le logo vivant est là
            setVisibility(oui ? VISIBLE : GONE);
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            if (image == null) return;
            float demi = 625 * Math.min(getWidth(), getHeight() * 0.8f) / 1290f, x = getWidth() / 2f, y = getHeight() * 0.46f;
            place.set(x - demi, y - demi, x + demi, y + demi);
            c.drawBitmap(image, null, place, p);
        }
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
