package fr.maman.vocal;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Appli de test : retrouver un objet au son, comme un radar de recul. Plus le téléphone vise l'objet, et plus l'objet est près, plus ça bipe vite.
 * Google dit où est l'objet sur une image toutes les 4 secondes ; entre deux images, le gyroscope du téléphone suit ses mouvements tout de suite.
 * Ce n'est pas une mesure : aucune distance n'est jamais annoncée. Objet pas vu : silence.
 */
final class Radar implements SensorEventListener {
    /** Plus aigu que « tu peux parler » (988 Hz) : on ne les confond pas. */
    static final double[] NOTE = {1480.0};
    static final int BIP_MS = 60, ENTRE_IMAGES_MS = 4200, VALABLE_MS = 7500;
    private static final int TAUX = 24000;
    private static final String[] MODELES = {"gemini-flash-lite-latest", "gemini-flash-latest"};

    interface Etat { int tenu(); boolean parle(); boolean ecoute(); }

    private final Context ctx;
    private final String cle, objet;
    private final Etat etat;
    private final HandlerThread fil = new HandlerThread("radar");
    private final Handler h;
    private volatile boolean actif = true, demande = false;
    private AudioTrack piste;
    private SensorManager capteurs;
    private long derniereImage = -ENTRE_IMAGES_MS, gyroA = 0;
    private volatile double versHaut = 0, versDroite = 0;       // de combien le téléphone a tourné depuis le début, en radians
    private volatile Place place;
    private int modele = 0, vus = 0, demandes = 0;
    private boolean reglage = true;

    /** Où était l'objet sur une image : milieu et grandeur, de 0 à 1, et comment était tourné le téléphone à cet instant. */
    static final class Place { double x, y, grand, haut, droite; long quand; }

    Radar(Context c, String cle, String objet, Etat e) {
        ctx = c.getApplicationContext();
        this.cle = cle;
        this.objet = objet;
        etat = e;
        fil.start();
        h = new Handler(fil.getLooper());
        h.post(this::preparer);
    }

    private void preparer() {
        try {
            byte[] b = Sons.notes(NOTE, BIP_MS);
            piste = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(TAUX).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(b.length).setTransferMode(AudioTrack.MODE_STATIC).build();
            piste.write(b, 0, b.length);
            capteurs = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
            Sensor g = capteurs == null ? null : capteurs.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
            if (g != null) capteurs.registerListener(this, g, SensorManager.SENSOR_DELAY_GAME, h);
        } catch (Exception ignored) { }
        h.post(this::battre);
    }

    @Override public void onAccuracyChanged(Sensor s, int a) { }
    @Override public void onSensorChanged(SensorEvent e) {
        if (gyroA != 0) {
            double dt = Math.min(0.1, (e.timestamp - gyroA) / 1e9);
            double[] v = redresser(e.values[0], e.values[1], etat.tenu());
            versDroite += v[0] * dt;
            versHaut += v[1] * dt;
        }
        gyroA = e.timestamp;
    }

    /** Vitesse de rotation du téléphone (axes de l'écran) → axes de la pièce : {autour de la droite, autour du haut}. tenu : 0 debout, 90 tourné d'un quart dans le sens de l'horloge… */
    static double[] redresser(double x, double y, int tenu) {
        double a = Math.toRadians(tenu), c = Math.cos(a), s = Math.sin(a);
        return new double[]{x * c + y * s, y * c - x * s};
    }

    /** Où est l'objet maintenant : le téléphone tourne à gauche, l'objet part à droite de l'image ; il se lève, l'objet descend. */
    static double[] maintenant(Place p, double droite, double haut, boolean debout) {
        double champX = debout ? 0.87 : 1.13, champY = debout ? 1.13 : 0.87;       // ce que voit la caméra d'un bord à l'autre, à peu près
        return new double[]{p.x + (haut - p.haut) / champX, p.y + (droite - p.droite) / champY};
    }

    /** Millisecondes entre deux bips ; 0 = silence, l'objet n'est plus devant la caméra. */
    static int rythme(double x, double y, double grand) {
        double loin = Math.hypot(x - 0.5, y - 0.5);
        if (loin > 0.85) return 0;
        double vise = 1 - Math.min(1, loin / 0.6), pres = Math.min(1, grand / 0.4);
        return (int) Math.round(1000 - 870 * (0.45 * vise + 0.55 * pres));
    }

    private int rythme() {
        Place p = place;
        if (p == null || SystemClock.uptimeMillis() - p.quand > VALABLE_MS) return 0;
        double[] o = maintenant(p, versDroite, versHaut, etat.tenu() % 180 == 0);
        return rythme(o[0], o[1], p.grand);
    }

    private void battre() {
        if (!actif) return;
        int ms = rythme();
        if (ms > 0 && !etat.ecoute()) try {                          // elle parle : on se tait et on l'écoute
            piste.stop();
            piste.reloadStaticData();
            piste.setVolume(etat.parle() ? 0.25f : 0.8f);            // Nour parle : les bips passent derrière sa voix
            piste.play();
        } catch (Exception ignored) { }
        h.postDelayed(this::battre, ms > 0 ? ms : 120);
    }

    /** Pour la voix : la même chose que les bips, avec des mots. Vide si on ne sait pas. */
    String ou() {
        Place p = place;
        if (p == null || SystemClock.uptimeMillis() - p.quand > VALABLE_MS) return "";
        double[] o = maintenant(p, versDroite, versHaut, etat.tenu() % 180 == 0);
        return ou(o[0], o[1], p.grand);
    }
    static String ou(double x, double y, double grand) {
        String cote = x < 0.35 ? "à gauche" : x > 0.65 ? "à droite" : "", haut = y < 0.3 ? "en haut" : y > 0.7 ? "en bas" : "";
        String r = cote.isEmpty() ? haut : haut.isEmpty() ? cote : cote + " et " + haut;
        return r.isEmpty() ? grand > 0.4 ? "au milieu, tout près" : "au milieu" : r;
    }

    /** Une image de la caméra, déjà redressée. */
    void image(byte[] jpeg) {
        long now = SystemClock.uptimeMillis();
        if (!actif || demande || now - derniereImage < ENTRE_IMAGES_MS || modele >= MODELES.length) return;
        derniereImage = now;
        demande = true;
        final double haut = versHaut, droite = versDroite;
        new Thread(() -> {
            try {
                Place p = lirePlace(demander(jpeg));
                demandes++;
                if (p != null) {
                    vus++;
                    p.haut = haut;
                    p.droite = droite;
                    p.quand = now;
                    if (vus == 1) Journal.note(ctx, "radar : objet repéré, réponse en " + (SystemClock.uptimeMillis() - now) + " ms");
                }
                place = p;
            } catch (Exception e) {
                Journal.note(ctx, "radar : " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
            } finally { demande = false; }
        }, "radarImage").start();
    }

    private String demander(byte[] jpeg) throws Exception {
        String consigne = "Une personne aveugle cherche cet objet : « " + objet + " ». Est-il visible sur cette image ? Réponds seulement en JSON : "
                + "{\"vu\": true, \"box_2d\": [ymin, xmin, ymax, xmax]} avec des nombres de 0 à 1000 autour de l'objet, ou {\"vu\": false} s'il n'est pas là ou si tu n'es pas sûr.";
        JSONObject gen = new JSONObject().put("responseMimeType", "application/json");
        if (reglage) gen.put("thinkingConfig", new JSONObject().put("thinkingLevel", "minimal"));
        JSONObject corps = new JSONObject().put("generationConfig", gen).put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", new JSONArray()
                .put(new JSONObject().put("inline_data", new JSONObject().put("mime_type", "image/jpeg").put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP))))
                .put(new JSONObject().put("text", consigne)))));
        HttpURLConnection c = (HttpURLConnection) new URL("https://generativelanguage.googleapis.com/v1beta/models/" + MODELES[modele] + ":generateContent").openConnection();
        try {
            c.setRequestMethod("POST");
            c.setConnectTimeout(4000);
            c.setReadTimeout(6000);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            c.setRequestProperty("x-goog-api-key", cle);
            try (OutputStream o = c.getOutputStream()) { o.write(corps.toString().getBytes("UTF-8")); }
            int code = c.getResponseCode();
            if (code == 400 && reglage) { reglage = false; throw new Exception("réglage refusé, on réessaie sans"); }
            if (code == 429 || code == 404 || code == 400) { modele++; throw new Exception("modèle " + modele + " refusé (" + code + ")"); }      // trop de demandes, ou nom retiré : l'autre modèle, puis la voix seule
            if (code >= 400) throw new Exception("Google " + code);
            ByteArrayOutputStream r = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) { byte[] b = new byte[8192]; int n; while ((n = in.read(b)) > 0) r.write(b, 0, n); }
            JSONArray parts = new JSONObject(r.toString("UTF-8")).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts");
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < parts.length(); i++) if (!parts.getJSONObject(i).optBoolean("thought", false)) s.append(parts.getJSONObject(i).optString("text", ""));
            return s.toString();
        } finally { c.disconnect(); }
    }

    /** Les quatre nombres du cadre, ou rien si l'objet n'est pas vu ou si la réponse n'a pas de sens. */
    static Place lirePlace(String t) {
        if (t == null || t.replaceAll("\\s", "").contains("\"vu\":false")) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\[\\s*([0-9.]+)\\s*,\\s*([0-9.]+)\\s*,\\s*([0-9.]+)\\s*,\\s*([0-9.]+)\\s*]").matcher(t);
        if (!m.find()) return null;
        double[] v = new double[4];
        for (int i = 0; i < 4; i++) v[i] = Double.parseDouble(m.group(i + 1)) / 1000;
        if (v[2] <= v[0] || v[3] <= v[1] || v[2] > 1.01 || v[3] > 1.01) return null;
        Place p = new Place();
        p.y = (v[0] + v[2]) / 2;
        p.x = (v[1] + v[3]) / 2;
        p.grand = Math.max(v[2] - v[0], v[3] - v[1]);
        return p;
    }

    void fermer() {
        if (!actif) return;
        actif = false;
        place = null;
        Journal.note(ctx, "radar fermé : " + demandes + " images, objet vu " + vus + " fois");
        h.post(() -> {
            try { if (capteurs != null) capteurs.unregisterListener(this); } catch (Exception ignored) { }
            try { if (piste != null) piste.release(); } catch (Exception ignored) { }
            fil.quitSafely();
        });
    }
}
