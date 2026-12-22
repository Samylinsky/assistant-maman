package fr.maman.vocal;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

/**
 * Appli de test : le tasbih avec Sofia. Elle dit chaque phrase, Hajja la dit avec elle.
 * Les phrases sont créées une seule fois avec la voix de Sofia, le fils les écoute et les valide, puis tout marche sans internet.
 * Un toucher : pause / reprise. Appui long : arrêt.
 */
class Tasbih {

    static final String[] IDS = {"subhanallah", "alhamdulillah", "allahuakbar", "astaghfirullah", "lailaha", "salat"};
    static final String[] NOMS = {"SubhanAllah", "Alhamdulillah", "Allahu Akbar", "Astaghfirullah", "La ilaha illallah", "Salat sur le Prophète ﷺ"};
    private static final String[] TEXTES = {"سُبْحَانَ اللَّهِ", "الْحَمْدُ لِلَّهِ", "اللَّهُ أَكْبَرُ", "أَسْتَغْفِرُ اللَّهَ",
            "لَا إِلَهَ إِلَّا اللَّهُ", "اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ"};
    /** La même Sofia que dans la discussion (même modèle, même voix) : c'est cette voix que la famille aime. */
    private static final String CONSIGNE = "Tu es Sofia, une femme algérienne musulmane, douce et pieuse. Tu fais le tasbih à voix haute, à côté d'une dame âgée qui le dit avec toi. "
            + "Voix douce, calme, recueillie, lente, bien articulée, prononciation arabe parfaite. Tu dis UNIQUEMENT la phrase demandée : aucun autre mot, pas de bonjour, pas de commentaire.";

    // ------------------------------------------------------------------ choix et réglages
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("tasbih", Context.MODE_PRIVATE); }
    static File fichier(Context c, int i) { return new File(new File(c.getFilesDir(), "tasbih_direct"), IDS[i] + ".wav"); }
    static boolean cree(Context c, int i) { return fichier(c, i).exists(); }
    static boolean valide(Context c, int i) { return cree(c, i) && prefs(c).getBoolean("direct_ok_" + IDS[i], false); }
    static void valider(Context c, int i, boolean oui) { prefs(c).edit().putBoolean("direct_ok_" + IDS[i], oui).commit(); }
    static int takbir(Context c) { return prefs(c).getInt("takbir", 34); }
    static void takbir(Context c, int n) { prefs(c).edit().putInt("takbir", n).commit(); }

    /** Ce que Hajja a demandé → {phrase, nombre} à la suite. nombre 0 = le nombre habituel. */
    static int[][] programme(String quoi, int nombre, int takbir) {
        String q = " " + (quoi == null ? "" : quoi.toLowerCase(java.util.Locale.ROOT)) + " ";
        int n = Math.min(Math.max(nombre, 0), 1000);
        if (q.contains("staghf") || q.contains("pardon")) return new int[][]{{3, n == 0 ? 100 : n}};
        if (q.contains("ilaha")) return new int[][]{{4, n == 0 ? 100 : n}};
        if (q.contains("salat") || q.contains("prophete") || q.contains("prophète") || q.contains("salli")) return new int[][]{{5, n == 0 ? 10 : n}};
        if (q.contains("subhan") || q.contains("sobhan")) return new int[][]{{0, n == 0 ? 33 : n}};
        if (q.contains("hamd")) return new int[][]{{1, n == 0 ? 33 : n}};
        if (q.contains("akbar")) return new int[][]{{2, n == 0 ? 33 : n}};
        return new int[][]{{0, 33}, {1, 33}, {2, takbir}};
    }

    static boolean pret(Context c, int[][] p) {
        for (int[] x : p) if (!valide(c, x[0])) return false;
        return true;
    }

    // ------------------------------------------------------------------ dire le tasbih
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static Context app;
    private static int[][] suite;
    private static int etape = 0, fait = 0, pauseMs = 900;
    private static boolean marche = false, enPause = false;
    private static long pauseA = 0;
    private static MediaPlayer mp;
    private static AudioFocusRequest focus;
    private static PowerManager.WakeLock veille;
    private static Runnable fini;
    private static Consumer<String> affiche;

    static boolean actif() {
        if (marche && enPause && SystemClock.uptimeMillis() - pauseA > 10 * 60_000L) arreter();     // oublié en pause : on n'y revient pas
        return marche;
    }
    static boolean enPause() { return enPause; }

    static void lancer(Context c, int[][] p, boolean lent, Consumer<String> a, Runnable quandFini) {
        arreter();
        app = c.getApplicationContext();
        suite = p; etape = 0; fait = 0; pauseMs = lent ? 1900 : 900;
        affiche = a; fini = quandFini;
        marche = true; enPause = false;
        try {
            veille = ((PowerManager) app.getSystemService(Context.POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "maman:tasbih");
            veille.acquire(40 * 60_000L);
        } catch (Exception ignored) { }
        demanderSon();
        dire();
    }

    private static void demanderSon() {
        try {
            AudioAttributes s = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
            focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(s)
                    .setOnAudioFocusChangeListener(f -> { if (f < 0) pause(); }, main).build();     // un appel arrive : pause
            ((AudioManager) app.getSystemService(Context.AUDIO_SERVICE)).requestAudioFocus(focus);
        } catch (Exception ignored) { }
    }

    private static final Runnable suivant = Tasbih::dire;

    private static void dire() {
        if (!marche || enPause) return;
        final int i = suite[etape][0];
        try {
            if (mp == null) {
                mp = new MediaPlayer();
                mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
                mp.setDataSource(fichier(app, i).getPath());
                mp.prepare();
                mp.setOnCompletionListener(x -> uneDeFaite());
            } else mp.seekTo(0);
            mp.start();
            vibrer(35);
            if (affiche != null) affiche.accept(NOMS[i] + "  " + (fait + 1) + " / " + suite[etape][1]);
        } catch (Exception e) {
            if (affiche != null) affiche.accept("Tasbih : " + e.getClass().getSimpleName());
            arreter();
        }
    }

    private static void uneDeFaite() {
        if (!marche) return;
        fait++;
        int attente = pauseMs;
        if (fait >= suite[etape][1]) {
            vibrer(600);
            liberer();
            etape++; fait = 0; attente = 2500;
            if (etape >= suite.length) {
                final Runnable f = fini;
                arreter();
                if (f != null) main.postDelayed(f, 1200);
                return;
            }
        }
        main.removeCallbacks(suivant);
        if (!enPause) main.postDelayed(suivant, attente);
    }

    static void pause() {
        if (!marche || enPause) return;
        enPause = true;
        pauseA = SystemClock.uptimeMillis();
        main.removeCallbacks(suivant);
        try { if (mp != null && mp.isPlaying()) mp.pause(); } catch (Exception ignored) { }
    }

    /** Un toucher : pause ou reprise (la phrase coupée est redite, le compte est gardé). */
    static void basculer() {
        if (!marche) return;
        vibrer(120);
        if (!enPause) { pause(); return; }
        enPause = false;
        demanderSon();
        main.postDelayed(suivant, 500);
    }

    static void arreter() {
        marche = false; enPause = false;
        main.removeCallbacks(suivant);
        liberer();
        try { if (focus != null) ((AudioManager) app.getSystemService(Context.AUDIO_SERVICE)).abandonAudioFocusRequest(focus); } catch (Exception ignored) { }
        focus = null;
        try { if (veille != null && veille.isHeld()) veille.release(); } catch (Exception ignored) { }
        veille = null;
        fini = null;
    }

    private static void liberer() {
        try { if (mp != null) { mp.setOnCompletionListener(null); mp.release(); } } catch (Exception ignored) { }
        mp = null;
    }

    private static void vibrer(int ms) {
        try { ((Vibrator) app.getSystemService(Context.VIBRATOR_SERVICE)).vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)); }
        catch (Exception ignored) { }
    }

    /** Le fils écoute une phrase. */
    static void ecouter(Context c, int i) {
        try {
            MediaPlayer m = new MediaPlayer();
            m.setDataSource(fichier(c, i).getPath());
            m.setOnCompletionListener(MediaPlayer::release);
            m.prepare();
            m.start();
        } catch (Exception ignored) { }
    }

    // ------------------------------------------------------------------ créer les phrases avec la voix de Sofia
    /** Crée une phrase (internet). reponse : null si c'est bon, sinon l'erreur. La phrase devra être validée par le fils. */
    static void creer(Context ctx, String cle, int i, Consumer<String> reponse) {
        final Context c = ctx.getApplicationContext();
        new Thread(() -> {
            String erreur = "";
            for (int k = 0; k < Conversation.MODELES.length * 2; k++) {                 // chaque modèle a 2 essais
                try {
                    byte[] wav = choisir(demander(cle, Conversation.MODELES[k / 2], TEXTES[i], i < 5 ? 3 : 1), i < 5 ? 3 : 1);
                    double s = wav == null ? 0 : (wav.length - 44) / 48000.0;
                    if (s < 0.5 || s > (i < 5 ? 4.5 : 9)) { erreur = "Sofia n'a pas dit seulement la phrase. Réessayez."; continue; }
                    File f = fichier(c, i), t = new File(f.getPath() + ".tmp");
                    f.getParentFile().mkdirs();
                    try (FileOutputStream o = new FileOutputStream(t)) { o.write(wav); }
                    valider(c, i, false);
                    if (!t.renameTo(f)) { erreur = "enregistrement impossible"; continue; }
                    main.post(() -> reponse.accept(null));
                    return;
                } catch (Exception e) { erreur = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage(); }
            }
            final String e = erreur;
            main.post(() -> reponse.accept(e));
        }, "tasbih").start();
    }

    /** Une petite discussion en direct avec Sofia : elle dit la phrase, on garde le son (24 kHz, mono, 16 bits). */
    private static byte[] demander(String cle, String modele, String texte, int fois) throws Exception {
        final ByteArrayOutputStream son = new ByteArrayOutputStream();
        final String[] erreur = {null};
        final CountDownLatch fin = new CountDownLatch(1);
        final JSONObject reglage = new JSONObject().put("setup", new JSONObject()
                .put("model", "models/" + modele)
                .put("generationConfig", new JSONObject().put("responseModalities", new JSONArray().put("AUDIO"))
                        .put("speechConfig", new JSONObject().put("voiceConfig", new JSONObject().put("prebuiltVoiceConfig", new JSONObject().put("voiceName", Conversation.VOIX)))))
                .put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", CONSIGNE)))));
        final String ordre = fois == 1 ? "Dis une seule fois, lentement et d'un seul souffle : « " + texte + " ». Puis tais-toi."
                : "Dis exactement " + fois + " fois, lentement, avec un vrai silence d'une seconde entre chaque fois, toujours sur le même ton : « " + texte + " ». Puis tais-toi.";
        OkHttpClient http = new OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(0, TimeUnit.MILLISECONDS).build();
        WebSocket ws = http.newWebSocket(new Request.Builder()
                .url("wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=" + cle).build(), new WebSocketListener() {
            @Override public void onOpen(WebSocket w, Response x) { w.send(reglage.toString()); }
            @Override public void onMessage(WebSocket w, okio.ByteString b) { onMessage(w, b.utf8()); }
            @Override public void onMessage(WebSocket w, String t) {
                try {
                    JSONObject m = new JSONObject(t);
                    if (m.has("setupComplete")) { w.send(new JSONObject().put("realtimeInput", new JSONObject().put("text", ordre)).toString()); return; }
                    JSONObject sc = m.optJSONObject("serverContent");
                    if (sc == null) return;
                    JSONObject tour = sc.optJSONObject("modelTurn");
                    JSONArray parts = tour == null ? null : tour.optJSONArray("parts");
                    for (int i = 0; parts != null && i < parts.length(); i++) {
                        JSONObject d = parts.getJSONObject(i).optJSONObject("inlineData");
                        if (d != null) son.write(Base64.decode(d.getString("data"), Base64.DEFAULT));
                    }
                    if (sc.optBoolean("turnComplete", false)) fin.countDown();
                } catch (Exception e) { erreur[0] = e.getClass().getSimpleName(); fin.countDown(); }
            }
            @Override public void onClosing(WebSocket w, int code, String raison) { w.close(1000, null); if (fin.getCount() > 0) erreur[0] = "Google a coupé : " + code + " " + raison; fin.countDown(); }
            @Override public void onFailure(WebSocket w, Throwable e, Response x) {
                if (fin.getCount() > 0) erreur[0] = x != null ? "Google " + x.code() + (x.code() == 429 ? " (trop de demandes : réessayez plus tard)" : "") : "connexion impossible (" + e.getClass().getSimpleName() + ")";
                fin.countDown();
            }
        });
        boolean arrive = fin.await(35, TimeUnit.SECONDS);
        ws.close(1000, null);
        http.dispatcher().executorService().shutdown();
        if (erreur[0] != null) throw new Exception(erreur[0]);
        if (!arrive) throw new Exception("Sofia n'a pas répondu à temps");
        if (son.size() == 0) throw new Exception("pas de son dans la réponse");
        return son.toByteArray();
    }

    /** Elle l'a dit plusieurs fois : on garde celle du milieu, la plus naturelle. null si on ne retrouve pas le bon nombre. */
    static byte[] choisir(byte[] pcm, int fois) {
        if (fois == 1) return nettoyer(pcm);
        short[] s = new short[pcm.length / 2];
        ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(s);
        final int bloc = 480;                                      // 20 ms
        int n = s.length / bloc;
        double[] e = new double[n];
        double max = 1;
        for (int i = 0; i < n; i++) {
            double x = 0;
            for (int k = 0; k < bloc; k++) x += (double) s[i * bloc + k] * s[i * bloc + k];
            e[i] = Math.sqrt(x / bloc);
            max = Math.max(max, e[i]);
        }
        java.util.List<int[]> l = new java.util.ArrayList<>();
        int debut = -1, dernier = -1;
        for (int i = 0; i < n; i++) {
            if (e[i] < max * 0.04) continue;
            if (debut >= 0 && i - dernier > 17) { l.add(new int[]{debut, dernier}); debut = -1; }        // 350 ms de silence : phrase suivante
            if (debut < 0) debut = i;
            dernier = i;
        }
        if (debut >= 0) l.add(new int[]{debut, dernier});
        l.removeIf(x -> x[1] - x[0] < 15);                          // un souffle, un petit bruit
        if (l.size() != fois) return null;
        int[] x = l.get(fois / 2);
        int a = Math.max(0, x[0] - 4) * bloc, z = Math.min(n, x[1] + 12) * bloc;
        return nettoyer(java.util.Arrays.copyOfRange(pcm, a * 2, z * 2));
    }

    /** WAV ou son brut (24 kHz, mono, 16 bits) → WAV sans blanc au début et à la fin, volume égal pour toutes les phrases. */
    static byte[] nettoyer(byte[] b) {
        int debut = 0, taille = b.length;
        if (b.length > 44 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F') {
            ByteBuffer x = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
            int p = 12;
            while (p + 8 <= b.length) {
                int n = x.getInt(p + 4);
                if (b[p] == 'd' && b[p + 1] == 'a' && b[p + 2] == 't' && b[p + 3] == 'a') {
                    debut = p + 8;
                    taille = n <= 0 || n > b.length - debut ? b.length - debut : n;
                    break;
                }
                if (n < 0) break;
                p += 8 + n + (n & 1);
            }
        }
        short[] s = new short[taille / 2];
        ByteBuffer.wrap(b, debut, s.length * 2).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(s);
        int max = 1;
        for (short v : s) max = Math.max(max, Math.abs((int) v));
        int seuil = Math.max(60, max / 50), a = 0, z = s.length;
        while (a < z && Math.abs((int) s[a]) < seuil) a++;
        while (z > a && Math.abs((int) s[z - 1]) < seuil) z--;
        a = Math.max(0, a - 1200);                  // 50 ms avant
        z = Math.min(s.length, z + 4800);           // 200 ms après
        double g = Math.min(8, 26000.0 / max);
        ByteBuffer o = ByteBuffer.allocate(44 + (z - a) * 2).order(ByteOrder.LITTLE_ENDIAN);
        int n = (z - a) * 2;
        o.put(new byte[]{'R', 'I', 'F', 'F'}).putInt(36 + n).put(new byte[]{'W', 'A', 'V', 'E', 'f', 'm', 't', ' '}).putInt(16)
                .putShort((short) 1).putShort((short) 1).putInt(24000).putInt(48000).putShort((short) 2).putShort((short) 16)
                .put(new byte[]{'d', 'a', 't', 'a'}).putInt(n);
        for (int i = a; i < z; i++) o.putShort((short) Math.round(s[i] * g));
        return o.array();
    }
}
