package fr.maman.vocal;

import android.content.Context;
import android.content.SharedPreferences;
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
import androidx.media3.session.MediaSession;

import org.json.JSONArray;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Télévision et radio (Pack TV) : un seul lecteur natif Media3 ExoPlayer, son seulement.
 * Le catalogue vient de assets/catalogue.json (+ chaînes ajoutées par le fils). Une chaîne ne joue pour maman
 * QUE si le fils l'a approuvée dans le mode administrateur (lecture testée, droits vérifiés, sans publicité en mode strict).
 */
class Chaines {

    /** A = flux direct en https (lecteur natif) ; X = pas de flux direct officiel connu (jamais joué). */
    static final class Chaine {
        final char type;
        final String id, nom, nomAr, groupe;
        final String[] mots;       // noms pour la demander à la voix
        final String[] adresses;   // flux https (le 2e sert si le 1er ne marche pas)
        final String[] pages;      // pages officielles / références (jamais jouées)
        final boolean perso;
        final CatalogueTV.Entree entree;
        Chaine(CatalogueTV.Entree e) {
            entree = e; id = e.id; nom = CatalogueTV.nomCourt(e.nomFr); nomAr = e.nomAr; groupe = e.groupe;
            mots = e.alias; adresses = e.flux; pages = e.pages; perso = e.perso;
            type = e.flux.length > 0 ? 'A' : 'X';
        }
    }

    static Chaine[] LISTE = new Chaine[0];
    private static List<CatalogueTV.Entree> entrees = new ArrayList<>();

    /** Charge le catalogue (à faire au démarrage, et après un ajout / retrait). */
    static void charger(Context c) {
        List<CatalogueTV.Entree> l = new ArrayList<>();
        try (InputStream in = c.getAssets().open("catalogue.json")) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[8192]; int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
            l.addAll(CatalogueTV.lire(o.toString("UTF-8")));
        } catch (Exception ignored) { }
        try {
            JSONArray p = new JSONArray(admin(c).getString("perso", "[]"));
            for (int i = 0; i < p.length(); i++) l.add(CatalogueTV.entree(p.getJSONObject(i)));
        } catch (Exception ignored) { }
        if (BuildConfig.ESSAI) DzTv.completer(l);
        entrees = l;
        Chaine[] t = new Chaine[l.size()];
        for (int i = 0; i < t.length; i++) t[i] = new Chaine(l.get(i));
        LISTE = t;
        java.util.Set<String> dits = new java.util.HashSet<>();
        for (Chaine ch : t) dits.add(SofiaDit.nomSeul(CatalogueTV.nomDit(ch.nom)));
        SofiaDit.nomsSeuls = dits;
        if (index >= LISTE.length) index = 0;
    }

    // ---------------------------------------------------------------- réglages du fils (gardés dans le téléphone)
    private static SharedPreferences admin(Context c) { return c.getSharedPreferences("tv_admin", Context.MODE_PRIVATE); }
    private static String id(int i) { return LISTE[norm(i)].id; }

    static boolean strict(Context c) { return admin(c).getBoolean("strict", true); }
    static void setStrict(Context c, boolean oui) { admin(c).edit().putBoolean("strict", oui).apply(); }
    static boolean approuvee(Context c, int i) { return admin(c).getBoolean("ok_" + id(i), false); }
    static boolean droits(Context c, int i) { return admin(c).getBoolean("droits_" + id(i), false); }
    static boolean sansPub(Context c, int i) { return admin(c).getBoolean("sanspub_" + id(i), false); }
    static boolean favori(Context c, int i) { return admin(c).getBoolean("fav_" + id(i), true); }
    static String lecture(Context c, int i) { return admin(c).getString("lect_" + id(i), ""); }
    static boolean lectureOk(Context c, int i) { return lecture(c, i).startsWith("✓"); }

    static void regler(Context c, int i, boolean droits, boolean sansPub, boolean favori) {
        admin(c).edit().putBoolean("droits_" + id(i), droits).putBoolean("sanspub_" + id(i), sansPub)
                .putBoolean("fav_" + id(i), favori).apply();
    }

    /** Ce qui empêche d'approuver la chaîne ; null si elle peut l'être. */
    static String pourquoiPas(Context c, int i) {
        Chaine ch = LISTE[norm(i)];
        if (ch.type != 'A') return "pas de flux direct officiel connu pour cette chaîne";
        if (!lectureOk(c, i)) return "la lecture n'a pas encore réussi : appuyez sur « Tester »";
        if (!droits(c, i)) return "cochez « Droits d'intégration vérifiés » après avoir vérifié la source";
        if (strict(c) && !sansPub(c, i)) return "mode strict : cochez « Sans publicité » seulement après l'avoir écoutée";
        return null;
    }

    static void approuver(Context c, int i, boolean oui) { admin(c).edit().putBoolean("ok_" + id(i), oui).apply(); }

    /** Le fils ajoute une chaîne (adresse https d'un flux officiel). Elle commence désactivée. */
    static boolean ajouter(Context c, String nom, String url) {
        if (nom == null || nom.trim().isEmpty() || !CatalogueTV.fluxValide(url)) return false;
        try {
            CatalogueTV.Entree e = new CatalogueTV.Entree();
            e.id = "perso_" + System.currentTimeMillis();
            e.nomFr = nom.trim(); e.nomAr = ""; e.groupe = "Ajoutée par le fils"; e.perso = true;
            e.alias = new String[]{nom.trim()}; e.flux = new String[]{url.trim()};
            JSONArray p = new JSONArray(admin(c).getString("perso", "[]"));
            p.put(CatalogueTV.versJson(e));
            admin(c).edit().putString("perso", p.toString()).apply();
            charger(c);
            return true;
        } catch (Exception e) { return false; }
    }

    static void retirer(Context c, int i) {
        String cible = id(i);
        try {
            JSONArray p = new JSONArray(admin(c).getString("perso", "[]")), q = new JSONArray();
            for (int k = 0; k < p.length(); k++) if (!cible.equals(p.getJSONObject(k).optString("id"))) q.put(p.get(k));
            admin(c).edit().putString("perso", q.toString()).remove("ok_" + cible).apply();
        } catch (Exception ignored) { }
        charger(c);
    }

    // ---------------------------------------------------------------- panne passagère : sautée 24 h, puis réessayée
    static final long PANNE_MS = 24L * 3600_000L;
    private static SharedPreferences pref(Context c) { return c.getSharedPreferences("chaines_panne", Context.MODE_PRIVATE); }
    static boolean enPanne(Context c, int i) {
        long t = pref(c).getLong("t" + id(i), 0);
        return pref(c).contains("p" + id(i)) && System.currentTimeMillis() - t < PANNE_MS;
    }
    /** Appli de test : DZ TV est installée, l'accès est actif et le fils l'a laissée activée (mis à jour par MainActivity). */
    static volatile boolean dz = false;
    /** Cette chaîne passe par l'appli DZ TV (le flux direct approuvé reste prioritaire). */
    static boolean parDz(Context c, int i) { return BuildConfig.ESSAI && dz && DzTv.bouton(id(i)) != null && !directe(c, i); }
    private static boolean enPanneDz(Context c, int i) { return System.currentTimeMillis() - pref(c).getLong("dz" + id(i), 0) < 3600_000L; }
    static boolean dzActivee(Context c) { return admin(c).getBoolean("dztv", true); }
    static void setDzActivee(Context c, boolean oui) { admin(c).edit().putBoolean("dztv", oui).apply(); }

    static void mettreEnPanne(Context c, int i, String raison) {
        if (parDz(c, i)) { pref(c).edit().putLong("dz" + id(i), System.currentTimeMillis()).apply(); return; }   // réessayée dans 1 heure
        pref(c).edit().putString("p" + id(i), raison).putLong("t" + id(i), System.currentTimeMillis()).apply();
    }
    static void enlevePanne(Context c, int i) { pref(c).edit().remove("p" + id(i)).remove("t" + id(i)).apply(); }
    /** Elle la demande elle-même : on lui redonne sa chance, même après une panne. */
    static void redonner(Context c, int i) { pref(c).edit().remove("p" + id(i)).remove("t" + id(i)).remove("dz" + id(i)).apply(); }
    static void toutRemettre(Context c) { pref(c).edit().clear().apply(); }

    /** Maman ne peut écouter que les chaînes approuvées, favorites, avec un flux, et pas en panne. */
    static boolean permise(Context c, int i) { return directe(c, i) || (parDz(c, i) && favori(c, i) && !enPanneDz(c, i)); }
    private static boolean directe(Context c, int i) {
        return LISTE[norm(i)].type == 'A' && approuvee(c, i) && favori(c, i) && !enPanne(c, i)
                && (!strict(c) || sansPub(c, i));
    }
    static boolean[] permises(Context c) {
        boolean[] p = new boolean[LISTE.length];
        for (int i = 0; i < p.length; i++) p[i] = permise(c, i);
        return p;
    }
    static int nbPermises(Context c) { int n = 0; for (boolean b : permises(c)) if (b) n++; return n; }
    static int nbEnPanne(Context c) { int n = 0; for (int i = 0; i < LISTE.length; i++) if (approuvee(c, i) && enPanne(c, i)) n++; return n; }

    static int prochaineQuiMarche(Context c, int i, int sens) { return CatalogueTV.prochaine(norm(i), sens, permises(c)); }

    static String bilan(Context c) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < LISTE.length; i++) {
            if (!approuvee(c, i)) continue;
            b.append(permise(c, i) ? "✓ " : "✗ ").append(LISTE[i].nom);
            if (enPanne(c, i)) b.append(" : ").append(pref(c).getString("p" + id(i), "en panne"));
            b.append('\n');
        }
        return b.length() == 0 ? "Aucune chaîne approuvée." : b.toString().trim();
    }

    /** Retient la chaîne courante (pour le pouce et la prochaine fois). */
    static void choisir(Context c, int i) {
        index = norm(i);
        c.getSharedPreferences("chaines", Context.MODE_PRIVATE).edit().putInt("i", index).apply();
    }

    private static ExoPlayer lecteur;
    private static MediaSession session;
    private static int index = 0, adresse = 0;
    private static Context ctx;
    private static final Handler ui = new Handler(Looper.getMainLooper());

    /** Appelé (fil principal) quand une chaîne ne marche pas : le texte est le nom de la chaîne. */
    static java.util.function.Consumer<String> surEchec = null;
    static Runnable surRienNeMarche = null;
    static String derniereErreur = "";

    static boolean existe() { return lecteur != null; }
    static boolean enLecture() { try { return lecteur != null && lecteur.isPlaying(); } catch (Exception e) { return false; } }
    static int courante() { return LISTE.length == 0 ? 0 : norm(index); }
    /** Le nom dit à la voix : « Algérie 3 », sans ce qui est écrit après la barre. */
    static String nomDit(int i) { return CatalogueTV.nomDit(nom(i)); }
    static String nom(int i) { return LISTE[norm(i)].nom; }

    static int derniere(Context c) { return norm(c.getSharedPreferences("chaines", Context.MODE_PRIVATE).getInt("i", 0)); }

    private static int norm(int i) { int n = Math.max(1, LISTE.length); return ((i % n) + n) % n; }

    /** Cherche la chaîne demandée dans la phrase telle qu'entendue (français, darja ou arabe). -1 si rien. */
    static int chercher(Context c, String phrase) { return CatalogueTV.chercher(entrees, phrase, permises(c)); }

    static boolean internet(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = cm.getActiveNetwork();
            NetworkCapabilities nc = n == null ? null : cm.getNetworkCapabilities(n);
            return nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Exception e) { return true; }
    }

    /** Joue la chaîne i (toujours sur le fil principal). Un seul lecteur à la fois. */
    static void jouer(Context c, int i) {
        ctx = c.getApplicationContext();
        choisir(ctx, i);
        adresse = 0;
        if (LISTE[index].type != 'A') { derniereErreur = "pas de flux"; ui.post(Chaines::echecChaine); return; }
        lancer();
    }

    private static void lancer() {
        liberer();
        try {
            lecteur = new ExoPlayer.Builder(ctx).build();
            lecteur.setWakeMode(C.WAKE_MODE_NETWORK);      // continue écran éteint
            lecteur.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), true);   // focus audio géré
            lecteur.addListener(new Player.Listener() {
                @Override public void onPlayerError(PlaybackException e) {
                    derniereErreur = LISTE[index].nom + " : " + e.getErrorCodeName();
                    ui.post(Chaines::adresseSuivante);
                }
                @Override public void onPlaybackStateChanged(int etat) {
                    if (etat == Player.STATE_ENDED) ui.postDelayed(Chaines::lancer, 1000);   // un direct qui « finit » : on relance
                }
            });
            try { session = new MediaSession.Builder(ctx, lecteur).setId("tv" + System.nanoTime()).build(); } catch (Exception ignored) { }
            lecteur.setMediaItem(MediaItem.fromUri(LISTE[index].adresses[adresse]));
            lecteur.setPlayWhenReady(true);
            lecteur.prepare();
        } catch (Exception e) {
            derniereErreur = e.getClass().getSimpleName();
            ui.post(Chaines::adresseSuivante);
        }
    }

    /** Cette adresse ne marche pas : l'adresse suivante de la même chaîne, sinon on le signale. */
    private static void adresseSuivante() {
        if (lecteur == null) return;           // arrêté entre-temps
        adresse++;
        if (adresse < LISTE[index].adresses.length) { lancer(); return; }
        liberer();
        echecChaine();
    }

    private static void echecChaine() { if (surEchec != null) surEchec.accept(LISTE[index].nom); }

    // ---------------------------------------------------------------- test réel sur le téléphone (n'active rien)
    private static ExoPlayer testeur;
    private static int[] aTester;
    private static int testK, testA;
    private static StringBuilder testRapport;
    private static java.util.function.Consumer<String> testFin;
    private static Runnable testTrop;

    /** Teste les chaînes données (toutes si null), son coupé, 12 s maximum chacune. Le résultat est noté, rien n'est activé. */
    static void tester(Context c, int[] lesquelles, java.util.function.Consumer<String> fin) {
        ctx = c.getApplicationContext();
        if (lesquelles == null) { lesquelles = new int[LISTE.length]; for (int i = 0; i < lesquelles.length; i++) lesquelles[i] = i; }
        aTester = lesquelles; testK = 0; testA = 0; testRapport = new StringBuilder(); testFin = fin;
        testerSuivante();
    }
    static void testerTout(Context c, java.util.function.Consumer<String> fin) { tester(c, null, fin); }

    private static String aujourdhui() { return new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.FRANCE).format(new java.util.Date()); }

    private static void testerSuivante() {
        if (testeur != null) { try { testeur.release(); } catch (Exception ignored) { } testeur = null; }
        if (testTrop != null) ui.removeCallbacks(testTrop);
        if (testK >= aTester.length) { if (testFin != null) testFin.accept(testRapport.toString().trim()); return; }
        final int i = aTester[testK], a = testA, k = testK;
        if (LISTE[i].type != 'A') {
            testRapport.append("– ").append(LISTE[i].nom).append(" : pas de flux direct officiel\n");
            testK++; testA = 0;
            ui.post(Chaines::testerSuivante);
            return;
        }
        try {
            testeur = new ExoPlayer.Builder(ctx).build();
            testeur.setVolume(0f);
            testeur.addListener(new Player.Listener() {
                @Override public void onPlaybackStateChanged(int etat) {
                    if (etat == Player.STATE_READY && k == testK && a == testA) {
                        admin(ctx).edit().putString("lect_" + LISTE[i].id, "✓ lu le " + aujourdhui() + " (France)").apply();
                        enlevePanne(ctx, i);
                        testRapport.append("✓ ").append(LISTE[i].nom).append('\n');
                        testK++; testA = 0;
                        ui.post(Chaines::testerSuivante);
                    }
                }
                @Override public void onPlayerError(PlaybackException e) {
                    if (k == testK && a == testA) ui.post(() -> echecTest(e.getErrorCodeName()));
                }
            });
            testeur.setMediaItem(MediaItem.fromUri(LISTE[i].adresses[a]));
            testeur.prepare();
            testTrop = () -> { if (k == testK && a == testA) echecTest("trop lent"); };
            ui.postDelayed(testTrop, 12000);
        } catch (Exception e) { echecTest(e.getClass().getSimpleName()); }
    }

    private static void echecTest(String raison) {
        int i = aTester[testK];
        if (testA + 1 < LISTE[i].adresses.length) { testA++; testerSuivante(); return; }
        admin(ctx).edit().putString("lect_" + LISTE[i].id, "✗ " + raison + " le " + aujourdhui()).apply();
        testRapport.append("✗ ").append(LISTE[i].nom).append(" : ").append(raison).append('\n');
        testK++; testA = 0;
        testerSuivante();
    }

    static void pause() { try { if (lecteur != null) lecteur.pause(); } catch (Exception ignored) { } }
    static void reprendre() { try { if (lecteur != null) lecteur.play(); } catch (Exception ignored) { } }

    static void baisser(boolean bas) { try { if (lecteur != null) lecteur.setVolume(bas ? 0.15f : 1f); } catch (Exception ignored) { } }

    /** Le direct est muet pendant qu'elle dit « Voilà… », puis il revient. */
    static void couper(boolean oui) { try { if (lecteur != null) lecteur.setVolume(oui ? 0f : 1f); } catch (Exception ignored) { } }

    private static void liberer() {
        if (session != null) { try { session.release(); } catch (Exception ignored) { } session = null; }
        if (lecteur != null) { try { lecteur.release(); } catch (Exception ignored) { } lecteur = null; }
    }

    static void arreter() {
        ui.removeCallbacksAndMessages(null);
        liberer();
        if (testeur != null) { try { testeur.release(); } catch (Exception ignored) { } testeur = null; }
    }
}
