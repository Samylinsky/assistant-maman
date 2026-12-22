package fr.maman.vocal;

import android.app.Activity;
import android.content.Context;
import android.net.ConnectivityManager;
import android.opengl.GLSurfaceView;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import java.io.File;

import ai.guiji.duix.sdk.client.Constant;
import ai.guiji.duix.sdk.client.DUIX;
import ai.guiji.duix.sdk.client.VirtualModelUtil;
import ai.guiji.duix.sdk.client.render.DUIXRenderer;
import ai.guiji.duix.sdk.client.render.DUIXTextureView;

/**
 * Appli de test : Sofia, visage réaliste Duix qui tourne dans le téléphone.
 * La voix de Gemini (24 kHz) est convertie en 16 kHz et envoyée à Duix, qui la joue et bouge les lèvres en même temps.
 */
final class Avatar {
    interface Etat { void texte(String t); }

    static final String BASE = "https://github.com/duixcom/Duix-Mobile/releases/download/v1.0.0/gj_dh_res.zip";
    static final String SOFIA = "https://github.com/duixcom/Duix-Mobile/releases/download/v2.0.1/Sofia.zip";

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static DUIX duix;
    private static volatile DUIXRenderer rendu;       // toujours celui de l'écran ouvert maintenant
    private static volatile long images = 0;
    private static long vues = -1;
    private static int mauvais = 0, relances = 0;
    private static float volume = 1f;
    private static String derniereErreur = "aucune";
    private static volatile boolean pret = false;
    private static boolean enCours = false, telechargement = false;
    private static long octets = 0;
    private static Etat etat;
    private static Context app;

    static View creer(Activity a, Etat e) {
        etat = e;
        app = a.getApplicationContext();
        DUIXTextureView vue = new DUIXTextureView(a);
        vue.setEGLContextClientVersion(2);
        vue.setEGLConfigChooser(8, 8, 8, 8, 16, 0);
        vue.setOpaque(false);
        rendu = new DUIXRenderer(a, vue);
        vue.setRenderer(rendu);
        vue.setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);
        preparer();
        return vue;
    }

    static boolean pret() { return pret; }

    private static void dire(String t) { main.post(() -> { if (etat != null) etat.texte(t); }); }

    /** Télécharge le visage une seule fois (environ 170 Mo), en Wi-Fi seulement. */
    static void preparer() {
        if (pret || telechargement || app == null) return;
        boolean base = VirtualModelUtil.checkBaseConfig(app), modele = VirtualModelUtil.checkModel(app, SOFIA);
        if (base && modele) { demarrer(); return; }
        ConnectivityManager cm = (ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null || cm.getActiveNetwork() == null) { dire("Visage de Sofia : pas d'internet, il se téléchargera plus tard."); return; }   // Wi-Fi, 4G ou 5G
        telechargement = true;
        VirtualModelUtil.ModelDownloadCallback cb = new VirtualModelUtil.ModelDownloadCallback() {
            long dernier = 0;
            @Override public void onDownloadProgress(String url, long cur, long total) {
                long now = System.currentTimeMillis();
                if (now - dernier < 1500 || total <= 0) return;
                dernier = now;
                dire("Téléchargement du visage de Sofia : " + (url.contains("Sofia") ? "2/2 " : "1/2 ") + (cur * 100 / total) + " %");
            }
            @Override public void onUnzipProgress(String url, long cur, long total) { }
            @Override public void onDownloadComplete(String url, File dir) {
                if (!VirtualModelUtil.checkModel(app, SOFIA)) { VirtualModelUtil.modelDownload(app, SOFIA, this); return; }
                telechargement = false;
                demarrer();
            }
            @Override public void onDownloadFail(String url, int code, String msg) {
                telechargement = false;
                dire("Le visage de Sofia n'a pas pu se télécharger (" + code + "). Il réessaiera plus tard.");
            }
        };
        if (!base) VirtualModelUtil.baseConfigDownload(app, BASE, cb);
        else VirtualModelUtil.modelDownload(app, SOFIA, cb);
    }

    private static void demarrer() {
        main.post(() -> {
            if (duix != null) return;
            // L'écran peut être fermé puis rouvert : les images vont toujours vers l'écran actuel
            duix = new DUIX(app, SOFIA, f -> {
                images++;
                DUIXRenderer r = rendu;
                if (r != null) r.onVideoFrame(f);
            }, (ev, msg, info) -> {
                if (Constant.CALLBACK_EVENT_INIT_READY.equals(ev)) { pret = true; dire("Sofia est prête."); }
                else if (Constant.CALLBACK_EVENT_INIT_ERROR.equals(ev)) { pret = false; derniereErreur = msg; dire("Visage de Sofia : erreur (" + msg + ")"); }
            });
            duix.setVolume(volume);
            duix.init();
        });
    }

    static void volume(float v) { volume = v; if (duix != null) duix.setVolume(v); }

    static String diagnostic() {
        return "Visage : " + (pret ? "prêt" : "pas prêt") + " · images " + images + " · relances " + relances + " · erreur : " + derniereErreur;
    }

    /** Toutes les 4 secondes, écran ouvert : si Sofia est figée 8 secondes, on la relance toute seule (4 fois au maximum). */
    static void surveiller(android.view.TextureView v) {
        if (!pret || duix == null || v == null) { vues = -1; mauvais = 0; return; }
        boolean avance = images != vues;
        vues = images;
        boolean vide = false;
        if (avance && v.isAvailable() && v.getWidth() > 0) {
            try {
                android.graphics.Bitmap b = v.getBitmap(8, 8);
                if (b != null) { vide = (b.getPixel(4, 4) >>> 24) < 200; b.recycle(); }
            } catch (Throwable ignored) { }
        }
        if (avance && !vide) { mauvais = 0; return; }
        if (++mauvais < 2 || relances >= 4) return;
        mauvais = 0;
        relances++;
        if (avance) {                                  // les images arrivent mais rien ne se dessine : on refait la surface
            android.view.ViewGroup p = (android.view.ViewGroup) v.getParent();
            if (p == null) return;
            int i = p.indexOfChild(v);
            p.removeView(v);
            p.addView(v, i);
            return;
        }
        synchronized (Avatar.class) {                  // plus d'images : on relance le visage
            pret = false;
            enCours = false;
            DUIX d = duix;
            duix = null;
            d.release();
        }
        main.postDelayed(Avatar::demarrer, 1500);
    }

    /** Un morceau de voix de Gemini : Sofia le dit en bougeant les lèvres. */
    static synchronized void pousser(byte[] pcm, int taux) {
        if (!pret || duix == null || pcm.length < 2) return;
        byte[] p = taux == 16000 ? pcm : en16k(pcm, taux);
        if (!enCours) { duix.startPush(); enCours = true; octets = 0; }
        duix.pushPcm(p);
        octets += p.length;
    }

    /** Fin d'une phrase de Gemini (Duix veut au moins 1 seconde par morceau : on complète avec du silence). */
    static synchronized void finir() {
        if (!enCours || duix == null) return;
        if (octets < 32000) duix.pushPcm(new byte[(int) (32000 - octets) & ~1]);
        duix.stopPush();
        enCours = false;
    }

    /** Hajja coupe la parole : Sofia se tait tout de suite. */
    static synchronized void couper() {
        if (duix != null && pret) { if (enCours) duix.stopPush(); duix.stopAudio(); }
        enCours = false;
    }

    /** 24 kHz → 16 kHz (interpolation linéaire, mono 16 bits). */
    static byte[] en16k(byte[] in, int taux) {
        int n = in.length / 2;
        int m = (int) ((long) n * 16000 / taux);
        byte[] out = new byte[m * 2];
        double pas = taux / 16000.0;
        for (int i = 0; i < m; i++) {
            double x = i * pas;
            int k = (int) x;
            double f = x - k;
            int a = (short) ((in[2 * k] & 0xff) | (in[2 * k + 1] << 8));
            int b = k + 1 < n ? (short) ((in[2 * k + 2] & 0xff) | (in[2 * k + 3] << 8)) : a;
            int v = (int) Math.round(a + (b - a) * f);
            out[2 * i] = (byte) v;
            out[2 * i + 1] = (byte) (v >> 8);
        }
        return out;
    }
}
