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

    static final class Chaine {
        final String nom;          // dit à voix haute
        final String[] mots;       // mots pour la demander (« mets la Mecque »)
        final String[] adresses;   // flux officiels, essayés dans l'ordre
        Chaine(String nom, String[] mots, String... adresses) { this.nom = nom; this.mots = mots; this.adresses = adresses; }
    }

    /** La liste. Pour ajouter une chaîne : une ligne de plus ici. */
    static final Chaine[] LISTE = {
            new Chaine("La Mecque", new String[]{"mecque", "mekka", "makka", "makkah", "kaaba"},
                    "https://live.kwikmotion.com/saudiqurantv/saudiqurantv.smil/playlist.m3u8"),
            new Chaine("Médine", new String[]{"medine", "madina", "medina", "madinah", "nabawi"},
                    "https://live.kwikmotion.com/saudisunnah/saudisunnah.smil/playlist.m3u8"),
            new Chaine("Coran, télé algérienne", new String[]{"algerie", "algerienne", "djazair", "jazair", "dzair", "eptv"},
                    "https://cdn02.hta.dz/abr_htatv/TV_5/playlist.m3u8"),
            new Chaine("Radio Coran, Maher Al Mouaïqli", new String[]{"maher", "mouaiqli", "muaiqly"},
                    "https://backup.qurango.net/radio/maher"),
            new Chaine("Radio Coran, plusieurs récitants", new String[]{"recitants", "mix", "melange"},
                    "https://backup.qurango.net/radio/mix"),
    };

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
        index = norm(i);
        adresse = 0;
        ctx.getSharedPreferences("chaines", Context.MODE_PRIVATE).edit().putInt("i", index).apply();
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
                    .setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), false);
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
