package fr.maman.vocal;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.YuvImage;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Size;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;

/** Appli de test : les yeux de Sofia. La caméra arrière donne une image par seconde à la discussion en cours. */
class Yeux {
    interface Vue {
        void image(byte[] jpeg, int[] grille);
        void erreur(String e);
    }

    private final Context ctx;
    private final Vue vue;
    private volatile boolean actif = false;
    private HandlerThread camFil;
    private Handler camH;
    private volatile CameraDevice cam;
    static final java.util.concurrent.atomic.AtomicInteger ouvertes = new java.util.concurrent.atomic.AtomicInteger();
    private boolean comptee = false;                   // dans le fil de la caméra
    private ImageReader lecteur;
    private int rotation = 90;
    private volatile int tenu = 0;                     // comment le téléphone est tenu (0 = debout) : sinon, couché, la gauche et la droite seraient fausses
    int tenu() { return tenu; }
    private android.view.OrientationEventListener sens;
    /** Degrés du capteur (0 à 359, -1 = à plat) → 0, 90, 180 ou 270. Entre deux, on garde l'ancien. */
    static int tenu(int degres, int avant) {
        if (degres < 0) return avant;
        int q = ((degres + 45) / 90 % 4) * 90, e = Math.abs(degres - q);
        return Math.min(e, 360 - e) <= 35 ? q : avant;
    }
    private long dernierEnvoi = 0;

    Yeux(Context c, Vue v) { ctx = c.getApplicationContext(); vue = v; }

    private void erreur(String e) { if (!actif) return; fermer(); vue.erreur(e); }

    void ouvrir() {
        actif = true;
        try {
            sens = new android.view.OrientationEventListener(ctx) { @Override public void onOrientationChanged(int d) { tenu = tenu(d, tenu); } };
            if (sens.canDetectOrientation()) sens.enable();
        } catch (Exception ignored) { sens = null; }
        camFil = new HandlerThread("cameraLive");
        camFil.start();
        camH = new Handler(camFil.getLooper());
        try {
            CameraManager cm = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
            String id = null;
            for (String c : cm.getCameraIdList()) {
                Integer f = cm.getCameraCharacteristics(c).get(CameraCharacteristics.LENS_FACING);
                if (f != null && f == CameraCharacteristics.LENS_FACING_BACK) { id = c; break; }
            }
            if (id == null) { erreur("pas de camera arriere"); return; }
            CameraCharacteristics car = cm.getCameraCharacteristics(id);
            Integer o = car.get(CameraCharacteristics.SENSOR_ORIENTATION);
            rotation = o == null ? 90 : o;
            StreamConfigurationMap map = car.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            Size t = choisir(map.getOutputSizes(ImageFormat.YUV_420_888));
            lecteur = ImageReader.newInstance(t.getWidth(), t.getHeight(), ImageFormat.YUV_420_888, 3);
            lecteur.setOnImageAvailableListener(this::image, camH);
            cm.openCamera(id, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice d) {
                    cam = d;
                    if (!actif) { d.close(); return; }
                    if (!comptee) { comptee = true; ouvertes.incrementAndGet(); }
                    try {
                        d.createCaptureSession(Arrays.asList(lecteur.getSurface()), new CameraCaptureSession.StateCallback() {
                            @Override public void onConfigured(CameraCaptureSession s) {
                                try {
                                    CaptureRequest.Builder b = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                                    b.addTarget(lecteur.getSurface());
                                    b.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
                                    b.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                                    s.setRepeatingRequest(b.build(), null, camH);
                                } catch (Exception e) { erreur("" + e.getMessage()); }
                            }
                            @Override public void onConfigureFailed(CameraCaptureSession s) { erreur("session"); }
                        }, camH);
                    } catch (Exception e) { erreur("" + e.getMessage()); }
                }
                @Override public void onDisconnected(CameraDevice d) { cam = d; if (actif) erreur("deconnectee"); }
                @Override public void onError(CameraDevice d, int e) { cam = d; if (actif) erreur("erreur " + e); }
            }, camH);
        } catch (SecurityException e) {
            erreur("permission");
        } catch (Exception e) {
            erreur("" + e.getMessage());
        }
    }

    private static Size choisir(Size[] tailles) {
        Size best = null;
        for (Size s : tailles) {
            int g = Math.max(s.getWidth(), s.getHeight());
            if (g >= 640 && g <= 1280 && (best == null || g < Math.max(best.getWidth(), best.getHeight()))) best = s;
        }
        return best != null ? best : tailles[0];
    }

    private void image(ImageReader r) {
        Image im = null;
        try {
            im = r.acquireLatestImage();
            if (im == null || !actif) return;
            long now = SystemClock.uptimeMillis();
            if (now - dernierEnvoi < 1000) return;
            dernierEnvoi = now;
            int[] g = grille(im);
            byte[] j = jpeg(im);
            im.close(); im = null;
            if (j != null && actif) vue.image(j, g);
        } catch (Exception ignored) {
        } finally {
            if (im != null) try { im.close(); } catch (Exception ignored) { }
        }
    }

    /** Luminosité moyenne de 8 x 8 cases (pour voir si la scène a changé). */
    private static int[] grille(Image im) {
        Image.Plane y = im.getPlanes()[0];
        ByteBuffer b = y.getBuffer();
        int w = im.getWidth(), h = im.getHeight(), rs = y.getRowStride(), ps = y.getPixelStride();
        int[] g = new int[64];
        for (int cy = 0; cy < 8; cy++) for (int cx = 0; cx < 8; cx++) {
            int somme = 0, n = 0;
            for (int yy = 0; yy < 4; yy++) for (int xx = 0; xx < 4; xx++) {
                int px = (cx * w / 8) + (xx * w / 32) + w / 64;
                int py = (cy * h / 8) + (yy * h / 32) + h / 64;
                int idx = py * rs + px * ps;
                if (idx < b.limit()) { somme += b.get(idx) & 0xff; n++; }
            }
            g[cy * 8 + cx] = n == 0 ? 0 : somme / n;
        }
        return g;
    }

    /** Comme ecart, mais une lumière qui monte ou baisse partout ne compte pas : seulement ce qui a bougé. */
    static int change(int[] a, int[] b) {
        int ma = 0, mb = 0, s = 0;
        for (int i = 0; i < a.length; i++) { ma += a[i]; mb += b[i]; }
        ma /= a.length; mb /= b.length;
        for (int i = 0; i < a.length; i++) s += Math.abs((a[i] - ma) - (b[i] - mb));
        return s / a.length;
    }

    static final int BOUGE = 6, NOUVEAU = 9;
    /** Faut-il dire ce qu'il y a de nouveau ? L'endroit a changé depuis la dernière description, et la caméra s'est
     *  posée (image nette), ou elle bouge depuis plus de 3 secondes. */
    static boolean nouveau(int depuisDit, int bouge, long msMouvement) {
        return depuisDit >= NOUVEAU && (bouge < BOUGE || msMouvement > 3000);
    }

    static int ecart(int[] a, int[] b) {
        int s = 0;
        for (int i = 0; i < a.length; i++) s += Math.abs(a[i] - b[i]);
        return s / a.length;
    }

    /** YUV -> JPEG droit, 640 px. */
    private byte[] jpeg(Image im) {
        try {
            int w = im.getWidth(), h = im.getHeight();
            byte[] nv21 = new byte[w * h * 3 / 2];
            Image.Plane[] p = im.getPlanes();
            // Y
            ByteBuffer yb = p[0].getBuffer();
            int yrs = p[0].getRowStride();
            int pos = 0;
            for (int row = 0; row < h; row++) {
                yb.position(row * yrs);
                yb.get(nv21, pos, w);
                pos += w;
            }
            // V puis U, entrelacés (NV21)
            ByteBuffer ub = p[1].getBuffer(), vb = p[2].getBuffer();
            int urs = p[1].getRowStride(), ups = p[1].getPixelStride();
            int vrs = p[2].getRowStride(), vps = p[2].getPixelStride();
            for (int row = 0; row < h / 2; row++) {
                for (int col = 0; col < w / 2; col++) {
                    int vi = row * vrs + col * vps, ui = row * urs + col * ups;
                    nv21[pos++] = vi < vb.limit() ? vb.get(vi) : 0;
                    nv21[pos++] = ui < ub.limit() ? ub.get(ui) : 0;
                }
            }
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            new YuvImage(nv21, ImageFormat.NV21, w, h, null).compressToJpeg(new Rect(0, 0, w, h), 70, o);
            byte[] brut = o.toByteArray();
            Bitmap bm = BitmapFactory.decodeByteArray(brut, 0, brut.length);
            if (bm == null) return brut;
            float k = 640f / Math.max(w, h);
            Matrix m = new Matrix();
            if (k < 1f) m.postScale(k, k);
            m.postRotate((rotation + tenu) % 360);
            Bitmap r = Bitmap.createBitmap(bm, 0, 0, w, h, m, true);
            ByteArrayOutputStream o2 = new ByteArrayOutputStream();
            r.compress(Bitmap.CompressFormat.JPEG, 65, o2);
            return o2.toByteArray();
        } catch (Throwable t) {
            return null;
        }
    }

    void fermer() {
        actif = false;
        try { if (sens != null) sens.disable(); } catch (Exception ignored) { }
        final Handler h = camH;
        final HandlerThread f = camFil;
        camH = null;
        if (h == null) return;
        h.post(() -> {
            try { if (cam != null) cam.close(); if (comptee) { comptee = false; ouvertes.decrementAndGet(); } } catch (Exception ignored) { }
            try { if (lecteur != null) lecteur.close(); } catch (Exception ignored) { }
            f.quitSafely();
        });
    }
}
