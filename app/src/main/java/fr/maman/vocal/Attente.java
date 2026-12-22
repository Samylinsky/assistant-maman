package fr.maman.vocal;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.view.TextureView;
import android.widget.ImageView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Appli de test : Sofia qui attend (elle cligne des yeux, bouge un peu) par-dessus TikTok, à la place de la photo fixe.
 * Une seule fois, on filme 10 secondes de Sofia au repos sur l'écran principal, puis on rejoue ces images en boucle (aller-retour).
 */
class Attente extends ImageView {

    private static final int IMAGES = 125, PAS_MS = 80;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final ExecutorService fil = Executors.newSingleThreadExecutor();
    private static boolean filme = false;

    private static File dossier(Context c) { return new File(c.getFilesDir(), "sofia_attente_2"); }
    static boolean pret(Context c) { return new File(dossier(c), "ok").exists(); }

    interface Calme { boolean oui(); }

    /** Filme Sofia au repos. S'arrête tout seul si elle se met à parler ; on réessaiera plus tard. */
    static void filmer(TextureView v, Calme calme) {
        final Context c = v.getContext().getApplicationContext();
        if (filme || pret(c) || !calme.oui() || !v.isAvailable() || v.getWidth() == 0) return;
        filme = true;
        final File d = dossier(c);
        d.mkdirs();
        fil.execute(() -> {                      // l'ancien film (avec le texte sur l'image) ne sert plus
            File vieux = new File(c.getFilesDir(), "sofia_attente_1");
            File[] l0 = vieux.listFiles();
            if (l0 != null) for (File f : l0) f.delete();
            vieux.delete();
        });
        final int l = 540, h = Math.round(540f * v.getHeight() / v.getWidth());
        final int[] n = {0};
        main.post(new Runnable() {
            @Override public void run() {
                if (!calme.oui() || !v.isAvailable()) { filme = false; return; }
                try {
                    final Bitmap b = v.getBitmap(l, h);
                    if (b == null || (b.getPixel(l / 2, h / 2) >>> 24) < 200) { filme = false; return; }     // pas encore d'image
                    final int k = n[0]++;
                    fil.execute(() -> {
                        try (FileOutputStream o = new FileOutputStream(new File(d, k + ".jpg"))) { b.compress(Bitmap.CompressFormat.JPEG, 82, o); }
                        catch (Exception e) { filme = false; }
                        b.recycle();
                        if (k == IMAGES - 1 && filme) {
                            try { new File(d, "ok").createNewFile(); } catch (Exception ignored) { }
                            filme = false;
                        }
                    });
                } catch (Throwable e) { filme = false; return; }
                if (n[0] < IMAGES && filme) main.postDelayed(this, PAS_MS);
            }
        });
    }

    // ------------------------------------------------------------------ rejouer
    private volatile boolean joue = false;

    Attente(Context c, int photo) {
        super(c);
        setScaleType(ScaleType.CENTER_CROP);
        setImageResource(photo);                 // en attendant la première image
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        joue = true;
        if (pret(getContext())) image(0, 1); else balancer(1);
    }

    @Override protected void onDetachedFromWindow() {
        joue = false;
        animate().cancel();
        super.onDetachedFromWindow();
    }

    private void image(int k, int sens) {
        if (!joue) return;
        final long debut = android.os.SystemClock.uptimeMillis();
        fil.execute(() -> {
            if (!joue) return;
            final Bitmap b = BitmapFactory.decodeFile(new File(dossier(getContext()), k + ".jpg").getPath());
            long reste = Math.max(0, PAS_MS - (android.os.SystemClock.uptimeMillis() - debut));
            main.postDelayed(() -> {
                if (!joue) return;
                if (b != null) setImageBitmap(b);
                int s = k + sens < 0 || k + sens >= IMAGES ? -sens : sens;
                image(k + s, s);
            }, reste);
        });
    }

    /** Pas encore filmée : la photo bouge doucement, de droite à gauche. */
    private void balancer(int sens) {
        if (!joue) return;
        float dp = getResources().getDisplayMetrics().density;
        setScaleX(1.06f); setScaleY(1.06f);
        animate().translationX(sens * 7 * dp).rotation(sens * 0.6f).setDuration(2600)
                .withEndAction(() -> balancer(-sens)).start();
    }
}
