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
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.function.Consumer;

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
    private static final String STYLE = "very soft, slow and reverent, like a gentle dhikr after prayer, clear classical Arabic pronunciation, no singing";
    private static final String[] MODELES = {"gemini-3.8-flash-tts", "gemini-3.8-flash-lite-tts"};

    // ------------------------------------------------------------------ choix et réglages
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("tasbih", Context.MODE_PRIVATE); }
    static File fichier(Context c, int i) { return new File(new File(c.getFilesDir(), "tasbih"), IDS[i] + ".wav"); }
    static boolean cree(Context c, int i) { return fichier(c, i).exists(); }
    static boolean valide(Context c, int i) { return cree(c, i) && prefs(c).getBoolean("ok_" + IDS[i], false); }
    static void valider(Context c, int i, boolean oui) { prefs(c).edit().putBoolean("ok_" + IDS[i], oui).commit(); }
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
            for (String modele : MODELES) {
                try {
                    byte[] wav = nettoyer(demander(cle, modele, TEXTES[i]));
                    double s = (wav.length - 44) / 48000.0;
                    if (s < 0.4 || s > 14) { erreur = "durée bizarre (" + Math.round(s * 10) / 10.0 + " s)"; continue; }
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

    private static byte[] demander(String cle, String modele, String texte) throws Exception {
        JSONObject note = new JSONObject().put("type", "speech_metadata").put("style", STYLE);
        JSONObject contenu = new JSONObject().put("type", "text").put("text", texte).put("annotations", new JSONArray().put(note));
        JSONObject corps = new JSONObject().put("model", modele)
                .put("input", new JSONArray().put(new JSONObject().put("type", "user_input").put("content", new JSONArray().put(contenu))))
                .put("response_format", new JSONObject().put("type", "audio"))
                .put("generation_config", new JSONObject().put("speech_config", new JSONArray().put(new JSONObject().put("voice", Conversation.VOIX))));
        HttpURLConnection h = (HttpURLConnection) new URL("https://generativelanguage.googleapis.com/v1beta/interactions").openConnection();
        try {
            h.setRequestMethod("POST");
            h.setConnectTimeout(15_000);
            h.setReadTimeout(60_000);
            h.setDoOutput(true);
            h.setRequestProperty("Content-Type", "application/json");
            h.setRequestProperty("x-goog-api-key", cle);
            h.getOutputStream().write(corps.toString().getBytes("UTF-8"));
            int code = h.getResponseCode();
            InputStream in = code < 400 ? h.getInputStream() : h.getErrorStream();
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] t = new byte[16384];
            for (int n; in != null && (n = in.read(t)) > 0; ) b.write(t, 0, n);
            String s = b.toString("UTF-8");
            if (code >= 400) throw new Exception(erreurGoogle(code, s));
            String d = son(new JSONObject(s));
            if (d == null) throw new Exception("pas de son dans la réponse");
            return Base64.decode(d, Base64.DEFAULT);
        } finally { h.disconnect(); }
    }

    static String erreurGoogle(int code, String s) {
        String m = "";
        try { m = new JSONObject(s).getJSONObject("error").optString("message", ""); } catch (Exception ignored) { }
        return "Google " + code + (code == 429 ? " (trop de demandes : réessayez plus tard)" : "") + (m.isEmpty() ? "" : " : " + m.substring(0, Math.min(140, m.length())));
    }

    /** Cherche le son (texte base64 le plus long nommé « data »), où qu'il soit dans la réponse. */
    static String son(Object o) {
        String r = null;
        if (o instanceof JSONObject) {
            JSONObject j = (JSONObject) o;
            for (java.util.Iterator<String> k = j.keys(); k.hasNext(); ) {
                String n = k.next();
                Object v = j.opt(n);
                String x = v instanceof String ? ("data".equals(n) && ((String) v).length() > 2000 ? (String) v : null) : son(v);
                if (x != null && (r == null || x.length() > r.length())) r = x;
            }
        } else if (o instanceof JSONArray) {
            JSONArray a = (JSONArray) o;
            for (int i = 0; i < a.length(); i++) {
                String x = son(a.opt(i));
                if (x != null && (r == null || x.length() > r.length())) r = x;
            }
        }
        return r;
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
