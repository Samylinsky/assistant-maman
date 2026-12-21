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

    /** A = son direct (radio), T = direct officiel dans l'appli YouTube, D = chaîne de l'appli DZ TV. */
    static final class Chaine {
        final char type;
        final String nom;          // dit à voix haute
        final String[] mots;       // mots pour la demander (« mets la Mecque »)
        final String[] adresses;   // A : flux ; Y : identifiant de la chaîne YouTube ; D : texte du bouton dans DZ TV
        Chaine(char type, String nom, String[] mots, String... adresses) { this.type = type; this.nom = nom; this.mots = mots; this.adresses = adresses; }
    }

    private static final String[] RIEN = {};

    /** Le grand paquet : maman glisse le pouce, sans retenir les noms. Pour ajouter une chaîne : une ligne de plus. */
    static final Chaine[] LISTE = {
            new Chaine('T', "La Mecque", new String[]{"mecque", "mekka", "makka", "makkah", "kaaba"}, "UCos52azQNBgW63_9uDJoPDA"),
            new Chaine('T', "Médine", new String[]{"medine", "madina", "medina", "madinah", "nabawi"}, "UCROKYPep-UuODNwyipe6JMw"),
            new Chaine('D', "Coran, télé algérienne", new String[]{"dawla5", "coran algerie", "algerienne coran"}, "Dawla5"),
            new Chaine('A', "Radio Coran, Maher Al Mouaïqli", new String[]{"maher", "mouaiqli", "muaiqly"}, "https://backup.qurango.net/radio/maher"),
            new Chaine('A', "Radio Coran, plusieurs récitants", new String[]{"recitants", "mix", "melange"}, "https://backup.qurango.net/radio/mix"),
            new Chaine('D', "Télé algérienne", new String[]{"dawla1", "nationale", "terrestre"}, "Dawla1"),
            new Chaine('D', "Canal Algérie", new String[]{"dawla2", "canal"}, "Dawla2"),
            new Chaine('D', "A3", new String[]{"dawla3"}, "Dawla3"),
            new Chaine('D', "Tamazight", new String[]{"dawla4", "tamazight"}, "Dawla4"),
            new Chaine('D', "Télé algérienne 6", new String[]{"dawla6"}, "Dawla6"),
            new Chaine('D', "AL 24", new String[]{"al24", "alg24"}, "ALG24"),
            new Chaine('T', "Ennahar", new String[]{"ennahar", "nahar", "hanar"}, "@ennahartvonline"),
            new Chaine('D', "El Fadjr", new String[]{"fadjr", "fajr"}, "alfadjrtv"),
            new Chaine('D', "Berbère télé", new String[]{"berbere"}, "berberetv"),
            new Chaine('T', "Echorouk News", new String[]{"echorouk news", "chorouk news"}, "UCI1x-9TX2eCgrBzZGJLeyNQ"),
            new Chaine('T', "Echorouk", new String[]{"echorouk", "chorouk"}, "UCd9ox6D3VbhNp3kJNTxQzCQ"),
            new Chaine('D', "El Bahia", new String[]{"bahia"}, "elbahiatv"),
            new Chaine('T', "El Bilad", new String[]{"bilad"}, "UCJ2HfXlSB9ZkfNqeqLRlndQ"),
            new Chaine('T', "El Hayat", new String[]{"hayat"}, "UCfOU7pvD66X5yVTNIbOhILw"),
            new Chaine('D', "El Heddaf", new String[]{"heddaf", "hadaf"}, "elheddaftv"),
            new Chaine('T', "Samira télé", new String[]{"samira"}, "UC7juqGpIJG7yAQugsXAoYUQ"),
            new Chaine('D', "El Watania", new String[]{"watania"}, "alwatania"),
    };

    // ---- Chaînes en panne : enlevées du paquet, pour que tout reste fluide ----
    private static android.content.SharedPreferences pref(Context c) { return c.getSharedPreferences("chaines_panne", Context.MODE_PRIVATE); }
    static boolean enPanne(Context c, int i) { return pref(c).contains("p" + norm(i)); }
    static void mettreEnPanne(Context c, int i, String raison) { pref(c).edit().putString("p" + norm(i), raison).apply(); }
    static void toutRemettre(Context c) { pref(c).edit().clear().apply(); }
    static int nbEnPanne(Context c) { int n = 0; for (int i = 0; i < LISTE.length; i++) if (enPanne(c, i)) n++; return n; }
    static String bilan(Context c) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < LISTE.length; i++)
            if (enPanne(c, i)) b.append("✗ ").append(LISTE[i].nom).append(" : ").append(pref(c).getString("p" + i, "")).append('\n');
        return b.length() == 0 ? "Toutes les chaînes marchent." : b.toString().trim();
    }
    /** La prochaine chaîne qui marche, en partant de i (i compris) dans le sens donné. -1 si aucune. */
    static int prochaineQuiMarche(Context c, int i, int sens) {
        for (int k = 0; k < LISTE.length; k++) { int j = norm(i + k * sens); if (!enPanne(c, j)) return j; }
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
