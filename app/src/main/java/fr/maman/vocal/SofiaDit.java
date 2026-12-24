package fr.maman.vocal;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayDeque;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

/**
 * Appli de test : de petites phrases dites avec la VRAIE voix de Sofia (la même que dans la discussion) quand la
 * discussion est arrêtée et qu'une autre appli est devant (télé). La phrase est préparée pendant l'attente, puis gardée
 * dans le téléphone : elle part au bon moment, sans délai et sans micro.
 */
final class SofiaDit {
    private SofiaDit() { }

    static String prete(String chaine) { return "C'est bon, c'est ouvert. Voilà " + chaine + ", vous pouvez écouter."; }
    static final String ENCORE = "Encore un petit peu de patience, ça arrive.";

    /** Les phrases fixes en algérien (voix Achernar), gardées dans l'application : elles marchent sans internet. 0 : pas de son pour cette phrase. */
    static int clip(String t) {
        if (t == null) return 0;
        if (t.startsWith("Votre batterie est à ")) return R.raw.dz_batterie30;
        if (t.startsWith("La batterie est faible, ")) return R.raw.dz_batterie15;
        if (t.startsWith("Attention, batterie à ")) return R.raw.dz_batterie7;
        if (t.startsWith("C'est bon, c'est ouvert. Voilà ")) return R.raw.dz_tele_ok;
        if (t.equals(ENCORE)) return R.raw.dz_tele_attente;
        if (t.startsWith("Je n'ai pas compris") || t.startsWith("Je n'ai pas entendu")) return R.raw.dz_pas_compris;
        if (t.startsWith("Pas de connexion internet") || t.startsWith("Pas d'internet. Les chaînes")) return R.raw.dz_internet;
        if (t.startsWith("Je ne trouve pas ") && !t.contains("clé")) return R.raw.dz_contact;
        if (t.startsWith("Petit problème") || t.startsWith("La télé ne marche pas") || t.startsWith("Les chaînes ne marchent pas")
                || t.startsWith("La récitation ne se charge pas") || t.equals("L'appel n'a pas marché.")
                || t.startsWith("WhatsApp n'a pas pu lancer") || t.equals("La conversation s'est arrêtée.")) return R.raw.dz_probleme;
        return 0;
    }

    /** Le son d'un fichier WAV, sans son en-tête. */
    static byte[] pcm(byte[] wav) {
        for (int i = 12; i + 8 <= wav.length; ) {
            int n = (wav[i + 4] & 255) | (wav[i + 5] & 255) << 8 | (wav[i + 6] & 255) << 16 | (wav[i + 7] & 255) << 24;
            if (wav[i] == 'd' && wav[i + 1] == 'a' && wav[i + 2] == 't' && wav[i + 3] == 'a')
                return java.util.Arrays.copyOfRange(wav, i + 8, i + 8 + (Math.min(n < 0 ? Integer.MAX_VALUE : n, wav.length - i - 8) & ~1));
            if (n < 0) break;
            i += 8 + n + (n & 1);
        }
        return new byte[0];
    }

    /** Joue tout de suite la phrase gardée dans l'application. Rend sa durée en ms, ou 0 si elle n'existe pas ou n'a pas pu partir. */
    static long direClip(Context ctx, String texte, int usage) {
        int r = clip(texte);
        if (r == 0) return 0;
        Context c = ctx.getApplicationContext();
        try (java.io.InputStream i = c.getResources().openRawResource(r)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            for (int n; (n = i.read(b)) > 0; ) o.write(b, 0, n);
            return jouer(c, pcm(o.toByteArray()), usage);
        } catch (Exception e) { return 0; }
    }

    private static final int TAUX = 24000;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final ArrayDeque<String> file = new ArrayDeque<>();
    private static WebSocket ws;
    private static OkHttpClient http;
    private static int modele = 0;
    private static boolean pret = false;
    private static final ByteArrayOutputStream son = new ByteArrayOutputStream();
    private static final StringBuilder dit = new StringBuilder();
    private static AudioTrack piste;
    private static Niveau.Tete tete;
    private static volatile long parleJusqua = 0;
    private static int demande = 0;

    /** Vrai pendant (et juste après) une phrase : ce son n'est pas celui de la chaîne. */
    static boolean parle() { return SystemClock.uptimeMillis() < parleJusqua + 700; }

    private static File fichier(Context c, String t) {
        File d = new File(c.getFilesDir(), "sofia_dit");
        d.mkdirs();
        return new File(d, Conversation.VOIX + "_" + Integer.toHexString(t.hashCode()) + ".pcm");
    }

    static boolean gardee(Context c, String t) { return clip(t) != 0 || fichier(c, t).exists(); }

    /** Prépare les phrases qui manquent (fil principal). */
    static void preparer(Context ctx, String cle, String... textes) {
        final Context c = ctx.getApplicationContext();
        for (String t : textes) if (clip(t) == 0 && !fichier(c, t).exists() && !file.contains(t)) file.add(t);
        if (file.isEmpty() || ws != null || cle == null || cle.isEmpty()) return;
        modele = 0;
        connecter(c, cle);
    }

    private static void connecter(final Context c, final String cle) {
        pret = false;
        if (http == null) http = new OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(0, TimeUnit.MILLISECONDS).build();
        final WebSocket[] moi = new WebSocket[1];
        moi[0] = ws = http.newWebSocket(new Request.Builder()
                .url("wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=" + cle)
                .build(), new WebSocketListener() {
            @Override public void onOpen(WebSocket s, Response r) {
                try {
                    s.send(new JSONObject().put("setup", new JSONObject()
                            .put("model", "models/" + Conversation.MODELES[modele])
                            .put("generationConfig", new JSONObject().put("responseModalities", new JSONArray().put("AUDIO"))
                                    .put("speechConfig", new JSONObject().put("voiceConfig", new JSONObject().put("prebuiltVoiceConfig",
                                            new JSONObject().put("voiceName", Conversation.VOIX)))))
                            .put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text",
                                    "Tu es l'assistante vocale d'un téléphone. Voix claire, calme et polie, français normal, sans accent. "
                                            + "Quand tu reçois [DIS] suivi d'une phrase, dis cette phrase exactement, une seule fois, et rien d'autre."))))
                            .put("outputAudioTranscription", new JSONObject())).toString());
                } catch (Exception e) { main.post(() -> panne(c, cle, s)); }
            }
            @Override public void onMessage(WebSocket s, String t) { main.post(() -> recu(c, s, t)); }
            @Override public void onMessage(WebSocket s, okio.ByteString o) { final String t = o.utf8(); main.post(() -> recu(c, s, t)); }
            @Override public void onClosing(WebSocket s, int code, String r) { s.close(1000, null); main.post(() -> panne(c, cle, s)); }
            @Override public void onFailure(WebSocket s, Throwable t, Response r) { main.post(() -> panne(c, cle, s)); }
        });
        main.postDelayed(() -> { if (ws == moi[0]) fermer(); }, 30_000);       // jamais une connexion oubliée
    }

    private static void panne(Context c, String cle, WebSocket s) {
        if (s != ws) return;
        boolean etaitPret = pret;
        ws = null;
        if (!etaitPret && ++modele < Conversation.MODELES.length) connecter(c, cle);
        else fermer();
    }

    private static void fermer() {
        WebSocket s = ws;
        ws = null; pret = false;
        file.clear();
        if (s != null) try { s.close(1000, null); } catch (Exception ignored) { }
    }

    private static void suivante() {
        son.reset(); dit.setLength(0);
        if (file.isEmpty() || ws == null) { fermer(); return; }
        try { ws.send(new JSONObject().put("realtimeInput", new JSONObject().put("text", "[DIS] " + file.peek())).toString()); }
        catch (Exception e) { fermer(); }
    }

    private static void recu(Context c, WebSocket s, String t) {
        if (s != ws) return;
        try {
            JSONObject m = new JSONObject(t);
            if (m.has("setupComplete")) { pret = true; suivante(); return; }
            JSONObject sc = m.optJSONObject("serverContent");
            if (sc == null) return;
            JSONObject tr = sc.optJSONObject("outputTranscription");
            if (tr != null) dit.append(tr.optString("text", ""));
            JSONObject tour = sc.optJSONObject("modelTurn");
            JSONArray p = tour == null ? null : tour.optJSONArray("parts");
            if (p != null) for (int i = 0; i < p.length(); i++) {
                JSONObject d = p.getJSONObject(i).optJSONObject("inlineData");
                if (d == null || !d.optString("mimeType", "audio").startsWith("audio")) continue;
                byte[] b = Base64.decode(d.optString("data", ""), Base64.DEFAULT);
                son.write(b, 0, b.length);
            }
            if (sc.optBoolean("turnComplete", false) && !file.isEmpty()) {
                String voulu = file.poll();
                byte[] pcm = son.toByteArray();
                if (bonne(voulu, dit.toString(), pcm.length / (2.0 * TAUX))) {
                    File f = fichier(c, voulu), tmp = new File(f.getPath() + ".tmp");
                    try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(pcm); }
                    tmp.renameTo(f);
                }
                suivante();
            }
        } catch (Exception ignored) { }
    }

    /** A-t-elle dit la phrase, et rien de plus ? (la transcription peut écrire les noms autrement) */
    static boolean bonne(String voulu, String entendu, double secondes) {
        if (secondes < 0.8 || secondes > 12) return false;
        String v = CatalogueTV.norm(voulu).trim(), e = CatalogueTV.norm(entendu).trim();
        if (e.isEmpty()) return true;                  // pas de transcription : la durée suffit
        if (e.length() > v.length() * 1.6 + 10) return false;
        String fin = v.substring(v.lastIndexOf(' ') + 1);
        return e.contains(fin);
    }

    /** Dit la phrase dès qu'elle est prête (attend au plus maxMs), si c'est encore utile. */
    static void dire(Context ctx, String texte, long maxMs, java.util.function.BooleanSupplier utile) {
        dire(ctx.getApplicationContext(), texte, SystemClock.uptimeMillis() + maxMs, utile, ++demande);
    }

    private static void dire(Context c, String texte, long limite, java.util.function.BooleanSupplier utile, int n) {
        if (n != demande || !utile.getAsBoolean()) return;
        if (clip(texte) != 0) {
            if (!parle()) { direClip(c, texte, AudioAttributes.USAGE_MEDIA); return; }
            if (SystemClock.uptimeMillis() < limite) main.postDelayed(() -> dire(c, texte, limite, utile, n), 150);
            return;
        }
        File f = fichier(c, texte);
        if (f.exists() && !parle()) { jouer(c, f); return; }
        if (SystemClock.uptimeMillis() < limite) main.postDelayed(() -> dire(c, texte, limite, utile, n), 150);
    }

    private static void jouer(Context c, File f) {
        try {
            byte[] pcm = new byte[(int) (f.length() / 2 * 2)];
            try (java.io.DataInputStream i = new java.io.DataInputStream(new FileInputStream(f))) { i.readFully(pcm); }
            jouer(c, pcm, AudioAttributes.USAGE_MEDIA);
        } catch (Exception ignored) { }
    }

    /** Rend la durée en ms, ou 0 si le son n'a pas pu partir. */
    private static long jouer(Context c, byte[] pcm, int usage) {
        if (pcm.length < 2) return 0;
        try {
            taire();
            final AudioAttributes a = new AudioAttributes.Builder().setUsage(usage).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
            final AudioTrack p = new AudioTrack.Builder().setAudioAttributes(a)
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(TAUX).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(pcm.length).setTransferMode(AudioTrack.MODE_STATIC).build();
            p.write(pcm, 0, pcm.length);
            p.setVolume(usage == AudioAttributes.USAGE_ALARM ? 1f : Conversation.gain(c));
            tete = () -> { try { return p.getPlaybackHeadPosition(); } catch (Exception e) { return 0; } };
            Niveau.ouvrir(TAUX, tete);                 // le logo suit aussi ces phrases
            Niveau.ecrire(tete, pcm, 0, pcm.length);
            // la télé baisse pendant que Sofia parle, puis remonte toute seule
            final AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            final AudioFocusRequest q = android.os.Build.VERSION.SDK_INT >= 26 ? new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(a).build() : null;
            if (q != null) am.requestAudioFocus(q);
            piste = p;
            long ms = pcm.length * 1000L / (2 * TAUX);
            parleJusqua = SystemClock.uptimeMillis() + ms;
            p.play();
            main.postDelayed(() -> {
                if (q != null) am.abandonAudioFocusRequest(q);
                if (piste == p) taire();
            }, ms + 150);
            return ms;
        } catch (Exception e) { return 0; }
    }

    /** Se tait tout de suite, et oublie ce qui attendait. */
    static void arreter() { demande++; taire(); }

    private static void taire() {
        AudioTrack p = piste;
        piste = null;
        if (p == null) return;
        parleJusqua = Math.min(parleJusqua, SystemClock.uptimeMillis());
        Niveau.fermer(tete);
        try { p.stop(); } catch (Exception ignored) { }
        try { p.release(); } catch (Exception ignored) { }
    }
}
