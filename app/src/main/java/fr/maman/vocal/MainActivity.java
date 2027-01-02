package fr.maman.vocal;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ContentUris;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.app.KeyguardManager;
import android.os.SystemClock;
import android.view.WindowManager;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Assistant vocal pour une personne non-voyante.
 * Tout l'écran est un seul bouton : on touche, la tête dit « Oui ? », on parle.
 *  - « Appel Sabrina » / « Appelle Sabrina » / « Sabrina »  -> appel téléphonique direct
 *  - « WhatsApp Sabrina »                                    -> appel WhatsApp direct
 *  - « TikTok », « YouTube », « Radio »…                     -> ouvre l'application
 *  - « Quelle heure », « Quel jour », « Aide »
 */
public class MainActivity extends Activity implements SensorEventListener {

    static final String EXTRA_COMMANDE = "commande";
    static final String EXTRA_ARRET = "arret";
    static final String EXTRA_ECOUTE = "ecoute";    // le bouton du côté gardé appuyé
    static final String EXTRA_PARLER = "parler";   // appli de test : la dame a été touchée par-dessus TikTok / YouTube
    static final String EXTRA_QUOI = "quoi";
    static final String EXTRA_RETOUR = "retour";   // appli de test : Nour revient toute seule devant, sans se mettre à parler
    static final String EXTRA_DIRE = "dire";       // une phrase à dire en revenant (« L'appel n'est pas parti »)
    private final Runnable arretCoran = this::arreterCoranLong;
    private void arreterCoranLong() {
        if (!CoranLecteur.existe()) return;
        coranLongFait = true;
        AppuiWhatsApp.vibrer(this);
        CoranLecteur.arreter();
        face.setEntendu("Coran arrêté");
        arreterVoix();
    }
    private boolean coranLongFait = false;
    private ArrayList<String> commandeEnAttente = null;
    private static final String[] MOTS_RECHERCHE = {"cherche", "recherche", "chercher", "rechercher", "trouve", "montre", "moi", "ouvre", "lance", "je", "veux", "voudrais", "mets", "met", "stp", "s il te plait"};
    private static final String WA_VOIP = "vnd.android.cursor.item/vnd.com.whatsapp.voip.call";
    private static final String WA_VIDEO = "vnd.android.cursor.item/vnd.com.whatsapp.video.call";

    private FaceView face;
    private String infoTechnique = "";
    private TextToSpeech tts;
    private boolean ttsPret = false;
    private SpeechRecognizer rec;
    private int essaisMicro = 0;                       // nouvel essai automatique si le micro est occupé
    static volatile long geminiOuvertA = 0;            // moment où « Regarde » a ouvert Gemini

    /** Gemini Live peut garder le micro en arrière-plan : on ferme Gemini quand on revient chez nous. */
    private void libererGemini() {
        if (geminiOuvertA == 0 || SystemClock.uptimeMillis() - geminiOuvertA > 3600_000L) return;
        try {
            android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
            if (am != null) am.killBackgroundProcesses("com.google.android.apps.bard");
        } catch (Exception ignored) { }
    }

    /** Jette le micro actuel : le prochain essai en recrée un tout neuf. */
    private void micropNeuf() {
        if (rec != null) { try { rec.cancel(); } catch (Exception ignored) { } try { rec.destroy(); } catch (Exception ignored) { } }
        rec = null;
    }
    private boolean ecoute = false;
    private VisageVideo video;
    private String dernierPartiel = null;   // ce que Google a entendu pendant qu'on parlait
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Map<String, Runnable> apresParole = new HashMap<>();
    private int compteur = 0;

    /** Un contact du téléphone. */
    static class Contact {
        String nom, cle, tel;
        boolean mobile;
        long waId = -1;
        long waVideoId = -1;   // lien « appel vidéo WhatsApp »
        String waNum = null;   // numéro WhatsApp complet (chiffres)
        java.util.Set<String> fins = new java.util.HashSet<>();   // 9 derniers chiffres de chaque numéro
    }
    private volatile List<Contact> contacts = new ArrayList<>();

    /** Une application installée. */
    static class Appli {
        String nom, cle, pkg;
    }
    private volatile List<Appli> applis = new ArrayList<>();

    /** Autres façons de dire le nom de certaines applis. */
    private static final String[][] ALIAS = {
            {"tiktok", "tik tok", "tic tac", "tic toc", "tiktoc", "tictoc", "tik tak", "tiktak", "tick tock", "ticktock", "titok", "titoc", "ti toc", "tic tok", "tik toc", "tictac", "ticket tok", "tik-tok"},
            {"youtube", "you tube", "youtub", "yu tube", "youtoube", "you tub", "utube"},
            {"facebook", "face book"},
            {"instagram", "insta"},
            {"snapchat", "snap"},
            {"appareil photo", "camera", "photo"},
    };
    private static final String[] MOTS_WHATSAPP = {
            "whatsapp", "whats app", "watsap", "watsapp", "what s app", "watts app", "wattsap", "ouatsap", "what s up", "whatsup", "watsup", "wat sap", "what sapp", "whatsap", "ouat sap"};
    private static final String[] MOTS_APPEL = {
            "appel", "appelle", "appeler", "appelez", "telephone", "telephoner", "appelles"};
    private static final String[] MOTS_VIDES = {
            "ouvre", "ouvrir", "lance", "lancer", "mets", "met", "je", "veux", "voudrais", "a", "au", "le", "la",
            "les", "l", "sur", "avec", "par", "s", "il", "te", "plait", "stp", "moi", "mon", "ma", "un", "une"};

    // ---------------------------------------------------------------- cycle de vie

    // --- écran allumé tant que le téléphone est dans la main ---
    private SensorManager capteurs;
    private float dx, dy, dz;
    private boolean premiereMesure = true;
    private long dernierMouvement = 0;
    private boolean ecranRetenu = false;
    private static final long GARDE_ECRAN_MS = 10000;   // 10 s sans mouvement -> on laisse l'écran s'éteindre

    private final Runnable surveilleEcran = new Runnable() {
        @Override public void run() {
            boolean occupe = ecoute || (conv != null && (conv.enTasbih() || conv.regarde())) || (tts != null && tts.isSpeaking());
            boolean bouge = SystemClock.uptimeMillis() - dernierMouvement < GARDE_ECRAN_MS;
            retenirEcran(occupe || bouge);
            ui.postDelayed(this, 1000);
        }
    };

    static boolean quitterSiDiscute() {
        MainActivity m = ecran;
        if (m != null && (m.arreterLecture() || m.annulerVocal())) return true;
        if (!BuildConfig.ESSAI || m == null || m.conv == null || !m.conv.actif()) return false;
        m.reprendreApres = false;
        m.sonEnPause = false;
        m.videoEnPause = null;
        m.conv.arreter("quitte");
        return true;
    }

    /** Nour a été appelée pendant qu'une autre application était à l'écran (TikTok…) : en la fermant, on la retrouve. */
    static volatile boolean dessous = false;

    /** Elle écoute, elle parle, elle lit ou elle enregistre. */
    private long occupeeA = 0;
    /** Le bouton du côté passe une seconde devant elle : elle était en train d'enregistrer ou de lire juste avant. */
    boolean occupeeAvant() { return occupee() || parleEnCours() || SystemClock.uptimeMillis() - occupeeA < 1500; }
    boolean occupee() { return conv != null || ecoute || vocalPour != null || lecture || live != null && live.actif(); }

    /** Une phrase est en train d'être dite, avec n'importe laquelle de ses voix. */
    private boolean parleEnCours() {
        try { return SofiaDit.resteMs() > 0 || voixMp != null || tts != null && tts.isSpeaking(); } catch (Exception e) { return false; }
    }
    private void couperVoix() { apresParole.clear(); arreterVoix(); SofiaDit.arreter(); }
    /** La télé, la radio ou le Coran que Nour a mis. */
    boolean media() { return !sonEnPause && (modeChaines || coranYaqin || CoranLecteur.existe() && CoranLecteur.enLecture()); }
    void arreterMedia() { if (modeChaines) arreterChaines(); pauseCoran(); }

    /** Le bouton du côté pendant qu'elle écoute : tout se ferme (micro, caméra, Google), sans phrase, et l'écran normal revient. */
    void toutFermer() {
        dessous = false;
        arreterMedia();
        ouverture++;                                             // elle était peut-être en train de s'ouvrir
        occupeeA = 0;                                            // l'appui suivant la rouvre
        if (lecture) finLecture();                               // sans son : il n'y en a qu'un, à la fin
        couperVoix();
        annulerVocal();
        reprendreApres = false;
        sonEnPause = false;
        videoEnPause = null;
        if (live != null && live.actif()) live.arreter("cache");
        arreterEcoute();
        SofiaDit.arreter();
        if (conv != null) conv.arreter("action");
        verifierFermeture(null, 0);
        final boolean avant = dessous || verrouille(this);                 // accueil : l'écran normal du téléphone, jamais l'application d'avant
        dessous = false;
        if (avant && moveTaskToBack(true)) { devant = false; return; }
        ouvrirEcranNormal();
        devant = false;
    }

    static final String RETOUR = "Retour à l'accueil.";

    /** Discussion finie : on vérifie que le micro, la caméra et Google sont vraiment fermés, et seulement après on le dit. */
    private void verifierFermeture(final String phrase, final int essai) {
        ui.postDelayed(() -> {
            if (conv != null) return;                  // une autre discussion a commencé
            if (Conversation.toutFerme()) {
                Sons.fin(this);
                if (phrase != null) ui.postDelayed(() -> { if (conv == null) direVite(phrase); }, 500);
                return;
            }
            if (essai == 5) Conversation.couperLiens();
            if (essai < 16) { verifierFermeture(phrase, essai + 1); return; }
            android.util.Log.w("SonsNour", "pas ferme : " + Conversation.ouvert());
            AppuiWhatsApp.vibrer(this);
            ui.postDelayed(() -> direVite("Attention, tout n'a pas pu être fermé. Le micro est peut-être encore ouvert."), 700);
        }, 250);
    }

    /** Une petite phrase hors discussion : avec sa vraie voix si elle est déjà gardée dans le téléphone, sinon la voix du téléphone. */
    private void direVite(String t) {
        face.setEntendu(t);
        if (SofiaDit.gardee(this, t)) { SofiaDit.dire(this, t, 1000, () -> conv == null); return; }
        if (ttsPret) try { tts.setLanguage(Locale.FRANCE); tts.speak(t, TextToSpeech.QUEUE_FLUSH, new Bundle(), "vite"); } catch (Exception ignored) { }
        ui.postDelayed(() -> { if (conv == null && visible && !cleIA().isEmpty()) SofiaDit.preparer(this, cleIA(), t); }, 6000);      // la prochaine fois, ce sera la sienne
    }

    /** Une phrase hors discussion : on attend un peu sa vraie voix, sinon la voix du téléphone le dit. apres : dès qu'elle a fini (jamais si ce n'est plus utile). */
    private void parlerSeule(final String t, final long attente, final java.util.function.BooleanSupplier utile, final Runnable apres) {
        face.setEntendu(t);
        SofiaDit.arreter();
        if (!cleIA().isEmpty()) SofiaDit.preparer(this, cleIA(), t);
        parlerDes(t, SystemClock.uptimeMillis() + attente, utile, apres);
    }
    private void parlerDes(final String t, final long limite, final java.util.function.BooleanSupplier utile, final Runnable apres) {
        if (!utile.getAsBoolean()) return;
        long duree = 0;
        if (SofiaDit.gardee(this, t)) { SofiaDit.dire(this, t, 2500, utile); duree = SofiaDit.dureeMs(this, t); }
        else if (SystemClock.uptimeMillis() < limite) { ui.postDelayed(() -> parlerDes(t, limite, utile, apres), 150); return; }
        else if (ttsPret) {
            final String simple = t.replace(", Hajja", "");               // la voix du téléphone dirait « Adja »
            try { tts.setLanguage(Locale.FRANCE); tts.speak(simple, TextToSpeech.QUEUE_FLUSH, new Bundle(), "vite"); duree = 600 + simple.length() * 75L; } catch (Exception ignored) { }
        }
        if (apres != null) ui.postDelayed(() -> { if (utile.getAsBoolean()) apres.run(); }, duree + 120);
    }
    /** Dit la phrase tout de suite, sans rien attendre : sa voix si elle est gardée, sinon celle du téléphone. Rend la durée en ms. */
    private long direTout(String t, boolean avantVideo) {
        face.setEntendu(t);
        SofiaDit.arreter();
        if (SofiaDit.gardee(this, t)) {
            if (avantVideo) SofiaDit.direAvantVideo(this, t); else SofiaDit.dire(this, t, 0, () -> true);
            return SofiaDit.dureeMs(this, t);
        }
        if (!cleIA().isEmpty()) SofiaDit.preparer(this, cleIA(), t);      // la prochaine fois, ce sera la sienne
        if (!ttsPret) return 0;
        final String simple = t.replace(", Hajja", "");
        try { tts.setLanguage(Locale.FRANCE); tts.speak(simple, TextToSpeech.QUEUE_FLUSH, new Bundle(), "vite"); } catch (Exception e) { return 0; }
        return 400 + simple.length() * 75L;
    }
    /** La vidéo est en train de s'ouvrir : « Voilà TikTok » tient dans ce petit moment, avant le son. */
    void voilaAvantVideo(String t) {
        Journal.note(this, "ça s'ouvre : elle le dit avant le son");
        direTout(t, true);
    }
    boolean seule() { return conv == null && !ecoute && vocalPour == null && !RappelService.actif(); }
    /** L'action a vraiment réussi : elle le dit, une fois. */
    void voila(String t, long attente) {
        Journal.note(this, "réussi : elle le dit");
        parlerSeule(t, attente, this::seule, null);
    }
    /** L'action a raté : une phrase simple, sans bip d'échec (Samy, 29 décembre 2026). Jamais « voilà ». */
    void rater(final String pourquoi) {
        AppuiWhatsApp.annoncer(null);
        if (!BuildConfig.ESSAI) { dire(pourquoi, null); return; }
        Journal.note(this, "raté : elle le dit");
        SofiaDit.arreter();
        AppuiWhatsApp.vibrer(this);
        final String dite = !pourquoi.contains("autorisation") && !pourquoi.contains("installé") && !Chaines.internet(this) ? Darja.SANS_INTERNET : pourquoi;      // la vraie raison, quand on la connaît
        ui.postDelayed(() -> { if (seule()) parlerSeule(dite, 2500, this::seule, null); }, 300);
    }
    // ------------------------------------------------------------------ une autorisation manque : elle le dit, jamais un silence
    /** Ce qui manque pour que Nour marche vraiment ; vide si tout va bien. */
    private List<String> autorisationsManquantes() {
        List<String> l = new ArrayList<>();
        if (AppuiWhatsApp.instance == null) l.add("l'accessibilité");
        if (!aPermission(Manifest.permission.RECORD_AUDIO)) l.add("le micro");
        if (!aPermission(Manifest.permission.READ_CONTACTS)) l.add("les contacts");
        if (!aPermission(Manifest.permission.CALL_PHONE)) l.add("les appels");
        return l;
    }
    private static final long RAPPEL_AUTORISATION = 3 * 3600_000L;
    private static long autorisationDiteA = 0;
    /** En ouvrant Nour : une phrase s'il manque une autorisation, puis toutes les 3 heures au plus. */
    private void prevenirAutorisations(final int essai) {
        if (!BuildConfig.ESSAI || !visible || cleIA().isEmpty()) return;      // sans la clé, le fils est encore en train d'installer
        final List<String> l = autorisationsManquantes();
        if (l.isEmpty()) { autorisationDiteA = 0; return; }
        if (autorisationDiteA != 0 && SystemClock.elapsedRealtime() - autorisationDiteA < RAPPEL_AUTORISATION) return;
        AppuiWhatsApp tel = AppuiWhatsApp.instance;
        android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
        if (!seule() || verrouille(this) || SofiaDit.parle() || modeChaines || am.isMusicActive() || am.getMode() != android.media.AudioManager.MODE_NORMAL || tel != null && tel.enAppelOuSonne()) {
            if (essai < 20) ui.postDelayed(() -> prevenirAutorisations(essai + 1), 15_000);
            return;
        }
        autorisationDiteA = SystemClock.elapsedRealtime();
        String quoi = String.join(", ", l);
        Journal.note(this, "il manque : " + quoi);
        face.messageFils("⚠ Il manque : " + quoi + ". Dites « administrateur », puis « Nour et rappels », puis « Autorisations ».", 60_000);
        direVite("Attention, il manque une autorisation à Nour : " + quoi + ". Demandez à votre fils de la remettre.");
    }
    /** Menu du fils : ouvre la bonne page pour la première autorisation qui manque. */
    private void reparerAutorisations() {
        List<String> l = autorisationsManquantes();
        if (l.isEmpty()) { face.messageFils("Toutes les autorisations importantes sont là ✓"); return; }
        face.messageFils("⚠ Il manque : " + String.join(", ", l), 60_000);
        try {
            if (AppuiWhatsApp.instance == null) startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
            else startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        } catch (Exception ignored) { }
    }
    /** Sans l'accessibilité, on regarde au moins si le téléphone est passé en mode appel : elle le dit, ou le double son. */
    private void verifierAppelSansAcces(final String phrase, final long limite) {
        ui.postDelayed(() -> {
            if (AppuiWhatsApp.instance != null || conv != null) return;
            int m = ((android.media.AudioManager) getSystemService(AUDIO_SERVICE)).getMode();
            if (m == android.media.AudioManager.MODE_IN_CALL || m == android.media.AudioManager.MODE_IN_COMMUNICATION) { voila(phrase, 500); return; }
            if (SystemClock.uptimeMillis() > limite) rater("L'appel n'est pas parti. Il manque une autorisation à Nour. Demandez à votre fils.");
            else verifierAppelSansAcces(phrase, limite);
        }, 700);
    }

    // ------------------------------------------------------------------ les réglages dans un fichier
    private void sauver() {
        new android.app.AlertDialog.Builder(this).setTitle("Sauvegarder les réglages")
                .setMessage("Choisissez où garder le fichier. Le mieux : votre Google Drive, il survit à une réinitialisation du téléphone.\n\nNour le mettra à jour une fois par jour.\n\nCe fichier contient la clé Gemini et les informations sur la famille : ne l'envoyez à personne.")
                .setPositiveButton("Choisir", (d, w) -> {
                    try {
                        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                                .putExtra(Intent.EXTRA_TITLE, Sauvegarde.NOM), Sauvegarde.CREER);
                    } catch (Exception e) { face.messageFils("Ce téléphone ne permet pas de choisir un fichier."); }
                }).setNegativeButton("Annuler", null).show();
    }
    private void remettre() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), Sauvegarde.OUVRIR);
        } catch (Exception e) { face.messageFils("Ce téléphone ne permet pas de choisir un fichier."); }
    }
    @Override
    protected void onActivityResult(int code, int resultat, Intent i) {
        super.onActivityResult(code, resultat, i);
        if (code == Portrait.CHOISIR || code == Portrait.COMPLETE) { if (resultat == RESULT_OK && i != null && i.getData() != null) { if (code == Portrait.COMPLETE) imageComplete(i.getData()); else portraitChoisi(i.getData()); } return; }
        if (code != Sauvegarde.CREER && code != Sauvegarde.OUVRIR) return;
        final Uri u = resultat == RESULT_OK && i != null ? i.getData() : null;
        if (u == null) return;
        face.messageFils(code == Sauvegarde.CREER ? "Sauvegarde en cours…" : "Je remets les réglages…");
        new Thread(() -> {
            final boolean ok = code == Sauvegarde.CREER ? Sauvegarde.ecrire(this, u) : Sauvegarde.lire(this, u);
            ui.post(() -> {
                if (code == Sauvegarde.CREER) { face.messageFils(ok ? "Réglages sauvegardés ✓" : "La sauvegarde n'a pas marché. Choisissez un autre endroit."); return; }
                if (!ok) { face.messageFils("Ce fichier n'est pas une sauvegarde de Nour. Rien n'a été changé."); return; }
                Chaines.charger(this);
                Rappels.programmerTout(this);
                chargerMemoire();
                face.setTextes(textesAffiches());
                majDz();
                face.messageFils("Réglages remis ✓ Il reste à redonner les autorisations.", 60_000);
            });
        }).start();
    }

    /** « Naâm, Hajja ? » d'abord, même si une discussion s'ouvre déjà : Nour écoute dès son ouverture, et la phrase n'était jamais préparée. */
    private void preparerAccueil() {
        if (!BuildConfig.ESSAI || cleIA().isEmpty() || Accueil.pretes(this) || !Chaines.internet(this)) return;
        if (!Accueil.peutPreparer(Accueil.manquent(this), SystemClock.elapsedRealtime())) return;
        SofiaDit.preparer(this, cleIA(), Accueil.toutes());
        ui.removeCallbacks(encoreAccueil);
        ui.postDelayed(encoreAccueil, 10_000);
    }
    private final Runnable encoreAccueil = () -> { if (visible) preparerAccueil(); };      // jusqu'à ce qu'elles soient toutes gardées
    private static boolean phrasesPretes = false;
    /** Les phrases de tous les jours sont préparées d'avance, quand rien ne se passe : elles partent sans attendre. */
    private void preparerPhrases() {
        if (!BuildConfig.ESSAI || phrasesPretes || !visible || !seule() || cleIA().isEmpty() || !Chaines.internet(this)) return;
        java.util.List<String> l = new ArrayList<>(java.util.Arrays.asList(Accueil.toutes()));
        l.addAll(java.util.Arrays.asList(SofiaDit.ouvert(), SofiaDit.jouvre("TikTok"), SofiaDit.voila("TikTok"), SofiaDit.jeMets("les chaînes algériennes"), SofiaDit.voila("Canal Algérie"), SofiaDit.jouvre("YouTube"), SofiaDit.voila("YouTube"), SofiaDit.jouvre("WhatsApp"), SofiaDit.jeMets(Cheikh.NOM), AppuiWhatsApp.trouveCheikh(), Cheikh.RATE));
        l.addAll(java.util.Arrays.asList(Darja.COURANTES));
        l.addAll(java.util.Arrays.asList(SofiaDit.voila("le Coran"), SofiaDit.voila("Ennahar TV"), SofiaDit.voila("Echorouk TV"), SofiaDit.voila("El Bilad TV"), AppuiWhatsApp.rechercheTiktok()));
        for (int i = 0; i < Chaines.LISTE.length; i++) if (Chaines.permise(this, i)) l.add(SofiaDit.nomSeul(Chaines.nomDit(i)));
        l.removeIf(t -> SofiaDit.gardee(this, t));
        if (l.isEmpty()) { phrasesPretes = true; return; }
        if (++phrasesEssais > 18) { phrasesPretes = true; Journal.note(this, "voix : " + l.size() + " phrases pas encore préparées"); return; }
        SofiaDit.preparer(this, cleIA(), l.subList(0, Math.min(6, l.size())).toArray(new String[0]));      // six à la fois : la ligne ne reste ouverte que 30 secondes
        ui.removeCallbacks(encorePhrases);
        ui.postDelayed(encorePhrases, 32_000);
    }
    private static int phrasesEssais = 0;
    private final Runnable encorePhrases = this::preparerPhrases;

    private int changerVoix(int pas, android.media.AudioManager am) {
        int avant = Conversation.volumeVoix(this);
        if (pas > 0 && avant >= 100 && am != null)            // déjà au maximum : on monte aussi le son d'appel du téléphone
            try { am.adjustStreamVolume(android.media.AudioManager.STREAM_VOICE_CALL, android.media.AudioManager.ADJUST_RAISE, 0); } catch (Exception ignored) { }
        int p = Conversation.reglerVoix(this, avant + pas, conv);
        face.messageFils("Voix de Nour : " + p + " %", 3000);
        return p;
    }

    private void retenirEcran(boolean oui) {
        if (oui == ecranRetenu) return;
        ecranRetenu = oui;
        if (oui) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        float x = e.values[0], y = e.values[1], z = e.values[2];
        if (!premiereMesure) {
            float d = Math.abs(x - dx) + Math.abs(y - dy) + Math.abs(z - dz);
            if (d > 0.35f) dernierMouvement = SystemClock.uptimeMillis();   // petits mouvements de la main
        }
        premiereMesure = false;
        dx = x; dy = y; dz = z;
    }

    @Override public void onAccuracyChanged(Sensor s, int a) { }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ecran = this;
        Conversation.chauffer(getApplicationContext());
        SofiaDit.chargerNom(this);
        if (BuildConfig.ESSAI) Rappels.programmerTout(this);
        if (BuildConfig.ESSAI) try { ((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE)).deleteNotificationChannel("veille"); } catch (Exception ignored) { }      // reste de « Nour attend son nom », enlevé en version 78
        // La tête jaune s'affiche directement quand on rallume l'écran avec le bouton du côté
        if (android.os.Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(peutAllumer);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (km != null) km.requestDismissKeyguard(this, null);
        capteurs = (SensorManager) getSystemService(SENSOR_SERVICE);
        face = new FaceView(this);
        android.widget.FrameLayout cadre = new android.widget.FrameLayout(this);
        cadreRacine = cadre;
        video = new VisageVideo(this);
        cadre.addView(video);
        logo = BuildConfig.ESSAI ? Avatar.creer(this, false) : null;
        if (logo != null) {                          // appli de test : le logo vivant, l'ancienne vidéo est cachée
            video.setVisibility(android.view.View.GONE);
            cadre.addView(logo);
        }
        face.setSansVisage(true);
        if (BuildConfig.ESSAI) face.setTextes(textesAffiches());
        cadre.addView(face);
        boutonNormal = boutonEcranNormal();
        cadre.addView(boutonNormal);
        if (BuildConfig.ESSAI) { boutonReglages = boutonReglages(); cadre.addView(boutonReglages); }
        if (BuildConfig.ESSAI) { appelVue = new AppelVue(this); cadre.addView(appelVue); }      // les touchers passent au travers
        setContentView(cadre);
        if (BuildConfig.ESSAI) {                       // seulement l'image de Nour, sur tout l'écran ; la barre du bas revient en glissant le doigt depuis le bas
            getWindow().setNavigationBarColor(0xFF000000);
            if (android.os.Build.VERSION.SDK_INT >= 29) getWindow().setNavigationBarContrastEnforced(false);
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                WindowManager.LayoutParams a = getWindow().getAttributes();
                a.layoutInDisplayCutoutMode = android.os.Build.VERSION.SDK_INT >= 30 ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                getWindow().setAttributes(a);
            }
            pleinEcran();
        }
        ecouterAllumage();
        // Toucher = parler (ou pause / reprise pendant le Coran)
        // Appui long = toujours parler
        // Glisser le pouce vers le haut / le bas = sourate suivante / précédente (comme TikTok)
        // Toucher facile pour une personne âgée : un toucher compte même si le doigt bouge un peu
        // ou reste appuyé ; on réagit dès que le doigt se lève. Glisser vraiment = sourate / vidéo suivante.
        face.setOnTouchListener((v, e) -> {
            int a = e.getActionMasked();
            float seuil = getResources().getDisplayMetrics().density * 70;   // ~ 1,5 à 2 cm
            if (a == android.view.MotionEvent.ACTION_DOWN) montrerMots();
            if (BuildConfig.ESSAI && AppuiWhatsApp.instance != null) {        // le doigt descend depuis le haut : les notifications, du premier coup
                int quoi = volet.doigt(a, e.getRawX(), e.getRawY(), getResources().getDisplayMetrics().density);
                if (quoi == Volet.OUVRIR) AppuiWhatsApp.instance.ouvrirNotifs();
                if (quoi != Volet.RIEN) { ui.removeCallbacks(arretCoran); appui.annule(); return true; }
            }
            if (a == android.view.MotionEvent.ACTION_DOWN) boutonAppel = false;
            if (a == android.view.MotionEvent.ACTION_DOWN && appelVue != null && AppuiWhatsApp.instance != null) {      // un appel : les boutons du haut et du bas ne raccrochent pas
                int zone = appelVue.zone(e.getX(), e.getY());
                if (zone != AppelVue.RACCROCHER) {
                    boutonAppel = true;
                    zoneAppel = zone;
                }
            }
            if (boutonAppel) {
                if (AppuiWhatsApp.instance != null) AppuiWhatsApp.instance.boutonAppel(e, zoneAppel);
                return true;
            }
            if (a == android.view.MotionEvent.ACTION_DOWN) {
                doigtY = e.getY(); doigtX = e.getX(); doigtA = e.getDownTime(); glisseFait = false; coranLongFait = false;
                teleDoigt = BuildConfig.ESSAI && modeChaines && conv == null && !ecoute && (AppuiWhatsApp.instance == null || AppuiWhatsApp.instance.etatAppel() == AppelVue.RIEN);
                if (teleDoigt) { ui.removeCallbacks(appuiSenti); appui.annule(); pouce.debut(); pouce.pose(e.getPointerId(0), e.getX(), e.getY(), e.getEventTime()); return true; }
                if (CoranLecteur.existe()) ui.postDelayed(arretCoran, 1500);
                vibreAppui = false;
                ui.removeCallbacks(appuiSenti);
                final float d = getResources().getDisplayMetrics().density;
                if (!appui.premier(e.getPointerId(0), e.getX(), e.getY(), enMm(e.getTouchMajor()), v.getWidth(), d, secondesAppui() * 1000L) && ouvrirait()) ui.postDelayed(appuiSenti, Doigt.EXPRES_MS);
                return true;
            }
            if (teleDoigt) { pouceTele(e, v.getWidth()); return true; }
            if (a == android.view.MotionEvent.ACTION_POINTER_DOWN) {
                final int i = e.getActionIndex();
                appui.pose(e.getPointerId(i), e.getX(i), e.getY(i), enMm(e.getTouchMajor(i)), v.getWidth(), getResources().getDisplayMetrics().density, secondesAppui() * 1000L);
                return true;
            }
            if (a == android.view.MotionEvent.ACTION_POINTER_UP) { appui.leve(e.getPointerId(e.getActionIndex())); return true; }
            if (a == android.view.MotionEvent.ACTION_MOVE) {
                if (appui.ouverte()) return true;                         // elle vient de s'ouvrir, et le doigt n'est pas encore levé
                for (int k = 0; k < e.getPointerCount(); k++) appui.bouge(e.getPointerId(k), e.getX(k), e.getY(k), enMm(e.getTouchMajor(k)), getResources().getDisplayMetrics().density);
                float dy = e.getY() - doigtY, dx = e.getX() - doigtX;
                if (Math.max(Math.abs(dy), Math.abs(dx)) > seuil * 48 / 70) ui.removeCallbacks(appuiSenti);
                if (Math.abs(dy) > seuil || Math.abs(dx) > seuil) ui.removeCallbacks(arretCoran);
                if (!glisseFait && !coranLongFait && Math.abs(dy) > seuil && Math.abs(dy) > Math.abs(dx) * 1.3f) {
                    glisseFait = true;
                    glisser(dy < 0);
                }
                return true;
            }
            if (a == android.view.MotionEvent.ACTION_UP) {
                ui.removeCallbacks(arretCoran);
                ui.removeCallbacks(appuiSenti);
                final int quoi = appui.fini();
                if (quoi == Appui.COURT) {
                    face.setEntendu("Gardez le doigt posé, jusqu'à la vibration.");
                    Journal.note(this, "écran touché " + (e.getEventTime() - doigtA) + " ms : trop court, rien");
                }
                if (quoi == Appui.AVANT && !glisseFait && !coranLongFait && !frole(v, e)) toucher();
                return true;
            }
            if (a == android.view.MotionEvent.ACTION_CANCEL) { ui.removeCallbacks(arretCoran); ui.removeCallbacks(appuiSenti); appui.annule(); }
            return true;
        });
        Chaines.charger(this);                         // catalogue Pack TV + chaînes ajoutées par le fils
        AppuiWhatsApp.dzGlisse = sens -> {
            if (!modeChaines) return;
            sensChaine = sens;
            teleSOuvre = false;
            annoncerEtJouer(Chaines.courante() + sens);
        };
        AppuiWhatsApp.dzToucher = () -> {
            boolean etait = modeChaines;
            arreterChaines();
            if (etait) { if (BuildConfig.ESSAI) sofiaRevient("Hajja a arrêté la télé en touchant l'écran. " + Conversation.SEULE + Conversation.APRES_ARRET); }
        };
        // Pas trouvée (fenêtre, pub, lenteur) : on passe, mais on ne l'enlève PAS
        AppuiWhatsApp.dzEchec = () -> {
            if (!modeChaines) return;
            jetonChaine++;
            face.setEntendu("DZ TV : « " + Chaines.LISTE[Chaines.courante()].nom + " » pas trouvée (gardée)");
            if (BuildConfig.ESSAI) { telePasPrete("DZ TV n'a pas lancé la chaîne après une minute d'attente", null); return; }
            if (++pannesDeSuite >= 3) { pannesDeSuite = 0; arreterChaines(); dire("La télé ne marche pas pour le moment.", null); return; }
            annoncerEtJouer(Chaines.courante() + sensChaine);
        };
        AppuiWhatsApp.dzPub = () -> {                                 // DZ TV veut une pub : on la refuse, on saute DZ TV 1 h
            if (!modeChaines) return;
            jetonChaine++;
            dzBloqueJusqua = android.os.SystemClock.elapsedRealtime() + DZ_PUB_MS;
            face.setEntendu("DZ TV demande une pub → chaînes DZ TV sautées pendant 1 heure");
            if (BuildConfig.ESSAI) { telePasPrete("l'application de télé demande de regarder une publicité", "DZ TV demande une publicité : refusée. Chaînes DZ TV arrêtées pendant 1 heure."); return; }
            annoncerEtJouer(Chaines.courante() + sensChaine);
        };
        AppuiWhatsApp.dzJoue = () -> {
            if (!modeChaines) return;
            final int k = Chaines.courante();
            verifierSon(k, 15000);
            annoncerDz(k);
        };
        AppuiWhatsApp.dzOuvert = () -> annoncerDz(Chaines.courante());
        AppuiWhatsApp.dzParti = () -> {                               // on a quitté DZ TV soi-même : tout s'arrête
            if (!modeChaines) return;
            modeChaines = false;
            jetonChaine++;
            Chaines.arreter();
            arreterYoutube();
        };
        Chaines.surEchec = nom -> chainePanne(Chaines.courante(), Chaines.derniereErreur);
        Chaines.surRienNeMarche = () -> {
            if (!modeChaines) return;
            face.setEntendu("Aucune chaîne ne marche : " + Chaines.derniereErreur);
            if (!Chaines.internet(this)) { sansInternet(); return; }
            arreterChaines();
            dire("Les chaînes ne marchent pas pour le moment. Réessayez plus tard.", null);
        };
        CoranLecteur.surErreur = () -> ui.post(() -> {
            face.setEntendu("Coran : chargement impossible (" + CoranLecteur.derniereErreur + ")");
            if (!Chaines.internet(this)) { sansInternet(); return; }
            rater("La récitation ne se charge pas. Vérifiez internet.");
        });

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                tts.setLanguage(Locale.FRANCE);
                tts.setSpeechRate(0.95f);
                ttsPret = true;
                if (commandeEnAttente == null) ui.post(this::accueil);
            }
        });
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { ui.post(() -> face.setEtat(FaceView.PARLE)); }
            @Override public void onDone(String id) { ui.post(() -> finParole(id)); }
            @Override public void onError(String id) { ui.post(() -> finParole(id)); }
        });

        demanderPermissions();
        if (b == null || !BuildConfig.ESSAI) prendreCommande(getIntent());      // recréée par Android : l'ouverture est déjà ancienne
    }

    /** Appli de test : les boutons du bas se cachent. Ils reviennent en glissant depuis le bord : ils ne sont jamais bloqués. */
    private void pleinEcran() {
        if (!BuildConfig.ESSAI) return;
        try {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                getWindow().setDecorFitsSystemWindows(false);
                android.view.WindowInsetsController c = getWindow().getDecorView().getWindowInsetsController();
                if (c == null) return;
                c.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                c.hide(android.view.WindowInsets.Type.systemBars());
            } else getWindow().getDecorView().setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
                    | android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        } catch (Exception ignored) { }
    }

    /** Revenir devant pendant que l'écran est éteint ne doit pas le rallumer. */
    private static volatile boolean peutAllumer = true;
    static void peutAllumer(boolean oui) {
        if (peutAllumer == oui) return;
        peutAllumer = oui;
        MainActivity m = ecran;
        if (m != null && android.os.Build.VERSION.SDK_INT >= 27) try { m.setTurnScreenOn(oui); } catch (Exception ignored) { }
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        Conversation.chauffer(getApplicationContext());
        setIntent(i);
        prendreCommande(i);
    }

    /** Une phrase dite par-dessus une autre appli (appui long sur volume +). */
    private void prendreCommande(Intent i) {
        if (i == null) return;
        if (BuildConfig.ESSAI && i.getBooleanExtra(EXTRA_RETOUR, false)) {   // elle revient toute seule : pas de discussion qui s'ouvre sans personne
            i.removeExtra(EXTRA_RETOUR);
            reprendreApres = false;
            final String phrase = i.getStringExtra(EXTRA_DIRE);
            i.removeExtra(EXTRA_DIRE);
            if (phrase != null && phrase.contains("message")) retenir("L'application : " + phrase);      // Gemini saura si le vocal est parti ou non
            if (phrase != null) ui.postDelayed(() -> {
                if (conv != null) return;
                if (phrase.startsWith("Voilà")) voila(phrase, 3000); else if (phrase.equals("C'est annulé.")) direVite(phrase); else rater(phrase);
            }, 700);
            return;
        }
        if (BuildConfig.ESSAI && i.getBooleanExtra(EXTRA_ECOUTE, false)) {
            i.removeExtra(EXTRA_ECOUTE);
            reprendreApres = false;
            ouverteExpres(0);
            return;
        }
        String parler = i.getStringExtra(EXTRA_PARLER);
        if (BuildConfig.ESSAI && parler != null) {          // pause de la vidéo : on parle à Gemini
            i.removeExtra(EXTRA_PARLER);
            reprendreApres = false;
            videoEnPause = parler;
            pauseA = SystemClock.uptimeMillis();
            verifierVideoArretee(0);
            ui.postDelayed(() -> demarrerConversation("Hajja a mis " + parler + " en pause pour te parler (si elle veut revoir la vidéo, "
                    + "utilise reprendre_son). " + Conversation.APRES_ARRET), 300);
            return;
        }
        if (BuildConfig.ESSAI && i.getBooleanExtra(EXTRA_ARRET, false) && !cleIA().isEmpty()) {   // appui long : arrêté, Gemini propose autre chose
            i.removeExtra(EXTRA_ARRET);
            String quoi = i.getStringExtra(EXTRA_QUOI);
            reprendreApres = false;
            videoEnPause = null;
            pauseCoran();
            prendreLeSon();
            verifierVideoArretee(0);
            ui.postDelayed(() -> demarrerConversation((quoi == null ? "Tout" : quoi) + " est arrêté. " + Conversation.SEULE + Conversation.APRES_ARRET), 500);
            return;
        }
        if (i.getBooleanExtra(EXTRA_ARRET, false)) {
            i.removeExtra(EXTRA_ARRET);
            pauseCoran();
            prendreLeSon();
            face.setEntendu("Tout est arrêté");
            ui.postDelayed(this::arreterVoix, 400);
            return;
        }
        ArrayList<String> c = i.getStringArrayListExtra(EXTRA_COMMANDE);
        if (c != null && !c.isEmpty()) {
            commandeEnAttente = c;
            i.removeExtra(EXTRA_COMMANDE);
        } else if (BuildConfig.ESSAI && Intent.ACTION_MAIN.equals(i.getAction()) && i.hasCategory(Intent.CATEGORY_LAUNCHER)
                && (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) {      // pas quand Android la remet lui-même devant
            i.removeCategory(Intent.CATEGORY_LAUNCHER);                // une seule fois par ouverture
            ouverteExpres(0);
        }
    }

    /** Deux appuis sur le bouton du côté (réglage Samsung), ou l'icône de Nour : elle écoute tout de suite, sans qu'il faille encore toucher l'écran. */
    private int ouverture = 0;
    void ouverteExpres(final int essai) {
        final int o = ouverture;
        ui.postDelayed(() -> {
            if (o != ouverture) return;                          // refermée entre-temps avec le bouton du côté
            if (!visible) { if (essai < 40) ouverteExpres(essai + 1); return; }
            AppuiWhatsApp tel = AppuiWhatsApp.instance;
            if (conv != null || ecoute || vocalPour != null || lecture || fenetreCle || RappelService.actif() || live != null && live.actif()
                    || cleIA().isEmpty() || !aPermission(Manifest.permission.RECORD_AUDIO) || tel != null && tel.enAppelOuSonne()) return;
            Journal.note(this, "ouverte exprès : elle écoute tout de suite");
            reprendreApres = false;
            android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
            if (!modeChaines && !coranYaqin && !CoranLecteur.existe() && am != null && am.isMusicActive()) { videoVueA = SystemClock.uptimeMillis(); verifierVideoArretee(0); }      // une vidéo joue encore derrière
            doigtA = SystemClock.uptimeMillis();
            toucher();
        }, 40);
    }

    private void pauseTele() {
        Chaines.pause();
        char t = Chaines.LISTE[Chaines.courante()].type;
        if (t == 'W' || t == 'T') arreterYoutube();
    }

    private void reprendreTele() {
        Chaines.Chaine c = Chaines.LISTE[Chaines.courante()];
        if (c.type == 'W' || c.type == 'T') jouerYoutube(c.adresses[0]); else Chaines.reprendre();
    }

    /** Commandes pendant la télé. Renvoie true si c'en était une. */
    private boolean commandeTele(ArrayList<String> res) {
        for (String phrase : res) {
            String t = norm(phrase);
            if (contientMot(t, "stop") || contientMot(t, "arrete") || contientMot(t, "arreter") || contientMot(t, "barka")
                    || contientMot(t, "safi") || contientMot(t, "khlas") || contientMot(t, "sors") || contientMot(t, "ferme")
                    || contientMot(t, "habsi") || contientMot(t, "hbsi") || contientMot(t, "hbes")
                    || phrase.contains("حبسي") || phrase.contains("حبس") || phrase.contains("وقف") || phrase.contains("بركة")) {
                arreterChaines();
                arreterVoix();
                return true;
            }
            if (t.contains(" suivant") || contientMot(t, "apres") || contientMot(t, "next") || contientMot(t, "autre")
                    || contientMot(t, "baadha") || contientMot(t, "ba3dha") || phrase.contains("بعدها") || phrase.contains("التالية")) {
                sensChaine = 1; teleSOuvre = false; annoncerEtJouer(Chaines.courante() + 1); return true;
            }
            if (t.contains(" precedent") || contientMot(t, "avant") || contientMot(t, "derniere")
                    || contientMot(t, "9belha") || contientMot(t, "qbelha") || phrase.contains("قبلها") || phrase.contains("السابقة")) {
                sensChaine = -1; teleSOuvre = false; annoncerEtJouer(Chaines.courante() - 1); return true;
            }
            int ch = Chaines.chercher(this, phrase);
            if (ch >= 0) { sensChaine = 1; demanderChaine(ch); return true; }
        }
        return false;
    }

    private void traiterListe(ArrayList<String> res) {
        face.setEntendu("Compris : " + res.get(0));
        if (ecouteChaine) {
            ecouteChaine = false;
            if (commandeTele(res)) return;
            arreterChaines();               // autre chose (appel, heure…) : la télé s'arrête et on fait la demande
        }
        commandeCoran = false;
        boolean fait = false;
        for (String phrase : res) {
            if (traiter(phrase, false)) { fait = true; break; }
        }
        if (!fait) traiter(res.get(0), true);
        // Elle est passée à autre chose : le Coran (en pause pendant qu'elle parlait) s'arrête complètement
        if (!commandeCoran && CoranLecteur.existe() && !CoranLecteur.enLecture()) CoranLecteur.arreter();
    }

    static volatile boolean visible = false;   // notre écran est devant (la tête jaune par-dessus n'est pas utile)
    /** Il est devant, ou il le sera quand l'écran se rallumera : aucune autre application ne l'a recouvert. */
    static volatile boolean devant = false;
    static volatile long arriveeA = 0, partieA = 0, vueA = 0;       // vueA : depuis quand il est vraiment affiché, prêt à être touché (0 : pas encore)

    @Override
    protected void onResume() {
        super.onResume();
        if (!BuildConfig.ESSAI && reprendreApres && conv == null && !RappelService.actif() && SystemClock.uptimeMillis() - actionA < 30 * 60_000L
                && SystemClock.uptimeMillis() - actionA > 3000 && !cleIA().isEmpty()) {
            reprendreApres = false;
            ui.postDelayed(() -> { if (conv == null && visible) demarrerConversation(
                    "Hajja revient dans l'application après l'action. " + Conversation.APRES_ARRET); }, 1200);
        }
        if (BuildConfig.ESSAI && !visible && AppuiWhatsApp.instance != null && AppuiWhatsApp.instance.surVideo()) videoVueA = SystemClock.uptimeMillis();
        visible = devant = true;
        arriveeA = SystemClock.uptimeMillis();
        montrerMots();
        if (BuildConfig.ESSAI && hasWindowFocus()) vueA = arriveeA;
        micropNeuf();
        libererGemini();
        AppuiWhatsApp sv = AppuiWhatsApp.instance;
        if (sv != null) { if (BuildConfig.ESSAI) sv.nourArrive(); else sv.majTete(); }
        if (capteurs != null) {
            Sensor acc = capteurs.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (acc != null) capteurs.registerListener(this, acc, SensorManager.SENSOR_DELAY_NORMAL);
        }
        premiereMesure = true;
        dernierMouvement = SystemClock.uptimeMillis();
        ui.removeCallbacks(surveilleEcran);
        ui.post(surveilleEcran);
        chargerEnArriereFond();
        ui.postDelayed(this::preparerAccueil, 100);
        ui.postDelayed(this::preparerPhrases, 8000);
        if (BuildConfig.ESSAI) {
            ui.removeCallbacks(controle);
            ui.postDelayed(controle, 6000);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
        boolean ecranEteint = pm != null && !pm.isInteractive();
        if (!ecranEteint) devant = false;                         // une autre application l'a recouvert
        if (conv != null) conv.fermerYeux();                      // la caméra n'est plus permise hors de l'écran
        if (BuildConfig.ESSAI && conv != null && conv.actif() && !ecranEteint) Journal.note(this, "Nour n'est plus à l'écran : la discussion se ferme");
        if (conv != null && conv.actif() && !(BuildConfig.ESSAI && ecranEteint)) conv.arreter("action");   // écran éteint : elle écoute encore
        // Écran éteint ou autre appli : la caméra n'est plus permise, on arrête le direct proprement
        if (live != null && live.actif()) live.arreter("cache");
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (voixFinieA > 0 && SystemClock.uptimeMillis() - actionA < 15_000) Journal.note(this, "vitesse : autre écran devant " + (SystemClock.uptimeMillis() - voixFinieA) + " ms après la fin de sa voix");
        voixFinieA = 0;
        if (live != null && live.actif() && isFinishing()) live.arreter("cache");
        if (occupee() || parleEnCours()) occupeeA = SystemClock.uptimeMillis();
        visible = false;
        dessous = false;
        vueA = 0;
        partieA = SystemClock.uptimeMillis();
        if (capteurs != null) capteurs.unregisterListener(this);
        ui.removeCallbacks(surveilleEcran);
        retenirEcran(false);
        arreterEcoute();
        annulerVocal();
        lecture = false;
        if (tts != null) tts.stop();
        apresParole.clear();
        face.setEtat(FaceView.REPOS);
    }

    // ---------------------------------------------------------------- mode Maman

    private final Volet volet = new Volet();

    /**
     * Les deux mots du haut (« Réglages », « Écran normal ») s'effacent après quelques secondes : rien ne doit rester écrit sur un Nom d'Allah.
     * Un toucher n'importe où les ramène, et ils marchent même quand on ne les voit pas.
     */
    private static final long MOTS_MS = 8000;
    private final Runnable effacerMots = () -> mots(false);
    private void montrerMots() {
        if (!BuildConfig.ESSAI) return;
        ui.removeCallbacks(effacerMots);
        mots(true);
        if (Avatar.decor(this) != DecorModele.ANCIEN && !Avatar.fixe(this)) ui.postDelayed(effacerMots, MOTS_MS);
    }
    private void mots(boolean oui) {
        Avatar.mots(oui);
        for (android.view.View v : new android.view.View[]{boutonNormal, boutonReglages}) if (v != null) v.animate().alpha(oui ? 1f : 0.01f).setDuration(oui ? 150 : 900).start();      // jamais tout à fait 0 : TalkBack les trouve encore
    }

    /** Petit bouton en haut à droite : rester appuyé 3 secondes = écran Samsung normal (pour les voyants). Appli de test : un simple toucher suffit. */
    private android.view.View boutonEcranNormal() {
        android.widget.TextView b = new android.widget.TextView(this);
        b.setText(BuildConfig.ESSAI ? "✕  Écran normal" : "Écran normal");
        final int gris = BuildConfig.ESSAI ? 0xFFC4C9CC : 0xFF888888;       // sur le ciel et l'or du décor : plus clair, avec une ombre
        if (BuildConfig.ESSAI) b.setShadowLayer(9f, 0, 0, 0xFF000000);
        b.setTextColor(gris);
        b.setTextSize(13);
        int pad = (int) (getResources().getDisplayMetrics().density * 14);
        b.setPadding(pad, pad * 3, pad, pad);
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT, android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.TOP | android.view.Gravity.END);
        b.setLayoutParams(lp);
        final Runnable ouvrir = this::ouvrirEcranNormal;
        final boolean[] lu = {true};                   // le mot était effacé : le premier toucher le montre seulement, il n'enlève pas la page
        b.setOnTouchListener((v, e) -> {
            int a = e.getActionMasked();
            if (a == android.view.MotionEvent.ACTION_DOWN) { lu[0] = b.getAlpha() > 0.4f; montrerMots(); b.setTextColor(0xFFFFFFFF); if (!BuildConfig.ESSAI) ui.postDelayed(ouvrir, 3000); }
            if (BuildConfig.ESSAI && a == android.view.MotionEvent.ACTION_UP && lu[0] && e.getX() >= 0 && e.getY() >= 0 && e.getX() <= v.getWidth() && e.getY() <= v.getHeight()) {
                AppuiWhatsApp.vibrer(this);
                Journal.note(this, "page enlevée : écran normal");
                if (AppuiWhatsApp.instance != null) AppuiWhatsApp.instance.pageEnlevee();
                ouvrir.run();
            }
            if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL) {
                b.setTextColor(gris); ui.removeCallbacks(ouvrir);
            }
            return true;   // ancienne appli : un toucher court ici ne fait rien du tout
        });
        return b;
    }

    private long reglagesA = 0;
    /** Le menu du fils, demandé à la voix ou avec le bouton. Une seule fois, même si Google et le téléphone le comprennent tous les deux. */
    private void ouvrirReglages() {
        long now = SystemClock.uptimeMillis();
        if (now - reglagesA < 3000) return;
        reglagesA = now;
        Journal.note(this, "menu administrateur");
        if (conv != null) conv.arreter("action");
        ui.postDelayed(this::adminTV, 500);
    }

    /** En haut à gauche, pour le fils : gardé appuyé 3 secondes, il ouvre le menu sans parler. Un toucher court ne fait rien, pour que sa mère ne l'ouvre pas. */
    private android.view.View boutonReglages() {
        final android.widget.TextView b = new android.widget.TextView(this);
        b.setText("⚙  Réglages");
        b.setContentDescription("Réglages. Garder appuyé trois secondes.");
        b.setShadowLayer(9f, 0, 0, 0xFF000000);
        b.setTextColor(0xFFC4C9CC);
        b.setTextSize(13);
        int pad = (int) (getResources().getDisplayMetrics().density * 14);
        b.setPadding(pad, pad * 3, pad, pad);
        b.setLayoutParams(new android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.WRAP_CONTENT, android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.TOP | android.view.Gravity.START));
        final Runnable ouvrir = () -> { AppuiWhatsApp.vibrer(this); ouvrirReglages(); };
        b.setOnTouchListener((v, e) -> {
            int a = e.getActionMasked();
            if (a == android.view.MotionEvent.ACTION_DOWN) { montrerMots(); b.setTextColor(0xFFFFFFFF); ui.postDelayed(ouvrir, 3000); }
            if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL) { b.setTextColor(0xFFC4C9CC); ui.removeCallbacks(ouvrir); }
            return true;
        });
        return b;
    }

    void ouvrirEcranNormal() {
        pauseCoran();
        Intent h = new Intent(Intent.ACTION_MAIN);
        h.addCategory(Intent.CATEGORY_HOME);
        for (android.content.pm.ResolveInfo r : getPackageManager().queryIntentActivities(h, 0)) {
            if (r.activityInfo == null || getPackageName().equals(r.activityInfo.packageName)) continue;
            if (BuildConfig.ESSAI && (r.activityInfo.packageName.startsWith("fr.maman.vocal") || r.activityInfo.packageName.equals("com.android.settings"))) continue;      // le vrai écran du téléphone, pas l'ancienne appli
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_HOME);
            i.setClassName(r.activityInfo.packageName, r.activityInfo.name);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { startActivity(i); return; } catch (Exception ignored) { }
        }
        // pas d'autre écran d'accueil trouvé : on ouvre le choix dans les réglages
        try { startActivity(new Intent(android.provider.Settings.ACTION_HOME_SETTINGS)); } catch (Exception ignored) { }
    }

    /** Quand l'écran s'allume (double tapotement), la tête jaune dit « Oui ? » toute seule. */
    private android.content.BroadcastReceiver allumage;

    private void ecouterAllumage() {
        allumage = new android.content.BroadcastReceiver() {
            @Override public void onReceive(android.content.Context c, Intent i) {
                ui.removeCallbacks(ouiAuReveil);
                ui.postDelayed(ouiAuReveil, 900);
            }
        };
        android.content.IntentFilter f = new android.content.IntentFilter(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_USER_PRESENT);
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(allumage, f, android.content.Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(allumage, f);
        } catch (Exception ignored) { }
    }

    private final Runnable ouiAuReveil = this::ouiAuReveilMaintenant;
    private void ouiAuReveilMaintenant() {
        if (BuildConfig.ESSAI) return;                                   // l'écran s'allume tout seul quand on prend le téléphone : elle attend un vrai appui
        if (RappelService.actif()) return;                               // un rappel sonne : le micro attend
        if (!visible || ecoute) return;                                  // seulement si la tête jaune est devant
        if (BuildConfig.ESSAI && conv != null && conv.actif()) return;   // on parle déjà avec Nour : pas de deuxième écoute
        if (CoranLecteur.existe() && CoranLecteur.enLecture()) return;   // le Coran joue : on ne coupe pas
        android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (km != null && km.isKeyguardLocked()) return;                // écran encore verrouillé
        AppuiWhatsApp sv = AppuiWhatsApp.instance;
        if (sv != null && (sv.enAppel() || sv.sonne())) return;
        ecouterMaintenant();
    }

    @Override
    protected void onDestroy() {
        try { if (allumage != null) unregisterReceiver(allumage); } catch (Exception ignored) { }
        if (rec != null) rec.destroy();
        if (conv != null && conv.actif()) conv.arreter("action");      // jamais une discussion oubliée derrière
        if (tts != null) tts.shutdown();
        if (ecran == this) { ecran = null; devant = false; }
        super.onDestroy();
    }

    private void accueil() {
        if (RappelService.actif()) return;
        if (BuildConfig.ESSAI && cleIA().isEmpty()) {
            ui.postDelayed(this::demanderCleIA, 600);
            dire("Bonjour. Pour parler avec moi, collez la clé Gemini dans la fenêtre.", null);
            return;
        }
        if (!aPermission(Manifest.permission.RECORD_AUDIO)) {
            dire("Bonjour. Il faut autoriser le micro.", null);
        } else {
            dire(BuildConfig.ESSAI ? "Bonjour. Gardez le doigt sur l'écran pour parler." : "Bonjour. Touchez l'écran pour parler.", null);
        }
    }

    // ---------------------------------------------------------------- permissions

    private boolean aPermission(String p) {
        return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    private final Runnable controle = () -> { prevenirAutorisations(0); Sauvegarde.chaqueJour(this); };

    private void demanderPermissions() {
        List<String> manque = new ArrayList<>();
        for (String p : new String[]{Manifest.permission.RECORD_AUDIO,
                Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.READ_PHONE_STATE}) {
            if (!aPermission(p)) manque.add(p);
        }
        if (BuildConfig.ESSAI && android.os.Build.VERSION.SDK_INT >= 33 && !aPermission("android.permission.POST_NOTIFICATIONS"))
            manque.add("android.permission.POST_NOTIFICATIONS");      // pour les rappels
        if (BuildConfig.ESSAI) {                                      // messages et appels manqués : demandé deux fois au plus, puis dans le menu de réglage
            int fois = getSharedPreferences("messages", MODE_PRIVATE).getInt("demande", 0);
            if (fois < 2) {
                boolean il = false;
                for (String p : PERMISSIONS_MESSAGES) if (!aPermission(p)) { manque.add(p); il = true; }
                if (il) getSharedPreferences("messages", MODE_PRIVATE).edit().putInt("demande", fois + 1).apply();
            }
        }
        if (!manque.isEmpty()) requestPermissions(manque.toArray(new String[0]), 1);
    }
    private static final String[] PERMISSIONS_MESSAGES = {Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS, Manifest.permission.READ_CALL_LOG};

    /** Menu de réglage : ce qu'il manque pour les messages et les appels manqués. */
    private void adminMessages() {
        List<String> manque = new ArrayList<>();
        for (String p : PERMISSIONS_MESSAGES) if (!aPermission(p)) manque.add(p);
        try {
            if (!manque.isEmpty()) {
                android.content.SharedPreferences sp = getSharedPreferences("messages", MODE_PRIVATE);
                int fois = sp.getInt("demande", 0);
                sp.edit().putInt("demande", fois + 1).apply();
                if (fois < 3) requestPermissions(manque.toArray(new String[0]), 1);
                else startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
            } else if (!Notifs.permis(this)) startActivity(new Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            else face.messageFils("Messages et appels manqués : tout est autorisé ✓");
        } catch (Exception ignored) { }
    }

    // ------------------------------------------------------------------ appli de test : messages (vocal WhatsApp, SMS, lecture)
    /** La voix du téléphone, directement : rien ne passe par Google. */
    private void voixTelephone(String texte, boolean suite, Runnable ensuite) {
        final String id = "u" + (++compteur);
        if (ensuite != null) apresParole.put(id, ensuite);
        if (!suite) arreterVoix();
        if (!ttsPret) { ui.postDelayed(() -> finParole(id), 300); return; }
        String t = texte;
        try {
            boolean ar = Messages.arabe(t);
            if (ar && tts.isLanguageAvailable(new Locale("ar")) < TextToSpeech.LANG_AVAILABLE) { t = "Ce message est écrit en arabe, et la voix de ce téléphone ne sait pas le lire."; ar = false; }
            tts.setLanguage(ar ? new Locale("ar") : Locale.FRANCE);
            voixDansLeTelephone();
        } catch (Exception ignored) { }
        if (tts.speak(t, suite ? TextToSpeech.QUEUE_ADD : TextToSpeech.QUEUE_FLUSH, new Bundle(), id) != TextToSpeech.SUCCESS) ui.postDelayed(() -> finParole(id), 300);
    }
    /** Certaines voix passent par internet : pour un message privé, on prend une voix gardée dans le téléphone. */
    private void voixDansLeTelephone() {
        android.speech.tts.Voice v = tts.getVoice();
        if (v == null || !v.isNetworkConnectionRequired()) return;
        for (android.speech.tts.Voice x : tts.getVoices()) if (!x.isNetworkConnectionRequired() && x.getLocale().getLanguage().equals(v.getLocale().getLanguage())
                && !x.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) { tts.setVoice(x); return; }
    }

    private String nomDuNumero(String tel) {
        String n = tel.replaceAll("[^0-9]", "");
        if (n.length() < 9) return null;                             // un numéro court (banque, livraison)
        String fin = n.substring(n.length() - 9);
        for (Contact c : contacts) if (c.fins.contains(fin)) return c.nom;
        return null;
    }

    private boolean lecture = false;                                 // la voix du téléphone lit des messages
    private void lireMessages(List<Messages.Msg> tous) {
        final List<Messages.Msg> l = tous.size() > Messages.AU_PLUS ? tous.subList(0, Messages.AU_PLUS) : tous;
        final int reste = tous.size() - l.size();
        lecture = true;
        retenirEcran(true);
        final java.util.LinkedHashSet<String> qui = new java.util.LinkedHashSet<>();
        voixTelephone(tous.size() == 1 ? "Vous avez un message." : "Vous avez " + tous.size() + " messages.", false, null);
        for (final Messages.Msg m : l) {
            qui.add(m.de + (m.wa ? " (WhatsApp)" : " (SMS)"));
            voixTelephone(Messages.annonce(m, java.time.ZoneId.systemDefault(), System.currentTimeMillis()), true, null);
            voixTelephone(Messages.aDire(m), true, () -> Messages.lu(this, m));
        }
        voixTelephone(reste > 0 ? "Il reste " + reste + (reste == 1 ? " autre message." : " autres messages.") : "C'est tout.", true, () -> {
            if (!lecture) return;
            finLecture();
            if (conv == null && visible && voixSofia()) demarrerConversation("L'application vient de lire à Hajja ses messages reçus de : " + String.join(", ", qui)
                    + (reste > 0 ? " ; il en reste " + reste + " à lire (outil lire_messages)" : "") + ". Tu ne connais pas leur contenu. " + Conversation.SEULE + Conversation.APRES_ARRET);
        });
    }
    private void finLecture() { lecture = false; retenirEcran(false); }
    private boolean arreterLecture() {
        if (!lecture) return false;
        finLecture();
        apresParole.clear();
        arreterVoix();
        Sons.fin(this);
        return true;
    }

    /** Le double son « ça n'a pas marché », puis pourquoi. */
    private void refuser(final String pourquoi) {
        AppuiWhatsApp.vibrer(this);
        ui.postDelayed(() -> { if (conv == null) voixTelephone(pourquoi, false, null); }, 600);
    }

    private Vocal vocal = null;
    private Contact vocalPour = null;
    private boolean vocalAttend = false;                             // la phrase « parlez après le bip » est en train d'être dite
    private void dicterVocal(final Contact c) {
        vocalPour = c;
        vocalAttend = true;
        retenirEcran(true);
        voixTelephone("Message vocal pour " + c.nom + ". Touchez l'écran quand vous avez fini. Parlez maintenant.", false, () -> commencerVocal(c));
    }
    private void commencerVocal(final Contact c) {
        if (!vocalAttend || vocalPour != c) return;
        vocalAttend = false;
        Sons.senti(this);
        ui.postDelayed(() -> {
            if (vocalPour != c || vocal != null) return;
            Vocal v = new Vocal(this);
            if (!v.demarrer(this, () -> ui.post(this::finirVocal))) { vocalPour = null; retenirEcran(false); refuser("Le micro ne marche pas. Réessayez."); return; }
            vocal = v;
            face.setEtat(FaceView.ECOUTE);
        }, 250);                                                     // la fin de la phrase, et son écho aussi : il n'est pas dans le message
    }
    /** Elle a touché l'écran (ou trois minutes sont passées) : le message part. */
    private void finirVocal() {
        final Vocal v = vocal;
        final Contact c = vocalPour;
        if (v == null || c == null) return;
        vocal = null;
        vocalPour = null;
        retenirEcran(false);
        face.setEtat(FaceView.REPOS);
        AppuiWhatsApp.vibrer(this);
        if (!v.arreter()) { refuser("Le message était trop court, je ne l'ai pas envoyé."); return; }
        final Uri u = VocalProvider.uri(this, v.fichier);
        final Intent i = new Intent(Intent.ACTION_SEND);
        i.setType(VocalProvider.type(v.fichier.getName()));
        i.setPackage("com.whatsapp");
        i.putExtra(Intent.EXTRA_STREAM, u);
        i.putExtra("jid", numeroWhatsApp(c) + "@s.whatsapp.net");     // directement dans la discussion de cette personne
        i.setClipData(android.content.ClipData.newRawUri("", u));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        final Intent sansNumero = new Intent(i);
        sansNumero.removeExtra("jid");
        unique(sansNumero);
        VocalProvider.pris = false;
        if (!cleIA().isEmpty()) SofiaDit.preparer(this, cleIA(), AppuiWhatsApp.messageEnvoye(c.nom));      // elle ne dit rien avant que WhatsApp l'ait vraiment pris
        AppuiWhatsApp.derriere("vocal", "com.whatsapp", () -> {
            try { startActivity(unique(i)); AppuiWhatsApp.envoyerVocal(c.nom, sansNumero); }
            catch (Exception e) { AppuiWhatsApp.pasOuvert(); refuser("Le message vocal n'est pas parti."); }
        });
    }
    private boolean annulerVocal() {
        if (vocalPour == null) return false;
        if (vocal != null) vocal.jeter();
        vocal = null;
        vocalPour = null;
        vocalAttend = false;
        retenirEcran(false);
        arreterVoix();
        return true;
    }

    private Contact smsPour = null;
    private String smsTexte = "";
    private long smsA = 0;
    private int smsNumero = 0;
    /** Envoie vraiment le SMS, et attend la réponse du réseau avant de dire que c'est parti. */
    @android.annotation.SuppressLint({"MissingPermission", "UnspecifiedRegisterReceiverFlag"})
    private void envoyerSms(final Contact c, String texte, final java.util.function.Consumer<String> rep) {
        final String action = getPackageName() + ".SMS_" + (++smsNumero);
        final boolean[] fini = {false};
        final int[] recus = {0};
        final android.telephony.SmsManager sm = android.os.Build.VERSION.SDK_INT >= 31 ? getSystemService(android.telephony.SmsManager.class) : android.telephony.SmsManager.getDefault();
        final ArrayList<String> morceaux = sm.divideMessage(texte);
        final android.content.BroadcastReceiver r = new android.content.BroadcastReceiver() {
            @Override public void onReceive(android.content.Context x, Intent i) {
                boolean ok = getResultCode() == RESULT_OK;
                if (fini[0] || ok && ++recus[0] < morceaux.size()) return;
                fini[0] = true;
                Journal.note(MainActivity.this, ok ? "SMS envoyé" : "SMS refusé par le réseau (" + getResultCode() + ")");
                try { unregisterReceiver(this); } catch (Exception ignored) { }
                rep.accept(ok ? "Le SMS est envoyé à " + c.nom + "." : "Le SMS n'est PAS parti : le réseau l'a refusé.");
            }
        };
        android.content.IntentFilter f = new android.content.IntentFilter(action);
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(r, f, RECEIVER_NOT_EXPORTED); else registerReceiver(r, f);
        ArrayList<android.app.PendingIntent> pi = new ArrayList<>();
        for (int k = 0; k < morceaux.size(); k++)
            pi.add(android.app.PendingIntent.getBroadcast(this, smsNumero * 100 + k, new Intent(action).setPackage(getPackageName()), android.app.PendingIntent.FLAG_IMMUTABLE | android.app.PendingIntent.FLAG_ONE_SHOT));
        ui.postDelayed(() -> {
            if (fini[0]) return;
            fini[0] = true;
            try { unregisterReceiver(r); } catch (Exception ignored) { }
            rep.accept("Le téléphone n'a pas encore confirmé que le SMS est parti. Dis à Hajja que tu n'es pas sûre, et ne le renvoie pas.");
        }, 20_000);
        try { sm.sendMultipartTextMessage(c.tel, null, morceaux, pi, null); }
        catch (Exception e) {
            if (fini[0]) return;
            fini[0] = true;
            try { unregisterReceiver(r); } catch (Exception ignored) { }
            rep.accept("Le SMS n'est PAS parti.");
        }
    }
    static final String DEMANDER_FILS = "Il manque une autorisation sur le téléphone. Dis-le simplement à Hajja : son fils peut la donner dans le menu de réglage.";

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        chargerEnArriereFond();
    }

    // ---------------------------------------------------------------- parole (TTS)

    /** Dit une phrase, puis lance « ensuite » quand elle a fini de parler. */
    private long panneGeminiJusqua = 0;

    /** Appli de test : une seule voix. Quand Gemini marche, l'ancienne voix du téléphone se tait (le texte reste affiché). */
    private boolean voixSofia() {
        return BuildConfig.ESSAI && !cleIA().isEmpty() && Chaines.internet(this)
                && SystemClock.uptimeMillis() > panneGeminiJusqua;
    }

    private void dire(String texte, Runnable ensuite) {
        if (SystemClock.uptimeMillis() < silenceJusqua || voixSofia()) {        // Gemini a déjà annoncé l'action : l'ancienne voix se tait
            face.setEntendu("(" + texte + ")");
            if (ensuite != null) ui.post(ensuite);
            return;
        }
        String id = "u" + (++compteur);
        if (ensuite != null) apresParole.put(id, ensuite);
        arreterVoix();
        if (BuildConfig.ESSAI && Darja.active && !SofiaDit.dits(texte).equals(texte)) {
            if (SofiaDit.gardee(this, texte)) {
                SofiaDit.arreter();
                SofiaDit.dire(this, texte, 1000, () -> conv == null);
                ui.postDelayed(() -> finParole(id), SofiaDit.dureeMs(this, texte) + 150);
                return;
            }
            if (!cleIA().isEmpty()) SofiaDit.preparer(this, cleIA(), texte);
        }
        java.util.List<Object> etapes = voixEnregistree(texte);
        if (etapes != null) { jouerEtapes(etapes, id, generationVoix); return; }
        if (!ttsPret) {
            if (ensuite != null) ui.postDelayed(() -> finParole(id), 300);
            return;
        }
        Bundle params = new Bundle();
        try { tts.setLanguage(Locale.FRANCE); } catch (Exception ignored) { }
        tts.speak(texte, TextToSpeech.QUEUE_FLUSH, params, id);
    }

    // ---------------------------------------------------------------- voix enregistrée (Ghalia : arabe puis français)

    private android.media.MediaPlayer voixMp;
    private int generationVoix = 0;

    /** Coupe ce qui est en train d'être dit (enregistrement ou voix du téléphone). */
    private void arreterVoix() {
        generationVoix++;
        if (voixMp != null) { try { voixMp.release(); } catch (Exception ignored) { } voixMp = null; }
        try { if (tts != null) tts.stop(); } catch (Exception ignored) { }
    }

    private boolean enArabe() { return !"fr".equals(getSharedPreferences("voix", MODE_PRIVATE).getString("langue", "ar")); }

    /** Ajoute la phrase n dans la langue choisie (arabe OU français). */
    private void ph(java.util.List<Object> l, int n) { l.add(enArabe() ? ar(n) : fr(n)); }

    private int ar(int n) { return getResources().getIdentifier(String.format(Locale.ROOT, "voix_ar_%02d", n), "raw", getPackageName()); }
    private int fr(int n) { return getResources().getIdentifier(String.format(Locale.ROOT, "voix_fr_%02d", n), "raw", getPackageName()); }

    /** Phrase connue → étapes à jouer (enregistrement arabe, enregistrement français, et parfois un nom dit par le téléphone). */
    private java.util.List<Object> voixEnregistree(String t) {
        java.util.List<Object> l = new ArrayList<>();
        java.util.regex.Matcher m;
        if (t.startsWith("Bonjour. Touchez l'écran")) { ph(l, 1); return l; }
        // 2, 3, 4, 5, 12 et 14 : enlevés avec les phrases inutiles (30 décembre 2026), ces enregistrements disaient encore les phrases longues
        if ((m = java.util.regex.Pattern.compile("^J'appelle (.+) sur WhatsApp\\.$").matcher(t)).find()) {
            String nom = m.group(1);
            ph(l, 7); l.add("@" + nom); return l;
        }
        if ((m = java.util.regex.Pattern.compile("^J'appelle (.+)\\.$").matcher(t)).find()) {
            String nom = m.group(1);
            ph(l, 6); l.add("@" + nom); return l;
        }
        if (t.equals("J'ouvre TikTok.")) { ph(l, 8); return l; }
        if (t.equals("J'ouvre YouTube.")) { ph(l, 9); return l; }
        if ((m = java.util.regex.Pattern.compile("^Je cherche (.+) sur (.+)\\.$").matcher(t)).find()) {
            ph(l, 10); l.add("@" + m.group(1)); return l;
        }
        if (t.startsWith("Sourate ")) { ph(l, 11); l.add("@" + t); return l; }
        if (t.startsWith("Je ne trouve pas")) { ph(l, 13); return l; }
        if (t.equals("L'appel n'a pas marché.") || t.startsWith("WhatsApp n'a pas pu lancer l'appel")) { ph(l, 15); return l; }
        return null;
    }

    /** Joue les étapes l'une après l'autre ; à la fin, la suite prévue (« ensuite ») est lancée. */
    private void jouerEtapes(java.util.List<Object> etapes, String id, int gen) {
        if (gen != generationVoix) return;                      // une autre phrase a pris la place
        if (etapes.isEmpty()) { ui.post(() -> finParole(id)); return; }
        Object e = etapes.remove(0);
        Runnable suite = () -> jouerEtapes(etapes, id, gen);
        face.setEtat(FaceView.PARLE);
        if (e instanceof Integer && (Integer) e != 0) {
            try {
                android.media.MediaPlayer mp = android.media.MediaPlayer.create(this, (Integer) e);
                if (mp == null) { ui.post(suite); return; }
                voixMp = mp;
                mp.setOnCompletionListener(x -> { x.release(); if (voixMp == x) voixMp = null; ui.postDelayed(suite, 150); });
                mp.start();
            } catch (Exception ex) { ui.post(suite); }
        } else if (e instanceof String && ttsPret) {
            String sous = "s" + (++compteur);
            apresParole.put(sous, suite);
            tts.speak(((String) e).substring(1), TextToSpeech.QUEUE_FLUSH, new Bundle(), sous);
        } else {
            ui.post(suite);
        }
    }

    private void finParole(String id) {
        if (!ecoute) face.setEtat(FaceView.REPOS);
        Runnable r = apresParole.remove(id);
        if (r != null) r.run();
    }

    // ---------------------------------------------------------------- écoute (reconnaissance vocale)

    // ---------------------------------------------------------------- radio / télé (Chaines)

    private boolean modeChaines = false;
    private boolean teleSOuvre = false;     // la télé vient d'être demandée : elle dira « c'est bon » une fois. Quand on zappe : seulement le nom
    private boolean ecouteChaine = false;   // elle a touché l'écran pendant la télé : on attend une commande télé
    private android.widget.FrameLayout cadreRacine;
    private android.webkit.WebView yt;
    private int sensChaine = 1, chainesSautees = 0;
    private String dzPkgCache = null;
    private int jetonChaine = 0, pannesDeSuite = 0;
    private static final long DZ_PUB_MS = 3600_000L;
    /** Pourquoi la télé ne peut pas marcher maintenant : la vraie raison, en mots simples. */
    private String raisonTele() {
        String fils = " Demandez à votre fils.";
        if (!Chaines.dzActivee(this)) return "La télé algérienne est désactivée dans les réglages." + fils;
        if (dzPkg() == null) return "L'application de télé n'est pas installée sur ce téléphone." + fils;
        if (AppuiWhatsApp.instance == null) return "La télé ne peut pas marcher, il manque l'autorisation d'accessibilité." + fils;
        if (android.os.SystemClock.elapsedRealtime() < dzBloqueJusqua) return "L'application de télé demande de regarder une publicité. Réessayez dans quelques minutes.";
        return "La télé ne marche pas pour le moment. Réessayez dans quelques minutes.";
    }
    /** Elle demande la télé : une ancienne pub ou une ancienne panne ne l'en prive plus pendant une heure. */
    private void redonnerTele(int voulue) {
        long reste = dzBloqueJusqua - android.os.SystemClock.elapsedRealtime();
        if (reste > 0 && reste < DZ_PUB_MS - 2 * 60_000L) dzBloqueJusqua = 0;
        majDz();
        if (voulue >= 0 && !Chaines.permise(this, voulue)) Chaines.redonner(this, voulue);
        if (Chaines.nbPermises(this) == 0) Chaines.toutRemettre(this);
    }
    private long dzBloqueJusqua = 0;      // DZ TV demande une pub : ses chaînes sont sautées jusque-là

    /** Vérifie, un peu après le lancement, qu'il y a bien du son. Sinon la chaîne est enlevée. */
    private void verifierSon(final int k, long apres) { verifierSon(k, apres, 0); }

    private void verifierSon(final int k, long apres, final int essai) {
        final int jeton = jetonChaine;
        ui.postDelayed(() -> {
            if (!modeChaines || jeton != jetonChaine) return;
            if (ecoute || ecouteChaine) { verifierSon(k, 5000, essai); return; }   // en pause pendant qu'elle parle
            boolean son = false;
            try { son = ((android.media.AudioManager) getSystemService(AUDIO_SERVICE)).isMusicActive(); } catch (Exception ignored) { }
            AppuiWhatsApp tele = AppuiWhatsApp.instance;
            if (son) { pannesDeSuite = 0; if (tele != null) tele.teleMarche(true); face.setEntendu("✓ " + Chaines.LISTE[k].nom); return; }
            if ((Chaines.LISTE[k].type == 'T' || Chaines.LISTE[k].type == 'W' || Chaines.parDz(this, k)) && essai == 0) { verifierSon(k, 10000, 1); return; }   // une page met du temps à démarrer
            AppuiWhatsApp sv = AppuiWhatsApp.instance;
            if (Chaines.parDz(this, k) && sv != null) {
                if (sv.dzNonVientDEtreClique()) {          // « NON » n'a pas suffi : la prochaine fois « OUI »
                    AppuiWhatsApp.dzMettreOui(this);
                    face.setEntendu("DZ TV : NON ne suffit pas → OUI la prochaine fois");
                    memeChaine = true;
                    annoncerEtJouer(k);
                    return;
                }
                if (sv.dzOccupe() && essai < 3) { verifierSon(k, 15000, essai + 1); return; }  // fenêtre ou pub : on attend
            }
            if (BuildConfig.ESSAI && Chaines.parDz(this, k) && sv != null && sv.essayerTeleCouchee()) { memeChaine = true; annoncerEtJouer(k); return; }      // elle a peut-être besoin de coucher l'écran : un deuxième essai
            chainePanne(k, "pas de son");
        }, apres);
    }

    /** Cette chaîne ne marche pas : on l'enlève du paquet et on passe à la suivante, sans rien dire. */
    private void chainePanne(int k, String raison) {
        if (!modeChaines) return;
        jetonChaine++;
        if (!Chaines.internet(this)) { sansInternet(); return; }   // pas la faute de la chaîne : on ne l'enlève pas
        Chaines.mettreEnPanne(this, k, raison);
        face.setEntendu("✗ " + Chaines.LISTE[k].nom + " indisponible : " + raison);
        final String nom = Chaines.LISTE[k].nom;
        if (++pannesDeSuite >= 3 || Chaines.nbPermises(this) == 0) {   // trop de pannes : on s'arrête, pas de boucle sans fin
            pannesDeSuite = 0;
            if (BuildConfig.ESSAI) { telePasPrete("la chaîne " + nom + " n'a pas de son", null); return; }
            arreterChaines();
            dire(nom + " n'est pas disponible. La télé ne marche pas pour le moment.", null);
            return;
        }
        dire(nom + " n'est pas disponible pour le moment. Je mets la suivante.", () -> { if (modeChaines) annoncerEtJouer(k + sensChaine); });
    }

    /** Une chaîne jouée par Nour : dès que le direct est vraiment là, il reste muet le temps de « Voilà… », puis on l'entend. */
    private void annoncerTele(final int k, final int jeton, final long limite, final int deSuite) {
        if (!modeChaines || jeton != jetonChaine || !teleSOuvre || SystemClock.uptimeMillis() > limite) return;
        final AppuiWhatsApp sv = AppuiWhatsApp.instance;
        final boolean flux = Chaines.LISTE[k].type == 'A';
        final int n = conv == null && (flux ? Chaines.enLecture() : sv != null && sv.sonActif()) ? deSuite + 1 : 0;
        if (n < (flux ? 1 : 3)) { ui.postDelayed(() -> annoncerTele(k, jeton, limite, n), 60); return; }
        couperTele(true);
        if (SofiaDit.resteMs() > 0) { ui.postDelayed(() -> annoncerTele(k, jeton, limite, n), 60); return; }      // elle finit « Oui, je mets… »
        teleSOuvre = false;
        ui.postDelayed(() -> couperTele(false), direTout(voilaTele(k), false) + 60);
    }
    private void couperTele(boolean oui) {
        Chaines.couper(oui);
        if (yt != null) yt.evaluateJavascript("document.querySelectorAll('video').forEach(function(v){v.volume=" + (oui ? 0 : 1) + "})", null);
    }

    /** DZ TV vient d'ouvrir la chaîne : elle le dit avant le son du direct. S'il est déjà là, elle se tait. */
    private void annoncerDz(int k) {
        if (!BuildConfig.ESSAI || !modeChaines || !teleSOuvre) return;
        if (SofiaDit.resteMs() > 0) { ui.postDelayed(() -> annoncerDz(k), SofiaDit.resteMs() + 20); return; }
        teleSOuvre = false;
        AppuiWhatsApp sv = AppuiWhatsApp.instance;
        if (conv != null) return;
        if (sv != null && sv.sonActif() && SofiaDit.autresSons(this) > 0) { Journal.note(this, "télé : le direct est déjà là, aucune phrase"); return; }
        direTout(voilaTele(k), true);
    }

    /** Pendant l'attente : on prépare la phrase. Elle ne dit rien ; une petite vibration de temps en temps montre que ça vient. */
    private void patienterDz(final int k, final int jeton) {
        if (!BuildConfig.ESSAI || !teleSOuvre) return;
        SofiaDit.preparer(this, cleIA(), voilaTele(k));
        vibrerEnAttendant(k, jeton);
    }
    private void vibrerEnAttendant(final int k, final int jeton) {
        ui.postDelayed(() -> {
            if (!modeChaines || jeton != jetonChaine || !teleSOuvre || conv != null) return;
            Sons.senti(this);
            vibrerEnAttendant(k, jeton);
        }, 3000);
    }

    /** La télé n'a pas marché : on ferme DZ TV et Sofia l'explique elle-même (jamais un silence). */
    private void telePasPrete(String raison, String pourLeFils) {
        pannesDeSuite = 0;
        arreterChaines();
        AppuiWhatsApp.vibrer(this);
        if (pourLeFils != null) face.messageFils(pourLeFils, 15000);
        sofiaRevient("La télévision n'a pas marché (" + raison + "). Dis-le-lui en une phrase simple et polie, sans détail technique, sans dire « Hajja », "
                + "et propose-lui autre chose, par exemple du Coran, ou de réessayer plus tard.");
    }

    /** Quand notre appli est revenue devant, Sofia reprend la discussion. */
    private void sofiaRevient(String debut) { sofiaRevient(debut, 0); }
    private void sofiaRevient(String debut, int essai) {
        ui.postDelayed(() -> {
            if (modeChaines || conv != null || RappelService.actif()) return;
            if (!visible) { if (essai < 8) sofiaRevient(debut, essai + 1); return; }
            if (!cleIA().isEmpty() && Chaines.internet(this)) demarrerConversation(debut);
        }, essai == 0 ? 1800 : 1000);
    }

    /** Met à jour ce qu'on sait de DZ TV : installée, accès actif, activée par le fils, pas de publicité demandée. */
    private void majDz() {
        Chaines.dz = BuildConfig.ESSAI && Chaines.dzActivee(this) && AppuiWhatsApp.instance != null && dzPkg() != null
                && android.os.SystemClock.elapsedRealtime() >= dzBloqueJusqua;
    }

    /** L'appli DZ TV installée (trouvée par son nom). */
    private String dzPkg() {
        if (dzPkgCache != null) return dzPkgCache;
        try {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            for (android.content.pm.ResolveInfo r : getPackageManager().queryIntentActivities(i, 0)) {
                String nom = norm(String.valueOf(r.loadLabel(getPackageManager()))).trim();
                if (nom.equals("dz tv") || nom.equals("dztv")) { dzPkgCache = r.activityInfo.packageName; break; }
            }
        } catch (Exception ignored) { }
        return dzPkgCache;
    }

    /** Direct YouTube officiel, lecteur caché : seulement le son. */
    private String sansPubJs = null;

    /** Hôtes et adresses de pub bloqués (comme Brave). */
    private static boolean estPub(android.net.Uri u) {
        String h = u.getHost() == null ? "" : u.getHost();
        String p = u.getPath() == null ? "" : u.getPath();
        return h.contains("doubleclick.net") || h.contains("googlesyndication") || h.contains("googleadservices")
                || h.contains("google-analytics") || h.startsWith("ad.") || p.startsWith("/pagead/")
                || p.startsWith("/api/stats/ads") || p.contains("/get_midroll") || p.startsWith("/ptracking");
    }

    /** Direct YouTube officiel joué DANS notre appli (lecteur caché), sans pub, son seulement. */
    private void jouerYoutube(String adresse) {
        try {
            if (yt == null) {
                yt = new android.webkit.WebView(this);
                android.webkit.WebSettings ws = yt.getSettings();
                ws.setJavaScriptEnabled(true);
                ws.setDomStorageEnabled(true);
                ws.setMediaPlaybackRequiresUserGesture(false);
                ws.setUserAgentString(ws.getUserAgentString().replace("; wv", ""));
                android.webkit.CookieManager cm = android.webkit.CookieManager.getInstance();
                cm.setAcceptCookie(true);
                cm.setCookie("https://www.youtube.com", "SOCS=CAI; domain=.youtube.com; path=/");   // cookies refusés : pas de page « Avant de continuer »
                cm.setCookie("https://m.youtube.com", "SOCS=CAI; domain=.youtube.com; path=/");
                try (java.io.InputStream in = getAssets().open("page.js")) {
                    java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
                    byte[] b = new byte[4096]; int n;
                    while ((n = in.read(b)) > 0) o.write(b, 0, n);
                    sansPubJs = o.toString("UTF-8");
                }
                if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT)) {
                    java.util.Set<String> regles = new java.util.HashSet<>();
                    regles.add("*");
                    androidx.webkit.WebViewCompat.addDocumentStartJavaScript(yt, sansPubJs, regles);
                }
                yt.setWebViewClient(new android.webkit.WebViewClient() {
                    @Override public android.webkit.WebResourceResponse shouldInterceptRequest(android.webkit.WebView v, android.webkit.WebResourceRequest r) {
                        String h = r.getUrl().getHost() == null ? "" : r.getUrl().getHost();
                        if (h.contains("youtube") && estPub(r.getUrl())) return new android.webkit.WebResourceResponse("text/plain", "utf-8", new java.io.ByteArrayInputStream(new byte[0]));
                        return null;
                    }
                    @Override public void onPageFinished(android.webkit.WebView v, String url) {
                        if (sansPubJs != null) v.evaluateJavascript(sansPubJs, null);   // au cas où le script du début n'a pas pu se mettre
                    }
                });
                // Derrière la dame : la page officielle est « à l'écran » (sinon le lecteur ne joue pas), mais on ne voit que la dame
                cadreRacine.addView(yt, 0, new android.widget.FrameLayout.LayoutParams(
                        android.widget.FrameLayout.LayoutParams.MATCH_PARENT, android.widget.FrameLayout.LayoutParams.MATCH_PARENT));
                ytEspion();
            }
            yt.setVisibility(android.view.View.VISIBLE);
            yt.onResume();
            String url = adresse.startsWith("http") ? adresse
                    : adresse.startsWith("@") ? "https://m.youtube.com/" + adresse + "/live"
                    : "https://m.youtube.com/channel/" + adresse + "/live";
            yt.loadUrl(url);
        } catch (Exception e) {
            face.setEntendu("YouTube : " + e.getClass().getSimpleName());
        }
    }

    /** Pas de son dans notre lecteur : on essaie Brave (sans pub), puis on abandonne la chaîne. */
    private void secoursBrave(final int k) {
        final Chaines.Chaine c = Chaines.LISTE[k];
        final AppuiWhatsApp sv = AppuiWhatsApp.instance;
        if (sv == null || !sv.appInstallee(AppuiWhatsApp.BRAVE)) { chainePanne(k, "pas de son (lecteur sans pub)"); return; }
        arreterYoutube();
        face.setEntendu("Chaîne → " + c.nom + " (Brave, secours)");
        String url = c.adresses[0].startsWith("@") ? "https://m.youtube.com/" + c.adresses[0] + "/live"
                                                   : "https://m.youtube.com/channel/" + c.adresses[0] + "/live";
        sv.appJouer(AppuiWhatsApp.BRAVE, url);
        verifierSon(k, 15000, 9);           // 9 = dernier essai : sinon la chaîne est enlevée
    }

    /** VERSION TEST : toutes les 3 s, écrit en gris ce que fait la page YouTube. */
    private void ytEspion() {
        ui.postDelayed(() -> {
            if (yt == null) return;
            if (yt.getVisibility() == android.view.View.VISIBLE && modeChaines) {
                yt.evaluateJavascript("(function(){var v=document.querySelector('video');"
                        + "var t=(document.body?document.body.innerText:'').replace(/\\s+/g,' ').slice(0,90);"
                        + "return location.host+location.pathname.slice(0,25)+' | vidéo:'+(v?((v.paused?'pause':'joue')+(v.muted?' muet':'')+' t='+Math.round(v.currentTime)):'aucune')+' | '+t;})()",
                        r -> { if (!ecouteChaine) face.setEntendu("Page officielle : " + r); });
            }
            ytEspion();
        }, 3000);
    }

    private void arreterYoutube() {
        if (yt == null) return;
        yt.setVisibility(android.view.View.GONE);
        try { yt.loadUrl("about:blank"); yt.onPause(); } catch (Exception ignored) { }
    }

    private String voilaTele(int k) { return SofiaDit.voila(Chaines.nomDit(k)); }

    // ------------------------------------------------------------------ le nom de la chaîne à chaque changement (demande de son fils, 30 décembre 2026)
    private boolean memeChaine = false;                        // un deuxième essai de la même chaîne : son nom est déjà dit
    /** Le nom de la chaîne qui arrive, tout de suite, pendant qu'elle se charge. Rend combien de temps il dure (0 : pas dit maintenant). */
    private long direNomChaine(final int k, final int jeton, final long limite) {
        if (!modeChaines || jeton != jetonChaine) return 0;
        // l'ancienne chaîne finit de se taire, ou Nour finit sa phrase : on attend un tout petit peu
        if ((conv != null || SofiaDit.autresSons(this) > 0) && SystemClock.uptimeMillis() < limite) { ui.postDelayed(() -> direNomChaine(k, jeton, limite), 60); return 0; }
        if (conv != null) return 0;
        arreterVoix();
        final long ms = direTout(SofiaDit.nomSeul(Chaines.nomDit(k)), Chaines.parDz(this, k));
        // les voisines se préparent, pour les prochains changements
        final int s = Chaines.prochaineQuiMarche(this, k + 1, 1), p = Chaines.prochaineQuiMarche(this, k - 1, -1);
        if (s >= 0 && p >= 0 && !cleIA().isEmpty()) SofiaDit.preparer(this, cleIA(), SofiaDit.nomSeul(Chaines.nomDit(s)), SofiaDit.nomSeul(Chaines.nomDit(p)));
        return ms;
    }

    private void ouvrirChaine(int i) {
        if (BuildConfig.ESSAI && Chaines.parDz(this, i) && verrouille(this)) { deverrouiller(() -> ouvrirChaine(i), () -> { }); return; }
        if (live != null && live.actif()) live.arreter("cache");
        pauseCoran();
        if (CoranLecteur.existe()) CoranLecteur.arreter();
        Chaines.arreter();
        if (!Chaines.internet(this)) { sansInternet(); return; }
        majDz();
        if (Chaines.nbPermises(this) == 0) {
            if (BuildConfig.ESSAI) { rater(raisonTele()); return; }
            dire("Aucune chaîne n'est encore choisie. Votre fils doit les choisir dans le mode administrateur.", null);
            return;
        }
        modeChaines = true;
        teleSOuvre = true;
        LecteurService.demarrer(this);
        sensChaine = 1;
        chainesSautees = 0;
        pannesDeSuite = 0;
        demanderChaine(i);
    }

    /** Elle a demandé une chaîne précise : si elle n'est pas disponible, on le dit et on met la suivante. */
    private void demanderChaine(int i) {
        if (i >= 0 && i < Chaines.LISTE.length && !Chaines.permise(this, i)) {
            final int k = i;
            dire(Chaines.LISTE[i].nom + " n'est pas disponible pour le moment. Je mets la suivante.",
                    () -> { if (modeChaines) annoncerEtJouer(k + 1); });
            return;
        }
        annoncerEtJouer(i);
    }

    /** Dit le nom de la chaîne puis la met (le nom n'est pas mélangé au son de la chaîne). */
    private void annoncerEtJouer(int i) {
        final int n = Chaines.LISTE.length;
        jetonChaine++;
        SofiaDit.arreter();
        final boolean nommer = BuildConfig.ESSAI && !teleSOuvre && !memeChaine && voixSofia();      // sans internet ou sans Google, « dire » le dit déjà avec la voix du téléphone
        memeChaine = false;
        majDz();
        final int k = Chaines.prochaineQuiMarche(this, i, sensChaine);
        if (k < 0) {
            arreterChaines();
            if (BuildConfig.ESSAI) { rater(raisonTele()); return; }
            dire("Aucune chaîne n'est disponible pour le moment.", null);
            return;
        }
        final Chaines.Chaine c = Chaines.LISTE[k];
        Chaines.arreter();
        arreterYoutube();
        Chaines.choisir(this, k);
        final AppuiWhatsApp sv = AppuiWhatsApp.instance;
        if (Chaines.parDz(this, k)) {
            final String pkg = dzPkg();
            if (pkg == null || sv == null || android.os.SystemClock.elapsedRealtime() < dzBloqueJusqua) {             // DZ TV absente ou accès coupé : on saute sans rien dire
                if (++chainesSautees < n) { annoncerEtJouer(k + sensChaine); return; }
                chainesSautees = 0;
                arreterChaines();
                if (BuildConfig.ESSAI) { rater(raisonTele()); return; }
                dire("La télé ne marche pas pour le moment.", null);
                return;
            }
            chainesSautees = 0;
            face.setEntendu("Chaîne → " + c.nom + " (DZ TV)  (" + (k + 1) + "/" + n + ")");
            final int jeton = jetonChaine;
            dire(SofiaDit.nomSeul(Chaines.nomDit(k)), () -> {
                if (!modeChaines) return;
                sv.dzJouer(pkg, DzTv.bouton(c.id));
                patienterDz(k, jeton);
                if (nommer) direNomChaine(k, jeton, SystemClock.uptimeMillis() + 1200);
            });
            return;
        }
        chainesSautees = 0;
        if (sv != null && sv.dzActif()) sv.dzQuitter();       // Brave ou une autre appli devant : retour à la dame
        face.setEntendu("Chaîne → " + c.nom + "  (" + (k + 1) + "/" + n + ")");
        String annonce = enArabe() && c.nomAr != null && !c.nomAr.isEmpty() ? c.nomAr.split(" - ")[0] : Chaines.nomDit(k);
        dire(annonce + ".", () -> {
            if (!modeChaines) return;
            if (c.type == 'T' || c.type == 'W') { jouerYoutube(c.adresses[0]); verifierSon(k, 20000); }
            else { Chaines.jouer(this, k); verifierSon(k, 15000); }
            if (nommer) {                                        // le direct reste muet le temps du nom
                final int jeton = jetonChaine;
                final long ms = direNomChaine(k, jeton, 0);
                if (ms > 0) { couperTele(true); ui.postDelayed(() -> { if (jeton == jetonChaine) couperTele(false); }, ms + 60); }
            }
            if (BuildConfig.ESSAI && teleSOuvre) {
                patienterDz(k, jetonChaine);
                annoncerTele(k, jetonChaine, SystemClock.uptimeMillis() + 24000, 0);
            }
        });
    }

    // ================================================================ MODE ADMINISTRATEUR (le fils)
    /** Liste de toutes les chaînes : état, source, droits, publicité. Toucher une chaîne pour la régler. */
    private void adminTV() {
        majDz();
        int n = Chaines.LISTE.length;
        String[] lignes = new String[n];
        for (int i = 0; i < n; i++) {
            Chaines.Chaine c = Chaines.LISTE[i];
            String etat = Chaines.parDz(this, i) ? (Chaines.permise(this, i) ? "✅ par DZ TV" : "DZ TV : en panne ou pas favorite")
                    : c.type != 'A' ? "pas de flux officiel"
                    : Chaines.permise(this, i) ? "✅ pour maman"
                    : Chaines.approuvee(this, i) ? "approuvée, " + (Chaines.enPanne(this, i) ? "en panne" : "pas favorite / pub")
                    : Chaines.lecture(this, i).isEmpty() ? "non testée" : Chaines.lecture(this, i).startsWith("✓") ? "lisible, à approuver" : "ne marche pas";
            lignes[i] = c.nom + "  ·  " + etat;
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("Chaînes de maman (" + Chaines.nbPermises(this) + " actives) · mode strict " + (Chaines.strict(this) ? "OUI" : "NON"))
                .setItems(lignes, (d, i) -> adminChaine(i))
                .setPositiveButton(BuildConfig.ESSAI ? "Nour et rappels" : "Ajouter une chaîne", (d, w) -> { if (BuildConfig.ESSAI) adminSofia(); else adminAjouter(); })
                .setNeutralButton("Tester tout", (d, w) -> {
                    face.messageFils("Test des chaînes en cours… (12 s maximum par chaîne)");
                    Chaines.testerTout(this, r -> { face.messageFils(r); adminTV(); });
                })
                .setNegativeButton("Mode strict : " + (Chaines.strict(this) ? "désactiver" : "activer"), (d, w) -> {
                    Chaines.setStrict(this, !Chaines.strict(this));
                    adminTV();
                })
                .show();
    }

    /** Une chaîne : source, état, droits, publicité, favori ; approuver ou retirer. Écran simple : texte + 3 grandes cases + boutons. */
    private void adminChaine(final int i) {
        final Chaines.Chaine c = Chaines.LISTE[i];
        StringBuilder m = new StringBuilder();
        m.append("Groupe : ").append(c.groupe).append('\n');
        m.append("Flux : ").append(c.adresses.length > 0 ? c.adresses[0] : "aucun flux direct officiel connu").append('\n');
        m.append("Lecture : ").append(Chaines.lecture(this, i).isEmpty() ? "non testée" : Chaines.lecture(this, i)).append('\n');
        m.append("Pour maman : ").append(Chaines.permise(this, i) ? "OUI ✅" : "non");
        if (c.entree != null && c.entree.note != null && !c.entree.note.isEmpty()) m.append("\nNote : ").append(c.entree.note);

        float d = getResources().getDisplayMetrics().density;
        android.widget.LinearLayout l = new android.widget.LinearLayout(this);
        l.setOrientation(android.widget.LinearLayout.VERTICAL);
        l.setPadding((int) (20 * d), (int) (8 * d), (int) (20 * d), 0);
        android.widget.TextView tv = new android.widget.TextView(this);
        tv.setText(m);
        tv.setTextSize(15);
        tv.setTextIsSelectable(true);
        l.addView(tv);
        final android.widget.CheckBox cDroits = new android.widget.CheckBox(this);
        cDroits.setText("Droits d'intégration vérifiés");
        cDroits.setChecked(Chaines.droits(this, i));
        final android.widget.CheckBox cPub = new android.widget.CheckBox(this);
        cPub.setText("Sans publicité (je l'ai écoutée)");
        cPub.setChecked(Chaines.sansPub(this, i));
        final android.widget.CheckBox cFav = new android.widget.CheckBox(this);
        cFav.setText("Favorite de maman");
        cFav.setChecked(Chaines.favori(this, i));
        for (android.widget.CheckBox cb : new android.widget.CheckBox[]{cDroits, cPub, cFav}) {
            cb.setTextSize(17);
            cb.setMinHeight((int) (52 * d));
            l.addView(cb);
        }
        android.widget.ScrollView sc = new android.widget.ScrollView(this);
        sc.addView(l);
        final Runnable garder = () -> Chaines.regler(this, i, cDroits.isChecked(), cPub.isChecked(), cFav.isChecked());

        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(this).setTitle(c.nom).setView(sc);
        if (c.type != 'A') {
            b.setPositiveButton("Retour", (x, w) -> { garder.run(); adminTV(); });
            if (c.perso) b.setNegativeButton("Supprimer", (x, w) -> { Chaines.retirer(this, i); adminTV(); });
            b.show();
            return;
        }
        if (Chaines.approuvee(this, i)) {
            b.setPositiveButton("Retirer pour maman", (x, w) -> {
                garder.run();
                Chaines.approuver(this, i, false);
                dire(c.nom + " est retirée.", null);
                adminTV();
            });
        } else {
            // Approuver : si elle n'a pas encore été testée, on la teste d'abord, puis on approuve si tout est bon
            b.setPositiveButton("Approuver pour maman", (x, w) -> {
                garder.run();
                Runnable fin = () -> {
                    String non = Chaines.pourquoiPas(this, i);
                    if (non != null) {
                        new android.app.AlertDialog.Builder(this).setTitle("Pas encore possible").setMessage(non)
                                .setPositiveButton("OK", (x2, w2) -> adminChaine(i)).show();
                        return;
                    }
                    Chaines.approuver(this, i, true);
                    Chaines.enlevePanne(this, i);
                    dire(c.nom + " est approuvée.", null);
                    adminTV();
                };
                if (Chaines.lectureOk(this, i)) { fin.run(); return; }
                face.messageFils("Test de " + c.nom + "…");
                Chaines.tester(this, new int[]{i}, r -> { face.messageFils(r); fin.run(); });
            });
        }
        b.setNeutralButton("Écouter", (x, w) -> {
            garder.run();
            ecouterAdmin(i);
        });
        b.setNegativeButton(c.perso ? "Supprimer" : "Retour", (x, w) -> {
            if (c.perso) { Chaines.retirer(this, i); dire("Chaîne supprimée.", null); }
            else garder.run();
            adminTV();
        });
        b.show();
    }

    /** Le fils écoute la chaîne (pour vérifier le son et la publicité), puis revient à sa fiche. */
    private void ecouterAdmin(final int i) {
        Chaines.arreter();
        Chaines.jouer(this, i);
        face.setEntendu("Écoute de " + Chaines.LISTE[i].nom + " · touchez « Arrêter » quand c'est bon");
        new android.app.AlertDialog.Builder(this)
                .setTitle("Écoute : " + Chaines.LISTE[i].nom)
                .setMessage("Écoutez quelques minutes : y a-t-il de la publicité ? Le son est-il bon ?")
                .setCancelable(false)
                .setPositiveButton("Arrêter", (x, w) -> { Chaines.arreter(); adminChaine(i); })
                .show();
    }

    static final String PROFIL_VIDE = "Son prénom : \nSon âge : 84 ans\nNée à : \nSon mari : \nSes enfants (prénom, ville) : \n"
            + "Ses petits-enfants : \nSes frères et sœurs : \nLes défunts à respecter : \nSa santé : \nSes médicaments et les heures : \n"
            + "Ce qu'elle aime manger : \nCe qu'elle aime écouter : \nSa journée (réveil, sieste, prières) : \nCe dont il ne faut pas parler : \n";

    /** On ne garde que les lignes remplies. */
    static String profilRempli(String s) {
        StringBuilder b = new StringBuilder();
        for (String l : s.split("\n")) if (!l.trim().isEmpty() && !l.trim().endsWith(":")) b.append(l.trim()).append("\n");
        return b.toString().trim();
    }

    // ================================================================ APPLI DE TEST : souvenirs et rappels
    static final String NOM = BuildConfig.ESSAI ? "Nour" : "Assistant Maman";
    static MainActivity ecran = null;           // l'écran en cours (pour les rappels)
    private Rappels.R rappelPrepare = null;
    private long rappelPrepareA = 0;

    /** Sofia est en conversation : c'est elle qui dit le rappel. Faux si elle n'est pas là. */
    boolean rappelParSofia(String quoi) {
        return conv != null && conv.actif() && conv.demander("RAPPEL À DIRE MAINTENANT : interromps gentiment la discussion et dis à Hajja, "
                + "en français : « C'est l'heure : " + quoi + " ». Demande-lui si elle a bien entendu, puis écoute-la.");
    }
    boolean discute() { return conv != null && conv.actif(); }
    /** La discussion est ouverte et elle peut entendre : le logo le montre. */
    boolean entend() { Conversation c = conv; return c != null && c.prete(); }
    boolean sofiaAParleDepuis(long t) { return conv != null && conv.dernierSon > t; }
    boolean hajjaAParleDepuis(long t) { return conv != null && conv.hajjaAParleDepuis(t); }

    // ------------------------------------------------------------------ appli de test : l'hologramme des appels
    private AppelVue appelVue;
    private boolean boutonAppel = false;
    private int zoneAppel = 0;
    private android.view.View boutonNormal, boutonReglages;
    private boolean sonneVu = false;

    /** Ça sonne : Sofia se tait et rend le micro. Toucher (ou dire « oui ») décroche. */
    void couperPourAppel() {
        AppuiWhatsApp.annoncer(null);
        SofiaDit.arreter();
        if (conv != null && conv.actif()) conv.arreter("action");
        if (live != null && live.actif()) live.arreter("cache");
        if (ecoute) arreterEcoute();
        annulerVocal();
        if (lecture) finLecture();
        arreterVoix();
    }

    /** « Décroche Maman » quand ça sonne, « Raccroche Maman » pendant l'appel, et Sofia un peu transparente derrière. */
    void montrerAppel(int etat, boolean hautParleur, boolean micCoupe, String qui) {
        if (etat == AppelVue.SONNE && !sonneVu) couperPourAppel();
        sonneVu = etat == AppelVue.SONNE;
        if (appelVue == null || cadreRacine == null) return;
        int e = visible ? etat : AppelVue.RIEN;
        appelVue.montrer(e, hautParleur, micCoupe, qui);
        boutonNormal.setVisibility(e == AppelVue.RIEN ? android.view.View.VISIBLE : android.view.View.GONE);
        if (boutonReglages != null) boutonReglages.setVisibility(boutonNormal.getVisibility());
        float a = e == AppelVue.RIEN ? 1f : 0.5f;
        for (int i = 0; i < cadreRacine.getChildCount(); i++) {
            android.view.View v = cadreRacine.getChildAt(i);
            if (v != face && v != appelVue && v != boutonNormal && v != boutonReglages && v.getAlpha() != a) v.setAlpha(a);
        }
    }

    /** Un rappel commence à sonner : tout le reste se tait. */
    void rappelSonne(String quoi) {
        if (conv != null) conv.arreter("action");
        if (live != null && live.actif()) live.arreter("cache");
        arreterEcoute();
        arreterVoix();
        face.setEntendu("⏰ Rappel : " + quoi + " · touchez l'écran");
    }

    private java.util.List<String> souvenirs() {
        java.util.List<String> l = new ArrayList<>();
        for (String s : getSharedPreferences("conversation", MODE_PRIVATE).getString("souvenirs", "").split("\n")) if (!s.trim().isEmpty()) l.add(s.trim());
        return l;
    }

    private void garderSouvenirs(java.util.List<String> l) {
        getSharedPreferences("conversation", MODE_PRIVATE).edit().putString("souvenirs", String.join("\n", l)).commit();          // écrit tout de suite : un souvenir ne se perd pas si le téléphone s'éteint
        Conversation.souvenirs = String.join("\n", l);
    }

    /** Le souvenir qui ressemble le plus à la demande (au moins 60 % des mots importants), ou -1. */
    static int trouverSouvenir(java.util.List<String> l, String q) {
        java.util.Set<String> mots = new java.util.HashSet<>();
        for (String m : norm(q).trim().split(" ")) if (m.length() > 2) mots.add(m);
        int meilleur = -1; double note = 0.6;
        for (int i = 0; i < l.size() && !mots.isEmpty(); i++) {
            String s = norm(l.get(i));
            int n = 0;
            for (String m : mots) if (s.contains(" " + m + " ")) n++;
            double r = n / (double) mots.size();
            if (r >= note && (meilleur < 0 || r > note)) { note = r; meilleur = i; }
        }
        return meilleur;
    }

    private void effacerDiscussion() {
        memoire.clear();
        entenduTampon.setLength(0);
        getSharedPreferences("conversation", MODE_PRIVATE).edit().remove("memoire").apply();
    }

    /** Menu du fils : qui est Hajja, ce que Sofia a retenu, les rappels. */
    /** Les deux applis ont leur accessibilité activée : l'ancienne dame passe devant Nour pendant les appels. Le fils peut l'arrêter ici. */
    private String[] avecAncienne(String[] l) {
        if (!AppuiWhatsApp.ancienneActive(this)) return l;
        String[] n = java.util.Arrays.copyOf(l, l.length + 1);
        n[l.length] = "⚠ L'ancienne dame au foulard passe devant Nour : désactiver « Assistant Maman » dans l'accessibilité";
        return n;
    }
    /** Ce que l'application a fait, à la seconde près. Jamais ce que Hajja a dit, jamais un nom ni un numéro. */
    private void montrerJournal() {
        final String j = infoTechnique + "\n" + android.os.Build.MODEL + ", Android " + android.os.Build.VERSION.RELEASE + "\n\n" + Journal.lire(this, 150);
        new android.app.AlertDialog.Builder(this).setTitle("Journal des pannes").setMessage(j)
                .setPositiveButton("Copier", (d, w) -> {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("Journal de Nour", j));
                    android.widget.Toast.makeText(this, "Copié. Collez-le dans la discussion avec Claude.", android.widget.Toast.LENGTH_LONG).show();
                }).setNegativeButton("Fermer", null).show();
    }

    private void adminSofia() {
        final List<String> manque = autorisationsManquantes();
        new android.app.AlertDialog.Builder(this).setTitle(manque.isEmpty() ? "Nour et rappels" : "Nour et rappels · ⚠ il manque " + String.join(", ", manque))
                .setItems(avecAncienne(new String[]{"Tasbih : Allahu Akbar " + Tasbih.takbir(this) + " fois (changer)", "Heures de prière", "Qui est Hajja ?", "Ce que Nour a retenu", "Comment Nour parle (corrections)", "Rappels (médicaments, rendez-vous)", "Tester un rappel dans 1 minute", "Ajouter une chaîne", "DZ TV : " + (!Chaines.dzActivee(this) ? "désactivée" : dzPkg() == null ? "pas installée" : AppuiWhatsApp.instance == null ? "accessibilité à activer" : "activée") + " (changer)",
                        textesAffiches() ? "Cacher les textes à l'écran" : "Afficher les textes à l'écran (dépannage)", "À propos",
                        "Logo : " + (Avatar.fixe(this) ? "sans mouvement" : "animé") + " (changer)",
                        "Silence avant de s'arrêter : " + (Conversation.silenceS(this) == 0 ? "jamais" : Conversation.silenceS(this) + " secondes") + " (changer)",
                        "Batterie faible : " + (Batterie.active(this) ? "elle prévient" : "elle ne dit rien") + " (changer)",
                        "Nour revient toute seule : " + (AppuiWhatsApp.retourAuto(this) ? "oui" : "non") + " (changer)",
                        "Journal des pannes (à copier pour Claude)", "Messages et appels manqués : autorisations",
                        "Coran sans internet : " + CoranLecteur.nbLocales(this) + " sourates sur 114 (télécharger)",
                        "Remettre les chaînes en panne (" + Chaines.nbEnPanne(this) + ")",
                        ancienneLa() ? "Désinstaller l'ancienne « Assistant Maman »" : "Ancienne « Assistant Maman » : déjà enlevée",
                        "Autorisations : " + (manque.isEmpty() ? "tout est là ✓" : "⚠ il manque " + String.join(", ", manque)),
                        "Sauvegarder les réglages" + (Sauvegarde.existe(this) ? " (déjà fait, mis à jour chaque jour)" : ""),
                        "Remettre les réglages sauvegardés",
                        "Garder le doigt posé pour ouvrir Nour : " + (secondesAppui() == 1 ? "1 seconde" : "2 secondes") + " (changer)",
                        "Le prénom que Nour dit : " + SofiaDit.nom + " (changer)",
                        "Quand on appuie sur Nour : " + Accueil.nomReglage(this) + " (changer)",
                        "Bouton du côté : " + (assistante() ? "ouvre et ferme Nour ✓" : "à régler (choisir Nour)"),
                        "Le matin, elle demande en plus" + (Accueil.enPlus.isEmpty() ? " (rien pour l'instant)" : " ✓") + " (écrire)",
                        "Langue de Nour : " + (Darja.active ? "arabe algérien" : "français") + " (changer)",
                        "Décor autour de Nour : " + nomDecor(Avatar.decor(this)) + " (changer)",
                        "Photo au milieu du cercle : " + (Portrait.la(this) ? "choisie ✓" : "aucune") + " (changer)"}), (d, i0) -> {
                    if (i0 == 26) { reglerCote(); return; }
                    if (i0 == 27) { adminMatin(); return; }
                    if (i0 == 28) { Darja.regler(this, !Darja.active); phrasesPretes = false; phrasesEssais = 0; ui.postDelayed(this::preparerPhrases, 1500); adminSofia(); return; }
                    if (i0 == 15) { montrerJournal(); return; }
                    if (i0 == 16) { adminMessages(); return; }
                    if (i0 == 17) {
                        if (CoranLecteur.nbLocales(this) >= 114) face.messageFils("Le Coran entier est déjà dans le téléphone.");
                        else if (!CoranLecteur.wifi(this)) face.messageFils("Il faut le wifi pour télécharger le Coran.");
                        else {
                            face.messageFils("Le Coran se télécharge avec le wifi. Laissez Nour ouverte, environ une heure.");
                            CoranLecteur.telecharger(this, etat -> face.messageFils("Téléchargement du Coran : " + etat));
                        }
                        return;
                    }
                    if (i0 == 18) { Chaines.toutRemettre(this); face.messageFils("Toutes les chaînes sont remises."); return; }
                    if (i0 == 19) {
                        if (ancienneLa()) try { startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:fr.maman.vocal"))); } catch (Exception ignored) { }
                        return;
                    }
                    if (i0 == 20) { reparerAutorisations(); return; }
                    if (i0 == 21) { sauver(); return; }
                    if (i0 == 22) { remettre(); return; }
                    if (i0 == 23) { getSharedPreferences("conversation", MODE_PRIVATE).edit().putInt("appui", secondesAppui() == 1 ? 2 : 1).apply(); adminSofia(); return; }
                    if (i0 == 24) { adminPrenom(); return; }
                    if (i0 == 25) {
                        new android.app.AlertDialog.Builder(this).setTitle("Quand on appuie sur Nour")
                                .setSingleChoiceItems(Accueil.CHOIX, Accueil.reglage(this), (q, k) -> { Accueil.regler(this, k); q.dismiss(); face.messageFils("Enregistré : " + Accueil.CHOIX[k]); })
                                .setNegativeButton("Fermer", null).show();
                        return;
                    }
                    if (i0 == 29) { adminDecor(); return; }
                    if (i0 == 30) { adminPortrait(); return; }
                    if (i0 == 31) { try { startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)); } catch (Exception ignored) { } return; }
                    if (i0 == 14) { AppuiWhatsApp.retourAuto(this, !AppuiWhatsApp.retourAuto(this)); adminSofia(); return; }
                    if (i0 == 13) { Batterie.changer(this); adminSofia(); return; }
                    if (i0 == 12) {
                        int s = Conversation.silenceS(this);
                        getSharedPreferences("conversation", MODE_PRIVATE).edit().putInt(Conversation.SILENCE, s == 0 ? 10 : s < 15 ? 15 : s < 30 ? 30 : s < 60 ? 60 : 0).apply();
                        adminSofia();
                        return;
                    }
                    if (i0 == 11) { Avatar.changer(this, logo); adminSofia(); return; }
                    if (i0 == 4) { adminCorrections(); return; }
                    if (i0 == 8) { Chaines.setDzActivee(this, !Chaines.dzActivee(this)); dzBloqueJusqua = 0; majDz(); adminSofia(); return; }
                    final int i = (i0 > 8 ? i0 - 2 : i0 > 4 ? i0 - 1 : i0) - 2;
                    if (i == -2) { Tasbih.takbir(this, Tasbih.takbir(this) == 34 ? 33 : 34); adminSofia(); }
                    else if (i < 0) adminPrieres();
                    else if (i == 0) adminProfil();
                    else if (i == 1) adminSouvenirs();
                    else if (i == 2) adminRappels();
                    else if (i == 3) {
                        Rappels.R r = new Rappels.R();
                        java.time.LocalDateTime t = java.time.LocalDateTime.now().plusMinutes(1).plusSeconds(20);
                        r.h = t.getHour(); r.m = t.getMinute(); r.date = t.toLocalDate().toString();
                        r.quoi = "ceci est un test, prends tes cachets"; r.quoiAr = "هذا تجربة، اشربي دواك";
                        boolean ok = Rappels.ajouter(this, r);
                        face.messageFils(ok ? "Test à " + r.h + " h " + r.m + " : éteignez l'écran et posez le téléphone" : "Le téléphone refuse l'alarme : autorisez « Alarmes et rappels »");
                    } else if (i == 4) adminAjouter();
                    else if (i == 5) {
                        boolean v = !textesAffiches();
                        getSharedPreferences("ecran", MODE_PRIVATE).edit().putBoolean("textes", v).apply();
                        face.setTextes(v);
                    } else adminAPropos();
                }).setNegativeButton("Fermer", null).show();
    }

    // ------------------------------------------------------------------ la photo au milieu du cercle (Portrait) : elle reste dans le téléphone
    private void adminPortrait() {
        final boolean la = Portrait.la(this), entier = Portrait.entier(this);
        final String n = Portrait.nom(this), prenom = "Le prénom sous « Nour » : " + (n.isEmpty() ? "aucun" : n) + " (écrire)", complete = "Mon image est déjà complète (la choisir)", enlever = "Enlever la photo (remettre la dame)";
        new android.app.AlertDialog.Builder(this).setTitle("Photo au milieu du cercle")
                .setItems(entier ? new String[]{"Choisir la photo", complete, prenom, enlever}
                        : la ? new String[]{"Choisir la photo", complete, prenom, enlever, "Déplacer ou agrandir la photo"}
                        : new String[]{"Choisir la photo", complete, prenom}, (d, k) -> {
                    if (k == 0) choisirPortrait(Portrait.CHOISIR);
                    else if (k == 1) choisirPortrait(Portrait.COMPLETE);
                    else if (k == 2) adminNomPortrait();
                    else if (k == 4) new Thread(() -> {
                        final android.graphics.Bitmap b = Portrait.garde(this);
                        final float[] p = b == null ? null : Portrait.place(this, b);
                        ui.post(() -> { if (b == null) face.messageFils("Choisissez la photo à nouveau."); else placerPortrait(b, p, false); });
                    }).start();
                    else { Portrait.enlever(this); Avatar.portrait(this, logo); face.messageFils("Photo enlevée de Nour. Elle est toujours dans la galerie."); }
                }).setNegativeButton("Fermer", null).show();
    }
    private void choisirPortrait(int demande) {
        if (android.os.Build.VERSION.SDK_INT >= 33) try { startActivityForResult(new Intent(android.provider.MediaStore.ACTION_PICK_IMAGES).setType("image/*"), demande); return; } catch (Exception ignored) { }
        try { startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), demande); }
        catch (Exception e) { face.messageFils("Ce téléphone ne permet pas de choisir une photo."); }
    }
    /** L'image est montrée telle quelle, sans rien ajouter dessus que les lettres d'or. */
    private void imageComplete(final Uri u) {
        face.messageFils("Je prépare l'image…");
        new Thread(() -> {
            final android.graphics.Bitmap b = Portrait.lire(this, u);
            final boolean ok = b != null && Portrait.garderEntier(this, b);
            ui.post(() -> { Avatar.portrait(this, logo); face.messageFils(ok ? "Image enregistrée ✓" : "Cette image ne s'ouvre pas. Essayez-en une autre."); });
        }).start();
    }
    private void portraitChoisi(final Uri u) {
        face.messageFils("Je prépare la photo…");
        new Thread(() -> {
            final android.graphics.Bitmap b = Portrait.lire(this, u);
            final float[] p = b == null ? null : Portrait.placer(b);
            ui.post(() -> { if (b == null) face.messageFils("Cette photo ne s'ouvre pas. Essayez-en une autre."); else placerPortrait(b, p, true); });
        }).start();
    }
    /** Le cercle comme il sera. Rien ne change tant qu'on n'a pas touché « Enregistrer ». */
    private void placerPortrait(final android.graphics.Bitmap b, float[] p, final boolean neuve) {
        if (isFinishing() || isDestroyed()) return;
        final PortraitVue v = new PortraitVue(this, b, p);
        new android.app.AlertDialog.Builder(this).setTitle("Un doigt : déplacer. Deux doigts : agrandir.")
                .setView(v)
                .setPositiveButton("Enregistrer", (d, w) -> new Thread(() -> {
                    final boolean ok = Portrait.garder(this, b, v.place, neuve);
                    ui.post(() -> { Avatar.portrait(this, logo); face.messageFils(ok ? "Photo enregistrée ✓" : "La photo n'a pas pu être enregistrée."); });
                }).start())
                .setNegativeButton("Annuler", null).show();
    }
    private void adminNomPortrait() {
        final android.widget.EditText t = new android.widget.EditText(this);
        t.setSingleLine();
        t.setText(Portrait.nom(this));
        new android.app.AlertDialog.Builder(this).setTitle("Le prénom sous « Nour »")
                .setMessage("Il s'écrit en lettres d'or sous la photo. Vide : rien.")
                .setView(t)
                .setPositiveButton("Enregistrer", (d, w) -> {
                    String n = t.getText().toString().trim();
                    Portrait.nom(this, n.length() > 24 ? n.substring(0, 24).trim() : n);
                    if (!Portrait.la(this)) { face.messageFils("Enregistré. Il se verra avec la photo."); return; }
                    new Thread(() -> {
                        android.graphics.Bitmap b = Portrait.entier(this) ? null : Portrait.garde(this);
                        final boolean ok = Portrait.entier(this) ? Portrait.nomEntier(this) : b != null && Portrait.garder(this, b, Portrait.place(this, b), false);
                        ui.post(() -> { Avatar.portrait(this, logo); face.messageFils(ok ? "Prénom enregistré ✓" : "Choisissez la photo à nouveau."); });
                    }).start();
                })
                .setNegativeButton("Annuler", null).show();
    }

    /** Le décor autour du logo : il suit l'heure, ou toujours le même, ou l'ancien. */
    private static String nomDecor(int choix) { return choix >= 1 && choix <= DecorModele.TOUS.length ? DecorModele.TOUS[choix - 1].nom : choix == DecorModele.ANCIEN ? "l'ancien" : "selon l'heure"; }
    private void adminDecor() {
        final int n = DecorModele.TOUS.length;
        final String[] l = new String[n + 2];
        l[0] = "Selon l'heure (aube, jardin, or, lune)";
        for (int i = 0; i < n; i++) l[i + 1] = "Toujours « " + DecorModele.TOUS[i].nom + " » : " + DecorModele.TOUS[i].sous;
        l[n + 1] = "L'ancien décor (la mosquée sur la mer)";
        final int a = Avatar.decor(this);
        new android.app.AlertDialog.Builder(this).setTitle("Décor autour de Nour")
                .setSingleChoiceItems(l, a == DecorModele.ANCIEN ? n + 1 : a >= 1 && a <= n ? a : 0, (d, k) -> {
                    Avatar.decor(this, k == n + 1 ? DecorModele.ANCIEN : k);
                    d.dismiss();
                    face.messageFils("Enregistré : " + nomDecor(Avatar.decor(this)) + (Avatar.fixe(this) ? ". Allumez aussi « Logo : animé »." : ""));
                }).setNegativeButton("Fermer", null).show();
    }

    /** L'ancienne « Assistant Maman » est-elle encore installée ? Tout ce qu'elle faisait est maintenant dans Nour. */
    private boolean ancienneLa() {
        try { getPackageManager().getPackageInfo("fr.maman.vocal", 0); return true; } catch (Exception e) { return false; }
    }

    private android.view.View logo;                    // appli de test : le logo vivant

    private boolean textesAffiches() { return getSharedPreferences("ecran", MODE_PRIVATE).getBoolean("textes", false); }

    /** Version, contacts et mesures du logo. */
    private void adminAPropos() {
        new android.app.AlertDialog.Builder(this).setTitle("À propos")
                .setMessage(NOM + ", créé par Kamal.\n\n"
                        + infoTechnique + "\n\n" + Avatar.diagnostic() + "\nVoix de Nour : " + Conversation.volumeVoix(this) + " %")
                .setPositiveButton("Fermer", null).show();
    }

    /** Heures du jour, prières à rappeler, essai. */
    private void adminPrieres() {
        java.time.LocalDate j = java.time.LocalDate.now(Prieres.ZONE);
        java.time.ZonedDateTime[] t = Prieres.duJour(j);
        String[] x = new String[6];
        boolean[] ok = new boolean[6];
        for (int i = 0; i < 6; i++) { x[i] = i < 5 ? Prieres.NOMS[i] + "   " + Prieres.hm(t[i]) : "3 bips aussi à l'heure exacte"; ok[i] = Prieres.active(this, i); }
        new android.app.AlertDialog.Builder(this)
                .setTitle("Prières du " + j.getDayOfMonth() + "/" + j.getMonthValue() + " · Assalam Tourcoing\n" + "Calendrier MAWAQIT de la mosquée")
                .setMultiChoiceItems(x, ok, (d, i, oui) -> { Prieres.activer(this, i, oui); Prieres.programmer(this); })
                .setPositiveButton("Fermer", null)
                .setNeutralButton("Essayer dans 1 minute", (d, w) -> {
                    Rappels.R r = Prieres.rappel(System.currentTimeMillis() + 11 * 60_000L, 3);
                    r.id = Prieres.ID + 1;
                    boolean a = Rappels.programmerA(this, System.currentTimeMillis() + 60_000L, r);
                    face.messageFils(a ? "Essai dans 1 minute : éteignez l'écran et posez le téléphone" : "Le téléphone refuse l'alarme : autorisez « Alarmes et rappels »");
                }).show();
    }

    private java.util.List<String> corrections() {
        java.util.List<String> l = new ArrayList<>();
        for (String x : getSharedPreferences("conversation", MODE_PRIVATE).getString("parler", "").split("\n")) if (!x.trim().isEmpty()) l.add(x.trim());
        return l;
    }

    private void garderCorrections(java.util.List<String> l) {
        getSharedPreferences("conversation", MODE_PRIVATE).edit().putString("parler", String.join("\n", l)).apply();
        Conversation.parler = String.join("\n", l);
    }

    /** Ce que la famille lui a appris sur sa façon de parler. Le fils peut effacer ou écrire. */
    private void adminCorrections() {
        final java.util.List<String> l = corrections();
        new android.app.AlertDialog.Builder(this)
                .setTitle(l.isEmpty() ? "Aucune correction. Dites à Nour : « on ne dit pas…, on dit… »" : "Touchez une correction pour l'effacer")
                .setItems(l.toArray(new String[0]), (d, i) -> { l.remove(i); garderCorrections(l); adminCorrections(); })
                .setPositiveButton("Écrire", (d, w) -> {
                    final android.widget.EditText t = new android.widget.EditText(this);
                    t.setHint("Exemple : ne dis pas « comment vas-tu », dis « wach raki »");
                    new android.app.AlertDialog.Builder(this).setTitle("Comment Nour doit parler").setView(t)
                            .setPositiveButton("Enregistrer", (e, x) -> {
                                String c = t.getText().toString().replace('\n', ' ').trim();
                                if (!c.isEmpty()) { l.add(c.length() > 200 ? c.substring(0, 200) : c); garderCorrections(l); }
                                adminCorrections();
                            }).setNegativeButton("Annuler", (e, x) -> adminCorrections()).show();
                })
                .setNegativeButton("Fermer", null).show();
    }

    private void adminSouvenirs() {
        final java.util.List<String> l = souvenirs();
        new android.app.AlertDialog.Builder(this)
                .setTitle(l.isEmpty() ? "Nour n'a encore rien retenu" : "Touchez un souvenir pour l'effacer")
                .setItems(l.toArray(new String[0]), (d, i) -> { l.remove(i); garderSouvenirs(l); effacerDiscussion(); adminSouvenirs(); })
                .setNegativeButton("Fermer", null).show();
    }

    private void adminRappels() {
        final java.util.List<Rappels.R> l = Rappels.liste(this);
        String[] x = new String[l.size()];
        for (int i = 0; i < x.length; i++) x[i] = l.get(i).phrase();
        android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        boolean permis = nm.areNotificationsEnabled() && (android.os.Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent());
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(this)
                .setTitle((l.isEmpty() ? "Aucun rappel" : "Touchez un rappel pour le supprimer") + (permis ? "" : "\n⚠ Notifications à autoriser"))
                .setItems(x, (d, i) -> new android.app.AlertDialog.Builder(this).setMessage("Supprimer « " + x[i] + " » ?")
                        .setPositiveButton("Supprimer", (e, w) -> { Rappels.supprimer(this, l.get(i).id); adminRappels(); })
                        .setNegativeButton("Garder", (e, w) -> adminRappels()).show())
                .setPositiveButton("Ajouter", (d, w) -> adminAjouterRappel())
                .setNegativeButton("Fermer", null);
        if (!permis) b.setNeutralButton("Autoriser", (d, w) -> {
            Intent i = !nm.areNotificationsEnabled()
                    ? new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName())
                    : new Intent("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT", Uri.parse("package:" + getPackageName()));
            try { startActivity(i); } catch (Exception ignored) { }
        });
        b.show();
    }

    /** Le fils ajoute un rappel de tous les jours : ce qu'il faut dire, puis l'heure. */
    private void adminAjouterRappel() {
        final android.widget.EditText t = new android.widget.EditText(this);
        t.setHint("Exemple : prends tes cachets");
        new android.app.AlertDialog.Builder(this).setTitle("Rappel tous les jours").setView(t)
                .setPositiveButton("Choisir l'heure", (d, w) -> {
                    final String quoi = t.getText().toString().trim();
                    if (quoi.isEmpty()) return;
                    new android.app.TimePickerDialog(this, (v, h, m) -> {
                        Rappels.R r = new Rappels.R();
                        r.quoi = quoi; r.h = h; r.m = m;
                        if (!Rappels.ajouter(this, r)) face.setEntendu("Le téléphone refuse l'alarme : autorisez « Alarmes et rappels »");
                        adminRappels();
                    }, 16, 0, true).show();
                }).setNegativeButton("Annuler", null).show();
    }

    /** Appli de test : le fils écrit qui est Hajja, sa famille, ses habitudes — Gemini s'en sert pour discuter. */
    /** « Voilà, c'est ouvert, … » : le prénom reste dans le téléphone, et part seulement chez Google pour fabriquer la voix. */
    private void adminPrenom() {
        final android.widget.EditText t = new android.widget.EditText(this);
        t.setSingleLine();
        t.setText(getSharedPreferences("conversation", MODE_PRIVATE).getString("prenom", ""));
        t.setHint("Hajja");
        new android.app.AlertDialog.Builder(this).setTitle("Le prénom que Nour dit")
                .setMessage("Écrivez-le comme il se prononce. Vide : elle dit « Hajja ». Laissez Nour ouverte une minute : elle prépare ses phrases.")
                .setView(t)
                .setPositiveButton("Enregistrer", (d, w) -> {
                    getSharedPreferences("conversation", MODE_PRIVATE).edit().putString("prenom", t.getText().toString().replaceAll("[\\r\\n.!?,]", " ").trim()).apply();
                    SofiaDit.chargerNom(this);
                    phrasesPretes = false; phrasesEssais = 0;
                    ui.postDelayed(this::preparerPhrases, 1500);
                    face.messageFils("Enregistré. Nour prépare ses phrases, laissez-la ouverte une minute.");
                })
                .setNegativeButton("Annuler", null).show();
    }

    /** Nour est-elle l'assistant du téléphone ? C'est ce qui lui donne le bouton du côté gardé appuyé. */
    private boolean assistante() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 29) return ((android.app.role.RoleManager) getSystemService(ROLE_SERVICE)).isRoleHeld(android.app.role.RoleManager.ROLE_ASSISTANT);
            String a = android.provider.Settings.Secure.getString(getContentResolver(), "assistant");
            return a != null && a.startsWith(getPackageName() + "/");
        } catch (Exception e) { return false; }
    }
    private void reglerCote() {
        new android.app.AlertDialog.Builder(this).setTitle("Bouton du côté")
                .setMessage("1. Touchez « Ouvrir », puis « Application d'assistant numérique », et choisissez Nour.\n\n"
                        + "2. Ensuite, dans Paramètres > Fonctions avancées > Bouton latéral > Appui long, choisissez l'assistant numérique.\n\n"
                        + "Pour éteindre le téléphone après ça : bouton du côté et volume − ensemble.")
                .setPositiveButton("Ouvrir", (d, w) -> {
                    for (String x : new String[]{android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS, android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, android.provider.Settings.ACTION_SETTINGS})
                        try { startActivity(new Intent(x)); return; } catch (Exception ignored) { }
                }).setNegativeButton("Fermer", null).show();
    }
    private void adminMatin() {
        final android.widget.EditText t = new android.widget.EditText(this);
        t.setText(Accueil.enPlus);
        t.setHint("En lettres arabes de préférence");
        new android.app.AlertDialog.Builder(this).setTitle("Le matin, elle demande en plus")
                .setMessage("Une phrase courte, dite après « comment vas-tu aujourd'hui ? », au premier appui du jour. Elle reste dans le téléphone et est envoyée à Gemini pour la voix. Vide : rien en plus.")
                .setView(t)
                .setPositiveButton("Enregistrer", (d, w) -> {
                    String x = t.getText().toString().replaceAll("\\s+", " ").trim();
                    getSharedPreferences("conversation", MODE_PRIVATE).edit().putString("matin", x.length() > 120 ? x.substring(0, 120) : x).apply();
                    Accueil.charger(this);
                    preparerAccueil();
                    face.messageFils("Enregistré. Laissez Nour ouverte une minute, elle prépare sa phrase.");
                }).setNegativeButton("Annuler", null).show();
    }

    private void adminProfil() {
        final android.widget.EditText t = new android.widget.EditText(this);
        t.setMinLines(8);
        t.setGravity(android.view.Gravity.TOP);
        String deja = getSharedPreferences("conversation", MODE_PRIVATE).getString("profil", "");
        t.setText(deja.isEmpty() ? PROFIL_VIDE : deja);
        t.setHint("Exemple : Elle s'appelle Fatima, 72 ans, née à Sétif. Ses enfants : Kamal (Tourcoing), …\n"
                + "Elle aime le couscous, les histoires des prophètes, Oum Kalthoum…\nElle prend ses médicaments à 8 h et 20 h.");
        android.widget.ScrollView sc = new android.widget.ScrollView(this);
        t.setPadding(48, 24, 48, 24);
        sc.addView(t);
        new android.app.AlertDialog.Builder(this)
                .setTitle("Qui est Hajja ?")
                .setMessage("Écrivez ce que la dame doit savoir pour bien discuter avec votre mère. C'est gardé dans le téléphone et envoyé à Gemini pendant les conversations.")
                .setView(sc)
                .setPositiveButton("Enregistrer", (d, w) -> {
                    getSharedPreferences("conversation", MODE_PRIVATE).edit().putString("profil", profilRempli(t.getText().toString())).apply();
                    dire("C'est enregistré.", null);
                })
                .setNeutralButton("Effacer la mémoire", (d, w) -> {
                    effacerDiscussion();
                    garderSouvenirs(new ArrayList<>());
                    dire("La mémoire des conversations est effacée.", null);
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    /** Ajouter une chaîne : un nom et l'adresse https d'un flux officiel (elle commence désactivée). */
    private void adminAjouter() {
        android.widget.LinearLayout l = new android.widget.LinearLayout(this);
        l.setOrientation(android.widget.LinearLayout.VERTICAL);
        l.setPadding(48, 16, 48, 0);
        final android.widget.EditText nom = new android.widget.EditText(this);
        nom.setHint("Nom (dit à voix haute)");
        final android.widget.EditText url = new android.widget.EditText(this);
        url.setHint("https://…/playlist.m3u8 (flux officiel)");
        url.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_URI);
        l.addView(nom); l.addView(url);
        new android.app.AlertDialog.Builder(this)
                .setTitle("Ajouter une chaîne")
                .setMessage("Seulement un flux officiel en https. Pas de flux pirate. Elle reste désactivée jusqu'à son approbation.")
                .setView(l)
                .setPositiveButton("Ajouter", (d, w) -> {
                    if (Chaines.ajouter(this, nom.getText().toString(), url.getText().toString().trim())) {
                        dire("Chaîne ajoutée. Testez-la puis approuvez-la.", null);
                    } else {
                        dire("Adresse refusée : il faut un nom et une adresse https d'un flux officiel.", null);
                    }
                    adminTV();
                })
                .setNegativeButton("Annuler", (d, w) -> adminTV())
                .show();
    }

    private void arreterChaines() {
        modeChaines = false;
        ecouteChaine = false;
        LecteurService.arreter(this);
        SofiaDit.arreter();
        jetonChaine++;
        Chaines.arreter();
        arreterYoutube();
        AppuiWhatsApp sv = AppuiWhatsApp.instance;
        if (sv != null && sv.dzActif()) sv.dzQuitter();
    }

    /** Pas d'internet : le Coran enregistré dans le téléphone, s'il y en a. */
    private void sansInternet() {
        arreterChaines();
        int n = CoranLecteur.premiereLocale(this, CoranLecteur.derniere(this));
        if (n > 0) {
            face.setEntendu("Pas d'internet → Coran enregistré (" + CoranLecteur.nbLocales(this) + " sourates)");
            dire(Darja.SANS_INTERNET, () -> CoranLecteur.jouer(this, n));
        } else {
            face.setEntendu("Pas d'internet · aucun Coran enregistré (dites : télécharger le Coran, avec le wifi)");
            dire(Darja.SANS_INTERNET, null);
        }
    }

    private void telechargerCoran() {
        int deja = CoranLecteur.nbLocales(this);
        if (deja >= 114) { dire("Le Coran est déjà dans le téléphone.", null); return; }
        if (!CoranLecteur.wifi(this)) { dire("Il faut le wifi pour télécharger le Coran.", null); return; }
        dire("Je télécharge le Coran avec le wifi. Ça peut prendre une heure.", null);
        CoranLecteur.telecharger(this, etat -> face.setEntendu("Téléchargement du Coran : " + etat));
    }

    // ------------------------------------------------------------------ la télé sur l'écran de Nour : le même scroll que sur TikTok, lent ou rapide, même avec un autre doigt posé
    private final Pouce pouce = new Pouce();
    private boolean teleDoigt = false;
    private void pouceTele(android.view.MotionEvent e, int largeur) {
        final int a = e.getActionMasked(), i = e.getActionIndex();
        final float d = getResources().getDisplayMetrics().density;
        if (a == android.view.MotionEvent.ACTION_POINTER_DOWN) pouce.pose(e.getPointerId(i), e.getX(i), e.getY(i), e.getEventTime());
        else if (a == android.view.MotionEvent.ACTION_MOVE) for (int k = 0; k < e.getPointerCount(); k++) pouce.bouge(e.getPointerId(k), e.getX(k), e.getY(k), d);
        else if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_POINTER_UP) {
            final int quoi = pouce.leve(e.getPointerId(i), e.getX(i), e.getY(i), e.getEventTime(), d, 0, largeur);
            if (quoi == Doigt.TOUCHER) toucher();
            else if (quoi != Doigt.RIEN && modeChaines) glisser(quoi == Doigt.HAUT);
        } else if (a == android.view.MotionEvent.ACTION_CANCEL) pouce.debut();
    }

    /** Pouce vers le haut = sourate suivante, vers le bas = précédente. */
    private void glisser(boolean versLeHaut) {
        if (BuildConfig.ESSAI && !modeChaines && !coranYaqin && !CoranLecteur.existe() && !AppuiWhatsApp.videoLance) return;      // rien à faire glisser : une main qui passe n'ouvre pas Nour
        if (ecoute) return;
        if (modeChaines) {
            sensChaine = versLeHaut ? 1 : -1;
            teleSOuvre = false;
            annoncerEtJouer(Chaines.courante() + sensChaine);
            return;
        }
        if (coranYaqin) {
            if (!Lecteur.accesNotifs(this)) { ouvrirReglageNotifs(); return; }
            if (versLeHaut) Lecteur.suivante(this); else Lecteur.precedente(this);
            face.setEntendu((versLeHaut ? "Coran → sourate suivante" : "Coran → sourate précédente")
                    + (Lecteur.controleur(this) == null ? " (accès notif. NON)" : ""));
            return;
        }
        if (!CoranLecteur.existe()) {
            // TikTok / YouTube en cours : on y retourne et on passe à la vidéo suivante
            if (retourVideo(s -> s.glisserDoigt(versLeHaut))) return;
            dire("Dites d'abord : TikTok, ou Coran.", null);
            return;
        }
        int n = CoranLecteur.sourateCourante() + (versLeHaut ? 1 : -1);
        if (n < 1) n = 1;
        if (n > 114) n = 114;
        // Comme TikTok : pas d'annonce, la sourate démarre tout de suite
        commandeCoran = true;
        face.setEntendu("Coran → sourate " + n);
        getSharedPreferences("coran", MODE_PRIVATE).edit().putInt("sourate", n).apply();
        try { if (tts != null) tts.stop(); } catch (Exception ignored) { }
        CoranLecteur.jouer(this, n);
    }

    // ------------------------------------------------------------------ le doigt gardé posé une ou deux secondes ouvre Nour (demande de son fils, 30 décembre 2026)
    private final Appui appui = new Appui(new Appui.Ecran() {
        @Override public boolean rienEnCours() { return ouvrirait() && !modeChaines && !coranYaqin && !CoranLecteur.existe(); }
        @Override public void dans(Runnable r, long ms) { ui.postDelayed(r, ms); }
        @Override public void annuler(Runnable r) { ui.removeCallbacks(r); }
        /** Le doigt est resté posé assez longtemps : une vibration nette, et elle s'ouvre tout de suite, sans attendre qu'il se lève. */
        @Override public void ouvrir() {
            Sons.ouvre(MainActivity.this);
            Journal.note(MainActivity.this, "doigt gardé posé " + secondesAppui() + " s : Nour s'ouvre");
            toucher();
        }
    });
    /** Une seconde, ou deux si le fils l'a choisi dans le menu. */
    private int secondesAppui() { return getSharedPreferences("conversation", MODE_PRIVATE).getInt("appui", 1) == 2 ? 2 : 1; }
    private float enMm(float px) { return px * 25.4f / Math.max(1, getResources().getDisplayMetrics().xdpi); }

    private long froleA = 0;
    private boolean vibreAppui = false;
    /** Pendant la télé ou le Coran : l'appui a assez duré, une vibration, elle peut lever le doigt. */
    private final Runnable appuiSenti = () -> { vibreAppui = true; Sons.senti(this); };
    private boolean ouvrirait() {
        AppuiWhatsApp tel = AppuiWhatsApp.instance;
        return BuildConfig.ESSAI && seule() && vocal == null && !vocalAttend && !lecture && !(live != null && live.actif()) && !(tel != null && tel.enAppelOuSonne());
    }
    /** Rien n'est en cours : ce toucher ouvrirait la discussion. Il faut un vrai appui, pas une main qui frôle l'écran. Un appel, un rappel, ou Nour qui parle : le moindre toucher compte, comme avant. */
    private boolean frole(android.view.View v, android.view.MotionEvent e) {
        if (!ouvrirait()) return false;
        float d = getResources().getDisplayMetrics().density, loin = Math.max(Math.abs(e.getX() - doigtX), Math.abs(e.getY() - doigtY));
        boolean main = e.getTouchMajor() > 30f / 25.4f * getResources().getDisplayMetrics().xdpi || loin > 48 * d || Doigt.auBord(doigtX, v.getWidth(), d);
        long leve = e.getEventTime();
        if (!main && Doigt.expres(leve - e.getDownTime(), froleA == 0 ? -1 : leve - froleA)) { froleA = 0; if (!vibreAppui) Sons.senti(this); return false; }
        froleA = main ? 0 : leve;
        face.setEntendu("Appuyez un peu plus longtemps, jusqu'à la vibration.");
        Journal.note(this, "écran frôlé : rien");
        return true;
    }

    private void toucher() {
        AppuiWhatsApp tel = AppuiWhatsApp.instance;
        if (BuildConfig.ESSAI && tel != null) {                      // appli de test : un appel passe avant tout, même si Sofia parle
            if (tel.vientDeRepondre(doigtA)) return;                 // deux touchers de suite : on ne raccroche pas
            if (tel.sonne()) { couperPourAppel(); tel.decrocher(); return; }
            if (tel.etatAppel() == AppelVue.APPEL) { if (!tel.joue(null)) tel.raccrocher(); return; }
        }
        if (vocal != null) { finirVocal(); return; }                 // le message vocal est fini : il part
        if (vocalAttend) { apresParole.clear(); arreterVoix(); commencerVocal(vocalPour); return; }      // elle connaît déjà la phrase : le bip tout de suite
        if (vocalPour != null) return;                               // le bip est en train de sonner
        if (arreterLecture()) return;                                // un toucher arrête la lecture des messages
        if (live != null && live.actif()) { live.arreter(null); return; }
        if (conv != null && conv.actif()) {
            if (BuildConfig.ESSAI) { conv.toucher(); return; }       // appli de test : elle se tait et le micro se ferme
            conv.arreter(null); return;
        }
        AppuiWhatsApp sv = AppuiWhatsApp.instance;     // ça sonne : toucher = décrocher
        if (sv != null && sv.sonne()) { sv.decrocher(); return; }
        if (RappelService.actif()) {                   // un rappel sonne : toucher = elle a entendu, Sofia prend la suite
            String quoi = RappelService.texte();
            RappelService.entendu();
            if (!cleIA().isEmpty() && Chaines.internet(this)) demarrerConversation("Un rappel vient de sonner et Hajja a touché l'écran. Dis seulement, en français : "
                    + "« D'accord. C'est l'heure : " + quoi + ". » Puis tais-toi et écoute-la.");
            else face.setEntendu("Rappel entendu ✓");
            return;
        }
        if (BuildConfig.ESSAI && ecoute && !ecouteChaine && !cleIA().isEmpty() && Chaines.internet(this)) {      // l'écran vient de se rallumer et le téléphone écoute déjà : un seul toucher suffit pour parler avec Nour
            arreterEcoute();
            CoranLecteur.baisser(false);
            micropNeuf();
            demarrerConversation();
            return;
        }
        if (ecoute && ecouteChaine) {              // toucher encore = annuler, la chaîne reprend
            arreterEcoute();
            ecouteChaine = false;
            reprendreTele();
            return;
        }
        if (BuildConfig.ESSAI && !ecoute && !cleIA().isEmpty() && Chaines.internet(this)
                && (modeChaines || coranYaqin || CoranLecteur.existe())) {   // appli de test : pause, et on parle à Gemini
            String quoi = modeChaines ? "la chaîne " + Chaines.LISTE[Chaines.courante()].nom : "le Coran";
            if (modeChaines) pauseTele();
            else if (coranYaqin) Lecteur.pause(this);
            else CoranLecteur.pause();
            sonEnPause = true;
            pauseA = SystemClock.uptimeMillis();
            demarrerConversation("Hajja a mis " + quoi + " en pause pour te parler (si elle veut le réécouter, utilise reprendre_son). "
                    + Conversation.APRES_ARRET);
            return;
        }
        if (!ecoute && modeChaines) {              // télé : toucher = elle va dire une commande
            if (!aPermission(Manifest.permission.RECORD_AUDIO)) { arreterChaines(); return; }
            pauseTele();                           // le micro ne doit pas entendre la télé
            ecouteChaine = true;
            face.setEntendu("Télé : suivante · précédente · La Mecque · télé algérienne · stop");
            essaisMicro = 0;
            ecouter();
            return;
        }
        if (!ecoute && coranYaqin) {               // Coran (Yaqin) : toucher = pause / reprise
            Lecteur.pauseOuLecture(this);
            return;
        }
        // Coran en cours : toucher = pause, toucher encore = reprise
        if (!ecoute && CoranLecteur.existe()) {
            if (CoranLecteur.enLecture()) CoranLecteur.pause();
            else CoranLecteur.reprendre();
            return;
        }
        if (BuildConfig.ESSAI && !ecoute) { demarrerConversation(); return; }   // appli de test : on discute avec Gemini
        ecouterMaintenant();
    }

    // ================================================================ APPLI DE TEST : conversation avec Gemini
    private volatile Conversation conv;                // lue aussi par le logo animé, dans son fil à lui
    private long silenceJusqua = 0;
    private final java.util.ArrayDeque<String> memoire = new java.util.ArrayDeque<>();   // dernières phrases échangées
    private boolean reprendreApres = false;     // une action a fait sortir de l'appli : on reprendra en revenant
    private long actionA = 0;
    private boolean sonEnPause = false;         // télé / Coran mis en pause pour parler
    private static final String LIGNE_COUPEE = "La ligne a coupé";
    private static final long PAUSE_MS = 2 * 60_000L;
    private long pauseA = -PAUSE_MS;            // quand la télé, le Coran ou la vidéo a été mis en pause
    private long videoVueA = -60_000;           // une vidéo jouait encore quand on a ouvert Nour
    private String videoEnPause = null;         // TikTok / YouTube mis en pause pour parler

    /** Vérifie qu'aucune vidéo ne joue encore derrière ; sinon on envoie « pause » (2 essais). */
    private void verifierVideoArretee(int essai) {
        ui.postDelayed(() -> {
            android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
            if (am == null || !am.isMusicActive() || modeChaines || CoranLecteur.enLecture() || BuildConfig.ESSAI && !visible) return;
            am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE));
            am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE));
            face.setEntendu("Vidéo encore active : pause envoyée");
            if (essai < 2) verifierVideoArretee(essai + 1);
        }, 900);
    }

    private String dateDiscussion = null;              // écrite devant la première phrase de chaque discussion
    private void retenir(String ligne) {
        if (!QuiParle.hajja()) return;            // les discussions avec le reste de la famille ne vont pas dans la mémoire de Hajja
        if (ligne.length() > 300) ligne = ligne.substring(0, 300) + "…";
        if (dateDiscussion != null) { memoire.addLast(dateDiscussion); dateDiscussion = null; }
        memoire.addLast(ligne);
        while (memoire.size() > 300) memoire.removeFirst();
        getSharedPreferences("conversation", MODE_PRIVATE).edit().putString("memoire", String.join("\n", memoire)).apply();
    }

    private final StringBuilder entenduTampon = new StringBuilder();   // Gemini envoie ses phrases en petits morceaux
    private void viderEntendu() {
        if (entenduTampon.length() > 0) retenir("Hajja : " + entenduTampon.toString().trim());
        entenduTampon.setLength(0);
    }

    /** « Je ne trouve pas Untel », « je ne peux pas l'appeler » : Google relisait ces phrases à chaque discussion et refusait d'essayer encore, même une fois la fiche corrigée. */
    static List<String> sansEchecs(java.util.Collection<String> lignes) {
        List<String> l = new ArrayList<>();
        for (String x : lignes)
            if (x.startsWith("La dame :") && Darja.echec(x)) continue;
            else if (!x.startsWith("La dame :") || !norm(x).matches(".* (trouve|trouver|peux|arrive|existe|connais|plusieurs|quelle personne|quel contact) .*") || !norm(x).matches(".* (contacts?|appel|appeler|appelle|personnes?|trouve|trouver|plusieurs) .*")) l.add(x);
        return l;
    }
    /** Les anciens ordres, et les réponses qui vont avec, ne sont plus relus à Google : il les prenait pour des ordres à faire (TikTok d'il y a dix minutes, un appel déjà passé).
     *  Les vraies discussions restent. */
    static List<String> sansOrdres(java.util.Collection<String> lignes) {
        List<String> l = new ArrayList<>();
        String date = null;
        boolean dansOrdre = false, question = false;                  // question : Nour venait de demander « lequel ? », « je l'appelle ? »
        for (String x : lignes) {
            if (x.startsWith("---")) { date = x; dansOrdre = question = false; continue; }
            boolean elle = x.startsWith("Hajja :");
            String t = x.substring(x.indexOf(':') + 1).trim();
            if (elle) {
                dansOrdre = Conversation.pourNour(t) || Darja.ordre(t) || OrdreSimple.admin(t) || question && t.split("\\s+").length <= 8;
                question = false;
            } else if (x.startsWith("La dame :") && (Darja.annonce(t) || norm(t).matches(".* (j ouvre|je mets|j appelle|je lance|voila|c est ouvert|voulez vous (l )?(appeler|envoyer|que j)|quelle personne|vous voulez (l )?appeler) .*"))) dansOrdre = true;
            if (dansOrdre) { question = !elle && (t.contains("?") || t.contains("؟")); continue; }
            if (date != null) { l.add(date); date = null; }
            l.add(x);
        }
        return l;
    }
    private void chargerMemoire() {
        if (!memoire.isEmpty()) return;
        String m = getSharedPreferences("conversation", MODE_PRIVATE).getString("memoire", "");
        for (String l : m.split("\n")) if (!l.trim().isEmpty()) memoire.addLast(l);
    }
    private Contact appelPrepare = null;
    private boolean videoPrepare = false;
    private String moyenPrepare = "whatsapp";
    private long appelPrepareA = 0;

    /** Prend la clé Gemini copiée (presse-papier). Vrai si elle a été trouvée et enregistrée. */
    private boolean cleDepuisPressePapier() {
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip() || cm.getPrimaryClip().getItemCount() == 0) return false;
            String copie = String.valueOf(cm.getPrimaryClip().getItemAt(0).coerceToText(this)).trim();
            if (!copie.startsWith("AIza") || copie.length() < 30 || copie.contains(" ")) return false;
            getSharedPreferences("ia", MODE_PRIVATE).edit().putString("cle", copie).apply();
            face.setEntendu("Clé Gemini trouvée et enregistrée ✓");
            return true;
        } catch (Exception e) { return false; }
    }

    private boolean fenetreCle = false;
    private long fenetreCleFermeeA = 0;

    /** Appli de test sans clé : dès qu'elle est à l'écran, on prend la clé copiée, sinon on ouvre la fenêtre. */
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) { pleinEcran(); montrerMots(); }
        if (BuildConfig.ESSAI) {
            vueA = focus ? SystemClock.uptimeMillis() : 0;
            AppuiWhatsApp sv = AppuiWhatsApp.instance;
            if (focus && sv != null) sv.nourVue();
        }
        if (!BuildConfig.ESSAI || !focus || !cleIA().isEmpty() || fenetreCle) return;
        if (cleDepuisPressePapier()) { dire("J'ai trouvé la clé, c'est enregistré. Gardez le doigt sur l'écran pour parler avec moi.", null); return; }
        if (SystemClock.uptimeMillis() - fenetreCleFermeeA < 4000) return;
        ui.postDelayed(() -> { if (cleIA().isEmpty() && !fenetreCle && hasWindowFocus()) demanderCleIA(); }, 500);
    }

    private void demarrerConversation() { demarrerConversation(null); }

    /** debut : ce que Gemini doit dire en premier (null = saluer). */
    private void demarrerConversation(String debut) {
        if (RappelService.actif()) RappelService.entendu();
        if (!aPermission(Manifest.permission.RECORD_AUDIO)) {
            demanderPermissions();
            if (BuildConfig.ESSAI) { AppuiWhatsApp.vibrer(this); ui.postDelayed(() -> direVite("Je ne peux pas vous entendre. Il manque l'autorisation du micro. Demandez à votre fils."), 600); }
            return;
        }
        if (cleIA().isEmpty()) {
            if (cleDepuisPressePapier()) {
                dire("J'ai trouvé la clé, c'est enregistré. Gardez le doigt sur l'écran pour parler avec moi.", null);
                return;
            }
            face.setEntendu("Pas de clé : copiez-la sur aistudio.google.com/apikey (deux carrés), puis revenez ici et gardez le doigt sur l'écran.");
            demanderCleIA();
            dire("Il faut la clé Gemini. Copiez-la sur le site de Google, puis revenez ici et gardez le doigt sur l'écran.", null);
            return;
        }
        if (!Chaines.internet(this)) { if (BuildConfig.ESSAI) AppuiWhatsApp.vibrer(this); dire(Darja.SANS_INTERNET, this::ecouterMaintenant); return; }
        Journal.note(this, "on parle à Nour" + (verrouille(this) ? " (téléphone verrouillé)" : ""));
        String aSavoir = "";
        final boolean seule = debut != null && debut.contains(Conversation.SEULE);
        if (BuildConfig.ESSAI && debut != null && debut.contains(Conversation.APRES_ARRET)) {      // pas de phrase : elle le sait, un bip, et elle écoute
            aSavoir = debut.replace(Conversation.APRES_ARRET, "").replace(Conversation.SEULE, "").trim();
            debut = null;
            if (conv != null && conv.actif()) { conv.interrompre(); return; }
        }
        if (BuildConfig.ESSAI && conv != null && conv.actif()) {      // jamais deux à la fois : c'est la même discussion qui continue
            if (debut != null && !debut.isEmpty() && !conv.demander(debut)) conv.commencerPar(debut);
            return;
        }
        final boolean suite = "".equals(debut) || aSavoir.startsWith(LIGNE_COUPEE);      // Google a coupé au milieu : c'est la même discussion
        if (!suite) {                                                 // un nouvel appui : rien de ce qui attendait avant ne doit partir maintenant
            appelPrepare = null; videoPrepare = false; smsPour = null; rappelPrepare = null;
            ordre = ""; entenduTampon.setLength(0);
            if (aSavoir.isEmpty() && SystemClock.uptimeMillis() - pauseA > PAUSE_MS) { videoEnPause = null; sonEnPause = false; }      // une vidéo mise en pause il y a longtemps revenait quand on refermait Nour
        }
        final boolean media = !aSavoir.isEmpty() || sonEnPause || videoEnPause != null || modeChaines || SystemClock.uptimeMillis() - videoVueA < 30_000;      // TikTok, YouTube, la télé, le Coran : pas de phrase
        AppuiWhatsApp.annoncer(null);
        CoranLecteur.avant = null;
        SofiaDit.arreter();
        arreterVoix();
        face.setEtat(FaceView.PARLE);
        chargerMemoire();
        Conversation.profil = getSharedPreferences("conversation", MODE_PRIVATE).getString("profil", "");
        Conversation.souvenirs = String.join("\n", souvenirs());
        Conversation.parler = String.join("\n", corrections());
        String contexte = String.join("\n", suite ? sansEchecs(memoire) : sansOrdres(sansEchecs(memoire))) + (aSavoir.isEmpty() ? "" : "\n(À savoir, n'en parle pas de toi-même : " + aSavoir + ")");
        final Conversation[] moi = new Conversation[1];
        if (!"".equals(debut)) dateDiscussion = "--- " + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM, HH 'h' mm", Locale.FRANCE)) + " ---";
        Conversation.suite = suite;
        moi[0] = conv = new Conversation(this, cleIA(), contexte, debut, new Conversation.Ecouteur() {
            final StringBuilder dit = new StringBuilder();
            String etat = "";
            @Override public void etat(String t) { etat = t; face.setEntendu("[" + t + "]"); }
            @Override public void parole(String t) {
                viderEntendu();
                dit.append(t);
                String d = dit.toString();
                face.setEntendu("[" + etat + "] " + (d.length() > 160 ? d.substring(d.length() - 160) : d));
            }
            @Override public void entendu(String t) {
                if (dit.length() > 0) retenir("La dame : " + dit);
                dit.setLength(0);
                face.setEntendu("[" + etat + "] Hajja : " + t);
                if (OrdreSimple.admin(t)) { ouvrirReglages(); return; }      // le fils : réglages (jamais via Gemini)
                entenduTampon.append(t);
                if (BuildConfig.ESSAI) surveillerOrdre(moi[0], t);
            }
            @Override public void compris(List<String> textes) {
                for (String t : textes) {
                    if (OrdreSimple.admin(t)) { ouvrirReglages(); return; }
                    String[] o = OrdreSimple.commande(t, nomsChaines());
                    if (o != null) { ordreDirect(moi[0], o, "le téléphone"); return; }
                }
            }
            @Override public ArrayList<String> motsAttendus() {
                ArrayList<String> l = new ArrayList<>(java.util.Arrays.asList("TikTok", "YouTube", "WhatsApp", "Chemsou", "Coran", "administrateur", "télévision", "chaîne algérienne", "chaînes algériennes"));
                for (int i = 0; i < Chaines.LISTE.length; i++) if (Chaines.permise(MainActivity.this, i)) l.add(Chaines.LISTE[i].nom);
                return l;
            }
            @Override public void pasPourElle() { entenduTampon.setLength(0); }
            @Override public void outil(String nom, org.json.JSONObject args, java.util.function.Consumer<String> rep) {
                if (dejaFait == moi[0]) { rep.accept("C'est déjà fait. Ne dis rien."); return; }      // l'ordre simple est parti sans l'attendre
                if (moi[0].rienEntendu() && AGIT.contains(nom)) {      // personne n'a parlé depuis l'appui : ce ne peut être qu'un ancien ordre
                    ui.postDelayed(() -> {                            // l'écriture de ce qu'elle a dit arrive parfois juste après
                        if (conv != moi[0] || !moi[0].actif()) return;
                        if (!moi[0].rienEntendu()) { outil(nom, args, rep); return; }
                        Journal.note(MainActivity.this, "ancien ordre refusé (" + nom + ") : personne n'a parlé depuis l'appui");
                        rep.accept("Refusé : Hajja n'a encore rien demandé depuis qu'elle a appuyé. C'est un ancien ordre, déjà fait. Ne dis rien et attends qu'elle parle.");
                    }, 1200);
                    return;
                }
                outilA = SystemClock.uptimeMillis();
                Journal.note(MainActivity.this, "Google utilise l'outil " + nom);
                executerOutil(nom, args, r -> { if (BuildConfig.ESSAI) noterResultat(r); rep.accept(r); });
            }
            @Override public void fini(String raison) {
                viderEntendu();
                if (dit.length() > 0) retenir("La dame : " + dit);
                if (conv != null && conv != moi[0]) return;             // une autre discussion a déjà pris la suite
                if (!"duree".equals(raison)) QuiParle.retourHajja();      // prochaine discussion : Hajja, douce et respectueuse
                conv = null;
                if (raison != null && !"action".equals(raison)) Journal.note(MainActivity.this, "discussion finie : " + raison);
                EcouteService.arreter(MainActivity.this);
                if ("duree".equals(raison)) { demarrerConversation(""); return; }   // Google coupe à 15 min : on reprend sans rien dire
                if ("repos".equals(raison)) { face.setEntendu("Nour se repose. Gardez le doigt sur l'écran pour parler."); if (BuildConfig.ESSAI) verifierFermeture(null, 0); return; }
                if (BuildConfig.ESSAI && raison != null && raison.startsWith("coupure") && visible && reconnexionPermise()) {
                    face.setEntendu("La ligne a coupé, je reviens…");
                    reconnecter(raison, SystemClock.uptimeMillis() + 10_000);
                    return;
                }
                face.setEtat(FaceView.REPOS);
                if ("quitte".equals(raison)) { verifierFermeture(RETOUR, 0); return; }
                if (raison == null && BuildConfig.ESSAI && !sonEnPause && videoEnPause == null) verifierFermeture(null, 0);
                if (raison == null && sonEnPause) { sonEnPause = false; reprendreSon(); }   // au revoir : la télé / le Coran reprend
                if (raison == null && videoEnPause != null) { videoEnPause = null; retourVideo(AppuiWhatsApp::reprendreVideo); }   // au revoir : la vidéo reprend
                if (raison == null || "action".equals(raison)) return;
                direPanne(raison);
            }
        });
        if (BuildConfig.ESSAI && debut == null) {
            AppuiWhatsApp tel = AppuiWhatsApp.instance;
            String bonjour = Accueil.pour(this, media || tel != null && tel.enAppelOuSonne());
            preparerAccueil();
            conv.accueillir(bonjour);
        }
        if (seule) conv.ouverteSeule();
        conv.demarrer();
        EcouteService.demarrer(this);
    }

    private long coupureA = 0;
    private int coupuresLigne = 0;
    /** Deux fois par minute au plus : jamais une boucle si Google refuse. */
    private boolean reconnexionPermise() {
        long now = SystemClock.uptimeMillis();
        if (now - coupureA > 60_000) coupuresLigne = 0;
        coupureA = now;
        return ++coupuresLigne <= 2;
    }
    /** La ligne a coupé pendant la discussion : elle revient toute seule, avec le son « vous pouvez parler ». Une petite vibration pendant l'attente. */
    private void reconnecter(final String raison, final long limite) {
        ui.postDelayed(() -> {
            AppuiWhatsApp tel = AppuiWhatsApp.instance;
            if (conv != null || ecoute || !visible || RappelService.actif() || tel != null && tel.enAppelOuSonne()) return;      // elle a déjà touché, ou un appel passe avant
            if (Chaines.internet(this)) {
                Journal.note(this, "la ligne a coupé : je me reconnecte");
                demarrerConversation(LIGNE_COUPEE + " un instant pendant que vous parliez. " + Conversation.SEULE + Conversation.APRES_ARRET);
                return;
            }
            if (SystemClock.uptimeMillis() > limite) { face.setEtat(FaceView.REPOS); direPanne(raison); return; }
            Sons.senti(this);
            reconnecter(raison, limite);
        }, 1000);
    }

    /** La discussion s'est arrêtée sans qu'on le veuille : le double son, puis une phrase. */
    private void direPanne(final String raison) {
        face.setEntendu("Conversation arrêtée : " + raison);
        if (BuildConfig.ESSAI) AppuiWhatsApp.vibrer(this);
        final Runnable suite = () -> {
            if (conv != null || ecoute) return;                      // elle a déjà touché de nouveau
            if (!"duree".equals(raison)) panneGeminiJusqua = SystemClock.uptimeMillis() + 60_000;   // panne : l'ancienne voix peut prévenir
            if ("cle".equals(raison)) dire("La clé Gemini ne marche pas. Demandez à votre fils.", null);
            else if (raison.startsWith("micro")) dire("Je n'arrive pas à vous entendre, le micro ne marche pas.", null);
            else if ("duree".equals(raison)) dire("On a bien parlé. Gardez le doigt sur l'écran pour reparler.", null);
            else if (raison.startsWith("connexion") || raison.startsWith("coupure"))
                ecouterMaintenant();                                       // aucune phrase : la vibration est déjà partie, et le téléphone écoute les ordres simples
            else dire("La conversation s'est arrêtée.", null);
        };
        if (BuildConfig.ESSAI) ui.postDelayed(suite, 600); else suite.run();          // le double son d'abord, la phrase après
    }

    /** « TikTok », et rien d'autre : si Google a entendu mais n'a rien fait une seconde et demie après, l'application l'ouvre elle-même. */
    private long outilA = 0, ordreA = 0;
    private String ordre = "";
    private Runnable filet = null;
    private Conversation dejaFait = null;
    private List<String> nomsChaines() {
        List<String> l = new ArrayList<>();
        for (Chaines.Chaine c : Chaines.LISTE) { l.addAll(java.util.Arrays.asList(c.mots)); l.add(c.nom); }
        return l;
    }
    /** Un ordre tout simple, juste après le toucher : il part tout de suite, sans attendre la réponse de Google. */
    private void ordreDirect(final Conversation c, final String[] o, String qui) {
        if (conv != c || !c.actif() || !c.premier() || dejaFait == c) return;
        Journal.note(this, qui + " a compris « " + (o[2].isEmpty() ? "télévision" : o[2]) + " » : je le fais tout de suite");
        dejaFait = c;
        try { executerOutil(o[0], new org.json.JSONObject().put(o[1], o[2]), x -> { }); } catch (Exception ignored) { }
        if (c.actif() && !c.bientotFinie()) dejaFait = null; else outilA = SystemClock.uptimeMillis();      // ça n'a pas pu se faire : Google, qui a entendu aussi, s'en occupe et l'explique
    }
    /** Google a écrit l'ordre : dès qu'elle a fini de parler, il part. */
    private void directQuandFini(final Conversation c, final String[] o) {
        filet = () -> {
            if (conv != c || !c.actif() || outilA >= ordreA) return;
            if (!c.calme()) { ui.postDelayed(filet, 40); return; }
            ordreDirect(c, o, "Google");
        };
        ui.postDelayed(filet, 60);
    }
    private void surveillerOrdre(final Conversation c, String morceau) {
        long now = SystemClock.uptimeMillis();
        if (now - ordreA > 4000 || outilA > ordreA) ordre = "";          // une nouvelle phrase
        ordre += morceau;
        ordreA = now;
        if (filet != null) ui.removeCallbacks(filet);
        if (OrdreSimple.admin(ordre)) { ordre = ""; ouvrirReglages(); return; }      // le mot est arrivé en plusieurs morceaux
        final String[] direct = c.premier() ? OrdreSimple.commande(ordre, nomsChaines()) : null;
        if (direct != null) { directQuandFini(c, direct); return; }
        final boolean cheikh = Cheikh.demande(ordre);
        final String appli = cheikh ? Cheikh.NOM : OrdreSimple.appli(ordre);
        if (appli == null) return;
        filet = () -> {
            if (conv != c || !c.actif() || outilA >= ordreA) return;
            if (!c.calme()) { ui.postDelayed(filet, 60); return; }
            Journal.note(this, "Google a compris « " + appli + " » mais ne l'ouvre pas : je l'ouvre");
            outilA = SystemClock.uptimeMillis();
            try { executerOutil(cheikh ? Cheikh.OUTIL : "ouvrir_application", new org.json.JSONObject().put("nom", appli), x -> { }); } catch (Exception ignored) { }
        };
        ui.postDelayed(filet, c.attendReponse() ? 1500 : 300);      // au milieu d'une discussion, un ordre tout simple part aussi tout de suite
    }

    // ------------------------------------------------------------------ le téléphone est verrouillé derrière Nour
    /** Nour se montre par-dessus l'écran verrouillé (bouton du côté). Une autre application, non : il faut d'abord le déverrouiller. */
    static boolean verrouille(android.content.Context c) {
        KeyguardManager km = (KeyguardManager) c.getSystemService(KEYGUARD_SERVICE);
        return km != null && km.isKeyguardLocked();
    }
    /** Sans code : il s'ouvre tout de suite, sans rien demander. Avec un code ou une empreinte : Android les demande. */
    void deverrouiller(final Runnable ok, final Runnable non) {
        KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (km == null || !km.isKeyguardLocked()) { ok.run(); return; }
        final boolean code = km.isDeviceLocked();
        Journal.note(this, "téléphone verrouillé" + (code ? " (avec un code)" : "") + " : on le déverrouille d'abord");
        final boolean[] fait = {false};
        km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
            private void finir(boolean oui) {
                if (fait[0]) return;
                fait[0] = true;
                Journal.note(MainActivity.this, oui ? "déverrouillé" : "resté verrouillé");
                if (oui) ui.postDelayed(ok, 120); else { non.run(); if (conv == null) direVite("Le téléphone est verrouillé."); }
            }
            @Override public void onDismissSucceeded() { finir(true); }
            @Override public void onDismissCancelled() { finir(false); }
            @Override public void onDismissError() { ui.postDelayed(() -> finir(!verrouille(MainActivity.this)), 400); }
        });
        if (code) ui.postDelayed(() -> { if (!fait[0] && conv == null && visible) direVite("Déverrouillez le téléphone."); }, 1800);
    }

    /** Arrête la conversation (micro libéré), puis fait l'action qui sort de l'écran ou fait du son. */
    private void apresConversation(Runnable action) { apresConversation(action, true); }

    /** sortDeLAppli : TikTok, YouTube, appel… → on reprendra la conversation quand elle revient. */
    /** Une commande simple (« TikTok ») : aucune phrase, une petite vibration, et ça s'ouvre. Si Nour parlait, elle se tait : l'ordre passe avant (Samy, 31 décembre 2026). */
    private void sansPhrase(final Runnable action, final boolean sortDeLAppli) {
        if (!BuildConfig.ESSAI || conv == null) { apresConversation(action, sortDeLAppli); return; }
        AppuiWhatsApp.vibrer(this);
        sortir(action, sortDeLAppli);
    }

    private long voixFinieA = 0;                                     // la fin de son ordre, pour mesurer (journal)
    private void sortir(Runnable action, boolean sortDeLAppli) {
        voixFinieA = conv == null ? 0 : conv.finVoixA();
        if (voixFinieA > 0) Journal.note(this, "vitesse : action lancée " + (SystemClock.uptimeMillis() - voixFinieA) + " ms après la fin de sa voix");
        if (conv != null) conv.arreter("action");
        sonEnPause = false;
        silenceJusqua = SystemClock.uptimeMillis() + 8000;
        reprendreApres = sortDeLAppli;
        actionA = SystemClock.uptimeMillis();
        action.run();
    }

    /** Un message du téléphone (batterie) pendant une discussion : c'est elle qui le dit, entre deux phrases. */
    boolean direDansLaDiscussion(String t) {
        return conv != null && conv.actif() && conv.demander("MESSAGE DU TÉLÉPHONE : dis seulement, d'une voix neutre et polie, sans rien ajouter : « " + t + " » Puis tais-toi et écoute-la.");
    }

    private void apresConversation(Runnable action, boolean sortDeLAppli) {
        if (conv != null) conv.bientotFini();
        final long debut = SystemClock.uptimeMillis();
        final Runnable[] attendre = new Runnable[1];
        attendre[0] = () -> {                                 // laisser Gemini finir sa phrase (« Voilà, je t'ouvre TikTok »), même longue
            boolean fini = conv == null || !conv.actif() || conv.annonceFinie(debut, SystemClock.uptimeMillis());
            if (!fini) { ui.postDelayed(attendre[0], 150); return; }
            if (conv != null) conv.arreter("action");
            sonEnPause = false;
            silenceJusqua = SystemClock.uptimeMillis() + 8000;
            reprendreApres = sortDeLAppli;
            actionA = SystemClock.uptimeMillis();
            action.run();
        };
        ui.postDelayed(attendre[0], 400);
    }

    /** Remet la télé / la radio / le Coran mis en pause pour parler. */
    private void reprendreSon() {
        if (modeChaines) reprendreTele();
        else if (coranYaqin) Lecteur.pauseOuLecture(this);
        else if (CoranLecteur.existe()) CoranLecteur.reprendre();
    }

    /** Exécute VRAIMENT l'outil demandé par Gemini, vérifie, et renvoie le vrai résultat. */
    /** La phrase de réussite : préparée tout de suite, dite seulement quand c'est vraiment fait. */
    private void bientot(String phrase) {
        AppuiWhatsApp.annoncer(phrase);
        if (!cleIA().isEmpty()) SofiaDit.preparer(this, cleIA(), phrase);
    }

    /** Les outils qui font vraiment quelque chose. */
    private static final java.util.Set<String> AGIT = new java.util.HashSet<>(java.util.Arrays.asList("appeler", "confirmer_appel", "vocal_whatsapp", "preparer_sms", "confirmer_sms", "lire_messages", "appels_manques",
            "ouvrir_application", "chercher_youtube", "chercher_tiktok", Cheikh.OUTIL, "coran", "mettre_chaine", "lire_sourate", "reprendre_son", "regarder", "programmer_rappel", "confirmer_rappel", "supprimer_rappel", "tasbih"));
    private void executerOutil(String nom, org.json.JSONObject a, java.util.function.Consumer<String> rep) {
        face.setEntendu("Outil → " + nom + " " + a);
        try {
            if (BuildConfig.ESSAI && a.has("nom")) a.put("nom", Arabe.nom(a.optString("nom", "")));      // « الحاجّة » : le reste de l'application connaît « Hajja »
            if (BuildConfig.ESSAI && Darja.arabe(a.optString("nom", ""))) {      // un nom d'application ou de chaîne écrit en arabe
                String n = a.optString("nom", ""), x = nom.equals("ouvrir_application") ? OrdreSimple.appli(n) : nom.equals("mettre_chaine") ? OrdreSimple.tele(n, nomsChaines()) : null;
                if (x != null) a.put("nom", x);
            }
            if (BuildConfig.ESSAI && (nom.equals("ouvrir_application") || nom.equals("mettre_chaine") || nom.startsWith("chercher_"))) {      // « Chemsou », par un autre chemin
                String cle = nom.startsWith("chercher_") ? "recherche" : "nom";
                if (Cheikh.demande(a.optString(cle, ""))) { executerOutil(Cheikh.OUTIL, new org.json.JSONObject(), rep); return; }
                else if (cle.equals("recherche")) a.put(cle, Cheikh.recherche(a.optString(cle, "")));
            }
            switch (nom) {
                case Cheikh.OUTIL: {
                    if (AppuiWhatsApp.instance == null) { rep.accept(DEMANDER_FILS); return; }
                    final String pkg = tiktokInstalle();
                    if (pkg == null) { rep.accept("TikTok n'est pas installé sur ce téléphone."); return; }
                    rep.accept("Ses vidéos arrivent. Ne dis rien.");
                    bientot(AppuiWhatsApp.trouveCheikh());
                    sansPhrase(() -> mettreCheikh(pkg), false);
                    return;
                }
                case "appeler": {
                    String qui = a.optString("nom", "");
                    String dem = norm(a.optString("moyen", "whatsapp"));
                    String moyen = dem.contains("tel") ? "telephone" : "whatsapp";
                    boolean enVideo = dem.contains("video") || dem.contains("visio");
                    if (enVideo) moyen = "whatsapp";
                    if (BuildConfig.ESSAI && (!aPermission(Manifest.permission.READ_CONTACTS) || moyen.equals("telephone") && !aPermission(Manifest.permission.CALL_PHONE))) { Journal.note(this, "appel : il manque l'autorisation " + (aPermission(Manifest.permission.READ_CONTACTS) ? "Téléphone" : "Contacts")); rep.accept(DEMANDER_FILS); return; }
                    appelPrepare = null; videoPrepare = false;            // nom introuvable, puis « oui » : on n'appelle surtout pas la personne d'avant
                    {
                        String plus = nomComplet(qui, entenduTampon.toString());
                        if (!plus.equals(qui) && contactProche(plus, false, true) instanceof Contact) { qui = plus; a.put("nom", plus); }
                    }
                    Object r = chercherContact(norm(qui), "whatsapp".equals(moyen));
                    if (r == null && "whatsapp".equals(moyen)) r = chercherContact(norm(qui), false);
                    if (r == null && relireContacts(nom, a, rep)) return;
                    r = mieux(r, qui, false);
                    if (r instanceof Contact) {
                        appelPrepare = (Contact) r;
                        moyenPrepare = ((Contact) r).waId < 0 ? "telephone" : moyen;
                        videoPrepare = enVideo && ((Contact) r).waId >= 0;
                        appelPrepareA = android.os.SystemClock.uptimeMillis();
                        rep.accept("Contact trouvé : " + appelPrepare.nom + " (" + moyenPrepare + (videoPrepare ? " AVEC vidéo" : " sans vidéo") + ")"
                                + (((Contact) r).waId < 0 && "whatsapp".equals(moyen) ? ", il n'a pas WhatsApp donc appel normal" : "")
                                + (motsDuNom(norm(qui)).size() > 1 && !memeNom(qui, appelPrepare) ? ". ATTENTION, ce n'est pas exactement le nom demandé : dis que tu ne trouves pas « " + qui + " » et demande si c'est " + appelPrepare.nom + " qu'elle veut" : "")
                                + ". Demande à Hajja de confirmer en disant le nom complet, puis appelle confirmer_appel si elle dit oui.");
                    } else if (r instanceof String) {
                        rep.accept(plusieurs((String) r));
                    } else {
                        rep.accept(introuvable(qui, "dans le téléphone"));
                    }
                    return;
                }
                case "vocal_whatsapp": {
                    String qui = a.optString("nom", "");
                    Object r = chercherContact(norm(qui), true);
                    if (r == null && relireContacts(nom, a, rep)) return;
                    {
                        final Object avant = r;
                        r = mieux(r, qui, true);
                        if (r instanceof Contact && (r != avant || motsDuNom(norm(qui)).size() > 1 && !memeNom(qui, (Contact) r))) { rep.accept("Un contact s'écrit presque pareil : " + ((Contact) r).nom + ". Demande à Hajja si c'est bien lui. Si oui, refais vocal_whatsapp avec exactement ce nom."); return; }      // le message partirait sans autre question
                    }
                    if (r instanceof String) { rep.accept(plusieurs((String) r)); return; }
                    if (r == null) { rep.accept(introuvable(qui, "avec WhatsApp")); return; }
                    final Contact c = (Contact) r;
                    if (c.waId < 0 || numeroWhatsApp(c) == null) { rep.accept(c.nom + " n'a pas WhatsApp. Propose un SMS."); return; }
                    if (!AppuiWhatsApp.enMarche) { rep.accept(DEMANDER_FILS); return; }
                    rep.accept("L'application enregistre le message pour " + c.nom + ". Ne dis rien.");
                    sortir(() -> dicterVocal(c), false);             // tout de suite : Gemini n'a pas le temps d'annoncer un envoi qui n'a pas eu lieu
                    return;
                }
                case "preparer_sms": {
                    String qui = a.optString("nom", ""), texte = a.optString("texte", "").trim();
                    smsPour = null;
                    if (!aPermission(Manifest.permission.SEND_SMS)) { rep.accept(DEMANDER_FILS); return; }
                    Object r = chercherContact(norm(qui), false);
                    if (r == null && relireContacts(nom, a, rep)) return;
                    r = mieux(r, qui, false);
                    if (r instanceof String) { rep.accept(plusieurs((String) r)); return; }
                    if (r == null) { rep.accept(introuvable(qui, "dans le téléphone")); return; }
                    Contact c = (Contact) r;
                    if (!Messages.portable(c.tel)) { rep.accept("Le numéro de " + c.nom + " ne peut pas recevoir de SMS (téléphone fixe)."); return; }
                    if (texte.isEmpty()) { rep.accept("Le message est vide : demande à Hajja ce qu'il faut écrire."); return; }
                    smsPour = c;
                    smsTexte = texte;
                    smsA = SystemClock.uptimeMillis();
                    rep.accept("SMS prêt pour " + c.nom + " : « " + texte + " ». Relis-le à Hajja mot pour mot, demande si tu l'envoies, puis confirmer_sms si elle dit oui.");
                    return;
                }
                case "confirmer_sms": {
                    if (smsPour == null || SystemClock.uptimeMillis() - smsA > 180_000) { smsPour = null; rep.accept("Aucun SMS préparé : utilise d'abord preparer_sms."); return; }
                    final Contact c = smsPour;
                    smsPour = null;                                  // un seul envoi
                    envoyerSms(c, smsTexte, rep);
                    return;
                }
                case "lire_messages": {
                    String quoi = norm(a.optString("quoi", ""));
                    boolean wa = !quoi.contains("sms") || quoi.contains("whatsapp"), sms = !quoi.contains("whatsapp") || quoi.contains("sms");
                    boolean peutSms = aPermission(Manifest.permission.READ_SMS), peutWa = Notifs.permis(this);
                    if (!(sms && peutSms) && !(wa && peutWa)) { rep.accept(DEMANDER_FILS); return; }
                    final List<Messages.Msg> l = Messages.recus(this, sms, wa, a.optBoolean("encore", false), this::nomDuNumero);
                    String manque = sms && !peutSms ? " (Les SMS ne sont pas autorisés sur ce téléphone.)" : wa && !peutWa ? " (Les messages WhatsApp ne sont pas autorisés sur ce téléphone.)" : "";
                    if (l.isEmpty()) { rep.accept("Aucun nouveau message." + manque); return; }
                    rep.accept("L'application lit les messages elle-même. Ne dis rien.");
                    sansPhrase(() -> lireMessages(l), false);
                    return;
                }
                case "appels_manques": {
                    boolean journal = aPermission(Manifest.permission.READ_CALL_LOG);
                    if (!journal && !Notifs.permis(this)) { rep.accept(DEMANDER_FILS); return; }
                    rep.accept(Messages.appelsManques(this, journal, this::nomDuNumero)
                            + (journal ? "" : " (Les appels normaux ne sont pas autorisés sur ce téléphone : seulement WhatsApp.)"));
                    return;
                }
                case "confirmer_appel": {
                    if (appelPrepare == null || android.os.SystemClock.uptimeMillis() - appelPrepareA > 120_000) {
                        rep.accept("Aucun appel préparé : utilise d'abord l'outil appeler.");
                        return;
                    }
                    final Contact c = appelPrepare;
                    final boolean wa = "whatsapp".equals(moyenPrepare);
                    final boolean vid = videoPrepare;
                    appelPrepare = null;
                    videoPrepare = false;
                    rep.accept((vid ? "Appel vidéo" : "Appel") + " en cours de lancement vers " + c.nom + ". Ne dis rien : l'application le dira quand l'appel sera vraiment parti.");
                    bientot("Voilà, j'appelle " + c.nom + ", " + SofiaDit.nom + ".");
                    sansPhrase(() -> {
                        if (wa) appelWhatsApp(c, vid); else appelTelephone(c);
                        if (BuildConfig.ESSAI && AppuiWhatsApp.instance == null && (wa || aPermission(Manifest.permission.CALL_PHONE)))
                            verifierAppelSansAcces("Voilà, j'appelle " + c.nom + ", " + SofiaDit.nom + ".", SystemClock.uptimeMillis() + 15_000);
                    }, true);
                    return;
                }
                case "ouvrir_application": {
                    String n = norm(a.optString("nom", ""));
                    String[][] permis = {{"youtube", "com.google.android.youtube", "YouTube"}, {"whatsapp", "com.whatsapp", "WhatsApp"},
                            {"tiktok", "com.zhiliaoapp.musically", "TikTok"}, {"viber", "com.viber.voip", "Viber"}};
                    for (String[] x : permis) if (n.contains(x[0]) || n.replace(" ", "").contains(x[0])) {
                        if (x[0].equals("tiktok") && getPackageManager().getLaunchIntentForPackage(x[1]) == null) x[1] = "com.ss.android.ugc.trill";      // l'autre TikTok
                        if (getPackageManager().getLaunchIntentForPackage(x[1]) == null) { rep.accept(x[2] + " n'est pas installé sur ce téléphone."); return; }
                        rep.accept(x[2] + " est en train de s'ouvrir. Ne dis rien.");
                        bientot(SofiaDit.ouvert());
                        boolean video = x[0].equals("youtube") || x[0].equals("tiktok");
                        sansPhrase(() -> { ouvrirAppli(x[1], x[2]); SofiaDit.siGardee(this, cleIA(), SofiaDit.jouvre(x[2])); }, !video);
                        return;
                    }
                    if (BuildConfig.ESSAI) {                      // comme l'ancienne Assistant Maman : toutes les applications du téléphone
                        Appli x = chercherAppli(n);
                        if (x == null) x = chercherAppliApprox(n);
                        if (x == null) { rep.accept("Aucune application de ce nom sur ce téléphone. Demande à Hajja de redire le nom."); return; }
                        final Appli y = x;
                        rep.accept(y.nom + " est en train de s'ouvrir. Ne dis rien.");
                        bientot(SofiaDit.ouvert());
                        sansPhrase(() -> { ouvrirAppli(y.pkg, y.nom); SofiaDit.siGardee(this, cleIA(), SofiaDit.jouvre(y.nom)); }, true);
                        return;
                    }
                    rep.accept("Cette application n'est pas autorisée. Autorisées : YouTube, WhatsApp, TikTok, Viber.");
                    return;
                }
                case "chercher_youtube": {
                    final String q = a.optString("recherche", "").trim();
                    if (q.isEmpty()) { rep.accept("Il manque ce qu'il faut chercher."); return; }
                    if (getPackageManager().getLaunchIntentForPackage("com.google.android.youtube") == null) { rep.accept("YouTube n'est pas installé."); return; }
                    rep.accept("Recherche YouTube lancée : " + q + ". Ne dis rien.");
                    bientot(SofiaDit.voila("YouTube"));
                    sansPhrase(() -> rechercher("youtube", q), false);
                    return;
                }
                case "chercher_tiktok": {
                    final String q = a.optString("recherche", "").trim();
                    if (q.isEmpty()) { rep.accept("Il manque ce qu'il faut chercher."); return; }
                    if (AppuiWhatsApp.instance == null) { rep.accept(DEMANDER_FILS); return; }
                    rep.accept("Recherche TikTok lancée : " + q + ". Ne dis rien.");
                    bientot(AppuiWhatsApp.rechercheTiktok());
                    sansPhrase(() -> rechercher("tiktok", q), false);
                    return;
                }
                case "coran": {
                    String quoi = norm(a.optString("action", ""));
                    if (quoi.contains("telecharg")) {
                        int deja = CoranLecteur.nbLocales(this);
                        if (deja >= 114) { rep.accept("Le Coran entier est déjà dans le téléphone, il marche sans internet."); return; }
                        if (!CoranLecteur.wifi(this)) { rep.accept("Il faut le wifi pour télécharger le Coran. Rien n'a commencé."); return; }
                        CoranLecteur.telecharger(this, etat -> face.setEntendu("Téléchargement du Coran : " + etat));
                        rep.accept("Le téléchargement a commencé avec le wifi (" + deja + " sourates sur 114 déjà là). Ça peut prendre une heure. Il faut laisser Nour ouverte.");
                        return;
                    }
                    if (quoi.contains("arret")) {
                        CoranLecteur.arreter();
                        if (!modeChaines) sonEnPause = false;
                        rep.accept("Le Coran est arrêté.");
                        return;
                    }
                    int n = CoranLecteur.existe() ? CoranLecteur.sourateCourante() : CoranLecteur.derniere(this);
                    if (quoi.contains("suivant")) n++; else if (quoi.contains("precedent")) n--;
                    if (n < 1 || n > 114) { rep.accept(n < 1 ? "C'est déjà la première sourate." : "C'est déjà la dernière sourate."); return; }
                    final int k = n;
                    rep.accept("La sourate " + CoranLecteur.nom(k) + " se lance. Ne dis rien.");
                    sansPhrase(() -> lireSourate(k), false);
                    return;
                }
                case "mettre_chaine": {
                    String q = a.optString("nom", "");
                    majDz();
                    int ch = q.isEmpty() ? Chaines.derniere(this) : Chaines.chercher(this, q);
                    redonnerTele(ch);
                    if (Chaines.nbPermises(this) == 0 || ch >= 0 && !Chaines.permise(this, ch) && DzTv.bouton(Chaines.LISTE[ch].id) != null && !Chaines.dz) {
                        String r = raisonTele();
                        Journal.note(this, "télé impossible : " + r);
                        rep.accept("La télé ne se met pas. Dis seulement : « " + r + " »");
                        return;
                    }
                    if (q.isEmpty() && ch >= 0 && !Chaines.permise(this, ch)) ch = -1;
                    if (ch >= 0 && !Chaines.permise(this, ch)) { rep.accept(Chaines.LISTE[ch].nom + " n'est pas disponible. Propose une autre chaîne."); return; }
                    final int k = ch >= 0 ? ch : Chaines.prochaineQuiMarche(this, Chaines.derniere(this), 1);
                    if (Chaines.parDz(this, k)) rep.accept("La chaîne " + Chaines.LISTE[k].nom + " se prépare, elle n'est PAS encore prête. "
                            + "Ne dis rien : l'application le dira avec ta voix quand la chaîne démarrera.");
                    else rep.accept("La chaîne " + Chaines.LISTE[k].nom + " se lance. Ne dis rien : l'application le dira quand le son sera là.");
                    final boolean toutes = CatalogueTV.algeriennes(q) && Chaines.LISTE[k].groupe.startsWith("Algérie");
                    sansPhrase(() -> {
                        ouvrirChaine(k);
                        if (modeChaines) SofiaDit.siGardee(this, cleIA(), SofiaDit.jeMets(toutes ? "les chaînes algériennes" : Chaines.LISTE[k].nom));
                    }, false);
                    return;
                }
                case "lire_sourate": {
                    final int n = a.optInt("numero", 0);
                    if (n < 1 || n > 114) { rep.accept("Numéro de sourate invalide (1 à 114)."); return; }
                    rep.accept("La sourate " + CoranLecteur.nom(n) + " se lance. Ne dis rien.");
                    sansPhrase(() -> lireSourate(n), false);
                    return;
                }
                case "regler_volume": {
                    android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
                    int max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC);
                    String act = a.optString("action", "").toLowerCase(Locale.ROOT);
                    int cible;
                    int avant = am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC);
                    if (act.startsWith("plus")) cible = Math.min(max, avant + Math.max(1, max / 5));
                    else if (act.startsWith("moins")) cible = Math.max(1, avant - Math.max(1, max / 5));
                    else cible = Math.max(1, Math.min(max, Math.round(a.optInt("niveau", 50) * max / 100f)));
                    am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, cible, 0);
                    int apres = am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC);   // on relit : vrai résultat
                    if (BuildConfig.ESSAI) {                    // la voix de Sofia change aussi, tout de suite
                        int v0 = Conversation.volumeVoix(this);
                        int v1 = act.startsWith("plus") ? changerVoix(20, am) : act.startsWith("moins") ? changerVoix(-20, am)
                                : changerVoix(a.optInt("niveau", 50) - v0, null);
                        rep.accept("Ta voix est réglée à " + v1 + " pour cent (avant : " + v0 + "). Vidéos et Coran : " + Math.round(apres * 100f / max) + " pour cent."
                                + (v1 == v0 ? " C'est déjà la limite." : ""));
                        return;
                    }
                    rep.accept("Volume réglé à " + Math.round(apres * 100f / max) + " pour cent (avant : " + Math.round(avant * 100f / max) + ").");
                    return;
                }
                case "heure_et_date": {
                    java.time.ZonedDateTime z = java.time.ZonedDateTime.now();
                    String d = z.format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM yyyy, HH 'heures' mm", Locale.FRANCE));
                    String h = "";
                    try {
                        java.time.chrono.HijrahDate hd = java.time.chrono.HijrahDate.now();
                        h = " Date de l'hégire : " + hd.get(java.time.temporal.ChronoField.DAY_OF_MONTH) + " du mois "
                                + hd.get(java.time.temporal.ChronoField.MONTH_OF_YEAR) + ", année " + hd.get(java.time.temporal.ChronoField.YEAR) + ".";
                    } catch (Exception ignored) { }
                    rep.accept("Nous sommes le " + d + "." + h);
                    return;
                }
                case "regarder": {
                    if (conv == null) { rep.accept("Erreur : pas de conversation."); return; }
                    if (!aPermission(Manifest.permission.CAMERA)) {
                        requestPermissions(new String[]{Manifest.permission.CAMERA}, 2);
                        rep.accept("PAS OUVERTE : la caméra n'est pas encore autorisée. Dis à Hajja de demander à son fils d'autoriser la caméra. Ne décris rien.");
                        return;
                    }
                    SharedPreferences pr = getSharedPreferences("ia", MODE_PRIVATE);
                    boolean premiere = !pr.getBoolean("averti", false);
                    if (premiere) pr.edit().putBoolean("averti", true).apply();
                    final boolean deja = conv.regarde();
                    conv.ouvrirYeux(a.optString("quoi", ""), a.optString("cherche", ""), a.optBoolean("guider", false));
                    final String objet = a.optString("cherche", "").trim();
                    if (!objet.isEmpty() && !a.optBoolean("guider", false)) {
                        rep.accept((deja ? "" : "La caméra s'ouvre. ") + "Dis seulement : « D'accord, on cherche. " + (deja ? "" : "Tenez le téléphone droit devant vous, et tournez doucement. Quand ça bipe plus vite, vous approchez.") + " »"
                                + (premiere ? " Ajoute : « Je peux me tromper, gardez votre canne. »" : "") + " Puis attends les messages [YEUX] : ils te diront de la guider, une phrase courte à la fois. "
                                + "Si elle dit qu'elle l'a trouvé, ou stop : outil arreter_regarder.");
                        return;
                    }
                    if (deja) { rep.accept("La caméra est déjà ouverte, tu continues de regarder. Ne dis rien, attends le message [YEUX]."); return; }
                    rep.accept("La caméra s'ouvre. Ne dis RIEN avant le message [YEUX] : tu ne vois pas encore. Quand il arrive, réponds."
                            + (premiere ? " Cette fois, finis par : « Je peux me tromper, gardez votre canne. »" : ""));
                    return;
                }
                case "arreter_regarder": {
                    if (conv != null) conv.fermerYeux();
                    rep.accept("La caméra est fermée.");
                    return;
                }
                case "reprendre_son": {
                    if (videoEnPause != null) {
                        final String v = videoEnPause;
                        videoEnPause = null;
                        rep.accept(v + " reprend. Ne dis rien.");
                        bientot(SofiaDit.voila(v));
                        sansPhrase(() -> { if (!retourVideo(AppuiWhatsApp::reprendreVideo)) rater(v + " ne peut pas reprendre."); }, false);
                        return;
                    }
                    if (!sonEnPause) { rep.accept("Il n'y avait rien en pause."); return; }
                    rep.accept("Le son reprend. Ne dis rien.");
                    sansPhrase(() -> {
                        if (!modeChaines && !coranYaqin && CoranLecteur.existe()) {
                            ui.postDelayed(() -> parlerSeule(SofiaDit.voila("le Coran"), 600, () -> conv == null && !ecoute && CoranLecteur.existe(), this::reprendreSon), 400);      // la discussion finit de se fermer
                            return;
                        }
                        if (modeChaines) {                                       // la phrase d'abord, le direct ensuite : jamais l'une sur l'autre
                            final int jeton = jetonChaine;
                            ui.postDelayed(() -> parlerSeule(SofiaDit.voila(Chaines.LISTE[Chaines.courante()].nom), 0, () -> conv == null && !ecoute && modeChaines && jeton == jetonChaine, this::reprendreSon), 400);
                            return;
                        }
                        reprendreSon();
                    }, false);
                    return;
                }
                case "changer_langue": {
                    final boolean fr = norm(a.optString("langue", "")).contains("fr");
                    Darja.regler(this, !fr);
                    phrasesPretes = false; phrasesEssais = 0;        // ses petites phrases se préparent dans l'autre langue, plus tard
                    Journal.note(this, "elle parle maintenant en " + (fr ? "français" : "arabe algérien"));
                    rep.accept(fr ? "C'est fait. À partir de maintenant, parle UNIQUEMENT en français simple, en disant « vous », même si tes consignes disent darija. Dis seulement : « D'accord, je parle français. »"
                            : "C'est fait. À partir de maintenant, parle UNIQUEMENT en darija algérienne, même si tes consignes disent français. Dis seulement : « صحّ، نهدر معاك بالعربية. »");
                    return;
                }
                case "retenir_info": {
                    String info = a.optString("info", "").replace('\n', ' ').trim();
                    if (info.isEmpty()) { rep.accept("Il manque l'information."); return; }
                    if (info.length() > 250) info = info.substring(0, 250);
                    java.util.List<String> l = souvenirs();
                    if (!l.contains(info)) l.add(info);
                    while (l.size() > 400) l.remove(0);
                    garderSouvenirs(l);
                    rep.accept("Retenu pour toujours : " + info);
                    return;
                }
                case "qui_parle": {
                    viderEntendu();
                    rep.accept(QuiParle.changer(a.optString("nom", "")));
                    return;
                }
                case "retenir_parler": {
                    String c = a.optString("correction", "").replace('\n', ' ').trim();
                    if (c.isEmpty()) { rep.accept("Il manque la correction."); return; }
                    if (c.length() > 200) c = c.substring(0, 200);
                    java.util.List<String> l = corrections();
                    if (!l.contains(c)) l.add(c);
                    while (l.size() > 60) l.remove(0);
                    garderCorrections(l);
                    rep.accept("Retenu pour toujours : " + c + ". Parle comme ça dès maintenant.");
                    return;
                }
                case "oublier_info": {
                    java.util.List<String> l = souvenirs();
                    int k = trouverSouvenir(l, a.optString("info", ""));
                    String efface = k >= 0 ? l.remove(k) : null;
                    if (k >= 0) garderSouvenirs(l);
                    effacerDiscussion();
                    rep.accept(efface != null ? "Effacé : " + efface + ". N'en reparle plus."
                            : "Aucun souvenir enregistré ne correspond. Les dernières discussions sont effacées. N'en reparle plus.");
                    return;
                }
                case "programmer_rappel": {
                    Rappels.R r = new Rappels.R();
                    r.quoi = a.optString("quoi", "").trim();
                    r.quoiAr = a.optString("quoi_arabe", "").trim();
                    r.date = a.optString("date", "").trim();
                    int dans = a.optInt("dans_minutes", 0);
                    if (dans > 0) {
                        java.time.LocalDateTime t = java.time.LocalDateTime.now().plusMinutes(dans).plusSeconds(30);
                        r.h = t.getHour(); r.m = t.getMinute(); r.date = t.toLocalDate().toString();
                    } else {
                        int[] h = Rappels.heure(a.optString("heure", ""));
                        if (h == null) { rep.accept("Il manque l'heure. Demande à Hajja à quelle heure."); return; }
                        r.h = h[0]; r.m = h[1];
                    }
                    if (r.quoi.isEmpty()) { rep.accept("Il manque ce qu'il faut rappeler."); return; }
                    if (Rappels.prochain(r, java.time.ZonedDateTime.now()) < 0) { rep.accept("Cette date est déjà passée ou illisible. Redemande."); return; }
                    rappelPrepare = r;
                    rappelPrepareA = SystemClock.uptimeMillis();
                    rep.accept("PAS ENCORE enregistré : " + r.phrase() + ". Répète-le à Hajja et demande si c'est bien ça, puis confirmer_rappel si elle dit oui.");
                    return;
                }
                case "confirmer_rappel": {
                    if (rappelPrepare == null || SystemClock.uptimeMillis() - rappelPrepareA > 120_000) { rep.accept("Aucun rappel préparé : utilise d'abord programmer_rappel."); return; }
                    Rappels.R r = rappelPrepare;
                    rappelPrepare = null;
                    rep.accept(Rappels.ajouter(this, r) ? "Rappel enregistré : " + r.phrase() + "."
                            : "Le rappel n'a PAS pu être enregistré (heure passée, ou alarmes interdites sur ce téléphone). Dis-le à Hajja et qu'il faut demander à Kamal.");
                    return;
                }
                case "tasbih": {
                    if (conv == null) { rep.accept("Erreur : pas de conversation."); return; }
                    boolean reprise = a.optBoolean("reprendre", false) && Conversation.tasbihAReprendre();
                    conv.lancerTasbih(reprise ? null : Tasbih.programme(a.optString("quoi", ""), a.optInt("nombre", 0), Tasbih.takbir(this)), a.optBoolean("lent", false));
                    rep.accept(reprise ? "On reprend où vous étiez. Dis seulement : « On continue. » L'application te dira ensuite quoi dire."
                            : "C'est parti. Dis seulement : « Bismillah, on y va ensemble. » L'application te dira ensuite quoi dire, et c'est elle qui compte.");
                    return;
                }
                case "heures_priere": {
                    rep.accept(Prieres.texte(java.time.ZonedDateTime.now()));
                    return;
                }
                case "lister_rappels": {
                    StringBuilder s = new StringBuilder();
                    for (Rappels.R r : Rappels.liste(this)) s.append("n° ").append(r.id).append(" : ").append(r.phrase()).append(". ");
                    rep.accept(s.length() == 0 ? "Aucun rappel enregistré." : s.toString());
                    return;
                }
                case "supprimer_rappel": {
                    int id = a.optInt("numero", -1);
                    for (Rappels.R r : Rappels.liste(this)) if (r.id == id) {
                        if (!a.optBoolean("confirme", false)) { rep.accept("PAS supprimé : demande d'abord à Hajja si elle veut vraiment supprimer « " + r.phrase() + " »."); return; }
                        Rappels.supprimer(this, id);
                        rep.accept("Rappel supprimé : " + r.phrase() + ".");
                        return;
                    }
                    rep.accept("Ce numéro n'existe pas : utilise lister_rappels.");
                    return;
                }
                case "terminer_conversation": {
                    if (conv != null) conv.bientotFini();
                    rep.accept("Conversation terminée.");
                    ui.postDelayed(() -> { if (conv != null) conv.arreter(null); }, 3500);   // le temps de dire au revoir
                    return;
                }
                default:
                    rep.accept("Outil inconnu.");
            }
        } catch (Exception e) {
            rep.accept("Erreur : " + e.getClass().getSimpleName() + ". Dis à Hajja que ça n'a pas marché.");
        }
    }

    /** Rouvre TikTok / YouTube (si elle l'avait lancé par la voix) puis fait l'action. */
    private boolean retourVideo(java.util.function.Consumer<AppuiWhatsApp> action) {
        String pkg = AppuiWhatsApp.dernierVideo;
        if (!AppuiWhatsApp.videoLance || pkg == null) return false;
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) return false;
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!BuildConfig.ESSAI) try { startActivity(i); } catch (Exception e) { return false; }
        face.setEntendu("Retour sur la vidéo");
        AppuiWhatsApp.derriere("appli", pkg, () -> {
            if (BuildConfig.ESSAI) try { startActivity(i); } catch (Exception e) { AppuiWhatsApp.pasOuvert(); return; }
            ui.postDelayed(() -> {
                AppuiWhatsApp s = AppuiWhatsApp.instance;
                if (s != null) { s.majTete(); s.glisserPlusTard(action); }
            }, 1200);
        });
        return true;
    }

    private void ecouterMaintenant() {
        if (coranYaqin && !ecoute) Lecteur.pause(this);   // le micro ne doit pas entendre la récitation
        if (ecoute) {               // toucher pendant l'écoute = annuler
            arreterEcoute();
            CoranLecteur.baisser(false);
            arreterVoix();
            return;
        }
        if (!aPermission(Manifest.permission.RECORD_AUDIO)) {
            demanderPermissions();
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            dire("La reconnaissance vocale n'est pas disponible sur ce téléphone.", null);
            return;
        }
        apresParole.clear();
        if (CoranLecteur.enLecture()) CoranLecteur.pause();   // le micro ne doit pas entendre la récitation
        // la dame dit sa phrase (« Salam aleykoum… »), puis on écoute
        arreterVoix();
        face.setEtat(FaceView.PARLE);
        essaisMicro = 0;
        if (premierToucherDuJour()) {
            // Une fois par jour (la journée commence à 4 h du matin) : « Salam alaikoum, al-hajja »
            if (video != null) video.parler(this::ecouter); else dire("Oui ?", this::ecouter);
        } else {
            direCourt(enArabe() ? "نعم يا " + Arabe.HAJJA + "؟" : "Oui, hajja ?", this::ecouter);
        }
    }

    private void ecouter() {
        if (rec == null) {
            rec = SpeechRecognizer.createSpeechRecognizer(this);
            rec.setRecognitionListener(new Ecouteur());
        }
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR");
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        dernierPartiel = null;
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
        ecoute = true;
        face.setEtat(FaceView.ECOUTE);
        rec.startListening(i);
    }

    private void arreterEcoute() {
        ecoute = false;
        if (rec != null) {
            try { rec.cancel(); } catch (Exception ignored) { }
        }
        face.setEtat(FaceView.REPOS);
    }

    private class Ecouteur implements RecognitionListener {
        { }
        @Override public void onReadyForSpeech(Bundle b) { }
        @Override public void onBeginningOfSpeech() { }
        @Override public void onRmsChanged(float v) { }
        @Override public void onBufferReceived(byte[] b) { }
        @Override public void onEndOfSpeech() { }
        @Override public void onPartialResults(Bundle b) {
            ArrayList<String> p = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (p != null && !p.isEmpty() && p.get(0) != null && !p.get(0).trim().isEmpty()) {
                dernierPartiel = p.get(0);
                face.setEntendu("… " + dernierPartiel);
            }
        }
        @Override public void onEvent(int t, Bundle b) { }

        @Override public void onError(int err) {
            CoranLecteur.baisser(false);
            if (ecouteChaine && dernierPartiel == null) {   // rien entendu : la chaîne reprend, sans rien dire
                ecouteChaine = false;
                ecoute = false;
                face.setEtat(FaceView.REPOS);
                reprendreTele();
                return;
            }
            ecoute = false;
            face.setEtat(FaceView.REPOS);
            if (dernierPartiel != null && (err == SpeechRecognizer.ERROR_NO_MATCH
                    || err == SpeechRecognizer.ERROR_SPEECH_TIMEOUT || err == SpeechRecognizer.ERROR_CLIENT)) {
                ArrayList<String> r = new ArrayList<>();
                r.add(dernierPartiel);
                dernierPartiel = null;
                traiterListe(r);
                return;
            }
            if (err == SpeechRecognizer.ERROR_NO_MATCH || err == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                dire("Je n'ai pas entendu.", null);
            } else if (err == SpeechRecognizer.ERROR_NETWORK || err == SpeechRecognizer.ERROR_NETWORK_TIMEOUT
                    || err == SpeechRecognizer.ERROR_SERVER) {
                dire(Darja.SANS_INTERNET, null);
            } else if (err == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                dire("Il faut autoriser le micro.", null);
            } else if (essaisMicro < 1) {
                // Micro occupé ou bloqué : on recommence tout seul une fois, sans rien dire
                essaisMicro++;
                face.setEntendu("micro : erreur " + err + " → nouvel essai");
                micropNeuf();
                libererGemini();
                ui.postDelayed(MainActivity.this::ecouter, 800);
            } else {
                face.setEntendu("micro : erreur " + err);
                dire("Petit problème.", null);
            }
        }

        @Override public void onResults(Bundle b) {
            CoranLecteur.baisser(false);
            ecoute = false;
            face.setEtat(FaceView.REPOS);
            ArrayList<String> res = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (res != null) res.removeIf(x -> x == null || x.trim().isEmpty());
            if ((res == null || res.isEmpty()) && dernierPartiel != null) {
                res = new ArrayList<>();
                res.add(dernierPartiel);
            }
            if (res == null || res.isEmpty()) {
                dire("Je n'ai pas compris.", null);
                return;
            }
            traiterListe(res);
        }
    }

    // ---------------------------------------------------------------- compréhension des commandes

    static String norm(String s) {
        String n = Normalizer.normalize(s.toLowerCase(Locale.FRANCE).replace("œ", "oe").replace("æ", "ae"), Normalizer.Form.NFD)      // « œ » n'est pas une lettre avec un accent : elle disparaissait
                
                .replaceAll("\\p{M}", "")
                .replaceAll("[^a-z0-9]", " ")
                .replaceAll("\\s+", " ").trim();
        return " " + n + " ";
    }

    private static boolean contientMot(String t, String mot) {
        return t.contains(" " + mot.trim() + " ");
    }

    private static String retirer(String t, String[] mots) {
        for (String m : mots) t = t.replace(" " + m + " ", " ");
        return t;
    }

    /**
     * Comprend une phrase et agit. Renvoie false si rien n'a été compris
     * (sauf si « dernierEssai » : on explique alors ce qui ne va pas).
     */
    private boolean traiter(String phrase, boolean dernierEssai) {
        String t = norm(phrase);

        // Changer la langue de Ghalia : « Arabe » ou « Français »
        String court = t.trim();
        if (court.matches("(en |parle |parle en |langue )?(arabe|arab|arabic|arbi|l arabe)")) {
            getSharedPreferences("voix", MODE_PRIVATE).edit().putString("langue", "ar").apply();
            face.setEntendu("Langue : arabe");
            arreterVoix();
            return true;
        }
        if (court.matches("(en |parle |parle en |langue )?(francais|france|fransais|le francais)")) {
            getSharedPreferences("voix", MODE_PRIVATE).edit().putString("langue", "fr").apply();
            face.setEntendu("Langue : français");
            arreterVoix();
            return true;
        }

        if (BuildConfig.ESSAI && (contientMot(t, "tasbih") || contientMot(t, "tesbih") || contientMot(t, "dhikr") || contientMot(t, "zikr") || contientMot(t, "dikr"))) {
            if (cleIA().isEmpty() || !Chaines.internet(this)) dire("Pour le tasbih avec Nour, il faut internet.", null);
            else demarrerConversation("Hajja vient de demander : « " + phrase + " ». Utilise tout de suite l'outil tasbih.");
            return true;
        }

        if (contientMot(t, "aide")) {
            dire("Dites : appel, puis le prénom. Ou : WhatsApp, puis le prénom. "
                    + "Ou le nom d'une application, comme TikTok ou YouTube. "
                    + "Pour chercher, dites : TikTok, puis ce que vous voulez voir. "
                    + (BuildConfig.ESSAI ? "Pour parler avec Nour, gardez le doigt sur l'écran, ou le bouton du côté appuyé. Pour la fermer, gardez le bouton du côté appuyé. " : "Pendant une vidéo, gardez le bouton volume plus appuyé, puis dites : suivant, pause ou retour. ")
                    + "Pour le Coran, dites : Coran, ou Coran puis le nom de la sourate. Pendant le Coran, touchez l'écran pour pause, touchez encore pour reprendre. Dites stop pour arrêter. "
                    + "Pour que la caméra vous dise ce qu'il y a autour, dites : regarde. "
                    + "Vous pouvez aussi demander l'heure.", null);
            return true;
        }
        if (t.contains(" diagnost") || contientMot(t, "verification") || contientMot(t, "test")) {
            int wa = 0;
            for (Contact c : contacts) if (c.waId >= 0) wa++;
            dire("J'ai trouvé " + contacts.size() + " contacts, dont " + wa + " avec WhatsApp.", null);
            return true;
        }
        if (contientMot(t, "heure")) {
            Calendar c = Calendar.getInstance();
            int min = c.get(Calendar.MINUTE);
            dire("Il est " + c.get(Calendar.HOUR_OF_DAY) + " heures" + (min > 0 ? " " + min : "") + ".", null);
            return true;
        }
        if (contientMot(t, "date") || t.contains(" quel jour ")) {
            String d = new java.text.SimpleDateFormat("EEEE d MMMM yyyy", Locale.FRANCE).format(new java.util.Date());
            dire("Nous sommes le " + d + ".", null);
            return true;
        }

        // ---- Télécharger le Coran (pour qu'il marche sans internet) ----
        if ((t.contains(" telecharg") || t.contains(" enregistre")) && (t.contains(" coran") || t.contains(" quran") || t.contains(" koran"))) {
            telechargerCoran();
            return true;
        }

        // ---- Pour le fils (mode administrateur) : choisir les chaînes favorites ----
        if (contientMot(t, "administrateur") || contientMot(t, "admin")
                || ((contientMot(t, "reglage") || contientMot(t, "reglages") || contientMot(t, "favorites") || contientMot(t, "favoris"))
                    && (t.contains(" chaine") || t.contains(" tele")))) {
            arreterChaines();
            adminTV();
            return true;
        }
        if ((contientMot(t, "tester") || contientMot(t, "teste")) && (t.contains(" chaine") || t.contains(" tele"))) {
            arreterChaines();
            face.messageFils("Test des chaînes en cours… (12 s maximum par chaîne)");
            dire("Je teste les chaînes. Patientez.", () -> Chaines.testerTout(this, rapport -> {
                face.setEntendu(rapport);
                int ok = 0; for (String l : rapport.split("\n")) if (l.startsWith("✓")) ok++;
                int avecFlux = 0; for (Chaines.Chaine c : Chaines.LISTE) if (c.type == 'A') avecFlux++;
                dire(ok + " chaînes lisibles sur " + avecFlux + ". Rien n'est activé : choisissez-les dans le mode administrateur.", null);
            }));
            return true;
        }

        // ---- Pour le fils : bilan des chaînes enlevées, et les remettre ----
        if ((contientMot(t, "bilan") || t.contains(" enlevee")) && (t.contains(" chaine") || t.contains(" tele") || t.contains(" radio"))) {
            String b = Chaines.bilan(this);
            face.setEntendu(b);
            int nb = Chaines.nbEnPanne(this);
            dire(Chaines.nbPermises(this) + " chaînes disponibles pour maman" + (nb > 0 ? ", " + nb + " en panne aujourd'hui" : "") + ". La liste est écrite à l'écran.", null);
            return true;
        }
        if (contientMot(t, "remettre") && (t.contains(" chaine") || t.contains(" tele") || t.contains(" radio"))) {
            Chaines.toutRemettre(this);
            dire("Toutes les chaînes sont remises.", null);
            return true;
        }

        // ---- Radio et télévision (pour maman c'est pareil : on écoute le son) ----
        {
            boolean motChaine = contientMot(t, "division") || contientMot(t, "radio") || contientMot(t, "radyo") || contientMot(t, "tele") || contientMot(t, "television")
                    || contientMot(t, "tv") || contientMot(t, "tele") || contientMot(t, "chaine") || contientMot(t, "chaines")
                    || contientMot(t, "tilifizion") || contientMot(t, "telfaza") || contientMot(t, "tlfaza")
                    || contientMot(t, "hatili") || contientMot(t, "mets") && Chaines.chercher(this, phrase) >= 0
                    || phrase.contains("تلفزيون") || phrase.contains("التلفزة") || phrase.contains("قناة") || phrase.contains("حطيلي");
            int ch = Chaines.chercher(this, phrase);
            boolean appel = t.contains(" appel") || t.contains(" whatsapp") || t.contains(" telephone") || t.contains(" message");
            String chId = ch >= 0 ? Chaines.LISTE[ch].id : "";
            boolean lieuSaint = ("makkah".equals(chId) || "madinah".equals(chId)) && !appel;   // La Mecque, Médine : pas besoin de dire « télé »
            if (motChaine || lieuSaint) {
                ouvrirChaine(ch >= 0 ? ch : Chaines.derniere(this));
                return true;
            }
        }

        // ---- Coran ----
        if (coranYaqin && (contientMot(t, "reprends") || contientMot(t, "reprend") || contientMot(t, "continue")
                || contientMot(t, "reprendre") || contientMot(t, "lecture"))) {
            Lecteur.lecture(this);
            return true;
        }
        if (contientMot(t, "stop") || contientMot(t, "arrete") || contientMot(t, "silence")) {
            android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
            if (coranYaqin || (am != null && am.isMusicActive())) {
                Lecteur.pause(this);
                coranYaqin = false;
                face.setEntendu("Coran arrêté");
                arreterVoix();
                return true;
            }
        }
        if (CoranLecteur.existe()) {
            if (contientMot(t, "stop") || contientMot(t, "arrete") || contientMot(t, "silence")) {
                CoranLecteur.arreter();          // arrêt complet : le toucher redevient « Oui ? »
                face.setEntendu("Coran arrêté");
                arreterVoix();
                return true;
            }
            if (contientMot(t, "pause")) {
                commandeCoran = true;
                CoranLecteur.pause();
                return true;
            }
            if (contientMot(t, "reprends") || contientMot(t, "reprend") || contientMot(t, "continue") || contientMot(t, "reprendre")) {
                commandeCoran = true;
                CoranLecteur.reprendre();
                return true;
            }
            if (t.contains(" suivant") && CoranLecteur.sourateCourante() < 114) { commandeCoran = true; lireSourate(CoranLecteur.sourateCourante() + 1); return true; }
            if (t.contains(" precedent") && CoranLecteur.sourateCourante() > 1) { commandeCoran = true; lireSourate(CoranLecteur.sourateCourante() - 1); return true; }
        }
        {
            String[] mots = t.trim().split(" ");
            int idx = -1;
            for (int k = 0; k < mots.length; k++) {
                String w = mots[k];
                boolean motCoran = w.equals("coran") || w.equals("courant") || w.equals("couran") || w.equals("courants")
                        || w.equals("koran") || w.equals("quran") || w.equals("qoran") || w.equals("kouran") || w.equals("corant")
                        || w.equals("corane") || w.equals("korane") || w.equals("curan") || w.equals("coranne")
                        || (w.length() >= 4 && ressemble(w, "coran") >= 0.75);
                if (motCoran) { idx = k; break; }
            }
            if (idx >= 0) {
                StringBuilder reste = new StringBuilder();
                for (int k = 0; k < mots.length; k++) if (k != idx) reste.append(mots[k]).append(' ');
                String r = retirer(" " + reste.toString().trim() + " ", MOTS_VIDES).trim();
                if (r.isEmpty() || r.equals("lis") || r.equals("mets") || r.equals("ecouter")) {
                    lireSourate(CoranLecteur.derniere(this));
                    return true;
                }
                int n = CoranLecteur.chercher(r);
                if (n > 0) { lireSourate(n); return true; }
                if (!dernierEssai) return false;
                dire("Je n'ai pas trouvé cette sourate. Dites par exemple : Coran Yassine.", null);
                return true;
            }
        }

        // ---- Clé Gemini (pour le fils) ----
        if (t.contains(" cle gemini ") || t.contains(" cle ia ")) { demanderCleIA(); return true; }
        // ---- Regarde : la caméra décrit ce qu'il y a autour (IA Gemini) ----
        if (contientMot(t, "regarde") || contientMot(t, "regarder") || contientMot(t, "regardes")
                || contientMot(t, "chouf") || contientMot(t, "chouff") || contientMot(t, "choufi") || contientMot(t, "chof")
                || contientMot(t, "camera") || contientMot(t, "gemini") || contientMot(t, "jemini")
                || t.contains(" ou je suis ") || t.contains(" qu est ce que je vois ")) {
            return regarder();
        }

        if (BuildConfig.ESSAI && Cheikh.demande(phrase)) {
            String p = tiktokInstalle();
            if (AppuiWhatsApp.instance == null) dire("Pour chercher dans TikTok, il faut activer l'accessibilité de " + NOM + ".", null);
            else if (p == null) dire("TikTok n'est pas installé.", null);
            else { bientot(AppuiWhatsApp.trouveCheikh()); mettreCheikh(p); }
            return true;
        }

        boolean whatsapp = false;
        for (String m : MOTS_WHATSAPP) if (t.contains(" " + m + " ")) { whatsapp = true; break; }
        if (!whatsapp) {
            String r = retirerApprox(retirer(t, MOTS_VIDES), "whatsapp", 0.7);
            if (r != null) { whatsapp = true; t = " " + r.trim() + " "; }
        }
        boolean appel = false;
        for (String m : MOTS_APPEL) if (contientMot(t, m)) { appel = true; break; }

        String reste = retirer(retirer(retirer(t, MOTS_WHATSAPP), MOTS_APPEL), MOTS_VIDES);
        reste = " " + reste.trim() + " ";

        // Appli de test : « WhatsApp vidéo Sabrina », « appel vidéo Sabrina »
        boolean enVideo = BuildConfig.ESSAI && (whatsapp || appel) && (contientMot(t, "video") || contientMot(t, "visio"));
        if (enVideo) {
            whatsapp = true;
            reste = " " + retirer(reste, new String[]{"video", "visio", "en"}).trim() + " ";
        }

        // 1) WhatsApp + prénom
        if (whatsapp) {
            if (reste.trim().isEmpty()) {
                return ouvrirAppli("com.whatsapp", "WhatsApp");
            }
            Object r = chercherContact(reste, true);
            if (r == null) r = chercherContact(reste, false);
            if (r instanceof Contact) {
                appelWhatsApp((Contact) r, enVideo);
                return true;
            }
            if (r instanceof String) { dire((String) r, null); return true; }
            if (!dernierEssai) return false;
            dire("Je ne trouve pas " + phrase.replaceAll("(?i)whats ?app", "").trim()
                    + " dans les contacts.", null);
            return true;
        }

        // 1b) Recherche dans TikTok ou YouTube : « TikTok voiture de luxe »
        String tt = t;
        for (String[] groupe : ALIAS) {
            for (int i = 1; i < groupe.length; i++) tt = tt.replace(" " + groupe[i] + " ", " " + groupe[0] + " ");
        }
        for (String app : new String[]{"tiktok", "youtube"}) {
            if (!tt.contains(" " + app + " ")) continue;
            String q = retirer(tt.replace(" " + app + " ", " "), MOTS_RECHERCHE).trim();
            if (q.startsWith("sur ")) q = q.substring(4);
            if (q.endsWith(" sur")) q = q.substring(0, q.length() - 4);
            if (q.equals("sur")) q = "";
            if (q.length() < 3) break;         // juste « TikTok » : on ouvre l'appli plus bas
            rechercher(app, q);
            return true;
        }

        // 1c) Pareil, avec un nom approximatif : « tic tac voiture de luxe », « you tub chats »
        {
            String sans = retirer(t, MOTS_RECHERCHE).trim();
            for (String app : new String[]{"tiktok", "youtube"}) {
                String q = retirerApprox(sans, app, 0.7);
                if (q == null) continue;
                q = q.trim();
                if (q.startsWith("sur ")) q = q.substring(4);
                if (q.endsWith(" sur")) q = q.substring(0, q.length() - 4);
                if (q.length() < 3 || q.equals("sur")) {
                    Appli a = chercherAppliApprox(app);
                    if (a != null) return ouvrirAppli(a.pkg, a.nom);
                    break;
                }
                rechercher(app, q);
                return true;
            }
        }

        // 2) Appel + prénom, ou prénom tout seul
        Object r = reste.trim().isEmpty() ? null : chercherContact(reste, false);
        if (r instanceof String) { dire((String) r, null); return true; }
        if (r instanceof Contact) {          // un contact trouvé : on l'appelle
            appelTelephone((Contact) r);
            return true;
        }
        Appli a = chercherAppli(t);

        // 3) Une application
        if (a == null) a = chercherAppliApprox(retirer(t, MOTS_VIDES));
        if (a != null) {
            return ouvrirAppli(a.pkg, a.nom);
        }

        if (!dernierEssai) return false;
        if (appel) {
            dire("Je ne trouve pas ce contact.", null);
        } else {
            dire("Je n'ai pas compris. Dites aide pour la liste.", null);
        }
        return true;
    }

    /**
     * Cherche un contact dans la phrase.
     * Renvoie un Contact, une phrase à dire (si plusieurs personnes ont le même prénom), ou null.
     */
    private Object chercherContact(String t, boolean whatsappSeulement) {
        if (BuildConfig.ESSAI) {
            for (String[] x : new String[][]{{"un", "1"}, {"une", "1"}, {"deux", "2"}, {"trois", "3"}})     // « Sabrina deux » = « Sabrina 2 »
                for (Contact c : contacts) if (c.cle.endsWith(" " + x[1] + " ") && t.contains(c.cle.substring(0, c.cle.length() - 2) + x[0] + " ")) t = t + c.cle.trim() + " ";
            // Nom complet (au moins deux mots) dans la phrase : c'est cette personne, même si elle n'a pas WhatsApp.
            // Sinon « WhatsApp Hocine Voisin » appelait l'autre Hocine, celui qui a WhatsApp.
            Contact exact = null;
            for (Contact c : contacts) {
                if (!c.cle.trim().contains(" ") || !t.contains(c.cle)) continue;
                if (exact == null || c.cle.length() > exact.cle.length() || (c.cle.equals(exact.cle) && exact.waId < 0 && c.waId >= 0)) exact = c;
            }
            if (exact != null) return exact;
        }
        List<Contact> liste = new ArrayList<>();
        for (Contact c : contacts) if (!whatsappSeulement || c.waId >= 0) liste.add(c);
        // a) nom complet présent dans la phrase : le plus long gagne
        Contact meilleur = null;
        int lg = 0;
        for (Contact c : liste) {
            if (c.cle.trim().isEmpty()) continue;
            if (t.contains(c.cle) && c.cle.length() > lg) { meilleur = c; lg = c.cle.length(); }
        }
        if (meilleur != null) return meilleur;

        // b) seulement le prénom (premier mot du nom)
        List<Contact> trouves = new ArrayList<>();
        for (Contact c : liste) {
            String[] mots = c.cle.trim().split(" ");
            if (mots.length > 0 && mots[0].length() >= 2 && contientMot(t, mots[0])) trouves.add(c);
        }
        // même nom en double (fiche téléphone + fiche WhatsApp) : ce n'est qu'une personne
        List<Contact> uniques = new ArrayList<>();
        for (Contact c : trouves) {
            boolean deja = false;
            for (Contact u : uniques) if (u.cle.equals(c.cle)) { deja = true; break; }
            if (!deja) uniques.add(c);
        }
        trouves = personnes(uniques);
        if (trouves.size() == 1) return trouves.get(0);
        if (trouves.size() > 1) {
            StringBuilder sb = new StringBuilder("J'ai trouvé plusieurs personnes : ");
            for (int i = 0; i < Math.min(3, trouves.size()); i++) {
                if (i > 0) sb.append(", ");
                sb.append(trouves.get(i).nom);
            }
            sb.append(". Gardez le doigt sur l'écran et dites le nom complet.");
            return sb.toString();
        }
        return null;
    }

    /** Pour le journal : où en est la demande, sans aucun nom. */
    private void noterResultat(String r) {
        if (r.startsWith("Contact trouvé")) Journal.note(this, "un contact trouvé : elle demande « oui »");
        else if (r.startsWith("Plusieurs contacts")) Journal.note(this, "plusieurs contacts : elle demande lequel");
        else if (r.startsWith("Un contact s'écrit presque pareil")) Journal.note(this, "un contact presque pareil : elle demande si c'est lui");
        else if (r.equals(DEMANDER_FILS)) Journal.note(this, "il manque une autorisation pour le faire");
    }
    private static String plusieurs(String r) {
        return "Plusieurs contacts possibles : " + r.replace("J'ai trouvé plusieurs personnes : ", "").replace(" Gardez le doigt sur l'écran et dites le nom complet.", "")
                + " Demande à Hajja lequel, en UNE question courte qui dit ces noms complets, tels quels. Si aucun n'est celui qu'elle a dit, dis d'abord que tu ne le trouves pas. Sa réponse est pour toi, même un seul mot (« le premier », un prénom, un surnom) : refais alors le même outil avec le nom complet, écrit comme dans cette liste.";
    }
    /** Deux fiches avec le même numéro : une seule personne. Et s'il reste plusieurs personnes, les lignes fixes sans WhatsApp ne comptent pas (Samy : « c'est qu'avec les portables »). */
    static List<Contact> personnes(List<Contact> l) {
        List<Contact> r = new ArrayList<>();
        for (Contact c : l) {
            int i = 0;
            while (i < r.size() && !memePersonne(r.get(i), c)) i++;
            if (i == r.size()) r.add(c);
            else if (r.get(i).waId < 0 && c.waId >= 0) r.set(i, c);        // celle qui a WhatsApp
        }
        if (r.size() < 2) return r;
        List<Contact> portables = new ArrayList<>();
        for (Contact c : r) if (c.waId >= 0 || c.mobile || !fixe(c.tel)) portables.add(c);
        return portables.isEmpty() ? r : portables;
    }
    private static boolean memePersonne(Contact a, Contact b) {
        if (a.waNum != null && !a.waNum.isEmpty() && a.waNum.equals(b.waNum)) return true;
        for (String f : a.fins) if (b.fins.contains(f)) return true;
        return false;
    }
    /** Ligne fixe française : 01 à 04, ou 09. */
    static boolean fixe(String tel) { return tel != null && tel.replaceAll("[^0-9+]", "").matches("(0|\\+33|0033)[12349][0-9]{8}"); }

    private volatile long contactsA = 0;
    /** Introuvable : la fiche vient peut-être d'être créée ou renommée. On relit les contacts une fois, puis on refait la demande. Faux : ils viennent déjà d'être lus. */
    private boolean relireContacts(final String outil, final org.json.JSONObject a, final java.util.function.Consumer<String> rep) {
        if (SystemClock.uptimeMillis() - contactsA < 5000 && contactsA != 0 || !aPermission(Manifest.permission.READ_CONTACTS)) return false;
        new Thread(() -> {
            contacts = lireContacts();
            contactsA = SystemClock.uptimeMillis();
            ui.post(() -> executerOutil(outil, a, rep));
        }).start();
        return true;
    }
    private String introuvable(String qui, String ou) {
        Journal.note(this, "contact introuvable " + ou + " (" + contacts.size() + " contacts lus)");      // jamais le nom
        if (norm(qui).trim().isEmpty()) return "Refais l'outil avec le nom écrit en lettres françaises (pas en arabe).";
        return "Aucun contact « " + qui + " » " + ou + ". Demande à Hajja de redire le nom.";
    }
    /** Google écrit parfois un nom autrement (« Fréro », « Frérot », « Frérot2 »). Un Contact, une phrase s'il y en a plusieurs, ou null.
     *  Seulement quand on demande ensuite « oui » avec le vrai nom : jamais un appel direct. */
    private Object contactProche(String qui, boolean whatsappSeulement, boolean entier) {
        String q = norm(qui);
        double seuil = entier ? NOM_ENTIER : 0.8, best = 0;
        for (Contact c : contacts) if (!whatsappSeulement || c.waId >= 0) best = Math.max(best, proximite(q, c.cle, entier));
        if (best <= seuil) return null;
        List<Contact> l = new ArrayList<>();
        for (Contact c : contacts) if ((!whatsappSeulement || c.waId >= 0) && proximite(q, c.cle, entier) > Math.max(seuil, best - (entier ? 0.08 : 0.001))) l.add(c);
        l = personnes(l);
        if (l.size() <= 1) return l.isEmpty() ? null : l.get(0);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < Math.min(3, l.size()); i++) b.append(i == 0 ? "" : ", ").append(l.get(i).nom);
        return b.append(".").toString();
    }
    static final double NOM_ENTIER = 0.7;
    /** « Prénom Surnom » : c'est bien cette fiche, pas seulement le même prénom. */
    static boolean memeNom(String qui, Contact c) { return norm(qui).equals(c.cle) || proximite(norm(qui), c.cle, true) > NOM_ENTIER; }
    /** r : ce que la recherche exacte a trouvé (un Contact, plusieurs, ou rien). Le nom complet passe avant tout : « Prénom Surnom » n'est jamais une autre personne
     *  qui a le même prénom (Samy : « il doit bien différencier tout »). Un seul mot dit : une fiche qui l'a, ou plusieurs, et elle demande laquelle. */
    private Object mieux(Object r, String qui, boolean whatsappSeulement) {
        String q = norm(qui);
        for (Contact c : contacts) if (c.cle.equals(q) && (!whatsappSeulement || c.waId >= 0)) return c;      // écrit exactement comme dans le répertoire
        if (r == null || motsDuNom(q).size() > 1) {
            Object p = contactProche(qui, whatsappSeulement, true);
            if (p != null) return p;
        }
        return r != null ? r : contactProche(qui, whatsappSeulement, false);
    }
    /** Google n'a parfois gardé que le prénom : la suite est dans la phrase entendue (« appelle Prénom Surnom »). */
    static String nomComplet(String qui, String entendu) {
        String q = norm(qui).trim(), e = norm(entendu);
        if (q.isEmpty() || q.contains(" ")) return qui;
        int i = e.lastIndexOf(" " + q + " ");
        if (i < 0) return qui;
        String suite = e.substring(i + q.length() + 2).trim();
        return suite.isEmpty() ? qui : q + " " + suite.split(" ")[0];
    }
    static List<String> motsDuNom(String q) {
        List<String> l = new ArrayList<>();
        for (String x : q.trim().split(" ")) if (!phon(x).isEmpty() && !x.matches("ma|mon|mes|la|le|les|de|du|a|l|d")) l.add(x);
        return l;
    }
    private static String sonDuNom(String mot) {
        String t = phon(mot).replace("eau", "o").replace("au", "o").replace("oeu", "e").replace("oe", "e").replace("eu", "e");
        if (t.length() < 4) return t;
        return t.matches(".*es?") ? t.replaceAll("es?$", "") : t.replaceAll("(?<=...)[tsxdp]+$", "");      // les lettres qu'on n'entend pas à la fin ; « ette » garde son t
    }
    private static double son(String x, String y) {
        String u = sonDuNom(x), v = sonDuNom(y);
        if (u.length() < 4 || v.length() < 4) return 0;                        // trop court : trop de confusions
        return 1 - lev(u, v) / (double) Math.max(u.length(), v.length());
    }
    /** Comme son(), même pour un mot court. */
    private static double sonCourt(String x, String y) {
        String u = sonDuNom(x), v = sonDuNom(y);
        return u.isEmpty() || v.isEmpty() ? 0 : 1 - lev(u, v) / (double) Math.max(u.length(), v.length());
    }
    /** De 0 à 1. entier : chaque mot dit compte autant que les autres, même court ; sinon, un seul suffit. */
    static double proximite(String dit, String fiche, boolean entier) {
        dit = dit.trim(); fiche = fiche.trim();
        if (dit.isEmpty() || fiche.isEmpty()) return 0;
        List<String> mots = motsDuNom(dit);
        if (entier && mots.size() > 1) {
            double somme = 0, pire = 1;
            for (String x : mots) {
                double m = 0;
                for (String y : motsDuNom(fiche)) m = Math.max(m, sonCourt(x, y));
                somme += m;
                pire = Math.min(pire, m);
            }
            double colle = motsDuNom(fiche).size() == 1 ? sonCourt(dit, fiche) : 0;                              // « Prénom Surnom » écrit en un seul mot
            return Math.max(colle > NOM_ENTIER ? colle : 0, pire < 0.5 ? 0 : somme / mots.size());
        }
        double best = son(dit, fiche);
        for (String x : mots) for (String y : fiche.split(" ")) best = Math.max(best, son(x, y));
        return entier && best <= 0.8 ? 0 : best;                               // un seul mot : la règle stricte
    }

    /** L'appli dont le nom ressemble le plus à ce qui a été dit (au moins 70 %). */
    private Appli chercherAppliApprox(String t) {
        String dit = t.trim();
        if (dit.isEmpty()) return null;
        String[] m = dit.split(" ");
        Appli meilleur = null;
        double best = 0.7;
        for (Appli a : applis) {
            String nom = a.cle.trim();
            if (phon(nom).length() < 4) continue;          // noms trop courts : trop de confusions
            for (int i = 0; i < m.length; i++) {
                for (int n = 1; n <= 3 && i + n <= m.length; n++) {
                    String bout = String.join(" ", java.util.Arrays.copyOfRange(m, i, i + n));
                    double r = ressemble(bout, nom);
                    if (r > best) { best = r; meilleur = a; }
                }
            }
        }
        return meilleur;
    }

    private Appli chercherAppli(String t) {
        String tt = t;
        for (String[] groupe : ALIAS) {
            for (int i = 1; i < groupe.length; i++) tt = tt.replace(" " + groupe[i] + " ", " " + groupe[0] + " ");
        }
        Appli meilleur = null;
        int lg = 0;
        for (Appli a : applis) {
            String cle = a.cle;
            String colle = cle.replace(" ", "");
            boolean ok = tt.contains(cle) || (colle.length() >= 5 && tt.replace(" ", "").contains(colle));
            if (cle.trim().length() >= 2 && ok && cle.length() > lg) {
                meilleur = a;
                lg = cle.length();
            }
        }
        return meilleur;
    }


    // ---------------------------------------------------------------- mots approximatifs

    /** Écriture « phonétique » simple : tic tac, tik tak, tiktok se ressemblent. */
    static String phon(String s) {
        String t = s.toLowerCase(Locale.FRANCE).replaceAll("[^a-z]", "");
        t = t.replace("ph", "f").replace("qu", "k").replace("ck", "k").replace("c", "k").replace("q", "k")
             .replace("y", "i").replace("ou", "u").replace("oo", "u").replace("h", "").replace("w", "v")
             .replace("z", "s");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < t.length(); i++) if (i == 0 || t.charAt(i) != t.charAt(i - 1)) b.append(t.charAt(i));
        return b.toString();
    }

    static int lev(String a, String b) {
        int[] p = new int[b.length() + 1], c = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) p[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            c[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int k = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                c[j] = Math.min(Math.min(c[j - 1] + 1, p[j] + 1), p[j - 1] + k);
            }
            int[] x = p; p = c; c = x;
        }
        return p[b.length()];
    }

    /** Ressemblance entre 0 et 1 (1 = pareil). « tic » au début de « tiktok » compte aussi. */
    static double ressemble(String dit, String nom) {
        String a = phon(dit), b = phon(nom);
        if (a.length() < 2 || b.length() < 2) return 0;
        if (a.equals(b)) return 1;
        double r = 1.0 - (double) lev(a, b) / Math.max(a.length(), b.length());
        if (a.length() >= 3 && b.startsWith(a)) r = Math.max(r, 0.75);
        return r;
    }

    /**
     * Cherche le nom « nom » au début ou à la fin de la phrase (1 à 3 mots).
     * Renvoie le reste de la phrase si trouvé, sinon null.
     */
    static String retirerApprox(String t, String nom, double seuil) {
        String[] m = t.trim().split(" ");
        if (m.length == 0 || m[0].isEmpty()) return null;
        String reste = null;
        double best = seuil;
        for (int n = 1; n <= Math.min(3, m.length); n++) {
            String debut = String.join(" ", java.util.Arrays.copyOfRange(m, 0, n));
            double r = ressemble(debut, nom);
            if (r >= best) { best = r; reste = String.join(" ", java.util.Arrays.copyOfRange(m, n, m.length)); }
            String fin = String.join(" ", java.util.Arrays.copyOfRange(m, m.length - n, m.length));
            r = ressemble(fin, nom);
            if (r >= best) { best = r; reste = String.join(" ", java.util.Arrays.copyOfRange(m, 0, m.length - n)); }
        }
        return reste;
    }

    // ---------------------------------------------------------------- actions

    private void appelTelephone(Contact c) {
        if (!aPermission(Manifest.permission.CALL_PHONE)) {
            if (BuildConfig.ESSAI) { rater("Je ne peux pas appeler. Il manque l'autorisation des appels. Demandez à votre fils."); demanderPermissions(); return; }
            dire("Il faut autoriser les appels.", this::demanderPermissions);
            return;
        }
        final String numero = c.tel;
        pauseCoran();
        QuiAppelle.onAppelle(c.nom);
        AppuiWhatsApp.appelLance = true;
        dire("J'appelle " + c.nom + ".", () -> AppuiWhatsApp.derriere("telephone", null, () -> {
            try {
                startActivity(new Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(numero))));
            } catch (Exception e) {
                AppuiWhatsApp.pasOuvert();
                rater("L'appel n'a pas marché.");
            }
        }));
    }

    private void appelWhatsApp(Contact c, boolean enVideo) {
        face.setEntendu("WhatsApp → " + c.nom + (c.waId >= 0 ? " ✓" : " (pas de lien WhatsApp)"));
        if (c.waId < 0) {
            dire(c.nom + " n'a pas WhatsApp, ou WhatsApp ne l'a pas encore trouvé. "
                    + "Voulez-vous un appel normal ? Dites : appel " + c.nom + ".", null);
            return;
        }
        pauseCoran();
        QuiAppelle.onAppelle(c.nom);
        AppuiWhatsApp.appelLance = true;
        final long id = c.waId;
        String n = c.waNum;
        if ((n == null || n.length() < 8) && c.tel != null) {
            n = c.tel.replaceAll("[^0-9+]", "");
            if (n.startsWith("+")) n = n.substring(1);
            else if (n.startsWith("00")) n = n.substring(2);
            else if (n.startsWith("0")) n = "33" + n.substring(1);
        }
        final String num = n;
        final String nom = c.nom;
        final long idVideo = c.waVideoId;
        dire("J'appelle " + nom + (enVideo ? " en vidéo" : "") + " sur WhatsApp.", () -> {
            if (AppuiWhatsApp.enMarche && num != null && num.length() >= 8) {
                // Méthode 2 (comme Olga) : ouvrir la discussion, le service appuie sur « Appel vocal »
                appelParDiscussion(num, nom, enVideo);
                if (enVideo && idVideo >= 0) ui.postDelayed(() -> {       // bouton « Appel vidéo » pas trouvé : demande directe à WhatsApp
                    if (AppuiWhatsApp.boutonAppui) return;
                    AppuiWhatsApp.attendreConfirmation();
                    appelVideoDirect(idVideo);
                }, 7000);
                return;
            }
            if (enVideo) {
                if (idVideo < 0) rater("WhatsApp n'a pas pu lancer l'appel."); else appelVideoDirect(idVideo);
                return;
            }
            // Méthode 1 : demande d'appel directe à WhatsApp
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, id), WA_VOIP);
            i.setPackage("com.whatsapp");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(unique(i));
            } catch (ActivityNotFoundException e) {
                rater("WhatsApp n'a pas pu lancer l'appel.");
            }
            if (!AppuiWhatsApp.enMarche) face.setEntendu("Activez l'accessibilité " + NOM);
        });
    }

    /** Le numéro complet, comme WhatsApp l'écrit (33…), ou null. */
    private static String numeroWhatsApp(Contact c) {
        String n = c.waNum;
        if ((n == null || n.length() < 8) && c.tel != null) {
            n = c.tel.replaceAll("[^0-9+]", "");
            if (n.startsWith("+")) n = n.substring(1);
            else if (n.startsWith("00")) n = n.substring(2);
            else if (n.startsWith("0")) n = "33" + n.substring(1);
        }
        return n == null || n.length() < 8 ? null : n;
    }

    private void appelVideoDirect(long id) {
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, id), WA_VIDEO);
        i.setPackage("com.whatsapp");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        AppuiWhatsApp.derriere("whatsapp", "com.whatsapp", () -> {
            try { startActivity(unique(i)); } catch (Exception e) { AppuiWhatsApp.pasOuvert(); rater("WhatsApp n'a pas pu lancer l'appel."); }
        });
    }

    /** Appeler Samia, puis Hocine, puis encore Samia : pour une demande déjà faite, Android remontre seulement WhatsApp comme il était,
     *  donc la discussion de Hocine, et on appuierait sur SON bouton d'appel. Chaque demande est donc rendue unique. */
    private static Intent unique(Intent i) {
        if (android.os.Build.VERSION.SDK_INT >= 29) i.setIdentifier("maman-" + SystemClock.elapsedRealtimeNanos());
        return i;
    }

    private void appelParDiscussion(String num, String nom, boolean enVideo) {
        face.setEntendu("WhatsApp → " + nom + " (méthode 2)");
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + num));
        i.setPackage("com.whatsapp");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        AppuiWhatsApp.derriere("whatsapp", "com.whatsapp", () -> {
            AppuiWhatsApp.demander(enVideo);
            try {
                startActivity(unique(i));
            } catch (Exception e) {
                AppuiWhatsApp.pasOuvert();
                rater("WhatsApp ne s'ouvre pas.");
            }
        });
    }

    /** « Coran » : récitation intégrée (Maher Al Meaqli), façon TikTok avec le pouce. */
    private void lireSourate(int n) {
        coranYaqin = false;
        commandeCoran = true;
        face.setEntendu("Coran → sourate " + n + " " + CoranLecteur.nom(n));
        getSharedPreferences("coran", MODE_PRIVATE).edit().putInt("sourate", n).apply();
        CoranLecteur.arreter();
        if (BuildConfig.ESSAI && voixSofia()) {            // la sourate est chargée : elle le dit, puis la récitation commence (jamais les deux ensemble)
            final String t = SofiaDit.voila("la sourate " + CoranLecteur.nom(n));
            SofiaDit.preparer(this, cleIA(), t);
            CoranLecteur.avant = lancer -> parlerSeule(t, 1000, () -> conv == null && !ecoute && CoranLecteur.existe() && CoranLecteur.sourateCourante() == n, lancer);
            CoranLecteur.jouer(this, n);
            return;
        }
        dire("Sourate " + CoranLecteur.nom(n) + ".", () -> CoranLecteur.jouer(this, n));
    }

    private float doigtY, doigtX;
    private long doigtA;                               // quand le doigt s'est posé
    private boolean glisseFait = false;
    /** Vrai si la dernière phrase était une commande du Coran (reprends, suivante, Coran…). */
    private boolean commandeCoran = false;

    /** Vrai quand « Coran » a été lancé (Yaqin en fond, commandé par les gestes). */
    private boolean coranYaqin = false;

    /** Met le Coran en pause avant un appel, TikTok, YouTube… */
    private void pauseCoran() {
        if (CoranLecteur.existe()) CoranLecteur.arreter();   // arrêt complet : pour réécouter, elle redit « Coran »
        if (!coranYaqin) return;
        Lecteur.pause(this);
        coranYaqin = false;
    }

    /** Ouvre directement la page « Accès aux notifications » d'Assistant Maman. */
    private void ouvrirReglageNotifs() {
        face.setEntendu("Activez : " + NOM + " - lecteur");
        Intent i;
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            i = new Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS);
            i.putExtra(android.provider.Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    new android.content.ComponentName(this, Notifs.class).flattenToString());
        } else {
            i = new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS");
        }
        try { startActivity(i); }
        catch (Exception e) {
            try { startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); } catch (Exception ignored) { }
        }
    }

    /** On « prend le son » : TikTok / YouTube doivent se taire. */
    private void prendreLeSon() {
        android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
        if (am == null) return;
        try {
            android.media.AudioFocusRequest r = new android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(new android.media.AudioAttributes.Builder()
                            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setOnAudioFocusChangeListener(f -> { }).build();
            am.requestAudioFocus(r);
        } catch (Exception ignored) { }
        // toujours du son après 1,5 s ? on insiste avec la touche pause
        ui.postDelayed(() -> { if (am.isMusicActive() && !CoranLecteur.enLecture()) toucheMedia(android.view.KeyEvent.KEYCODE_MEDIA_PAUSE); }, 1500);
    }

    private void toucheMedia(int code) {
        android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
        if (am == null) return;
        am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, code));
        am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, code));
    }

    private String tiktokInstalle() {
        for (String p : new String[]{"com.zhiliaoapp.musically", "com.ss.android.ugc.trill"}) if (getPackageManager().getLaunchIntentForPackage(p) != null) return p;
        return null;
    }
    /** « Chemsou » : ses vidéos drôles dans TikTok, la première démarre. Elle dit « je mets Cheikh Chemsou » pendant que ça s'ouvre. */
    private void mettreCheikh(final String pkg) {
        pauseCoran();
        AppuiWhatsApp.videoLance = true;
        SofiaDit.siGardee(this, cleIA(), SofiaDit.jeMets(Cheikh.NOM));
        AppuiWhatsApp.derriere("appli", pkg, () -> {
            AppuiWhatsApp sv = AppuiWhatsApp.instance;
            if (sv == null) { AppuiWhatsApp.pasOuvert(); return; }
            try { sv.chercherCheikh(pkg); } catch (Exception e) { AppuiWhatsApp.pasOuvert(); rater(Cheikh.RATE); }
        });
    }

    private void rechercher(String app, String q) {
        final String nom = app.equals("tiktok") ? "TikTok" : "YouTube";
        final Uri u = app.equals("tiktok")
                ? Uri.parse("https://www.tiktok.com/search?q=" + Uri.encode(q))
                : Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q));
        final String[] paquets = app.equals("tiktok")
                ? new String[]{"com.zhiliaoapp.musically", "com.ss.android.ugc.trill"}
                : new String[]{"com.google.android.youtube"};
        face.setEntendu(nom + " → « " + q + " »");
        // On ajoute le TikTok / YouTube trouvé par son nom sur ce téléphone
        List<String> liste = new ArrayList<>(java.util.Arrays.asList(paquets));
        for (Appli a : applis) {
            String c = a.cle.replace(" ", "");
            if (c.contains(app) && !liste.contains(a.pkg)) liste.add(0, a.pkg);
        }
        pauseCoran();
        AppuiWhatsApp.videoLance = true;
        dire("Je cherche " + q + " sur " + nom + ".", () -> {
            for (String pkg : liste) {
                if (app.equals("tiktok")) {
                    // TikTok n'accepte pas les liens de recherche : on ouvre l'appli et le service tape la recherche
                    Intent lance = getPackageManager().getLaunchIntentForPackage(pkg);
                    if (lance == null) continue;
                    AppuiWhatsApp sv = AppuiWhatsApp.instance;
                    if (sv == null) {
                        dire("Pour chercher dans TikTok, il faut activer l'accessibilité de " + NOM + ".", null);
                        return;
                    }
                    lance.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    if (!BuildConfig.ESSAI) {
                        try { startActivity(lance); sv.rechercheTiktok(pkg, q); return; } catch (Exception ignored) { }
                        continue;
                    }
                    AppuiWhatsApp.derriere("appli", pkg, () -> {
                        try { startActivity(lance); sv.rechercheTiktok(pkg, q); } catch (Exception e) { AppuiWhatsApp.pasOuvert(); rater(nom + " ne s'ouvre pas."); }
                    });
                    return;
                }
                if (getPackageManager().getLaunchIntentForPackage(pkg) == null) continue;
                Intent i = new Intent(Intent.ACTION_VIEW, u);
                i.setPackage(pkg);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (!BuildConfig.ESSAI) {
                    try {
                        startActivity(i);
                        AppuiWhatsApp sv = AppuiWhatsApp.instance;
                        if (sv != null) sv.jouerPremiere(pkg);   // la première vidéo démarre toute seule
                        return;
                    } catch (Exception ignored) { }
                    continue;
                }
                AppuiWhatsApp.derriere("appli", pkg, () -> {
                    try {
                        startActivity(i);
                        AppuiWhatsApp sv = AppuiWhatsApp.instance;
                        if (sv != null) sv.jouerPremiere(pkg);   // la première vidéo démarre toute seule
                    } catch (Exception e) { AppuiWhatsApp.pasOuvert(); rater(nom + " ne s'ouvre pas."); }
                });
                return;
            }
            dire(nom + " n'est pas installé.", null);
        });
    }

    // ---------------------------------------------------------------- « Regarde » : caméra + IA dans l'appli

    private boolean regardeEnCours = false;

    static boolean cle(android.content.Context c) { return !c.getSharedPreferences("ia", MODE_PRIVATE).getString("cle", "").isEmpty(); }
    private String cleIA() { return getSharedPreferences("ia", MODE_PRIVATE).getString("cle", ""); }

    // ---- Mode direct (comme Gemini Live) : caméra + micro en continu jusqu'à « Stop » ----
    private LiveIA live;
    private final StringBuilder liveTexte = new StringBuilder();
    private String liveEtat = "";

    /** Les derniers mots dits par l'IA (pour le texte gris). */
    private String dernierLive() {
        String a = liveTexte.toString();
        if (a.length() > 2000) { liveTexte.delete(0, a.length() - 300); a = liveTexte.toString(); }
        return a.length() > 140 ? "…" + a.substring(a.length() - 140) : a;
    }

    private boolean regarder() {
        if (BuildConfig.ESSAI && conv == null && !cleIA().isEmpty() && Chaines.internet(this)) {      // appli de test : c'est Sofia qui regarde et qui parle
            demarrerConversation("Hajja veut que tu regardes ce qu'il y a devant elle. Utilise tout de suite l'outil regarder.");
            return true;
        }
        if (live != null && live.actif()) return true;
        if (!aPermission(Manifest.permission.CAMERA) || !aPermission(Manifest.permission.RECORD_AUDIO)) {
            requestPermissions(new String[]{Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO}, 2);
            dire("Il faut autoriser la caméra, puis redites : regarde.", null);
            return true;
        }
        if (cleIA().isEmpty()) {
            dire("Il manque la clé Gemini. Demandez à votre fils.", null);
            demanderCleIA();
            return true;
        }
        pauseCoran();
        arreterEcoute();
        final SharedPreferences pr = getSharedPreferences("ia", MODE_PRIVATE);
        final boolean premiere = !pr.getBoolean("averti", false);
        if (premiere) pr.edit().putBoolean("averti", true).apply();
        final boolean arabe = enArabe();
        String phrase = (premiere ? "Attention, je peux me tromper. Gardez votre canne. " : "")
                + "Je regarde. Pour arrêter, dites stop, ou touchez l'écran.";
        face.setEntendu("Direct : démarrage…");
        dire(phrase, () -> {
            liveTexte.setLength(0);
            live = new LiveIA(this, cleIA(), arabe, new LiveIA.Ecouteur() {
                @Override public void etat(String t) { liveEtat = t; face.setEntendu("[" + t + "] " + dernierLive()); }
                @Override public void parole(String t) {
                    liveTexte.append(t);
                    face.setEntendu("[" + liveEtat + "] " + dernierLive());
                }
                @Override public void entendu(String t) { face.setEntendu("[" + liveEtat + "] Maman : " + t); }
                @Override public void fini(String raison) {
                    live = null;
                    if (raison == null) { arreterVoix(); return; }
                    face.setEntendu("Direct arrêté : " + raison);
                    if ("cache".equals(raison)) return;
                    if ("cle".equals(raison)) {
                        getSharedPreferences("ia", MODE_PRIVATE).edit().remove("cle").apply();
                        dire("La clé Gemini ne marche pas. Demandez à votre fils.", null);
                    } else if ("duree".equals(raison)) {
                        dire("Je m'arrête, ça fait dix minutes. Redites : regarde.", null);
                    } else if (raison.startsWith("connexion")) {
                        // Le mode direct ne marche pas avec cette clé : on garde la photo
                        dire("Le mode direct ne marche pas. Je prends une photo.", () -> regarderPhoto());
                    } else if (raison.startsWith("camera") || raison.startsWith("micro")) {
                        dire("Il faut autoriser la caméra et le micro.", null);
                    } else {
                        dire("La connexion s'est arrêtée. Redites : regarde.", null);
                    }
                }
            });
            live.demarrer();
        });
        return true;
    }

    /** Ancien mode : une seule photo, une description. Sert de secours. */
    private boolean regarderPhoto() {
        if (regardeEnCours) return true;
        if (!aPermission(Manifest.permission.CAMERA)) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 2);
            dire("Il faut autoriser la caméra, puis redites : regarde.", null);
            return true;
        }
        if (cleIA().isEmpty()) {
            dire("Il manque la clé Gemini. Demandez à votre fils.", null);
            demanderCleIA();
            return true;
        }
        pauseCoran();
        regardeEnCours = true;
        face.setEntendu("Regarde → photo…");
        final SharedPreferences pr = getSharedPreferences("ia", MODE_PRIVATE);
        final boolean premiere = !pr.getBoolean("averti", false);
        // L'arabe seulement si le téléphone sait le lire à voix haute
        final boolean arabe = enArabe() && ttsPret
                && tts.isLanguageAvailable(new Locale("ar")) >= TextToSpeech.LANG_AVAILABLE;
        dire("Je regarde.", () -> {
            final long debut = SystemClock.uptimeMillis();
            VueIA.decrire(this, cleIA(), arabe, (texte, erreur) -> {
                regardeEnCours = false;
                if (texte != null) {
                    face.setEntendu("[" + VueIA.temps + "] " + texte);
                    String avant = premiere ? "Attention, je peux me tromper. Gardez votre canne. " : "";
                    if (premiere) pr.edit().putBoolean("averti", true).apply();
                    if (!avant.isEmpty()) dire(avant, () -> direIA(texte, arabe));
                    else direIA(texte, arabe);
                    return;
                }
                face.setEntendu("Regarde : erreur " + erreur + " [" + VueIA.temps + "]");
                if ("cle".equals(erreur)) {
                    pr.edit().remove("cle").apply();
                    dire("La clé Gemini ne marche pas. Demandez à votre fils.", null);
                } else if (erreur != null && erreur.startsWith("internet")) {
                    dire(Darja.SANS_INTERNET, null);
                } else if ("quota".equals(erreur)) {
                    dire("Trop de photos d'un coup. Attendez une minute et réessayez.", null);
                } else if (erreur != null && erreur.startsWith("camera:permission")) {
                    dire("Il faut autoriser la caméra.", null);
                } else {
                    dire("Je n'arrive pas à voir.", null);
                }
            });
        });
        return true;
    }

    /** Vrai seulement au premier toucher de la journée (après 4 h du matin). Retenu même si le téléphone redémarre. */
    private boolean premierToucherDuJour() {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.add(java.util.Calendar.HOUR_OF_DAY, -4);
        String jour = c.get(java.util.Calendar.YEAR) + "-" + c.get(java.util.Calendar.DAY_OF_YEAR);
        SharedPreferences p = getSharedPreferences("salut", MODE_PRIVATE);
        if (jour.equals(p.getString("jour", ""))) return false;
        p.edit().putString("jour", jour).apply();
        return true;
    }

    /** Petite phrase avec la voix du téléphone (arabe si possible), puis la suite. */
    private void direCourt(String texte, Runnable ensuite) {
        if (voixSofia()) { face.setEntendu("(" + texte + ")"); if (ensuite != null) ui.postDelayed(ensuite, 300); return; }
        if (!ttsPret) { if (ensuite != null) ensuite.run(); return; }
        String id = "u" + (++compteur);
        if (ensuite != null) apresParole.put(id, ensuite);
        arreterVoix();
        boolean ar = texte.matches(".*[\\u0600-\\u06FF].*")
                && tts.isLanguageAvailable(new Locale("ar")) >= TextToSpeech.LANG_AVAILABLE;
        try { tts.setLanguage(ar ? new Locale("ar") : Locale.FRANCE); } catch (Exception ignored) { }
        tts.speak(ar || !texte.matches(".*[\\u0600-\\u06FF].*") ? texte : "Oui, hajja ?", TextToSpeech.QUEUE_FLUSH, new Bundle(), id);
    }

    /** Lit la réponse de l'IA avec la voix du téléphone (arabe ou français). */
    private void direIA(String texte, boolean arabe) {
        if (!ttsPret || voixSofia()) return;
        arreterVoix();
        try { tts.setLanguage(arabe ? new Locale("ar") : Locale.FRANCE); } catch (Exception ignored) { }
        tts.speak(texte, TextToSpeech.QUEUE_FLUSH, new Bundle(), "ia" + (++compteur));
    }

    /** Fenêtre pour coller la clé Gemini (c'est le fils qui le fait, une seule fois). */
    private void demanderCleIA() {
        if (fenetreCle) return;
        fenetreCle = true;
        final android.widget.EditText champ = new android.widget.EditText(this);
        champ.setHint("Collez ici la clé Gemini (AIza…)");
        champ.setSingleLine(true);
        new android.app.AlertDialog.Builder(this)
                .setTitle(BuildConfig.ESSAI ? "Clé Gemini pour parler avec la dame" : "Clé Gemini pour « Regarde »")
                .setMessage("Sur aistudio.google.com/apikey, appuyez sur les deux carrés à côté de la clé (copier), puis appuyez longtemps ici et choisissez Coller.")
                .setView(champ)
                .setPositiveButton("Enregistrer", (d, w) -> {
                    String c = champ.getText().toString().trim();
                    if (!c.isEmpty()) {
                        getSharedPreferences("ia", MODE_PRIVATE).edit().putString("cle", c).apply();
                        dire(BuildConfig.ESSAI ? "C'est enregistré. Gardez le doigt sur l'écran pour parler avec moi." : "C'est enregistré. Dites : regarde.", null);
                    }
                })
                .setNegativeButton(BuildConfig.ESSAI ? "Remettre une sauvegarde" : "Annuler", BuildConfig.ESSAI ? (d, w) -> remettre() : null)
                .setNeutralButton("Coller", (d, w) -> {
                    if (cleDepuisPressePapier()) dire(BuildConfig.ESSAI ? "C'est enregistré. Gardez le doigt sur l'écran pour parler avec moi." : "C'est enregistré. Dites : regarde.", null);
                    else dire("Je ne trouve pas de clé copiée. Copiez-la d'abord sur le site de Google.", null);
                })
                .setOnDismissListener(d -> { fenetreCle = false; fenetreCleFermeeA = SystemClock.uptimeMillis(); })
                .show();
    }

    /** « Regarde » : ouvre Gemini Live avec la caméra (le service appuie sur Live puis Caméra). */
    private boolean ouvrirGemini() {
        final String pkg = "com.google.android.apps.bard";
        final Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) {
            dire("Gemini n'est pas installé.", null);
            return true;
        }
        pauseCoran();
        geminiOuvertA = SystemClock.uptimeMillis();
        face.setEntendu("Regarde → Gemini caméra");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        arreterVoix();
        ui.post(() -> {
            try {
                startActivity(i);
                AppuiWhatsApp sv = AppuiWhatsApp.instance;
                if (sv != null) sv.lancerGeminiCamera();
            } catch (Exception e) { dire("Je n'arrive pas à ouvrir Gemini.", null); }
        });
        return true;
    }

    private boolean ouvrirAppli(String pkg, String nom) {
        final Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) {
            dire(nom + " n'est pas installé.", null);
            return true;
        }
        pauseCoran();
        if (pkg.contains("musically") || pkg.contains("trill") || pkg.contains("youtube")) AppuiWhatsApp.videoLance = true;
        else AppuiWhatsApp.lancee = pkg;
        dire("J'ouvre " + nom + ".", () -> AppuiWhatsApp.derriere("appli", pkg, () -> {
            try { startActivity(i); } catch (Exception e) { AppuiWhatsApp.pasOuvert(); rater("Je n'arrive pas à ouvrir " + nom + "."); }
        }));
        return true;
    }

    // ---------------------------------------------------------------- chargement contacts + applis

    private void chargerEnArriereFond() {
        new Thread(() -> {
            if (aPermission(Manifest.permission.READ_CONTACTS)) { contacts = lireContacts(); contactsA = SystemClock.uptimeMillis(); }
            applis = lireApplis();
            int wa = 0;
            for (Contact c : contacts) if (c.waId >= 0) wa++;
            final String i = (BuildConfig.ESSAI ? "Nour 100 · " : "") + "v1.78 · " + contacts.size() + " contacts · " + wa + " WhatsApp · accès "
                    + (AppuiWhatsApp.enMarche ? "OUI" : "NON") + " · notif " + (Lecteur.accesNotifs(this) ? "OUI" : "NON");
            ui.post(() -> {
                infoTechnique = i;
                face.setInfo(i);
                if (commandeEnAttente != null) {
                    ArrayList<String> c = commandeEnAttente;
                    commandeEnAttente = null;
                    traiterListe(c);
                }
            });
        }).start();
    }

    private List<Contact> lireContacts() {
        Map<Long, Contact> parId = new HashMap<>();
        String[] col = {ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.TYPE};
        try (Cursor cu = getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                col, null, null, null)) {
            while (cu != null && cu.moveToNext()) {
                long cid = cu.getLong(0);
                String nom = cu.getString(1), tel = cu.getString(2);
                boolean mobile = cu.getInt(3) == ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE;
                if (nom == null || tel == null) continue;
                Contact c = parId.get(cid);
                if (c == null) {
                    c = new Contact();
                    c.nom = nom;
                    c.cle = norm(nom);
                    c.tel = tel;
                    c.mobile = mobile;
                    parId.put(cid, c);
                }
                String f = fin9(tel);
                if (f != null) c.fins.add(f);
                if (mobile && !c.mobile && !tel.equals(c.tel)) {
                    c.tel = tel;          // on préfère le portable
                    c.mobile = true;
                }
            }
        } catch (Exception ignored) { }

        // Lien « appel vocal WhatsApp » que WhatsApp ajoute lui-même aux contacts
        String[] col2 = {ContactsContract.Data._ID, ContactsContract.Data.CONTACT_ID, ContactsContract.Data.DISPLAY_NAME,
                ContactsContract.Data.DATA1, ContactsContract.Data.DATA3};
        Map<String, Long> waParNumero = new HashMap<>();
        Map<Long, String> numeroParWa = new HashMap<>();
        try (Cursor cu = getContentResolver().query(ContactsContract.Data.CONTENT_URI, col2,
                ContactsContract.Data.MIMETYPE + "=?", new String[]{WA_VOIP}, null)) {
            while (cu != null && cu.moveToNext()) {
                long dataId = cu.getLong(0), cid = cu.getLong(1);
                String f1 = fin9(cu.getString(3)), f3 = fin9(cu.getString(4));
                String jid = cu.getString(3);
                if (jid != null) numeroParWa.put(dataId, jid.split("@")[0].replaceAll("[^0-9]", ""));
                if (f1 != null && !waParNumero.containsKey(f1)) waParNumero.put(f1, dataId);
                if (f3 != null && !waParNumero.containsKey(f3)) waParNumero.put(f3, dataId);
                Contact c = parId.get(cid);
                if (c == null) {
                    String nom = cu.getString(2);
                    if (nom == null) continue;
                    c = new Contact();
                    c.nom = nom;
                    c.cle = norm(nom);
                    c.tel = "";
                    parId.put(cid, c);
                }
                if (c.waId < 0) c.waId = dataId;
            }
        } catch (Exception ignored) { }

        // Lien par numéro : la fiche du téléphone reçoit l'appel WhatsApp du même numéro
        for (Contact c : parId.values()) {
            if (c.waId >= 0) continue;
            for (String f : c.fins) {
                Long id = waParNumero.get(f);
                if (id != null) { c.waId = id; break; }
            }
        }

        for (Contact c : parId.values()) if (c.waId >= 0) c.waNum = numeroParWa.get(c.waId);

        // Lien « appel vidéo WhatsApp » du même numéro
        Map<String, Long> videoParNumero = new HashMap<>();
        try (Cursor cu = getContentResolver().query(ContactsContract.Data.CONTENT_URI, col2,
                ContactsContract.Data.MIMETYPE + "=?", new String[]{WA_VIDEO}, null)) {
            while (cu != null && cu.moveToNext()) {
                String f = fin9(cu.getString(3));
                if (f != null) videoParNumero.put(f, cu.getLong(0));
            }
        } catch (Exception ignored) { }
        for (Contact c : parId.values()) {
            Long v = c.waNum == null ? null : videoParNumero.get(fin9(c.waNum));
            if (v != null) c.waVideoId = v;
        }

        // Fusion : si deux fiches ont le même nom, on garde le numéro de l'une et le WhatsApp de l'autre
        Map<String, Contact> parNom = new HashMap<>();
        for (Contact c : parId.values()) {
            Contact d = parNom.get(c.cle);
            if (d == null) { parNom.put(c.cle, c); continue; }
            if (d.waId < 0 && c.waId >= 0) { d.waId = c.waId; d.waNum = c.waNum; d.waVideoId = c.waVideoId; }
            if ((d.tel == null || d.tel.isEmpty()) && c.tel != null && !c.tel.isEmpty()) { d.tel = c.tel; d.mobile = c.mobile; }
        }
        return new ArrayList<>(parNom.values());
    }

    /** Les 9 derniers chiffres d'un numéro (06 12 34 56 78 = +33 6 12 34 56 78). */
    static String fin9(String s) {
        if (s == null) return null;
        String d = s.split("@")[0].replaceAll("[^0-9]", "");
        if (d.length() < 9) return null;
        return d.substring(d.length() - 9);
    }

    private List<Appli> lireApplis() {
        List<Appli> l = new ArrayList<>();
        PackageManager pm = getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(i, 0)) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || pkg.equals("fr.maman.vocal")) continue;
            Appli a = new Appli();
            a.nom = String.valueOf(ri.loadLabel(pm));
            a.cle = norm(a.nom).replaceFirst("^ (le|la|les|l) ", " ");
            a.pkg = pkg;
            l.add(a);
        }
        return l;
    }
}
