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
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.Image;
import android.media.ImageReader;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Base64;
import android.util.Size;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

/**
 * « Chouf » en continu, comme Gemini Live : la caméra envoie une image par seconde,
 * le micro reste ouvert, et l'IA décrit avec sa voix dès que l'image change.
 * « Stop » (ou toucher l'écran) arrête tout.
 */
class LiveIA {

    interface Ecouteur {
        void etat(String t);          // texte gris (pour le fils)
        void parole(String t);        // ce que l'IA dit (transcription)
        void entendu(String t);       // ce que maman a dit (transcription)
        void fini(String raison);     // tout est arrêté (raison null = normal)
    }

    /** Modèles « Live » essayés dans l'ordre. */
    private static final String[] MODELES = {"gemini-3.8-live", "gemini-live-1", "gemini-3.1-flash-live-preview"};
    private static final long DUREE_MAX = 10 * 60_000L;   // sécurité : 10 minutes maximum

    static final String CONSIGNE_FR =
            "Tu es les yeux d'une femme aveugle, chez elle. Tu reçois en direct l'image de la caméra de son téléphone, "
          + "qu'elle tient devant elle, et tu entends sa voix. Parle en français très simple, avec des phrases très courtes. "
          + "Quand on te dit que l'image a changé, décris en une ou deux phrases ce qui est devant elle : "
          + "d'abord un danger s'il y en a (objet par terre, marche, porte ouverte, coin de meuble, eau, fil, personne qui arrive), "
          + "puis les choses utiles (porte, chemin, table, chaise, objets posés, personnes), avec devant, à gauche, à droite, "
          + "et la distance en pas. "
          + "Elle marche souvent pendant que tu regardes : tu es son guide en continu. "
          + "Quand on te demande ce qui est nouveau, dis seulement ce qui est nouveau ou ce qui a changé, en une phrase courte "
          + "(par exemple : une voiture garée à droite ; le chemin tourne à gauche ; quelqu'un arrive en face). "
          + "Si rien n'a changé, ne dis rien du tout. Ne répète jamais une chose déjà dite. "
          + "Si elle te pose une question, réponds directement et court. "
          + "Si l'image est floue, trop sombre, ou montre seulement le sol ou le plafond, dis : tenez le téléphone droit devant vous. "
          + "N'invente jamais rien. Si tu n'es pas sûr, dis-le.";

    static final String CONSIGNE_AR =
            "Tu es les yeux d'une femme aveugle, chez elle. Tu reçois en direct l'image de la caméra de son téléphone, "
          + "qu'elle tient devant elle, et tu entends sa voix. Parle en arabe algérien simple (darja), avec des phrases très courtes. "
          + "Quand on te dit que l'image a changé, décris en une ou deux phrases ce qui est devant elle : "
          + "d'abord un danger s'il y en a, puis les choses utiles (porte, chemin, table, objets, personnes), "
          + "avec devant, à gauche, à droite, et la distance en pas. Elle marche souvent : tu es son guide en continu. "
          + "Quand on te demande ce qui est nouveau, dis seulement ce qui est nouveau, en une phrase courte. "
          + "Si rien n'a changé, ne dis rien. Ne répète jamais une chose déjà dite. "
          + "Si elle te pose une question, réponds directement et court. Si l'image est floue ou sombre, "
          + "dis-lui de tenir le téléphone droit devant elle. N'invente jamais rien.";

    private final Context ctx;
    private final String cle;
    private final boolean arabe;
    private final Ecouteur ec;
    private final Handler main = new Handler(Looper.getMainLooper());

    private OkHttpClient http;
    private WebSocket ws;
    private volatile boolean actif = false, pret = false, arrete = false;
    private int modeleIndex = 0;
    private boolean avecProactif = false;   // « proactif » laissait l'IA décider de se taire
    private long debut;

    // caméra
    private HandlerThread camFil;
    private Handler camH;
    private CameraDevice cam;
    private ImageReader lecteur;
    private int rotation = 90;
    private long dernierEnvoi = 0;
    private int[] grilleDecrite = null, grillePrec = null;
    private long dernierDemande = 0;
    private int nbQuestions = 0, nbReponses = 0;
    private long finParole = 0;           // moment où l'IA a fini sa dernière phrase

    // son
    private AudioRecord micro;
    private Thread filMicro;
    private AudioTrack hp;
    private int hpTaux = 24000;
    private volatile long parleJusqua = 0;      // l'IA parle : le micro n'envoie que du silence (pas d'écho)

    LiveIA(Context ctx, String cle, boolean arabe, Ecouteur ec) {
        this.ctx = ctx.getApplicationContext();
        this.cle = cle;
        this.arabe = arabe;
        this.ec = ec;
    }

    boolean actif() { return actif; }

    void demarrer() {
        actif = true;
        arrete = false;
        debut = SystemClock.uptimeMillis();
        http = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .pingInterval(20, TimeUnit.SECONDS)
                .build();
        connecter();
        main.postDelayed(() -> { if (actif) arreter("duree"); }, DUREE_MAX);
    }

    // ------------------------------------------------------------------ connexion

    private void connecter() {
        pret = false;
        String modele = MODELES[modeleIndex];
        etat("connexion " + modele.replace("gemini-", "") + "…");
        Request r = new Request.Builder()
                .url("wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=" + cle)
                .build();
        ws = http.newWebSocket(r, new WebSocketListener() {
            @Override public void onOpen(WebSocket s, Response resp) {
                try { s.send(setup(modele).toString()); } catch (Exception e) { echec("setup " + e.getMessage()); }
            }
            @Override public void onMessage(WebSocket s, String texte) { recu(texte); }
            @Override public void onMessage(WebSocket s, okio.ByteString octets) { recu(octets.utf8()); }
            @Override public void onClosing(WebSocket s, int code, String raison) {
                s.close(1000, null);
                if (s != ws) return;
                if (!pret) echec("refus " + code + " " + raison);
                else if (actif && !arrete) arreter("coupure " + code + " " + raison);
            }
            @Override public void onFailure(WebSocket s, Throwable t, Response resp) {
                if (s != ws) return;
                String m = t.getClass().getSimpleName() + " " + t.getMessage();
                if (resp != null) m = "http " + resp.code() + " " + m;
                if (!pret) echec(m);
                else if (actif && !arrete) arreter("coupure " + m);
            }
        });
    }

    /** La connexion n'a pas démarré : autre réglage, puis autre modèle, sinon on abandonne. */
    private void echec(String pourquoi) {
        if (!actif || arrete) return;
        String p = pourquoi == null ? "" : pourquoi;
        if (p.contains("API key") || p.contains("API_KEY") || p.contains("http 403") || p.contains("http 401")) {
            arreter("cle"); return;
        }
        modeleIndex++;
        if (modeleIndex < MODELES.length) { main.post(this::connecter); return; }
        arreter("connexion: " + p);
    }

    private JSONObject setup(String modele) throws Exception {
        JSONObject gen = new JSONObject().put("responseModalities", new JSONArray().put("AUDIO"));
        JSONObject s = new JSONObject()
                .put("model", "models/" + modele)
                .put("generationConfig", gen)
                .put("systemInstruction", new JSONObject().put("parts",
                        new JSONArray().put(new JSONObject().put("text", arabe ? CONSIGNE_AR : CONSIGNE_FR))))
                .put("outputAudioTranscription", new JSONObject())
                .put("inputAudioTranscription", new JSONObject())
                .put("contextWindowCompression", new JSONObject().put("slidingWindow", new JSONObject()));
        if (avecProactif) s.put("proactivity", new JSONObject().put("proactiveAudio", true));
        return new JSONObject().put("setup", s);
    }

    private void recu(String texte) {
        try {
            JSONObject m = new JSONObject(texte);
            if (m.has("setupComplete")) {
                pret = true;
                etat("en direct · " + MODELES[modeleIndex].replace("gemini-", ""));
                main.post(() -> { demarrerSon(); demarrerCamera(); });
                // Première description dès que la 1re image est partie
                main.postDelayed(() -> demander("Décris ce qui est devant moi."), 1800);
                return;
            }
            if (m.has("goAway")) { etat("Google va couper bientôt"); return; }
            JSONObject sc = m.optJSONObject("serverContent");
            if (sc == null) return;
            if (sc.optBoolean("interrupted", false)) { viderHp(); }
            if (sc.optBoolean("turnComplete", false)) { nbReponses++; finParole = Math.max(SystemClock.uptimeMillis(), parleJusqua); compteur(); }
            JSONObject tr = sc.optJSONObject("outputTranscription");
            if (tr != null && tr.optString("text", "").length() > 0) {
                final String t = tr.optString("text");
                main.post(() -> ec.parole(t));
            }
            JSONObject in = sc.optJSONObject("inputTranscription");
            if (in != null && in.optString("text", "").length() > 0) {
                final String t = in.optString("text");
                main.post(() -> { ec.entendu(t); if (estStop(t)) arreter(null); });
            }
            JSONObject tour = sc.optJSONObject("modelTurn");
            JSONArray parts = tour == null ? null : tour.optJSONArray("parts");
            if (parts != null) for (int i = 0; i < parts.length(); i++) {
                JSONObject d = parts.getJSONObject(i).optJSONObject("inlineData");
                if (d == null) continue;
                String mime = d.optString("mimeType", "");
                if (!mime.isEmpty() && !mime.startsWith("audio")) continue;
                int taux = 24000;
                int k = mime.indexOf("rate=");
                if (k >= 0) try { taux = Integer.parseInt(mime.substring(k + 5).replaceAll("[^0-9].*", "")); } catch (Exception ignored) { }
                jouer(Base64.decode(d.optString("data", ""), Base64.DEFAULT), taux);
            }
        } catch (Exception e) {
            etat("message illisible " + e.getClass().getSimpleName());
        }
    }

    private static boolean estStop(String t) {
        String n = MainActivity.norm(t);
        for (String m : new String[]{"stop", "stoppe", "arrete", "arreter", "barka", "baraka", "khlas", "khalas", "safi", "c est bon"})
            if (n.contains(" " + m + " ")) return true;
        return false;
    }

    /** Demande à l'IA de parler (première description, ou l'image a changé). */
    private void demander(String phrase) {
        if (!actif || !pret || ws == null) return;
        dernierDemande = SystemClock.uptimeMillis();
        nbQuestions++;
        compteur();
        try {
            ws.send(new JSONObject().put("realtimeInput", new JSONObject().put("text", phrase)).toString());
        } catch (Exception ignored) { }
    }

    // ------------------------------------------------------------------ son : micro -> Google, Google -> haut-parleur

    private void demarrerSon() {
        if (!actif) return;
        try {
            int min = AudioTrack.getMinBufferSize(hpTaux, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
            hp = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(hpTaux).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(Math.max(min, hpTaux * 2))
                    .setTransferMode(AudioTrack.MODE_STREAM).build();
            hp.play();
        } catch (Exception e) { etat("haut-parleur " + e.getMessage()); }

        try {
            int taux = 16000;
            int min = AudioRecord.getMinBufferSize(taux, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            micro = new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, taux,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, taux));
            try {
                if (android.media.audiofx.AcousticEchoCanceler.isAvailable())
                    android.media.audiofx.AcousticEchoCanceler.create(micro.getAudioSessionId()).setEnabled(true);
            } catch (Exception ignored) { }
            micro.startRecording();
        } catch (SecurityException e) { arreter("micro: permission"); return; }
        catch (Exception e) { etat("micro " + e.getMessage()); return; }

        filMicro = new Thread(() -> {
            byte[] buf = new byte[3200];              // 100 ms
            byte[] silence = new byte[3200];
            while (actif && micro != null) {
                int n = micro.read(buf, 0, buf.length);
                if (n <= 0) continue;
                // Pendant que l'IA parle, on envoie du silence : elle ne s'entend pas elle-même
                byte[] envoi = SystemClock.uptimeMillis() < parleJusqua ? silence : buf;
                try {
                    ws.send(new JSONObject().put("realtimeInput", new JSONObject().put("audio", new JSONObject()
                            .put("mimeType", "audio/pcm;rate=16000")
                            .put("data", Base64.encodeToString(envoi, 0, n, Base64.NO_WRAP)))).toString());
                } catch (Exception ignored) { }
            }
        }, "microLive");
        filMicro.start();
    }

    private synchronized void jouer(byte[] pcm, int taux) {
        if (!actif || pcm.length == 0) return;
        if (hp == null || taux != hpTaux) {
            hpTaux = taux;
            try { if (hp != null) hp.release(); } catch (Exception ignored) { }
            hp = null;
            main.post(this::demarrerHpSeul);
            return;
        }
        // durée de ce morceau, ajoutée à ce qui reste à jouer (+ 0,6 s de marge)
        long ms = pcm.length * 1000L / (2L * taux);
        long now = SystemClock.uptimeMillis();
        parleJusqua = Math.max(parleJusqua, now) + ms + (parleJusqua < now ? 600 : 0);
        try { hp.write(pcm, 0, pcm.length); } catch (Exception ignored) { }
    }

    private void demarrerHpSeul() {
        try {
            hp = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(hpTaux).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(hpTaux * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM).build();
            hp.play();
        } catch (Exception ignored) { }
    }

    private synchronized void viderHp() {
        try { if (hp != null) { hp.pause(); hp.flush(); hp.play(); } } catch (Exception ignored) { }
        parleJusqua = 0;
    }

    // ------------------------------------------------------------------ caméra : 1 image par seconde

    private void demarrerCamera() {
        if (!actif) return;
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
            if (id == null) { arreter("camera: pas de camera arriere"); return; }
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
                    try {
                        d.createCaptureSession(Arrays.asList(lecteur.getSurface()), new CameraCaptureSession.StateCallback() {
                            @Override public void onConfigured(CameraCaptureSession s) {
                                try {
                                    CaptureRequest.Builder b = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                                    b.addTarget(lecteur.getSurface());
                                    b.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
                                    b.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                                    s.setRepeatingRequest(b.build(), null, camH);
                                } catch (Exception e) { arreter("camera: " + e.getMessage()); }
                            }
                            @Override public void onConfigureFailed(CameraCaptureSession s) { arreter("camera: session"); }
                        }, camH);
                    } catch (Exception e) { arreter("camera: " + e.getMessage()); }
                }
                @Override public void onDisconnected(CameraDevice d) { cam = d; if (actif) arreter("camera: deconnectee"); }
                @Override public void onError(CameraDevice d, int e) { cam = d; if (actif) arreter("camera: erreur " + e); }
            }, camH);
        } catch (SecurityException e) {
            arreter("camera: permission");
        } catch (Exception e) {
            arreter("camera: " + e.getMessage());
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

    /** Chaque image de la caméra : 1 par seconde vers Google ; si l'image a changé puis s'est stabilisée, on redemande. */
    private void image(ImageReader r) {
        Image im = null;
        try {
            im = r.acquireLatestImage();
            if (im == null || !actif || !pret) return;
            long now = SystemClock.uptimeMillis();
            if (now - dernierEnvoi < 1000) return;
            dernierEnvoi = now;

            int[] g = grille(im);
            byte[] jpeg = jpeg(im);
            im.close(); im = null;
            if (jpeg != null && ws != null) {
                ws.send(new JSONObject().put("realtimeInput", new JSONObject().put("video", new JSONObject()
                        .put("mimeType", "image/jpeg")
                        .put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP)))).toString());
            }
            // Guide en continu : dès que l'IA a fini de parler (et au moins 3 s après la dernière question),
            // si l'image n'est plus la même que la dernière fois, on demande ce qui est nouveau.
            int depuisDecrit = grilleDecrite == null ? 999 : ecart(g, grilleDecrite);
            int bouge = grillePrec == null ? 999 : ecart(g, grillePrec);
            grillePrec = g;
            boolean silence = now > parleJusqua + 700;
            boolean repondu = nbReponses >= nbQuestions || now - dernierDemande > 12000;   // pas de question en attente
            if (silence && repondu && now - dernierDemande > 3000) {
                boolean nouveau = depuisDecrit > 14 || bouge > 8;
                boolean longtemps = now - dernierDemande > 9000 && (depuisDecrit > 6 || bouge > 4);
                if (nouveau || longtemps) {
                    grilleDecrite = g;
                    main.post(() -> demander("Qu'est-ce qui est nouveau devant moi maintenant ? Une phrase. Si rien n'a changé, ne dis rien."));
                }
            }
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

    private static int ecart(int[] a, int[] b) {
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
            m.postRotate(rotation);
            Bitmap r = Bitmap.createBitmap(bm, 0, 0, w, h, m, true);
            ByteArrayOutputStream o2 = new ByteArrayOutputStream();
            r.compress(Bitmap.CompressFormat.JPEG, 65, o2);
            return o2.toByteArray();
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------ arrêt

    void arreter(String raison) {
        if (arrete) return;
        arrete = true;
        actif = false;
        main.removeCallbacksAndMessages(null);
        try { if (ws != null) ws.close(1000, "fin"); } catch (Exception ignored) { }
        try { if (micro != null) { micro.stop(); micro.release(); } } catch (Exception ignored) { }
        micro = null;
        synchronized (this) {
            try { if (hp != null) { hp.pause(); hp.flush(); hp.release(); } } catch (Exception ignored) { }
            hp = null;
        }
        if (camH != null) camH.post(() -> {
            try { if (cam != null) cam.close(); } catch (Exception ignored) { }
            try { if (lecteur != null) lecteur.close(); } catch (Exception ignored) { }
            camFil.quitSafely();
        });
        try { if (http != null) http.dispatcher().executorService().shutdown(); } catch (Exception ignored) { }
        final String r = raison;
        main.post(() -> ec.fini(r));
    }

    private void etat(String t) { main.post(() -> ec.etat(t)); }

    private void compteur() {
        final String t = "questions " + nbQuestions + " · réponses " + nbReponses;
        main.post(() -> ec.etat(t));
    }
}
