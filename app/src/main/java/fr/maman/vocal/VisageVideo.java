package fr.maman.vocal;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.net.Uri;
import android.view.Surface;
import android.view.TextureView;

/** La vidéo de la dame : au repos elle sourit (boucle muette), quand l'appli écoute elle dit sa phrase. */
public class VisageVideo extends TextureView implements TextureView.SurfaceTextureListener {

    private MediaPlayer mp;
    private Surface surface;
    private int vidW = 540, vidH = 944;
    private boolean veutParler = false;
    private Runnable finParole;

    public VisageVideo(Context c) {
        super(c);
        setSurfaceTextureListener(this);
    }

    /** Boucle muette : elle sourit. */
    public void repos() {
        veutParler = false;
        finParole = null;
        jouer(R.raw.visage_repos, true, 0f);
    }

    /** Elle dit « Salam aleykoum… » avec le son, puis revient au sourire et lance « fin ». */
    public void parler(Runnable fin) {
        veutParler = true;
        finParole = fin;
        if (surface == null) {            // pas encore d'écran : on lance directement la suite
            Runnable f = finParole; finParole = null;
            if (f != null) f.run();
            return;
        }
        jouer(R.raw.visage_parle, false, 1f);
    }

    public void arreter() {
        if (mp != null) { try { mp.release(); } catch (Exception ignored) { } mp = null; }
        Runnable f = finParole; finParole = null;
        if (f != null) f.run();
    }

    private void jouer(int raw, boolean boucle, float volume) {
        if (surface == null) return;
        if (mp != null) { try { mp.release(); } catch (Exception ignored) { } mp = null; }
        try {
            MediaPlayer m = new MediaPlayer();
            mp = m;
            m.setDataSource(getContext(), Uri.parse("android.resource://" + getContext().getPackageName() + "/" + raw));
            m.setSurface(surface);
            m.setLooping(boucle);
            m.setVolume(volume, volume);
            m.setOnVideoSizeChangedListener((p, w, h) -> { if (w > 0 && h > 0) { vidW = w; vidH = h; recadrer(); } });
            m.setOnPreparedListener(MediaPlayer::start);
            m.setOnCompletionListener(p -> {
                if (boucle) return;
                Runnable f = finParole; finParole = null;
                repos();
                if (f != null) f.run();
            });
            m.setOnErrorListener((p, a, b) -> {
                Runnable f = finParole; finParole = null;
                if (f != null) post(f);
                return true;
            });
            m.prepareAsync();
        } catch (Exception e) {
            Runnable f = finParole; finParole = null;
            if (f != null) post(f);
        }
    }

    /** La vidéo remplit tout l'écran (on coupe un peu les côtés si besoin). */
    private void recadrer() {
        float w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        float s = Math.max(w / vidW, h / vidH);
        float sx = vidW * s / w, sy = vidH * s / h;
        Matrix m = new Matrix();
        m.setScale(sx, sy, w / 2f, h / 2f);
        setTransform(m);
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
        surface = new Surface(st);
        recadrer();
        if (veutParler && finParole != null) jouer(R.raw.visage_parle, false, 1f); else repos();
    }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) { recadrer(); }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
        if (mp != null) { try { mp.release(); } catch (Exception ignored) { } mp = null; }
        if (surface != null) surface.release();
        surface = null;
        return true;
    }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture st) { }
}
