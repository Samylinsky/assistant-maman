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

    /** Demande de son fils (25 décembre 2026) : rien avant que ce soit vraiment fait, puis cette phrase. */
    static String voila(String quoi) { return "Voilà " + quoi + ", " + nom + "."; }

    /** Le prénom qu'elle dit : écrit par le fils dans l'application, gardé dans le téléphone. Jamais dans le code ni dans le journal. */
    static volatile String nom = "Hajja";
    static void chargerNom(Context c) {
        String n = c.getSharedPreferences("conversation", Context.MODE_PRIVATE).getString("prenom", "").trim();
        nom = n.isEmpty() ? "Hajja" : Arabe.titre(n);
        Darja.charger(c);
        if (BuildConfig.ESSAI) Conversation.voixAuMaximum(c);
        Accueil.charger(c);
    }
    /** Le dialogue demandé par son fils (28 décembre 2026) : « TikTok » → j'ouvre ; ouvert pour de vrai → voilà. */
    static String jouvre(String quoi) { return "Oui, j'ouvre " + quoi + "."; }
    static String jeMets(String quoi) { return "Oui, je mets " + quoi + "."; }
    static String ouvert() { return "Voilà, c'est ouvert, " + nom + "."; }
    /** Tout de suite, seulement si la phrase est déjà gardée ; sinon elle se prépare pour la prochaine fois, et rien n'est retardé. */
    static void siGardee(Context c, String cle, String t) {
        if (gardee(c, t)) dire(c, t, 0, () -> true); else if (cle != null && !cle.isEmpty()) preparer(c, cle, t);
    }
    /** Combien de temps il reste à la phrase en cours. */
    static long resteMs() { return Math.max(0, parleJusqua - SystemClock.uptimeMillis()); }
    /** Le son d'une phrase gardée, ou null. */
    static byte[] son(Context c, String t) { try { return gardee(c, t) ? lire(fichier(c, t)) : null; } catch (Exception e) { return null; } }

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

    /** Les noms des chaînes, dits tout seuls quand elle zappe : « Samira TV. » */
    static volatile java.util.Set<String> nomsSeuls = java.util.Collections.emptySet();
    static String nomSeul(String nom) { return nom + "."; }

    /** Ce qui est vraiment dit : en arabe algérien, sauf si elle a demandé le français. */
    static String dits(String t) {
        if (Accueil.est(t)) return Accueil.dite(t);
        if (nomsSeuls.contains(t)) return Darja.active ? Darja.nom(t.substring(0, t.length() - 1)) : t;
        String d = Darja.active ? Darja.dire(t, nom) : null;
        return d == null ? t : d;
    }

    /** La phrase telle qu'elle part chez Google. Le son gardé porte son nom : quand l'écriture change, la phrase est refaite. */
    static String envoyee(String t) {
        String d = dits(t);
        if (Darja.arabe(d)) return d;
        return Arabe.ecrire(nom.startsWith("Hajja ") ? d.replace(", " + nom, " يا " + Arabe.appel(nom)) : d);
    }

    private static File fichier(Context c, String t) {
        File d = new File(c.getFilesDir(), "sofia_dit");
        d.mkdirs();
        return new File(d, Conversation.VOIX + "_" + Integer.toHexString(envoyee(t).hashCode()) + ".pcm");
    }

    static boolean gardee(Context c, String t) { return fichier(c, t).exists(); }

    /** Prépare les phrases qui manquent (fil principal). */
    static void preparer(Context ctx, String cle, String... textes) {
        final Context c = ctx.getApplicationContext();
        for (String t : textes) if (!fichier(c, t).exists() && !file.contains(t)) file.add(t);
        if (file.isEmpty() || ws != null || cle == null || cle.isEmpty()) return;
        modele = 0;
        connecter(c, cle);
    }

    private static void connecter(final Context c, final String cle) {
        pret = false;
        final boolean oui = file.contains(Accueil.OUI_COURT);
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
                                            + "« " + Arabe.HAJJA + " » se dit à l'algérienne : le ح soufflé du fond de la gorge, le « dj » appuyé, jamais « g », et aucun « r » dans ce mot. "
                                            + "Une phrase en lettres arabes est de la darija algérienne : dis-la comme une fille d'Alger qui parle à une dame âgée de sa famille, voix douce, claire et pas trop vite, vrai accent algérien, jamais marocain, égyptien ni littéraire : le ع et le ح s'entendent, le ر est roulé, le « jj » de « الحَاجَّة » est appuyé. Un nom écrit en lettres françaises dedans se dit normalement. "
                                            + (oui ? "« " + Accueil.enArabe(Accueil.OUI_COURT) + " » tout seul : un seul mot, en français, comme « oui, je t'écoute », doux et respectueux, le ton qui monte à peine à la fin. " : "")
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
        if (!etaitPret) Journal.note(c, "voix : pas de ligne pour préparer les phrases");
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
        try { ws.send(new JSONObject().put("realtimeInput", new JSONObject().put("text", "[DIS] " + envoyee(file.peek()))).toString()); }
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
                boolean ok = bonne(voulu, dit.toString(), pcm.length / (2.0 * TAUX));
                if (Accueil.est(voulu)) Journal.note(c, "accueil préparé : " + (ok ? "gardé" : "refusé") + " (" + pcm.length / (2 * TAUX / 1000) + " ms, " + dit.toString().trim().length() + " lettres)");
                if (ok) {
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
        final String vrai = dits(voulu);
        if (nomsSeuls.contains(voulu)) return secondes >= 0.35 && secondes <= 5 && entendu.replaceAll("\\p{Mn}", "").trim().length() <= vrai.length() * 2 + 12;      // un nom très court, que Google écrit de mille façons (« Algérie trois »)
        if (Accueil.OUI_COURT.equals(voulu)) return Accueil.ouiBon(entendu, secondes);
        if (Darja.arabe(vrai)) return Darja.bonne(vrai, entendu, secondes);
        String v = CatalogueTV.norm(voulu).trim(), e = CatalogueTV.norm(entendu).trim(), n = " " + CatalogueTV.norm(nom).trim();
        if (secondes < (v.startsWith("oui") && v.length() < 24 ? 0.4 : 0.8) || secondes > 12) return false;
        if (e.isEmpty()) return true;                  // pas de transcription : la durée suffit
        if (e.length() > v.length() * 1.6 + 10) return false;
        if (v.endsWith(" hajja")) v = v.substring(0, v.length() - 6);
        else if (n.length() > 1 && v.endsWith(n)) v = v.substring(0, v.length() - n.length());              // un prénom s'écrit de plusieurs façons
        String fin = v.substring(v.lastIndexOf(' ') + 1);
        if (e.replace(" ", "").contains(fin)) return true;                         // « Tik Tok »
        return v.startsWith("voila ") && e.contains("voila ") && e.length() >= v.length() * 0.6;      // un nom écrit autrement, mais la phrase est entière
    }

    /** Combien de temps dure une phrase gardée. */
    static long dureeMs(Context c, String t) {
        try { return lire(fichier(c, t)).length * 1000L / (2 * TAUX); } catch (Exception e) { return 0; }
    }

    private static byte[] lire(File f) throws java.io.IOException {
        byte[] pcm = new byte[(int) (f.length() / 2 * 2)];
        try (java.io.DataInputStream i = new java.io.DataInputStream(new FileInputStream(f))) { i.readFully(pcm); }
        return sansBlancs(pcm);
    }

    /** Enlève le silence du début et de la fin (on garde 40 ms) : la phrase part tout de suite et finit plus tôt. */
    static byte[] sansBlancs(byte[] pcm) {
        int n = pcm.length / 2, a = 0, b = n;
        while (a < n && Math.abs(echantillon(pcm, a)) < SILENCE) a++;
        if (a == n) return pcm;
        while (b > a && Math.abs(echantillon(pcm, b - 1)) < SILENCE) b--;
        int marge = TAUX * 40 / 1000;
        a = Math.max(0, a - marge);
        b = Math.min(n, b + marge);
        return java.util.Arrays.copyOfRange(pcm, a * 2, b * 2);
    }
    private static final int SILENCE = 300;
    private static int echantillon(byte[] pcm, int i) { return (short) ((pcm[2 * i] & 255) | pcm[2 * i + 1] << 8); }

    /** Combien d'autres sons (vidéo, télé) sont en marche dans le téléphone, sans compter les voix. */
    static int autresSons(Context c) {
        int n = 0;
        try {
            for (android.media.AudioPlaybackConfiguration p : ((AudioManager) c.getSystemService(Context.AUDIO_SERVICE)).getActivePlaybackConfigurations()) {
                AudioAttributes a = p.getAudioAttributes();
                int u = a.getUsage();
                if (a.getContentType() != AudioAttributes.CONTENT_TYPE_SPEECH
                        && (u == AudioAttributes.USAGE_MEDIA || u == AudioAttributes.USAGE_GAME || u == AudioAttributes.USAGE_UNKNOWN)) n++;
            }
        } catch (Exception ignored) { }
        return n;
    }

    /** Dit tout de suite une phrase gardée, juste avant une vidéo. Si la vidéo démarre avant la fin, elle s'efface : jamais sa voix sur la vidéo. */
    static void direAvantVideo(Context ctx, String texte) {
        demande++;
        final Context c = ctx.getApplicationContext();
        jouer(c, fichier(c, texte));
        if (piste != null) ceder(c, piste, autresSons(c), 0);
    }

    /** moins : le plus petit nombre d'autres sons vu depuis le début ; un de plus = la vidéo a démarré. */
    private static void ceder(final Context c, final AudioTrack p, final int moins, final int deSuite) {
        main.postDelayed(() -> {
            if (piste != p) return;
            int n = autresSons(c);
            if (n <= moins) { ceder(c, p, n, 0); return; }
            if (parleJusqua - SystemClock.uptimeMillis() < 350) return;                   // elle a presque fini
            if (deSuite < 4) { ceder(c, p, moins, deSuite + 1); return; }                 // un son ouvert à l'avance n'est pas encore la vidéo
            Journal.note(c, "la vidéo a démarré avant la fin de la phrase : elle se tait");
            try { p.setVolume(Conversation.gain(c) * 0.3f); } catch (Exception ignored) { }
            main.postDelayed(() -> { if (piste == p) taire(); }, 80);
        }, 50);
    }

    /** Dit la phrase dès qu'elle est prête (attend au plus maxMs), si c'est encore utile. */
    static void dire(Context ctx, String texte, long maxMs, java.util.function.BooleanSupplier utile) {
        dire(ctx.getApplicationContext(), texte, SystemClock.uptimeMillis() + maxMs, utile, ++demande);
    }

    private static void dire(Context c, String texte, long limite, java.util.function.BooleanSupplier utile, int n) {
        if (n != demande || !utile.getAsBoolean()) return;
        File f = fichier(c, texte);
        if (f.exists() && !parle()) { jouer(c, f); return; }
        if (SystemClock.uptimeMillis() < limite) main.postDelayed(() -> dire(c, texte, limite, utile, n), 150);
    }

    /** « Oui ? » hors d'une discussion (message vocal, sans internet). Rend sa durée ; pas encore préparé : la sonnette. */
    static long oui(Context ctx) {
        final Context c = ctx.getApplicationContext();
        long ms = gardee(c, Accueil.OUI_COURT) ? dureeMs(c, Accueil.OUI_COURT) : 0;
        if (ms == 0) { Sons.parleVocal(c); return Sons.VOCAL_MS; }
        demande++;
        Sons.senti(c);
        jouer(c, fichier(c, Accueil.OUI_COURT));
        return ms;
    }

    private static void jouer(Context c, File f) {
        try {
            byte[] pcm = lire(f);
            taire();
            final AudioAttributes a = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
            final AudioTrack p = new AudioTrack.Builder().setAudioAttributes(a)
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(TAUX).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(pcm.length).setTransferMode(AudioTrack.MODE_STATIC).build();
            p.write(pcm, 0, pcm.length);
            p.setVolume(Conversation.gain(c));
            tete = () -> { try { return p.getPlaybackHeadPosition(); } catch (Exception e) { return 0; } };
            Niveau.ouvrir(TAUX, tete);                 // le logo suit aussi ces phrases
            Niveau.ecrire(tete, pcm, 0, pcm.length);
            // la télé baisse pendant que Sofia parle, puis remonte toute seule
            final AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            final boolean appel = am.getMode() == AudioManager.MODE_IN_CALL || am.getMode() == AudioManager.MODE_IN_COMMUNICATION;      // pendant un appel, on ne touche pas à son son
            final AudioFocusRequest q = !appel && android.os.Build.VERSION.SDK_INT >= 26 ? new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(a).build() : null;
            if (q != null) am.requestAudioFocus(q);
            piste = p;
            long ms = pcm.length * 1000L / (2 * TAUX);
            parleJusqua = SystemClock.uptimeMillis() + ms;
            p.play();
            main.postDelayed(() -> {
                if (q != null) am.abandonAudioFocusRequest(q);
                if (piste == p) taire();
            }, ms + 150);
        } catch (Exception ignored) { }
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
