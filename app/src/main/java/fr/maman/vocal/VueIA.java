package fr.maman.vocal;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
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
import android.os.Looper;
import android.util.Base64;
import android.util.Size;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * « Regarde » : une photo avec la caméra arrière (sans rien montrer à l'écran),
 * envoyée à l'IA Gemini, qui répond en phrases courtes pour une personne aveugle.
 */
class VueIA {

    interface Reponse { void fini(String texte, String erreur); }

    /** Modèles essayés dans l'ordre (des noms « latest » : ils suivent les nouvelles versions de Google). */
    private static final String[] MODELES = {"gemini-flash-lite-latest", "gemini-flash-latest"};

    /** Temps de chaque étape, pour le texte gris (photo, envoi + réponse). */
    static volatile String temps = "";

    static final String CONSIGNE_FR =
            "Tu aides une femme aveugle à se repérer chez elle. Cette photo vient de son téléphone, tenu devant elle. "
          + "Réponds en français très simple, en 2 phrases courtes au maximum. Pas de liste, pas de symboles, pas de markdown. "
          + "D'abord un danger s'il y en a : objet par terre, marche, porte ouverte, coin de meuble, eau, fil. "
          + "Dis où sont les choses avec : devant vous, à gauche, à droite, et la distance en pas. "
          + "Dis s'il y a une porte et où, et si le chemin est libre devant. "
          + "Si la photo est floue, trop sombre ou montre le sol ou le plafond, dis seulement : "
          + "la photo n'est pas claire, tenez le téléphone droit devant vous. N'invente rien.";

    static final String CONSIGNE_AR =
            "Tu aides une femme aveugle à se repérer chez elle. Cette photo vient de son téléphone, tenu devant elle. "
          + "Réponds en arabe algérien simple (darja), écrit en lettres arabes, en 2 phrases courtes au maximum. "
          + "Pas de liste, pas de symboles, pas de markdown. "
          + "D'abord un danger s'il y en a : objet par terre, marche, porte ouverte, coin de meuble, eau, fil. "
          + "Dis où sont les choses avec : devant, à gauche, à droite, et la distance en pas. "
          + "Dis s'il y a une porte et où, et si le chemin est libre devant. "
          + "Si la photo est floue, trop sombre ou montre le sol ou le plafond, dis seulement que la photo n'est pas claire "
          + "et qu'il faut tenir le téléphone droit devant. N'invente rien.";

    static void decrire(Context ctx, String cle, boolean arabe, Reponse cb) {
        Handler main = new Handler(Looper.getMainLooper());
        final long t0 = android.os.SystemClock.uptimeMillis();
        temps = "";
        prendrePhoto(ctx, (jpeg, err) -> {
            final long t1 = android.os.SystemClock.uptimeMillis();
            temps = "photo " + sec(t1 - t0);
            if (jpeg == null) { main.post(() -> cb.fini(null, "camera:" + err)); return; }
            new Thread(() -> {
                String[] res = demander(cle, jpeg, arabe ? CONSIGNE_AR : CONSIGNE_FR);
                temps = "photo " + sec(t1 - t0) + " · IA " + sec(android.os.SystemClock.uptimeMillis() - t1)
                        + " · " + (jpeg.length / 1024) + " Ko" + (modeleUtilise.isEmpty() ? "" : " · " + modeleUtilise);
                main.post(() -> cb.fini(res[0], res[1]));
            }).start();
        });
    }

    private static String sec(long ms) { return (ms / 100) / 10.0 + " s"; }
    private static volatile String modeleUtilise = "";

    // ------------------------------------------------------------------ photo (Camera2, sans écran)

    interface Photo { void prise(byte[] jpeg, String erreur); }

    private static void prendrePhoto(Context ctx, Photo cb) {
        final HandlerThread fil = new HandlerThread("cameraIA");
        fil.start();
        final Handler h = new Handler(fil.getLooper());
        final AtomicBoolean fini = new AtomicBoolean(false);
        final CameraDevice[] cam = {null};
        final ImageReader[] lecteurs = {null, null};

        final Runnable fermer = () -> {
            try { if (cam[0] != null) cam[0].close(); } catch (Exception ignored) { }
            for (ImageReader r : lecteurs) try { if (r != null) r.close(); } catch (Exception ignored) { }
            fil.quitSafely();
        };
        final java.util.function.BiConsumer<byte[], String> terminer = (b, e) -> {
            if (!fini.compareAndSet(false, true)) return;
            h.post(fermer);
            cb.prise(b, e);
        };
        h.postDelayed(() -> terminer.accept(null, "delai"), 12000);   // jamais bloqué plus de 12 s

        try {
            CameraManager cm = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
            String id = null;
            for (String c : cm.getCameraIdList()) {
                Integer f = cm.getCameraCharacteristics(c).get(CameraCharacteristics.LENS_FACING);
                if (f != null && f == CameraCharacteristics.LENS_FACING_BACK) { id = c; break; }
            }
            if (id == null) { terminer.accept(null, "pas de camera arriere"); return; }
            CameraCharacteristics car = cm.getCameraCharacteristics(id);
            StreamConfigurationMap map = car.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            Size jpegTaille = choisir(map.getOutputSizes(ImageFormat.JPEG), 1600);
            Size apercu = choisir(map.getOutputSizes(ImageFormat.YUV_420_888), 640);
            Integer orient = car.get(CameraCharacteristics.SENSOR_ORIENTATION);
            final int rotation = orient == null ? 90 : orient;

            // Aperçu invisible : sert seulement à régler la lumière et la mise au point
            lecteurs[0] = ImageReader.newInstance(apercu.getWidth(), apercu.getHeight(), ImageFormat.YUV_420_888, 3);
            lecteurs[0].setOnImageAvailableListener(r -> {
                try { Image i = r.acquireLatestImage(); if (i != null) i.close(); } catch (Exception ignored) { }
            }, h);
            lecteurs[1] = ImageReader.newInstance(jpegTaille.getWidth(), jpegTaille.getHeight(), ImageFormat.JPEG, 2);
            lecteurs[1].setOnImageAvailableListener(r -> {
                try (Image i = r.acquireLatestImage()) {
                    if (i == null) return;
                    ByteBuffer buf = i.getPlanes()[0].getBuffer();
                    byte[] b = new byte[buf.remaining()];
                    buf.get(b);
                    terminer.accept(reduire(b, rotation), null);
                } catch (Exception e) { terminer.accept(null, "lecture " + e.getMessage()); }
            }, h);

            cm.openCamera(id, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice d) {
                    cam[0] = d;
                    try {
                        d.createCaptureSession(Arrays.asList(lecteurs[0].getSurface(), lecteurs[1].getSurface()),
                                new CameraCaptureSession.StateCallback() {
                                    @Override public void onConfigured(CameraCaptureSession s) {
                                        try {
                                            CaptureRequest.Builder p = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                                            p.addTarget(lecteurs[0].getSurface());
                                            p.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
                                            p.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                                            s.setRepeatingRequest(p.build(), null, h);
                                            h.postDelayed(() -> {
                                                if (fini.get()) return;
                                                try {
                                                    CaptureRequest.Builder c = d.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
                                                    c.addTarget(lecteurs[1].getSurface());
                                                    c.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
                                                    c.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                                                    c.set(CaptureRequest.JPEG_QUALITY, (byte) 85);
                                                    s.capture(c.build(), null, h);
                                                } catch (Exception e) { terminer.accept(null, "capture " + e.getMessage()); }
                                            }, 800);    // le temps que la lumière se règle
                                        } catch (Exception e) { terminer.accept(null, "apercu " + e.getMessage()); }
                                    }
                                    @Override public void onConfigureFailed(CameraCaptureSession s) { terminer.accept(null, "session"); }
                                }, h);
                    } catch (Exception e) { terminer.accept(null, "session " + e.getMessage()); }
                }
                @Override public void onDisconnected(CameraDevice d) { cam[0] = d; terminer.accept(null, "deconnectee"); }
                @Override public void onError(CameraDevice d, int e) { cam[0] = d; terminer.accept(null, "erreur " + e); }
            }, h);
        } catch (SecurityException e) {
            terminer.accept(null, "permission");
        } catch (Exception e) {
            terminer.accept(null, "ouverture " + e.getMessage());
        }
    }

    /** La plus petite taille dont le grand côté atteint « cible », sinon la plus grande. */
    private static Size choisir(Size[] tailles, int cible) {
        Size best = null, max = null;
        for (Size s : tailles) {
            int g = Math.max(s.getWidth(), s.getHeight());
            if (max == null || g > Math.max(max.getWidth(), max.getHeight())) max = s;
            if (g >= cible && (best == null || g < Math.max(best.getWidth(), best.getHeight()))) best = s;
        }
        return best != null ? best : max;
    }

    /** Remet la photo droite et la réduit à 1024 px (envoi plus rapide). */
    private static byte[] reduire(byte[] jpeg, int rotation) {
        try {
            Bitmap b = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length);
            if (b == null) return jpeg;
            float k = 768f / Math.max(b.getWidth(), b.getHeight());
            Matrix m = new Matrix();
            if (k < 1f) m.postScale(k, k);
            m.postRotate(rotation);
            Bitmap r = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            r.compress(Bitmap.CompressFormat.JPEG, 75, o);
            return o.toByteArray();
        } catch (Throwable t) { return jpeg; }
    }

    // ------------------------------------------------------------------ question à Gemini

    /** Renvoie {texte, erreur}. Essaie : réponse rapide (sans longue réflexion), puis réglage normal, puis l'autre modèle. */
    private static String[] demander(String cle, byte[] jpeg, String consigne) {
        String derniere = "inconnue";
        int coupures = 0;
        for (String modele : MODELES) {
            for (int essai = 0; essai < 3; essai++) {
                boolean rapide = essai == 0;            // 1er essai : on demande peu de réflexion
                HttpURLConnection c = null;
                try {
                    JSONObject image = new JSONObject().put("inline_data", new JSONObject()
                            .put("mime_type", "image/jpeg")
                            .put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP)));
                    JSONObject texte = new JSONObject().put("text", consigne);
                    JSONObject corps = new JSONObject().put("contents", new JSONArray().put(
                            new JSONObject().put("role", "user").put("parts", new JSONArray().put(image).put(texte))));
                    if (rapide) corps.put("generationConfig", new JSONObject()
                            .put("thinkingConfig", new JSONObject().put("thinkingLevel", "minimal")));

                    c = (HttpURLConnection) new URL("https://generativelanguage.googleapis.com/v1beta/models/"
                            + modele + ":generateContent").openConnection();
                    c.setRequestMethod("POST");
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(45000);
                    c.setDoOutput(true);
                    c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                    c.setRequestProperty("x-goog-api-key", cle);
                    try (OutputStream os = c.getOutputStream()) { os.write(corps.toString().getBytes("UTF-8")); }
                    int code = c.getResponseCode();
                    String rep = lire(code >= 400 ? c.getErrorStream() : c.getInputStream());
                    if (code == 401 || code == 403 || (code == 400 && (rep.contains("API_KEY") || rep.contains("API key")))) {
                        return new String[]{null, "cle"};
                    }
                    if (code == 400 && rapide) { derniere = "400 reglage"; continue; }   // réglage refusé : on réessaie sans
                    if (code == 429) return new String[]{null, "quota"};
                    if (code == 404) { derniere = "modele " + modele; break; }          // nom retiré : modèle suivant
                    if (code >= 500) { derniere = "google " + code; continue; }
                    if (code >= 400) { derniere = "http " + code; break; }
                    JSONArray cands = new JSONObject(rep).optJSONArray("candidates");
                    if (cands == null || cands.length() == 0) { derniere = "vide"; continue; }
                    JSONObject contenu = cands.getJSONObject(0).optJSONObject("content");
                    JSONArray parts = contenu == null ? null : contenu.optJSONArray("parts");
                    if (parts == null) { derniere = "vide"; continue; }
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < parts.length(); i++) {
                        JSONObject p = parts.getJSONObject(i);
                        if (p.optBoolean("thought", false)) continue;
                        sb.append(p.optString("text", "")).append(' ');
                    }
                    String t = sb.toString().replaceAll("[*#_`>]", " ").replaceAll("\\s+", " ").trim();
                    if (t.isEmpty()) { derniere = "vide"; continue; }
                    modeleUtilise = modele.replace("gemini-", "") + (rapide ? "" : " (normal)");
                    return new String[]{t, null};
                } catch (java.net.UnknownHostException e) {
                    return new String[]{null, "internet: adresse Google introuvable"};
                } catch (java.net.SocketTimeoutException e) {
                    derniere = "internet: trop long";
                    if (++coupures >= 2) return new String[]{null, derniere};
                } catch (java.io.IOException e) {
                    derniere = "internet: " + e.getClass().getSimpleName() + " " + e.getMessage();
                    if (++coupures >= 2) return new String[]{null, derniere};
                } catch (Exception e) {
                    derniere = e.getClass().getSimpleName() + " " + e.getMessage();
                } finally {
                    if (c != null) c.disconnect();
                }
            }
        }
        return new String[]{null, derniere};
    }

    private static String lire(InputStream in) throws java.io.IOException {
        if (in == null) return "";
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) > 0) o.write(b, 0, n);
        in.close();
        return o.toString("UTF-8");
    }
}
