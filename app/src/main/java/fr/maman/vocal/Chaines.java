package fr.maman.vocal;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;

/**
 * Radio et télévision : pour maman c'est pareil, on n'écoute que le son.
 * Une seule liste ; pouce vers le haut = chaîne suivante, vers le bas = précédente (comme TikTok).
 * Chaque chaîne a une ou plusieurs adresses : si la première ne marche pas, on essaie la suivante.
 */
class Chaines {

    /** A = flux direct officiel (lecteur natif), W = page officielle de direct de la chaîne (son propre lecteur), D/T = anciens essais. */
    static final class Chaine {
        final char type;
        final String nom;          // dit à voix haute
        final String[] mots;       // mots pour la demander (« mets la Mecque »)
        final String[] adresses;   // A : flux ; Y : identifiant de la chaîne YouTube ; D : texte du bouton dans DZ TV
        Chaine(char type, String nom, String[] mots, String... adresses) { this.type = type; this.nom = nom; this.mots = mots; this.adresses = adresses; }
    }

    private static final String[] RIEN = {};

    /** Le grand paquet : maman glisse le pouce, sans retenir les noms. Pour ajouter une chaîne : une ligne de plus. */
    /*
     * Lecteur IPTV natif. Sources étudiées : listes iptv-org (dz, arab, ara). On ne garde QUE des flux publiés par la
     * chaîne elle-même ou son diffuseur officiel (domaines de la chaîne, Autorité saoudienne de radiodiffusion, Globecast,
     * Qatar TV, EPTV via son CDN). Écartés : flux marqués « Geo-blocked », adresses IP nues, faux « referer »,
     * relais d'origine inconnue (omxx.net, alwaysdata, work.gd, servehttp…).
     * Chaque chaîne est vérifiée sur le téléphone (« tester les chaînes ») : celles qui ne marchent pas depuis la France
     * sont sautées 24 h, puis réessayées.
     */
    static final Chaine[] LISTE = {
            new Chaine('A', "La Mecque", new String[]{"mecque", "mekka", "makka", "makkah", "kaaba", "haram"},
                    "https://cdn-globecast.akamaized.net/live/eds/saudi_quran/hls_roku/index.m3u8",
                    "http://m.live.net.sa:1935/live/quran/playlist.m3u8"),
            new Chaine('A', "Médine", new String[]{"medine", "madina", "medina", "madinah", "nabawi"},
                    "https://cdn-globecast.akamaized.net/live/eds/saudi_sunnah/hls_roku/index.m3u8",
                    "http://m.live.net.sa:1935/live/sunnah/playlist.m3u8"),
            new Chaine('A', "Radio Coran, Maher Al Mouaïqli", new String[]{"maher", "mouaiqli", "muaiqly"}, "https://backup.qurango.net/radio/maher"),
            new Chaine('A', "Radio Coran, plusieurs récitants", new String[]{"recitants", "mix", "melange"}, "https://backup.qurango.net/radio/mix"),
            new Chaine('A', "Coran, télé du Qatar", new String[]{"qatar"}, "https://qatartv.akamaized.net/hls/live/20000612/qtvquran/master.m3u8"),
            new Chaine('A', "Iqraa Coran", new String[]{"iqraa coran", "iqra coran"}, "https://playlist.fasttvcdn.com/pl/dlkqw1ftuvuuzkcb4pxdcg/Iqraafasttv2/playlist.m3u8"),
            new Chaine('A', "Iqraa", new String[]{"iqraa", "iqra"}, "https://playlist.fasttvcdn.com/pl/dlkqw1ftuvuuzkcb4pxdcg/Iqraafasttv1/playlist.m3u8"),
            new Chaine('A', "Radio Coran d'Arabie saoudite", new String[]{"saoudite", "radio coran saoudi"}, "https://live.kwikmotion.com/sbrksaquranradiolive/srpksaquranradio/playlist.m3u8"),
            new Chaine('A', "Radio Coran de Sharjah", new String[]{"sharjah", "charjah"}, "https://live.kwikmotion.com/smcquranlive/quranradiolive/playlist.m3u8"),
            new Chaine('A', "Télévision algérienne, Canal Algérie", new String[]{"algerienne", "algerien", "algerie", "canal"},
                    "https://r.eu.cdn-redge.media/livehls/oeu/mt/live/canal_algerie/live.livx/playlist.m3u8"),
            new Chaine('W', "Ennahar", new String[]{"ennahar", "nahar", "hanar"}, "https://www.ennaharonline.com/live/"),
            new Chaine('W', "Echorouk", new String[]{"echorouk", "chorouk"}, "https://tv.echoroukonline.com/live"),
            new Chaine('A', "AL 24 News", new String[]{"al24", "al 24", "alg24"}, "https://cdn.live.easybroadcast.io/abr_corp/66_al24_u4yga6h/corp/66_al24_u4yga6h_240p/chunks.m3u8"),
            new Chaine('A', "El Heddaf", new String[]{"heddaf", "hadaf"}, "https://live.elheddaftv.com:8081/elheddaftv/index.m3u8"),
            new Chaine('A', "CNA", new String[]{"cna", "nord africaine"}, "https://live.creacast.com/cna/stream/playlist.m3u8",
                    "https://live.creacast.com/cna/smil:cna.smil/playlist.m3u8"),
    };

    /** Adresses en http (sans « s ») permises : seulement l'Autorité saoudienne de radiodiffusion. */
    static final String[] HTTP_PERMIS = {"m.live.net.sa"};

    // ---- Chaînes en panne : enlevées du paquet, pour que tout reste fluide ----
    private static android.content.SharedPreferences pref(Context c) { return c.getSharedPreferences("chaines_panne", Context.MODE_PRIVATE); }
    static final long PANNE_MS = 24L * 3600_000L;     // une chaîne en panne est sautée 24 h, puis réessayée
    static boolean enPanne(Context c, int i) {
        long t = pref(c).getLong("t" + norm(i), 0);
        return pref(c).contains("p" + norm(i)) && (t == 0 || System.currentTimeMillis() - t < PANNE_MS);
    }
    static void mettreEnPanne(Context c, int i, String raison) {
        pref(c).edit().putString("p" + norm(i), raison).putLong("t" + norm(i), System.currentTimeMillis()).apply();
    }
    static void enlevePanne(Context c, int i) { pref(c).edit().remove("p" + norm(i)).remove("t" + norm(i)).apply(); }

    // ---- Favoris (réglés par le fils, mode administrateur) : une chaîne décochée n'est jamais jouée
    private static android.content.SharedPreferences fav(Context c) { return c.getSharedPreferences("chaines_favoris", Context.MODE_PRIVATE); }
    static boolean favori(Context c, int i) { return !fav(c).getBoolean("x" + norm(i), false); }
    static void setFavori(Context c, int i, boolean oui) { fav(c).edit().putBoolean("x" + norm(i), !oui).apply(); }
    static void toutRemettre(Context c) { pref(c).edit().clear().apply(); }
    static int nbEnPanne(Context c) { int n = 0; for (int i = 0; i < LISTE.length; i++) if (enPanne(c, i)) n++; return n; }
    static String bilan(Context c) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < LISTE.length; i++)
            if (pref(c).contains("p" + i)) b.append(enPanne(c, i) ? "✗ " : "↻ ").append(LISTE[i].nom).append(" : ").append(pref(c).getString("p" + i, "")).append('\n');
        return b.length() == 0 ? "Toutes les chaînes marchent." : b.toString().trim();
    }
    /** La prochaine chaîne qui marche, en partant de i (i compris) dans le sens donné. -1 si aucune. */
    static int prochaineQuiMarche(Context c, int i, int sens) {
        for (int k = 0; k < LISTE.length; k++) { int j = norm(i + k * sens); if (favori(c, j) && !enPanne(c, j)) return j; }
        return -1;
    }

    /** Retient la chaîne courante (pour le pouce et la prochaine fois). */
    static void choisir(Context c, int i) {
        index = norm(i);
        c.getSharedPreferences("chaines", Context.MODE_PRIVATE).edit().putInt("i", index).apply();
    }

    private static ExoPlayer lecteur;
    private static int index = 0, adresse = 0, ratees = 0;
    private static Context ctx;
    private static final Handler ui = new Handler(Looper.getMainLooper());

    /** Appelé (fil principal) quand une chaîne ne marche pas du tout : le texte est le nom de la chaîne. */
    static java.util.function.Consumer<String> surEchec = null;
    /** Appelé (fil principal) quand aucune chaîne ne marche : sûrement pas d'internet. */
    static Runnable surRienNeMarche = null;
    static String derniereErreur = "";

    static boolean existe() { return lecteur != null; }
    static boolean enLecture() { try { return lecteur != null && lecteur.isPlaying(); } catch (Exception e) { return false; } }
    static int courante() { return index; }
    static String nom(int i) { return LISTE[norm(i)].nom; }

    static int derniere(Context c) { return norm(c.getSharedPreferences("chaines", Context.MODE_PRIVATE).getInt("i", 0)); }

    private static int norm(int i) { int n = LISTE.length; return ((i % n) + n) % n; }

    /** Cherche une chaîne dans ce qui a été dit. -1 si rien. */
    static int chercher(String dit) {
        String t = " " + dit + " ";
        for (int i = 0; i < LISTE.length; i++)
            for (String m : LISTE[i].mots) if (t.contains(" " + m + " ") || t.contains(" " + m)) return i;
        // « Echorouk News » avant « Echorouk »
        return -1;
    }

    static boolean internet(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = cm.getActiveNetwork();
            NetworkCapabilities nc = n == null ? null : cm.getNetworkCapabilities(n);
            return nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Exception e) { return true; }
    }

    /** Joue la chaîne i (toujours sur le fil principal). */
    static void jouer(Context c, int i) {
        ctx = c.getApplicationContext();
        choisir(ctx, i);
        adresse = 0;
        lancer();
    }

    /** Chaîne suivante (+1) ou précédente (-1). */
    static void bouger(Context c, int sens) {
        ratees = 0;
        jouer(c, index + sens);
    }

    private static void lancer() {
        liberer();
        try {
            lecteur = new ExoPlayer.Builder(ctx).build();
            lecteur.setWakeMode(C.WAKE_MODE_NETWORK);      // continue écran éteint
            lecteur.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), true);
            lecteur.addListener(new Player.Listener() {
                @Override public void onPlayerError(PlaybackException e) {
                    derniereErreur = LISTE[index].nom + " : " + e.getErrorCodeName();
                    ui.post(Chaines::adresseSuivante);
                }
                @Override public void onPlaybackStateChanged(int etat) {
                    if (etat == Player.STATE_READY) ratees = 0;
                    // Un direct qui « finit » : on le relance
                    if (etat == Player.STATE_ENDED) ui.postDelayed(Chaines::lancer, 1000);
                }
            });
            lecteur.setMediaItem(MediaItem.fromUri(LISTE[index].adresses[adresse]));
            lecteur.setPlayWhenReady(true);
            lecteur.prepare();
        } catch (Exception e) {
            derniereErreur = e.getClass().getSimpleName();
            ui.post(Chaines::adresseSuivante);
        }
    }

    /** Cette adresse ne marche pas : l'adresse suivante, sinon la chaîne suivante. */
    private static void adresseSuivante() {
        if (lecteur == null) return;           // arrêté entre-temps
        adresse++;
        if (adresse < LISTE[index].adresses.length) { lancer(); return; }
        ratees++;
        liberer();
        if (ratees >= LISTE.length) {           // plus aucune chaîne ne marche
            ratees = 0;
            if (surRienNeMarche != null) surRienNeMarche.run();
            return;
        }
        if (surEchec != null) surEchec.accept(LISTE[index].nom);
    }

    // ---- Test réel sur le téléphone (depuis la France) : chaque chaîne, son coupé, 12 s maximum
    private static ExoPlayer testeur;
    private static int testI, testA;
    private static StringBuilder testRapport;
    private static java.util.function.Consumer<String> testFin;
    private static Runnable testTrop;

    static void testerTout(Context c, java.util.function.Consumer<String> fin) {
        ctx = c.getApplicationContext();
        testI = 0; testA = 0; testRapport = new StringBuilder(); testFin = fin;
        testerSuivante();
    }

    private static void testerSuivante() {
        if (testeur != null) { try { testeur.release(); } catch (Exception ignored) { } testeur = null; }
        if (testTrop != null) ui.removeCallbacks(testTrop);
        if (testI >= LISTE.length) { if (testFin != null) testFin.accept(testRapport.toString().trim()); return; }
        if (LISTE[testI].type != 'A') {
            testRapport.append("• ").append(LISTE[testI].nom).append(" : page officielle, vérifiée à l'écoute\n");
            testI++; testA = 0;
            ui.post(Chaines::testerSuivante);
            return;
        }
        final int i = testI, a = testA;
        try {
            testeur = new ExoPlayer.Builder(ctx).build();
            testeur.setVolume(0f);
            testeur.addListener(new Player.Listener() {
                @Override public void onPlaybackStateChanged(int etat) {
                    if (etat == Player.STATE_READY && i == testI && a == testA) {
                        enlevePanne(ctx, i);
                        testRapport.append("✓ ").append(LISTE[i].nom).append('\n');
                        testI++; testA = 0;
                        ui.post(Chaines::testerSuivante);
                    }
                }
                @Override public void onPlayerError(PlaybackException e) {
                    if (i == testI && a == testA) ui.post(() -> echecTest(e.getErrorCodeName()));
                }
            });
            testeur.setMediaItem(MediaItem.fromUri(LISTE[i].adresses[a]));
            testeur.prepare();
            testTrop = () -> { if (i == testI && a == testA) echecTest("trop lent"); };
            ui.postDelayed(testTrop, 12000);
        } catch (Exception e) { echecTest(e.getClass().getSimpleName()); }
    }

    private static void echecTest(String raison) {
        if (testA + 1 < LISTE[testI].adresses.length) { testA++; testerSuivante(); return; }
        mettreEnPanne(ctx, testI, raison);
        testRapport.append("✗ ").append(LISTE[testI].nom).append(" : ").append(raison).append('\n');
        testI++; testA = 0;
        testerSuivante();
    }

    static void pause() { try { if (lecteur != null) lecteur.pause(); } catch (Exception ignored) { } }
    static void reprendre() { try { if (lecteur != null) lecteur.play(); } catch (Exception ignored) { } }

    static void baisser(boolean bas) { try { if (lecteur != null) lecteur.setVolume(bas ? 0.15f : 1f); } catch (Exception ignored) { } }

    private static void liberer() {
        if (lecteur != null) { try { lecteur.release(); } catch (Exception ignored) { } lecteur = null; }
    }

    static void arreter() {
        ui.removeCallbacksAndMessages(null);
        ratees = 0;
        liberer();
    }
}
