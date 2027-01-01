package fr.maman.vocal;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.KeyEvent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;

/**
 * Service d'accessibilité : quand l'appli a ouvert une discussion WhatsApp pour appeler,
 * il appuie tout seul sur le bouton « Appel vocal », puis sur « Appeler » si WhatsApp demande confirmation.
 * Il ne fait rien d'autre et seulement pendant quelques secondes après une demande.
 */
public class AppuiWhatsApp extends AccessibilityService implements SensorEventListener {

    static volatile long actifJusqua = 0;   // fenêtre de temps pendant laquelle on doit appuyer
    static volatile boolean boutonAppui = false;
    static volatile boolean enMarche = false;
    static volatile AppuiWhatsApp instance = null;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean appuiLongFait = false;
    private final Runnable appuiLong = () -> {
        appuiLongFait = true;
        if (enAppel()) { raccrocher(); return; }   // pendant un appel : volume + long = raccrocher
        Intent i = new Intent(this, EcouteActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        startActivity(i);
    };

    /** Nour a été fermée exprès avec le bouton du côté : rien ne la ramène, sauf une vraie demande (bouton, icône) ou un rappel. Gardé même si Android relance le service. */
    static volatile boolean ferme = false;
    private long fermeA = 0;
    private void fermee(boolean oui) {
        if (oui) fermeA = SystemClock.uptimeMillis();
        if (ferme == oui) return;
        ferme = oui;
        getSharedPreferences("voile", MODE_PRIVATE).edit().putBoolean("ferme", oui).apply();
    }
    // ------------------------------------------------------------------ le bouton du côté gardé appuyé (Nour est l'assistant du téléphone)
    private long coteA = 0, ouvreCoteA = 0;                      // le dernier appui ; le dernier appui qui l'a ouverte
    /** Un appui : Nour s'ouvre et demande. Encore : elle se ferme toujours tout de suite, qu'elle parle, écoute ou agisse ; ce qu'elle avait mis s'arrête, et l'écran normal revient. Ça sonne : il décroche. Pendant un appel : rien. */
    void boutonCote() {
        final MainActivity m = MainActivity.ecran;
        if (sonne() || ecranSonnerie() && !vraiAppel()) {
            Journal.note(this, "bouton du côté : on décroche");
            vibrer(this);
            if (m != null) m.couperPourAppel();                      // le micro est rendu à l'appel
            decrocher();
            return;
        }
        if (enAppelOuSonne() || whatsappEnCours() || decrocheEnCours()) { vibrer(this, 60); Journal.note(this, "bouton du côté pendant un appel : rien"); return; }
        final long now = SystemClock.uptimeMillis(), avant = coteA;
        coteA = now;
        if (now - avant < 500) return;                               // le même appui, reçu deux fois
        final boolean la = MainActivity.visible || MainActivity.devant;
        if (prepFin != 0) {                                          // une action est en train de partir
            if (prepQuoi.equals("telephone") || prepQuoi.equals("whatsapp") && boutonAppui) { vibrer(this, 60); Journal.note(this, "bouton du côté : l'appel est déjà parti"); return; }      // l'image d'appel arrive, elle sert à raccrocher
            if (prepQuoi.equals("whatsapp")) appelLance = false;
            toutArreterParBouton(m);
            return;
        }
        if (m != null && (la && m.occupeeAvant() || ouvreCoteA > fermeA && now - ouvreCoteA < 2500)) { fermerParBouton(); return; }      // ou elle est en train de s'ouvrir
        if (!la && (dzPkg != null || videoLance && estVideo(pkgCourant) || derriereNous() || SofiaDit.resteMs() > 0) || m != null && m.media()) { toutArreterParBouton(m); return; }
        Journal.note(this, "bouton du côté : Nour écoute");
        ouvreCoteA = now;
        fermeA = 0;                                                  // fermée juste avant : cette fois, on la veut
        if (!la && estVideo(pkgCourant)) { parBouton = true; teteToucher(); parBouton = false; return; }      // une vidéo ouverte à la main : pause, puis elle écoute
        vibrer(this, 60);
        MainActivity.dessous = !la;
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        i.putExtra(MainActivity.EXTRA_ECOUTE, true);
        try { startActivity(i); } catch (Exception ignored) { }
    }
    private void toutArreterParBouton(MainActivity m) {
        Journal.note(this, "bouton du côté : tout s'arrête");
        vibrer(this);
        annulerSansBruit();
        final boolean tele = dzPkg != null;
        if (tele) {
            dzGen++;
            dzEtapeN = 0;
            dzPkg = null;
            enleverDzCouche();
            if (dzParti != null) dzParti.run();
        }
        if (tele || videoLance) faireTaire();
        pageEnlevee();
        enleverPastille();
        fermee(true);
        lancee = null;
        if (m != null) { m.toutFermer(); return; }                    // voix, micro, télé, Coran : tout, puis l'écran normal
        SofiaDit.arreter();
        performGlobalAction(GLOBAL_ACTION_HOME);
        Sons.fin(this);
    }

    /** L'écran normal du téléphone revient, et tout ce que Nour avait mis s'arrête. */
    private void fermerParBouton() {
        Journal.note(this, "bouton du côté : Nour se ferme");
        vibrer(this);
        final MainActivity m = MainActivity.ecran;
        pageEnlevee();
        enleverPastille();
        fermee(true);
        m.toutFermer();
        final long t = SystemClock.uptimeMillis();
        ui.postDelayed(() -> {
            if (ouvreCoteA >= t) return;                             // rouverte entre-temps
            // Android l'a laissée devant : on montre l'écran normal du téléphone
            if (!MainActivity.visible || MainActivity.ecran == null || MainActivity.ecran.occupee() || enAppelOuSonne()) return;
            pageEnlevee();
            fermee(true);
            MainActivity.ecran.ouvrirEcranNormal();
        }, 900);
    }

    private boolean parBouton = false;
    /** Appui long sur volume + = écouter, où que l'on soit. Appui court = monter le son, comme d'habitude. */
    // Volume − appuyé 1 seconde = tout arrêter (sortie de secours). Appui court = baisser le son.
    private boolean appuiLongBasFait = false;
    private final Runnable appuiLongBas = () -> {
        appuiLongBasFait = true;
        if (MainActivity.quitterSiDiscute()) return;     // pendant une discussion : elle se ferme
        if (enAppel() || sonne()) return;          // pendant un appel : rien de spécial
        rechA = 0;
        tkEtape = 0; jouerJusqua = 0; actifJusqua = 0;   // on annule les actions automatiques en cours
        arreterTout();
    };

    @Override
    protected boolean onKeyEvent(KeyEvent e) {
        if (BuildConfig.ESSAI) return false;       // Nour (demande de son fils, 29 décembre 2026) : volume + et − restent au téléphone, seulement pour le son. Elle ne les reçoit même plus (voir res/xml de « essai »).
        if (e.getKeyCode() == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                if (e.getRepeatCount() == 0) {
                    appuiLongBasFait = false;
                    ui.postDelayed(appuiLongBas, 1000);
                }
                return true;
            }
            if (e.getAction() == KeyEvent.ACTION_UP) {
                ui.removeCallbacks(appuiLongBas);
                if (!appuiLongBasFait) {
                    AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
                    if (am != null) am.adjustSuggestedStreamVolume(AudioManager.ADJUST_LOWER,
                            AudioManager.USE_DEFAULT_STREAM_TYPE, AudioManager.FLAG_SHOW_UI);
                }
                return true;
            }
            return false;
        }
        if (e.getKeyCode() != KeyEvent.KEYCODE_VOLUME_UP) return false;
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.getRepeatCount() == 0) {
                appuiLongFait = false;
                ui.postDelayed(appuiLong, 700);
            }
            return true;
        }
        if (e.getAction() == KeyEvent.ACTION_UP) {
            ui.removeCallbacks(appuiLong);
            if (!appuiLongFait) {
                AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
                if (am != null) am.adjustSuggestedStreamVolume(AudioManager.ADJUST_RAISE,
                        AudioManager.USE_DEFAULT_STREAM_TYPE, AudioManager.FLAG_SHOW_UI);
            }
            return true;
        }
        return false;
    }


    // =====================================================================
    //  TÊTE JAUNE PAR-DESSUS : pendant un appel lancé par l'appli, ou TikTok / YouTube
    //  lancés par la voix. 1 toucher : raccrocher (appel) ou pause (vidéo).
    //  Appui long : « Oui ? ». Pouce haut / bas : vidéo suivante / précédente.
    // =====================================================================
    static volatile boolean appelLance = false;
    static volatile boolean videoLance = false;
    static volatile String dernierVideo = null;   // dernière appli vidéo ouverte (TikTok / YouTube)
    private android.view.View tete = null;
    private FaceView teteFace = null;
    private VisageVideo teteVideo = null;
    private boolean tBouton = false;
    private int tZone = 0;
    private OuiNon ouiNon = null;
    private float tY, tX;
    private long tDebut;
    private boolean tGlisse = false;
    private final Runnable tAppuiLong = () -> {
        if (tete == null) return;
        if (enAppel() || sonne()) return;   // pendant un appel ou quand ça sonne : rien
        tGlisse = true;   // le geste est consommé
        if (BuildConfig.ESSAI && this.dzPkg != null) { dzSecours(); return; }       // la télé s'ouvre encore
        arreterTout();
    };

    /** Appui long 2 secondes sur TikTok / YouTube : tout s'arrête, retour à l'écran normal. */
    void arreterTout() {
        vibrer(this);
        videoLance = false;
        sansTeteJusqua = SystemClock.uptimeMillis() + 2000;
        if (BuildConfig.ESSAI) { finVoile = SystemClock.uptimeMillis() + 5000; annulerSansBruit(); appelLance = false; lancee = null; videoQuittee = null; }
        cacherTete();
        if (CoranLecteur.existe()) CoranLecteur.arreter();
        android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
        // TikTok n'écoute pas la touche « pause » : un toucher au milieu de la vidéo la met en pause
        if (!BuildConfig.ESSAI && am != null && am.isMusicActive() && estVideo(pkgCourant)) {
            ui.postDelayed(this::toucherCentre, 150);
        }
        if (am != null) {
            am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE));
            am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE));
        }
        ui.postDelayed(this::retourEcranArret, 600);
    }

    /** Remet la vidéo mise en pause (appelé après la conversation). */
    void reprendreVideo() {
        if (BuildConfig.ESSAI) { ui.postDelayed(() -> relancerVideo(0), 1000); return; }
        ui.postDelayed(() -> {
            android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null && am.isMusicActive()) return;              // ça joue déjà
            if (pkgCourant != null && pkgCourant.contains("youtube")) { Lecteur.pkgPrefere = pkgCourant; Lecteur.pauseOuLecture(this); }
            else toucherCentre();
        }, 1500);
    }

    /** TikTok repart tout seul quand il revient devant, parfois après quelques secondes. On ne touche la vidéo que si elle reste muette. */
    private void relancerVideo(final int fois) {
        if (SofiaDit.parle()) { ui.postDelayed(() -> relancerVideo(fois), 500); return; }      // c'est elle qui parle : on ne sait pas encore si la vidéo joue
        if (!videoLance || sonActif() || MainActivity.visible || enAppel() || sonne()) return;
        if (fois == 7 || fois == 13) {
            Journal.note(this, "la vidéo ne repart pas : on la touche");
            if (pkgCourant.contains("youtube")) { Lecteur.pkgPrefere = pkgCourant; Lecteur.pauseOuLecture(this); } else toucherCentre();
        }
        if (fois < 16) ui.postDelayed(() -> relancerVideo(fois + 1), 500);
    }

    private void retourEcranArret() {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        i.putExtra(MainActivity.EXTRA_ARRET, true);
        if (dernierVideo != null) i.putExtra(MainActivity.EXTRA_QUOI, dernierVideo.contains("youtube") ? "YouTube" : "TikTok");
        startActivity(i);
    }

    /** Petite vibration : elle sent que l'ordre a marché. */
    static void vibrer(android.content.Context c) { vibrer(c, 300); }
    private static void vibrer(android.content.Context c, long ms) {
        try {
            android.os.Vibrator v = (android.os.Vibrator) c.getSystemService(VIBRATOR_SERVICE);
            if (v != null) v.vibrate(android.os.VibrationEffect.createOneShot(ms, android.os.VibrationEffect.DEFAULT_AMPLITUDE));
        } catch (Exception ignored) { }
    }

    /** Pendant qu'on raccroche / décroche, la tête jaune reste cachée (sinon elle clignote). */
    private volatile long sansTeteJusqua = 0;

    private boolean doitMontrerTete() {
        if (secours) return false;
        if (SystemClock.uptimeMillis() < sansTeteJusqua) return false;
        if (BuildConfig.ESSAI) return doitMettreVitre();
        if (MainActivity.visible) return false;           // notre écran a déjà sa tête jaune
        if (appelLance && enAppel()) return true;
        if (sonne()) return true;
        return videoLance && estVideo(pkgCourant);
    }

    /** TikTok ou YouTube, ouvert par Nour, est l'application d'où l'on vient. */
    boolean surVideo() { return dzPkg != null || videoLance && estVideo(pkgCourant); }

    /** Appli de test : la vitre invisible qui attrape les touchers quand le logo est devant une autre application. */
    private boolean doitMettreVitre() {
        if (SystemClock.uptimeMillis() < menuJusqua) return false;
        if (yeux) return false;                              // quelqu'un qui voit utilise l'application normalement
        if (sonne() || appelLance && vraiAppel()) return true;     // même si l'écran de Nour est dessous : un petit bandeau d'appel peut être posé en haut
        if (MainActivity.visible) return false;
        if (dzPkg != null) return dzCouche == null && SystemClock.uptimeMillis() > dzCoucheApres;       // la télé a sa propre vitre
        return prepFin != 0 || videoLance && estVideo(pkgCourant) || derriereNous();
    }

    /** Fait l'action sans la tête jaune par-dessus, puis remet la tête. */
    void glisserPlusTard(java.util.function.Consumer<AppuiWhatsApp> action) {
        if (BuildConfig.ESSAI) { ui.postDelayed(() -> action.accept(this), 150); return; }
        cacherTete();
        ui.postDelayed(() -> { action.accept(this); ui.postDelayed(this::majTete, 700); }, 150);
    }

    private int horsVideo = 0;
    private long horsVideoA = 0;
    // ------------------------------------------------------------------ lire les fenêtres sans jamais se bloquer
    /** L'ancienne appli peut être installée à côté, avec sa propre accessibilité. Si chacune regarde les fenêtres de l'autre au même moment,
     *  elles s'attendent 5 secondes et le téléphone se fige. L'appli de test ne regarde donc jamais les fenêtres de l'ancienne. */
    private static final String ANCIENNE = "fr.maman.vocal";
    private final java.util.Set<Integer> aEviter = java.util.Collections.synchronizedSet(new java.util.HashSet<>());

    private void noterAncienne(AccessibilityEvent e) {
        if (e.getPackageName() == null || !ANCIENNE.contentEquals(e.getPackageName()) || e.getWindowId() < 0) return;
        if (aEviter.size() > 60) aEviter.clear();
        aEviter.add(e.getWindowId());
    }
    private AccessibilityNodeInfo racine(android.view.accessibility.AccessibilityWindowInfo w) {
        if (BuildConfig.ESSAI && (w.getType() == android.view.accessibility.AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY || aEviter.contains(w.getId()))) return null;
        return w.getRoot();
    }
    /** Le nom écrit sur l'écran d'appel du téléphone ou de WhatsApp, quand les notifications ne le donnent pas. */
    String nomSurEcranAppel() {
        try {
            for (android.view.accessibility.AccessibilityWindowInfo w : getWindows()) {
                AccessibilityNodeInfo r = racine(w);
                CharSequence p = r == null ? null : r.getPackageName();
                if (p == null || !p.toString().startsWith("com.whatsapp") && !p.toString().contains("incallui") && !p.toString().contains("dialer")) continue;
                String n = nomDans(r, 0);
                if (n != null) return n;
            }
        } catch (Exception ignored) { }
        return null;
    }
    private String nomDans(AccessibilityNodeInfo n, int fond) {
        if (n == null || fond > 25) return null;
        if (QuiAppelle.caseDuNom(n.getViewIdResourceName())) {
            String t = QuiAppelle.propre(n.getText());
            if (t != null) return t;
        }
        for (int i = 0; i < n.getChildCount(); i++) { String t = nomDans(n.getChild(i), fond + 1); if (t != null) return t; }
        return null;
    }
    private AccessibilityNodeInfo racineActive() {
        if (BuildConfig.ESSAI && !aEviter.isEmpty()) try {
            for (android.view.accessibility.AccessibilityWindowInfo w : getWindows()) if (w.isActive() && aEviter.contains(w.getId())) return null;
        } catch (Exception ignored) { }
        return getRootInActiveWindow();
    }

    /** Regarde quelle appli est vraiment devant (plus sûr que les événements). */
    private void verifierPremierPlan() {
        if (BuildConfig.ESSAI && videoLance) {                   // TikTok très occupé met parfois plusieurs secondes à répondre : l'écran de Nour, le doigt et le bip ne l'attendent pas
            if (guette) return;
            guette = true;
            guet.execute(() -> { final String fg = paquetDevant(); guette = false; ui.post(() -> premierPlan(fg)); });
            return;
        }
        premierPlan(paquetDevant());
    }
    private final java.util.concurrent.ExecutorService guet = java.util.concurrent.Executors.newSingleThreadExecutor();
    private volatile boolean guette = false;

    private String paquetDevant() {
        try {
            AccessibilityNodeInfo r = racineActive();
            if (r != null && r.getPackageName() != null) return r.getPackageName().toString();
        } catch (Exception ignored) { }
        return null;
    }

    private void premierPlan(String fg) {
        if (fg == null || fg.equals("com.android.systemui") || fg.equals(getPackageName()) || BuildConfig.ESSAI && voile != null && assistant(fg)) return;
        pkgCourant = fg;
        if (BuildConfig.ESSAI) { sortieAccueil(fg); videoRevenue(fg); }
        if (estVideo(fg)) { dernierVideo = fg; horsVideo = 0; return; }
        if (!videoLance) { horsVideo = 0; return; }
        // elle a quitté TikTok / YouTube depuis plus de 4 secondes : on arrête la tête par-dessus
        if (horsVideo++ == 0) horsVideoA = SystemClock.uptimeMillis();
        if (BuildConfig.ESSAI ? SystemClock.uptimeMillis() - horsVideoA > 4000 : horsVideo >= 5) {
            Journal.note(this, "la vidéo n'est plus devant (" + fg + ")");
            videoLance = false; horsVideo = 0; videoQuittee = dernierVideo;
        }
    }

    void majTete() {
        if (BuildConfig.ESSAI) majAppel();
        if (doitMontrerTete()) {
            montrerTete();
            if (teteFace != null) teteFace.setInfo(sonne() ? (BuildConfig.ESSAI ? "" : "Ça sonne : touchez pour décrocher")
                    : enAppel() ? (BuildConfig.ESSAI ? "" : "Appel : touchez pour raccrocher") : "Touchez : pause · appui long : arrêter");
        } else cacherTete();
        if (BuildConfig.ESSAI) majVoile();
    }

    // ------------------------------------------------------------------ appli de test : hologramme, « oui / non », haut-parleur
    /** SONNE, APPEL (un vrai appel, pas une discussion avec Sofia) ou RIEN. */
    int etatAppel() {
        if (secours || SystemClock.uptimeMillis() < sansTeteJusqua) return AppelVue.RIEN;
        return sonne() ? AppelVue.SONNE : vraiAppel() ? AppelVue.APPEL : AppelVue.RIEN;
    }

    private Batterie batterie = null;
    boolean enAppelOuSonne() { return sonne() || vraiAppel(); }

    private boolean vraiAppel() {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (am != null && am.getMode() == AudioManager.MODE_IN_CALL || telephoneDecroche()) return true;
        boolean sofia = MainActivity.ecran != null && MainActivity.ecran.discute();
        return appelLance && !sofia && enAppel();
    }

    /** Un appel WhatsApp est en cours, même si quelqu'un a décroché ou appelé dans WhatsApp, sans Nour. */
    private boolean whatsappEnCours() {
        if (!BuildConfig.ESSAI) return false;
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        return am != null && am.getMode() == AudioManager.MODE_IN_COMMUNICATION && Notifs.whatsapp() == Notifs.EN_COURS;
    }
    /** Pour le haut-parleur tout seul. L'image de Nour, elle, ne vient que sur ses appels à elle (vraiAppel). */
    private boolean appelPourSon() { return vraiAppel() || whatsappEnCours(); }

    /** Le téléphone lui-même dit qu'un appel normal est en cours, dès la numérotation. */
    @SuppressWarnings("deprecation")
    @android.annotation.SuppressLint("MissingPermission")   // vérifiée juste dessous (permis)
    private boolean telephoneDecroche() {
        if (!BuildConfig.ESSAI) return false;
        try {
            if (!permis(android.Manifest.permission.READ_PHONE_STATE)) return false;
            android.telephony.TelephonyManager tm = (android.telephony.TelephonyManager) getSystemService(TELEPHONY_SERVICE);
            return tm != null && tm.getCallState() == android.telephony.TelephonyManager.CALL_STATE_OFFHOOK;
        } catch (Exception e) { return false; }
    }
    private boolean appelNormal() {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        return am != null && am.getMode() == AudioManager.MODE_IN_CALL || telephoneDecroche();
    }

    // ------------------------------------------------------------------ dès la première sonnerie (Samy, 1er janvier 2027) : Android prévient, on n'attend plus la vérification suivante
    private long viteFin = 0;
    private final Runnable vite = new Runnable() {
        @Override public void run() {
            majTete();
            ui.removeCallbacks(this);
            if (SystemClock.uptimeMillis() < viteFin && !QuiAppelle.connu()) ui.postDelayed(this, 150);
        }
    };
    /** Un appel arrive ou part, ou son nom vient d'être trouvé. */
    static void appelArrive() {
        final AppuiWhatsApp s = instance;
        if (!BuildConfig.ESSAI || s == null) return;
        s.sonneVuA = 0;
        s.viteFin = SystemClock.uptimeMillis() + 4000;
        s.ui.removeCallbacks(s.vite);
        s.ui.post(s.vite);
    }
    private Object modeSuivi = null;
    private void suivreMode() {
        if (!BuildConfig.ESSAI || modeSuivi != null || android.os.Build.VERSION.SDK_INT < 31) return;
        try {
            AudioManager.OnModeChangedListener l = m -> { if (m == AudioManager.MODE_RINGTONE || m == AudioManager.MODE_IN_CALL || m == AudioManager.MODE_IN_COMMUNICATION && appelLance) appelArrive(); };
            ((AudioManager) getSystemService(AUDIO_SERVICE)).addOnModeChangedListener(getMainExecutor(), l);
            modeSuivi = l;
        } catch (Exception ignored) { }
    }
    private void finirMode() {
        if (modeSuivi == null || android.os.Build.VERSION.SDK_INT < 31) return;
        try { ((AudioManager) getSystemService(AUDIO_SERVICE)).removeOnModeChangedListener((AudioManager.OnModeChangedListener) modeSuivi); } catch (Exception ignored) { }
        modeSuivi = null;
    }

    private boolean appelNormalVu = false;                       // l'image a déjà été mise pour cet appel : si quelqu'un l'enlève, on ne la remet pas
    private int etatVu = AppelVue.RIEN;
    private void majAppel() {
        final int e = etatAppel();
        if (e == AppelVue.SONNE && etatVu != e && yeux) { yeux = false; enleverPastille(); }       // un appel arrive : maman doit pouvoir répondre en touchant n'importe où
        etatVu = e;
        if (e == AppelVue.APPEL && !appelNormalVu && appelNormal()) {        // tout appel normal, même fait avec le clavier du téléphone : l'image et les trois boutons
            appelNormalVu = true;
            appelLance = true;
            yeux = false;
            menuJusqua = 0;
            enleverPastille();
        }
        final boolean hp = e == AppelVue.APPEL && hautParleurAllume();
        final boolean coupe = e == AppelVue.APPEL && microCoupe();
        final boolean debut = e != AppelVue.RIEN && !QuiAppelle.connu();
        final String qui = BuildConfig.ESSAI ? QuiAppelle.nom(this, e) : null;
        if (BuildConfig.ESSAI && debut && qui == null && viteFin < SystemClock.uptimeMillis() - 20_000) appelArrive();      // personne ne nous a prévenus : on cherche vite, une fois par appel
        if (MainActivity.ecran != null) MainActivity.ecran.montrerAppel(e, hp, coupe, qui);
        if (voileAppel != null) {
            voileAppel.montrer(e, hp, coupe, qui);
            float a = e == AppelVue.RIEN ? 1f : 0.5f;
            if (voileLogo != null && voileLogo.getAlpha() != a) voileLogo.setAlpha(a);        // on voit Nour, un peu transparente
        }
        Avatar.appel(e != AppelVue.RIEN);
        final boolean enLigne = e != AppelVue.SONNE && !sonne() && appelPourSon();      // dès qu'elle décroche, sans attendre l'image d'appel
        ecouterJoue(enLigne);
        if (enLigne && autoDebut == 0) { autoDebut = SystemClock.uptimeMillis(); autoFait = SonAppel.ATTENDRE; autoEssais = 0; autoManuel = false; sonSuivi = null; ui.postDelayed(autoSon, 500); }
        if (ouiNon == null) ouiNon = new OuiNon(this, oui -> {
            info(oui ? "« oui » : on décroche" : "« non » : on refuse");
            vibrer(this);
            if (!sonne()) return;
            if (oui) decrocher(); else refuser();
        });
        if (e == AppelVue.SONNE) ouiNon.demarrer(); else ouiNon.arreter();
    }

    /** Elle vient de décrocher ou de raccrocher : un deuxième toucher tout de suite ne compte pas.
     *  quand : l'heure où le doigt s'est posé (un téléphone lent traite parfois le deuxième toucher bien plus tard). */
    boolean vientDeRepondre(long quand) { return quand < bloqueJusqua; }

    /** « Non » : l'appel est refusé. */
    void refuser() {
        if (ouiNon != null) ouiNon.arreter();
        bloqueJusqua = SystemClock.uptimeMillis() + 2000;
        if (BuildConfig.ESSAI) finVoile = SystemClock.uptimeMillis() + 2500;
        sansTeteJusqua = SystemClock.uptimeMillis() + 3000;
        cacherTete();
        boolean telephone = false;
        try {
            android.telephony.TelephonyManager tm = (android.telephony.TelephonyManager) getSystemService(TELEPHONY_SERVICE);
            telephone = tm != null && permis(android.Manifest.permission.READ_PHONE_STATE)
                    && tm.getCallState() == android.telephony.TelephonyManager.CALL_STATE_RINGING;
        } catch (Exception ignored) { }
        if (telephone && android.os.Build.VERSION.SDK_INT >= 28 && permis(android.Manifest.permission.ANSWER_PHONE_CALLS)) { finAppel(); return; }
        ui.postDelayed(() -> {                   // WhatsApp : le bouton « Refuser »
            AccessibilityNodeInfo b = trouverDansFenetres(MOTS_REFUSER);
            if (b != null) cliquerNoeud(b); else info("bouton refuser introuvable");
        }, 200);
    }

    /** Fin d'appel (ou appel refusé) demandée à Android. */
    @android.annotation.SuppressLint("MissingPermission")   // vérifiée par ceux qui l'appellent
    private void finAppel() {
        if (android.os.Build.VERSION.SDK_INT < 28) return;
        final android.telecom.TelecomManager tc = (android.telecom.TelecomManager) getSystemService(TELECOM_SERVICE);
        if (tc != null) aPart(() -> { try { tc.endCall(); } catch (Exception ignored) { } });
    }

    /** Appli de test : demandé à part. Android peut mettre plusieurs secondes à répondre, l'appli ne doit pas se figer. */
    private static void aPart(Runnable r) { if (BuildConfig.ESSAI) new Thread(r).start(); else r.run(); }

    private static final String[] MOTS_HAUT_PARLEUR = {"haut parleur", "speaker"};
    private static final String[] MOTS_MICRO = {"couper le micro", "desactiver le micro", "activer le micro", "couper le son", "retablir le son",
            "reactiver le son", "activer le son", "muet", "silencieux", "sourdine", "mute", "micro"};

    @SuppressWarnings("deprecation")
    boolean hautParleurAllume() {
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am == null) return false;
            if (BuildConfig.ESSAI && appelNormal()) {                   // un appel normal : seulement la vraie sortie du son, pas ce qu'une application a demandé
                final int s = sortie();
                if (s != 0) return s == android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER;
            }
            if (am.isSpeakerphoneOn()) return true;
            if (android.os.Build.VERSION.SDK_INT < 31) return false;
            android.media.AudioDeviceInfo a = am.getCommunicationDevice();
            if (a != null && a.getType() == android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) return true;
            return appelNormal() && sortie() == android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER;
        } catch (Exception e) { return false; }
    }
    /** Par où le son de l'appel sort vraiment, d'après Android. Pendant un appel normal, les deux autres réponses parlent de ce que les applications ont demandé, pas de ce que le téléphone fait :
     *  le haut-parleur s'allumait peut-être, on ne le voyait pas, et le moyen suivant l'éteignait. 0 : on ne sait pas. */
    private int sortie() {
        if (android.os.Build.VERSION.SDK_INT < 33) return 0;
        try {
            java.util.List<android.media.AudioDeviceInfo> l = ((AudioManager) getSystemService(AUDIO_SERVICE)).getAudioDevicesForAttributes(
                    new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build());
            return l.isEmpty() ? 0 : l.get(0).getType();
        } catch (Exception e) { return 0; }
    }

    private boolean microApp = false, microNous = false, sonNous = false;      // coupé avec le bouton de WhatsApp ; réglages faits par nous, à défaire à la fin de l'appel
    boolean microCoupe() {
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            return microApp || am != null && am.isMicrophoneMute();
        } catch (Exception e) { return microApp; }
    }

    private boolean reglageEnCours = false;                      // un réglage à la fois : un deuxième toucher tout de suite n'annule pas le premier
    private long reglageA = 0;
    private boolean commenceReglage() {
        long now = SystemClock.uptimeMillis();
        if (reglageEnCours && now - reglageA < 13_000) return false;
        reglageEnCours = true;
        reglageA = now;
        return true;
    }

    /** Allume ou éteint le haut-parleur : on appuie sur le vrai bouton de l'écran d'appel (téléphone ou WhatsApp), qui est derrière Nour, et on vérifie que ça a marché. */
    void hautParleur() {
        if (!commenceReglage()) return;
        reglageAuto = false;
        autoManuel = true;                                       // quelqu'un a choisi : on ne le contredit pas tant que le téléphone ne bouge pas vers l'oreille, ou de l'oreille
        final Boolean b = appelNormal() ? etatBoutonHp() : null;
        reglage(true, !(b != null ? b : hautParleurSuivi()), 0);
    }
    /** « Activé » ou « Désactivé », lu sur le bouton haut-parleur de l'écran d'appel. null : pas de bouton, ou il ne le dit pas. */
    private Boolean etatBoutonHp() {
        for (AccessibilityNodeInfo b : boutonsAppel(true)) { final Boolean e = etatBoutonHp(b); if (e != null) return e; }
        return null;
    }
    private static Boolean etatBoutonHp(AccessibilityNodeInfo b) {
        if (!String.valueOf(b.getPackageName()).contains("incallui")) return null;      // ailleurs, les mots veulent parfois dire « ce que le bouton va faire »
        final CharSequence d = b.getContentDescription() != null ? b.getContentDescription() : b.getText();
        return d == null ? null : SonAppel.etatBouton(MainActivity.norm(d.toString()));
    }

    // ------------------------------------------------------------------ le haut-parleur tout seul (demande de son fils, 29 décembre 2026) : loin de l'oreille, haut-parleur ; à l'oreille, l'écouteur
    private long autoDebut = 0, autoA = 0;                       // autoDebut 0 : pas d'appel
    private int autoFait = SonAppel.ATTENDRE, autoEssais = 0;
    private boolean autoManuel = false, reglageAuto = false;
    private Boolean sonSuivi = null;                             // le bouton a bien changé, mais Android dit le contraire : on croit le bouton, jusqu'à la fin de l'appel
    private boolean hautParleurSuivi() { return sonSuivi != null ? sonSuivi : hautParleurAllume(); }
    private final Runnable autoSon = this::suivreOreille;
    private void suivreOreille() {
        if (!appelPourSon()) { autoDebut = 0; sonSuivi = null; if (sonNous && !appelLance) remettreSon(); return; }
        ui.postDelayed(autoSon, 250);
        final long now = SystemClock.uptimeMillis();
        if (reglageEnCours && now - reglageA < 13_000 || now - autoDebut < 1200 || !ecouteJoue || accessoire()) return;      // le son de l'appel s'installe ; un casque ou un appareil auditif : on ne touche à rien
        final int v = SonAppel.voulu(proche, now - procheDepuis, now - Math.max(procheA, autoDebut));
        if (v == SonAppel.ATTENDRE) return;
        if (v != autoFait) { autoFait = v; autoEssais = 0; autoManuel = false; }
        else if (autoManuel || autoEssais >= 2 || autoEssais > 0 && now - autoA < 4000) return;
        final boolean voulu = v == SonAppel.HAUT_PARLEUR;
        if (hautParleurSuivi() == voulu || !commenceReglage()) return;
        autoEssais++;
        autoA = now;
        reglageAuto = true;
        reglage(true, voulu, 0);
    }
    /** Un casque, des écouteurs, une voiture ou un appareil auditif sont branchés. */
    private boolean accessoire() {
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am == null) return true;
            for (android.media.AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) if (SonAppel.accessoire(d.getType())) return true;
        } catch (Exception ignored) { }
        return false;
    }

    /** Coupe ou remet le micro : l'autre personne n'entend plus, l'appel continue. */
    void micro() {
        if (!commenceReglage()) return;
        reglageAuto = false;
        reglage(false, !microCoupe(), 0);
    }

    private boolean etatReglage(boolean son) { return son ? hautParleurAllume() : microCoupe(); }

    /** Quatre moyens, l'un après l'autre, tant que rien n'a changé : le bouton de l'écran d'appel, celui de la notification, un vrai toucher sur l'écran d'appel, Android. */
    private void reglage(final boolean son, final boolean voulu, final int rang) {
        if (!appelPourSon()) { reglageEnCours = false; return; }
        final java.util.List<AccessibilityNodeInfo> l = boutonsAppel(son);
        if (rang < Math.min(2, l.size())) {
            final AccessibilityNodeInfo b = l.get(rang);
            final String avant = decrit(b);
            final Boolean dit = son ? etatBoutonHp(b) : null;
            if (dit != null && dit == voulu) { finReglage(true, voulu, true, "déjà"); return; }      // le presser ferait le contraire
            if (b.performAction(AccessibilityNodeInfo.ACTION_CLICK)) attendre(son, voulu, b, avant, 8, "bouton", () -> reglage(son, voulu, rang + 1));
            else reglage(son, voulu, rang + 1);
            return;
        }
        if (Notifs.boutonAppel(son ? MOTS_HAUT_PARLEUR : MOTS_MICRO)) attendre(son, voulu, null, "", 8, "notification", () -> reglageToucher(son, voulu));
        else reglageToucher(son, voulu);
    }
    private void reglageToucher(final boolean son, final boolean voulu) {
        if (reglageAuto && (!voulu || !vraiAppel())) { reglageAndroid(true, voulu); return; }      // il arrive à l'oreille : on ne ramène aucun écran, la joue est déjà là ; ni quand quelqu'un se sert de WhatsApp lui-même
        montrerEcranAppel();
        reglageToucher(son, voulu, boutonsAppel(son).isEmpty(), 0);
    }
    /** cache : l'écran d'appel n'était pas affiché derrière Nour. On attend qu'il arrive (3 s au plus), on presse son bouton, et seulement ensuite un vrai toucher. */
    private void reglageToucher(final boolean son, final boolean voulu, final boolean cache, final int essai) {
        ui.postDelayed(() -> {
            if (!vraiAppel()) { reglageEnCours = false; return; }
            if (etatReglage(son) == voulu) { finReglage(son, voulu, true, "en retard"); return; }
            java.util.List<AccessibilityNodeInfo> l = boutonsAppel(son);
            if (l.isEmpty()) {
                if (son && essai == 2 && appelNormal() && !Notifs.ouvrirAppel(this)) Journal.note(this, "écran d'appel : pas de notification à ouvrir");
                if (son && essai < 8) reglageToucher(son, voulu, cache, essai + 1); else reglageAndroid(son, voulu);
                return;
            }
            final AccessibilityNodeInfo b = l.get(0);
            final String avant = decrit(b);
            final Runnable doigt = () -> {
                if (etatReglage(son) == voulu) { finReglage(son, voulu, true, "en retard"); return; }
                final Boolean dit = son ? etatBoutonHp(b) : null;
                if (dit != null && dit == voulu) { finReglage(true, voulu, true, "déjà"); return; }
                toucherNoeud(b);
                attendre(son, voulu, b, avant, 8, "vrai toucher", () -> reglageAndroid(son, voulu));
            };
            if (cache && b.performAction(AccessibilityNodeInfo.ACTION_CLICK)) attendre(son, voulu, b, avant, 8, "bouton, écran d'appel ramené", doigt); else doigt.run();
        }, essai == 0 ? 900 : 350);
    }
    private void reglageAndroid(final boolean son, final boolean voulu) {
        directement(son, voulu);
        ui.postDelayed(() -> {
            boolean marche = etatReglage(son) == voulu;
            if (!marche) noterBoutons();
            finReglage(son, voulu, marche, "Android");
        }, 700);
    }
    /** On regarde tous les quarts de seconde si ça a marché, sinon on passe au moyen suivant. */
    private void attendre(boolean son, boolean voulu, AccessibilityNodeInfo b, String avant, int fois, String comment, Runnable sinon) {
        ui.postDelayed(() -> {
            if (etatReglage(son) == voulu || b != null && !avant.equals(decrit(b))) {
                if (!son && b != null && String.valueOf(b.getPackageName()).startsWith("com.whatsapp")) microApp = voulu;
                finReglage(son, voulu, true, comment);
            } else if (fois > 1) attendre(son, voulu, b, avant, fois - 1, comment, sinon);
            else sinon.run();
        }, 250);
    }

    /** Rien n'a marché : le Journal garde le nom des boutons de l'écran d'appel (jamais un numéro). */
    private void noterBoutons() {
        StringBuilder t = new StringBuilder(), f = new StringBuilder();
        try {
            for (android.view.accessibility.AccessibilityWindowInfo w : getWindows()) {
                AccessibilityNodeInfo r = racine(w);
                if (r != null && r.getPackageName() != null) f.append(r.getPackageName()).append(' ');
                if (r == null || r.getPackageName() == null || boutonRaccrocher(r) == null) continue;
                t.append(r.getPackageName()).append(" : ");
                nomsAppel(r, t);
            }
        } catch (Exception ignored) { }
        Journal.note(this, "boutons de l'écran d'appel : " + (t.length() == 0 ? "aucun trouvé" : t) + " ; fenêtres : " + f + "; sortie du son : " + sortie() + (Notifs.permis(this) ? "" : " ; accès aux notifications NON"));
    }
    private static void nomsAppel(AccessibilityNodeInfo n, StringBuilder t) {
        if (n == null || t.length() > 400) return;
        CharSequence d = n.getContentDescription() != null ? n.getContentDescription() : n.getText();
        if (n.isClickable() && d != null && !d.toString().matches(".*[0-9]{2}.*")) t.append(d).append(" | ");
        for (int i = 0; i < n.getChildCount(); i++) nomsAppel(n.getChild(i), t);
    }

    /** Tout ce qui dit si le bouton est allumé, y compris les images et les mots qu'il contient. */
    private static String decrit(AccessibilityNodeInfo n) {
        try { n.refresh(); } catch (Exception ignored) { }
        StringBuilder t = new StringBuilder();
        decrit(n, t, 0);
        return t.toString();
    }
    private static void decrit(AccessibilityNodeInfo n, StringBuilder t, int fond) {
        if (n == null || fond > 3) return;
        t.append(n.isChecked()).append(n.isSelected()).append(n.getContentDescription()).append(n.getText());
        if (android.os.Build.VERSION.SDK_INT >= 30) t.append(n.getStateDescription());
        for (int i = 0; i < n.getChildCount(); i++) decrit(n.getChild(i), t, fond + 1);
    }

    /** Elle ne voit pas : 1 vibration = haut-parleur allumé ou micro coupé, 2 = retour à la normale, 1 très longue = ça n'a pas marché. */
    private void finReglage(boolean son, boolean voulu, boolean marche, String comment) {
        reglageEnCours = false;
        final boolean seul = son && reglageAuto;
        reglageAuto = false;
        if (son && marche) sonSuivi = hautParleurAllume() == voulu ? null : (Boolean) voulu;
        Journal.note(this, (seul ? "tout seul : " : "") + (son ? "haut-parleur " + (voulu ? "allumé" : "éteint") : "micro " + (voulu ? "coupé" : "remis")) + (marche ? "" : " : RATÉ") + " (" + comment + ")");
        if (seul) { majTete(); return; }                         // rien à sentir : elle n'a rien touché
        if (marche) { vibrer(this); if (!voulu) ui.postDelayed(() -> vibrer(this), 550); } else vibrer(this, 1200);
        majTete();
    }

    @SuppressWarnings("deprecation")
    private void directement(boolean son, boolean voulu) {
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am == null) return;
            if (!son) { am.setMicrophoneMute(voulu); microNous = voulu; if (!voulu) microApp = false; return; }
            sonNous = voulu;
            if (android.os.Build.VERSION.SDK_INT < 31) { am.setSpeakerphoneOn(voulu); return; }
            if (!voulu) { am.clearCommunicationDevice(); return; }
            for (android.media.AudioDeviceInfo a : am.getAvailableCommunicationDevices())
                if (a.getType() == android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) { am.setCommunicationDevice(a); return; }
        } catch (Exception e) { Journal.note(this, "réglage du son refusé : " + e.getClass().getSimpleName()); }
    }

    /** L'appel est fini : ce que nous avons réglé nous-mêmes redevient normal. */
    @SuppressWarnings("deprecation")
    private void remettreSon() {
        microApp = false;
        reglageEnCours = false;
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null && microNous) am.setMicrophoneMute(false);
            if (am != null && sonNous) { if (android.os.Build.VERSION.SDK_INT < 31) am.setSpeakerphoneOn(false); else am.clearCommunicationDevice(); }
        } catch (Exception ignored) { }
        microNous = sonNous = false;
    }

    /** Les boutons de l'écran d'appel pour le haut-parleur (son) ou pour le micro. */
    private java.util.List<AccessibilityNodeInfo> boutonsAppel(boolean son) {
        java.util.List<AccessibilityNodeInfo> l = new java.util.ArrayList<>(), systeme = new java.util.ArrayList<>();
        try {
            for (android.view.accessibility.AccessibilityWindowInfo w : getWindows()) {
                AccessibilityNodeInfo r = racine(w);
                if (r == null || r.getPackageName() == null || getPackageName().contentEquals(r.getPackageName())) continue;
                boolean sys = "com.android.systemui".contentEquals(r.getPackageName()), ecran = !sys && boutonRaccrocher(r) != null;
                if (son) { if (!sys) parIdentifiant(r, l); boutonsAppel(r, MOTS_HAUT_PARLEUR, sys ? systeme : l, ecran ? 120 : 40); }
                else if (ecran) boutonsAppel(r, MOTS_MICRO, l, 120);      // « muet », « silencieux » : seulement sur un écran d'appel
            }
        } catch (Exception ignored) { }
        if (l.isEmpty()) l.addAll(systeme);                      // la notification de l'appel
        return l;
    }
    /** Le bouton du haut-parleur par son nom interne : le mot écrit dessus change d'un téléphone à l'autre. Seulement dans l'écran d'appel du téléphone. */
    private void parIdentifiant(AccessibilityNodeInfo n, java.util.List<AccessibilityNodeInfo> l) {
        if (n == null || l.size() >= 4 || n.getPackageName() == null || !n.getPackageName().toString().matches(".*(incallui|dialer|telecom|android\\.phone).*")) return;
        String id = n.getViewIdResourceName();
        if (id != null && id.substring(id.indexOf('/') + 1).toLowerCase(java.util.Locale.ROOT).contains("speaker")) {
            AccessibilityNodeInfo c = n;
            for (int k = 0; k < 4 && c != null && !c.isClickable(); k++) c = c.getParent();
            if (c != null && c.isClickable() && c.isEnabled() && !l.contains(c)) l.add(c);
        }
        for (int i = 0; i < n.getChildCount(); i++) parIdentifiant(n.getChild(i), l);
    }
    private void boutonsAppel(AccessibilityNodeInfo n, String[] mots, java.util.List<AccessibilityNodeInfo> l, int auPlus) {
        if (n == null || l.size() >= 4) return;
        for (CharSequence d : new CharSequence[]{n.getContentDescription(), n.getText()}) {
            if (d == null) continue;
            String t = MainActivity.norm(d.toString()).trim();
            boolean oui = false;
            if (mots == MOTS_HAUT_PARLEUR && String.valueOf(n.getPackageName()).matches(".*(incallui|dialer|telecom).*") && SonAppel.hp(t)) oui = true;      // Samsung : « Désactivé, HP, Touche »
            else if (t.length() < auPlus) for (String m : mots) if (t.contains(m)) { oui = true; break; }       // certains téléphones décrivent le bouton avec toute une phrase
            if (!oui) continue;
            AccessibilityNodeInfo c = n;
            for (int k = 0; k < 4 && c != null && !c.isClickable(); k++) c = c.getParent();
            if (c != null && c.isClickable() && c.isEnabled() && !l.contains(c)) l.add(c);
            break;
        }
        for (int i = 0; i < n.getChildCount(); i++) boutonsAppel(n.getChild(i), mots, l, auPlus);
    }

    private float bX, bY;
    private boolean bBon = false;
    /** Un doigt sur un bouton de l'image d'appel. Haut-parleur et micro partent dès que le doigt se pose ; « Enlever l'image » demande un vrai toucher court :
     *  la main qui tient le téléphone, posée en bas, l'enlevait toute seule. */
    void boutonAppel(android.view.MotionEvent e, int zone) {
        int a = e.getActionMasked();
        if (a == android.view.MotionEvent.ACTION_DOWN) {
            bX = e.getX(); bY = e.getY();
            bBon = !vientDeRepondre(e.getDownTime()) && !(zone == AppelVue.HAUT_PARLEUR ? joueHautParleur(e) : joueBouton(e));
            if (!bBon) Journal.note(this, "bouton d'appel ignoré : " + (vientDeRepondre(e.getDownTime()) ? "on vient de décrocher" : "la joue, d'après le capteur"));
            if (bBon && (zone == AppelVue.HAUT_PARLEUR || zone == AppelVue.MICRO)) lancerBouton(zone);
            return;
        }
        if (zone != AppelVue.IMAGE || !bBon) return;
        if (tropLarge(e)) { bBon = false; return; }
        if (a == android.view.MotionEvent.ACTION_CANCEL) { bBon = false; if (proche) lancerBouton(zone); return; }      // l'écran vient de s'éteindre sous la main
        if (a != android.view.MotionEvent.ACTION_UP) return;
        bBon = false;
        float loin = 40 * getResources().getDisplayMetrics().density;
        if (Math.abs(e.getX() - bX) < loin && Math.abs(e.getY() - bY) < loin && e.getEventTime() - e.getDownTime() < 1500) lancerBouton(zone);
    }
    /** Le capteur du haut est couvert : une main qui passe, ou l'oreille qui arrive ? On attend une seconde pour le savoir. */
    private void lancerBouton(final int zone) {
        if (zone == AppelVue.HAUT_PARLEUR || !proche || !aLOreille()) { faireBouton(zone); return; }      // la main qui va vers le bouton du haut couvre le capteur : ce n'est pas l'oreille
        ui.postDelayed(() -> { if (!proche && vraiAppel()) faireBouton(zone); }, 1000);
    }
    private void faireBouton(int zone) {
        if (zone == AppelVue.HAUT_PARLEUR) hautParleur();
        else if (zone == AppelVue.MICRO) micro();
        else ui.post(this::enleverLogo);
    }

    /** Comme joue(), mais la main qui approche du capteur ne compte pas : il faut que le haut du téléphone soit couvert depuis plus d'une seconde. */
    boolean joueBouton(android.view.MotionEvent e) {
        if (!vraiAppel()) return false;
        if (tropLarge(e)) return true;
        return proche && SystemClock.uptimeMillis() - procheDepuis > 1200 && (aLOreille() || !accessoire());
    }
    /** Pour le haut-parleur : son bouton du haut est tout près du capteur. Il faut 3 secondes couvert pour croire que c'est l'oreille. */
    private boolean joueHautParleur(android.view.MotionEvent e) { return vraiAppel() && (tropLarge(e) || proche && SystemClock.uptimeMillis() - procheDepuis > 3000 && aLOreille()); }
    private long procheDepuis = 0;
    private boolean tropLarge(android.view.MotionEvent e) { return e.getTouchMajor() > 30f / 25.4f * getResources().getDisplayMetrics().xdpi; }       // une surface de plus de 3 cm n'est pas un doigt

    @android.annotation.SuppressLint("MissingPermission")   // vérifiée juste dessous (permis)
    private void montrerEcranAppel() {
        try {
            android.telecom.TelecomManager tc = (android.telecom.TelecomManager) getSystemService(TELECOM_SERVICE);
            if (tc != null && permis(android.Manifest.permission.READ_PHONE_STATE)) tc.showInCallScreen(false);
        } catch (Exception ignored) { }
    }

    private void montrerTete() {
        if (tete != null) return;
        android.view.WindowManager wm = (android.view.WindowManager) getSystemService(WINDOW_SERVICE);
        android.view.WindowManager.LayoutParams lp = new android.view.WindowManager.LayoutParams(
                android.view.WindowManager.LayoutParams.MATCH_PARENT,
                android.view.WindowManager.LayoutParams.MATCH_PARENT,
                android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | android.view.WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                BuildConfig.ESSAI ? android.graphics.PixelFormat.TRANSLUCENT : android.graphics.PixelFormat.OPAQUE);
        if (BuildConfig.ESSAI) {                    // appli de test : une vitre invisible ; l'image de Nour est dans le voile, qui ne bouge pas
            android.view.View v = new android.view.View(this);
            v.setBackgroundColor(0x01000000);
            v.setOnTouchListener((x, e) -> toucheVitre(e));
            lp.setTitle("vitre");
            try { wm.addView(v, lp); tete = v; teteLp = lp; } catch (Exception ex) { info("vitre impossible : " + ex.getClass().getSimpleName()); }
            return;
        }
        FaceView f = new FaceView(this);
        f.setInfo(enAppel() ? "Appel : touchez pour raccrocher" : "Touchez : pause · appui long : arrêter");
        f.setSansVisage(true);
        f.setOnTouchListener((v, e) -> toucheTete(e));
        android.widget.FrameLayout fl = new android.widget.FrameLayout(this);
        teteVideo = new VisageVideo(this);
        fl.addView(teteVideo);
        fl.addView(f);
        teteFace = f;
        try { wm.addView(fl, lp); tete = fl; }
        catch (Exception ex) { info("tête jaune impossible : " + ex.getClass().getSimpleName()); }
    }

    private void cacherTete() {
        if (tete == null) return;
        lacherCroix();
        ui.removeCallbacks(tAppuiLong);
        try { ((android.view.WindowManager) getSystemService(WINDOW_SERVICE)).removeView(tete); } catch (Exception ignored) { }
        tete = null; teteFace = null; teteVideo = null; teteLp = null;
        ui.removeCallbacks(glisserVoulu);
    }

    // ------------------------------------------------------------------ appli de test : le doigt devant une vidéo
    /** On décide quand le doigt se LÈVE, jamais avant : tant qu'un vrai doigt touche l'écran, Android annule le geste refait sur TikTok. */
    private android.view.WindowManager.LayoutParams teteLp = null;
    private final android.util.SparseArray<float[]> doigts = new android.util.SparseArray<>();      // chaque doigt posé : x, y, le plus loin en x et en y ; heure
    private boolean gesteAppel = false;
    private int sensVoulu = 0;                                   // un glissement reconnu, à refaire dès que l'écran est libre
    private final Runnable glisserVoulu = this::faireGlissement;
    private void faireGlissement() {
        int s = sensVoulu;
        sensVoulu = 0;
        ui.removeCallbacks(glisserVoulu);
        if (s != 0) teteGlisser(s > 0);
    }

    // ------------------------------------------------------------------ les notifications : le doigt descend depuis le haut de l'écran, comme d'habitude
    private final Volet volet = new Volet();
    private boolean volet(android.view.MotionEvent e) {
        if (!BuildConfig.ESSAI) return false;
        int quoi = volet.doigt(e.getActionMasked(), e.getRawX(), e.getRawY(), getResources().getDisplayMetrics().density);
        if (quoi == Volet.OUVRIR) ouvrirNotifs();
        return quoi != Volet.RIEN;
    }
    /** Le logo s'écarte tant que les notifications sont ouvertes, puis il revient tout seul. */
    void ouvrirNotifs() {
        Journal.note(this, "notifications ouvertes");
        if (!nourLa()) ecarterLogo(120_000);
        performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
    }

    private boolean toucheVitre(android.view.MotionEvent e) {
        final int a = e.getActionMasked(), i = e.getActionIndex();
        if (gesteRevenu(e)) return true;
        if (volet(e)) { ui.removeCallbacks(tAppuiLong); return true; }
        if (a == android.view.MotionEvent.ACTION_DOWN) {
            doigts.clear();
            sensVoulu = 0;
            ui.removeCallbacks(glisserVoulu);
            gesteAppel = enAppel() || sonne();                   // un appel : rien ne change, un toucher raccroche ou décroche
        }
        if (gesteAppel) return toucheTete(e);
        if (toucheCroix(e)) { ui.removeCallbacks(tAppuiLong); return true; }
        final float d = getResources().getDisplayMetrics().density;
        switch (a) {
            case android.view.MotionEvent.ACTION_DOWN:
                tDebut = e.getDownTime();
                tGlisse = false;
                tJoue = false;
            case android.view.MotionEvent.ACTION_POINTER_DOWN:
                doigts.put(e.getPointerId(i), new float[]{e.getX(i), e.getY(i), 0, 0, e.getEventTime() - e.getDownTime()});
                if (!auBord(e, i)) { ui.removeCallbacks(tAppuiLong); ui.postDelayed(tAppuiLong, 2000); }
                return true;
            case android.view.MotionEvent.ACTION_MOVE:
                for (int k = 0; k < e.getPointerCount(); k++) plusLoin(e, k, d);
                return true;
            case android.view.MotionEvent.ACTION_POINTER_UP:      // un doigt se lève, un autre reste (la main qui tient le téléphone)
            case android.view.MotionEvent.ACTION_UP: {
                plusLoin(e, i, d);
                final float[] p = doigts.get(e.getPointerId(i));
                doigts.remove(e.getPointerId(i));
                final boolean dernier = a == android.view.MotionEvent.ACTION_UP;
                if (dernier) ui.removeCallbacks(tAppuiLong);
                if (p == null || tGlisse) return true;            // déjà compté comme un appui long
                int quoi = Doigt.juger(p[2] / d, p[3] / d, e.getEventTime() - e.getDownTime() - (long) p[4]);
                if (quoi == Doigt.HAUT || quoi == Doigt.BAS) {
                    ui.removeCallbacks(tAppuiLong);
                    sensVoulu = quoi;
                    if (!dernier) { ui.postDelayed(glisserVoulu, 120); return true; }
                } else if (quoi == Doigt.TOUCHER && !auBord(e, i)) {
                    ui.removeCallbacks(tAppuiLong);
                    final long leve = e.getEventTime();
                    if (tropLarge(e) || !Doigt.expres(leve - e.getDownTime() - (long) p[4], frole == 0 ? -1 : leve - frole)) {      // frôlé : la vidéo continue
                        frole = tropLarge(e) ? 0 : leve;
                        Journal.note(this, "écran frôlé : rien");
                        return true;
                    }
                    frole = 0;
                    teteToucher();
                    return true;
                }
                if (dernier) {
                    if (sensVoulu == 0 && sensRate != 0 && SystemClock.uptimeMillis() - rateA < 4000) sensVoulu = sensRate;      // la main empêchait le glissement : elle vient de se lever
                    faireGlissement();
                }
                return true;
            }
            case android.view.MotionEvent.ACTION_CANCEL:
                ui.removeCallbacks(tAppuiLong);
                sensVoulu = 0;
                return true;
        }
        return true;
    }
    private long frole = 0;                                     // le dernier toucher trop court pour compter
    private boolean auBord(android.view.MotionEvent e, int i) { return Doigt.auBord(e.getX(i), tete == null ? getResources().getDisplayMetrics().widthPixels : tete.getWidth(), getResources().getDisplayMetrics().density); }
    private void plusLoin(android.view.MotionEvent e, int k, float d) {
        float[] p = doigts.get(e.getPointerId(k));
        if (p == null) return;
        float x = e.getX(k) - p[0], y = e.getY(k) - p[1];
        if (Math.abs(x) > Math.abs(p[2])) p[2] = x;
        if (Math.abs(y) > Math.abs(p[3])) p[3] = y;
        if (Math.max(Math.abs(p[2]), Math.abs(p[3])) > 24 * d) ui.removeCallbacks(tAppuiLong);       // il bouge : ce n'est pas un appui long
    }

    // ------------------------------------------------------------------ TikTok s'ouvre : on lui laisse le temps
    private long ouvreA = 0, ouvreSonA = 0;
    /** Elle n'entend encore rien et retouche l'écran : avant, ça annulait tout. Maintenant ça ne compte pas, jusqu'à une seconde et demie après le début du son (10 secondes au plus). */
    private boolean ouvreEncore() {
        if (ouvreA == 0) return false;
        long now = SystemClock.uptimeMillis();
        if (ouvreSonA == 0 && prepFin == 0 && (sonActif() || SofiaDit.parle() && SofiaDit.autresSons(this) > 0)) { ouvreSonA = now; Journal.note(this, "la vidéo a du son, " + (now - ouvreA) + " ms après la demande"); if (tkEtape == 0 && !recherche()) aDire = null; }      // la vidéo joue : plus aucune phrase dessus
        if (now - ouvreA > 10_000 || ouvreSonA != 0 && now - ouvreSonA > 1500) {
            if (ouvreSonA == 0) Journal.note(this, "la vidéo est ouverte mais n'a pas de son après 10 s");
            if (ouvreSonA == 0 && prepFin == 0 && !recherche()) rate("C'est ouvert, mais il n'y a pas de son.");
            ouvreA = 0;
            return false;
        }
        return true;
    }

    private boolean toucheTete(android.view.MotionEvent e) {
        float seuil = getResources().getDisplayMetrics().density * 70;
        if (BuildConfig.ESSAI && toucheCroix(e)) { ui.removeCallbacks(tAppuiLong); return true; }
        switch (e.getActionMasked()) {
            case android.view.MotionEvent.ACTION_DOWN:
                tY = e.getY(); tX = e.getX(); tDebut = e.getDownTime(); tGlisse = false;
                tBouton = false;
                if (BuildConfig.ESSAI && voileAppel != null) {
                    float[] q = droit(e);
                    int zone = voileAppel.zone(q[0], q[1]);
                    if (zone != AppelVue.RACCROCHER) {             // un bouton, ou juste à côté : ce toucher ne raccroche jamais
                        tBouton = true;
                        tZone = zone;
                        boutonAppel(e, zone);
                        return true;
                    }
                }
                tJoue = joue(e);
                ui.postDelayed(tAppuiLong, BuildConfig.ESSAI ? 2000 : 1500);
                return true;
            case android.view.MotionEvent.ACTION_MOVE: {
                if (tBouton) { boutonAppel(e, tZone); return true; }
                float dy = e.getY() - tY, dx = e.getX() - tX;
                if (Math.abs(dy) > seuil || Math.abs(dx) > seuil) ui.removeCallbacks(tAppuiLong);
                if (!tGlisse && Math.abs(dy) > seuil && Math.abs(dy) > Math.abs(dx) * 1.3f) {
                    tGlisse = true;
                    teteGlisser(dy < 0);
                }
                return true;
            }
            case android.view.MotionEvent.ACTION_UP:
                ui.removeCallbacks(tAppuiLong);
                if (tBouton) { tBouton = false; boutonAppel(e, tZone); return true; }
                if (tJoue || joue(e)) return true;                 // la joue contre l'écran : ce n'est pas un toucher
                if (!tGlisse) teteToucher();   // un toucher compte, même un peu long (moins de 2 s)
                return true;
            case android.view.MotionEvent.ACTION_CANCEL:
                ui.removeCallbacks(tAppuiLong);
                if (tBouton) { tBouton = false; boutonAppel(e, tZone); }
                return true;
        }
        return true;
    }

    private void teteToucher() {
        if (!parBouton && vientDeRepondre(tDebut)) return;                     // deux touchers de suite : on ne raccroche pas
        // On regarde l'écran : bouton « Répondre » = décrocher, bouton rouge « Terminer » = raccrocher
        boolean repondre = ecranSonnerie();
        if (BuildConfig.ESSAI && (repondre || sonne()) && MainActivity.ecran != null) MainActivity.ecran.couperPourAppel();      // le micro est rendu à l'appel
        if (repondre || sonne()) { decrocher(); return; }
        if (enAppel()) { raccrocher(); return; }
        if (BuildConfig.ESSAI && dzPkg != null) { dzSecours(); return; }
        if (BuildConfig.ESSAI && videoLance && ouvreEncore()) { vibrerDoux(); Journal.note(this, "touché pendant que la vidéo s'ouvre : on continue"); return; }
        if (BuildConfig.ESSAI && prepFin != 0) { annulerPrep(); return; }
        if (BuildConfig.ESSAI) {                                  // appli de test : pause, retour à Nour, on parle à Gemini
            Journal.note(this, "touché : Nour revient");
            final String nom = pkgCourant.contains("youtube") ? "YouTube" : estVideo(pkgCourant) ? "TikTok" : null;
            vibrer(this);
            sansTeteJusqua = SystemClock.uptimeMillis() + 2500;
            cacherTete();
            MainActivity.dessous = true;                               // une autre application est dessous : c'est elle qu'on retrouve en fermant
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            if (nom != null) i.putExtra(MainActivity.EXTRA_PARLER, nom); else if (parBouton) i.putExtra(MainActivity.EXTRA_ECOUTE, true);
            startActivity(i);
            return;
        }
        if ("com.google.android.youtube".equals(pkgCourant)) {     // YouTube : bouton lecture / pause
            Lecteur.pkgPrefere = pkgCourant;
            Lecteur.pauseOuLecture(this);
            return;
        }
        // TikTok : un toucher au milieu de la vidéo = pause / reprise
        cacherTete();
        ui.postDelayed(() -> { toucherCentre(); ui.postDelayed(this::majTete, 250); }, 120);
    }

    private void teteGlisser(boolean versLeHaut) {
        if (enAppel()) return;
        if (BuildConfig.ESSAI) {
            if (estVideo(pkgCourant)) glisserDoigt(versLeHaut);  // sinon rien à faire glisser (l'application s'ouvre encore)
            return;
        }
        cacherTete();
        ui.postDelayed(() -> { glisser(versLeHaut); ui.postDelayed(this::majTete, 700); }, 150);
    }


    // --- appel qui arrive : toucher la tête jaune = décrocher ---
    static final String[] MOTS_DECROCHER = {"repondre", "accepter", "decrocher", "answer", "accept"};
    private long bloqueJusqua = 0;   // après avoir décroché, on ignore les touchers 3 secondes

    private boolean permis(String p) {
        return checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private long sonneVuA = 0;
    private boolean sonneVu = false;

    /** Un appel arrive (téléphone ou WhatsApp) ? La réponse est gardée un instant : on ne fouille pas l'écran trois fois de suite. */
    boolean sonne() {
        if (!BuildConfig.ESSAI) return chercheSonnerie();
        long t = SystemClock.uptimeMillis();
        if (t - sonneVuA > 150) { sonneVu = chercheSonnerie(); sonneVuA = SystemClock.uptimeMillis(); }
        return sonneVu;
    }

    private boolean chercheSonnerie() {
        if (BuildConfig.ESSAI && Notifs.whatsapp() == Notifs.SONNE && !vraiAppel()) return true;      // même si Nour était en train de parler ou d'écouter
        if (enAppel()) return false;
        try {
            if (permis(android.Manifest.permission.READ_PHONE_STATE)) {
                android.telephony.TelephonyManager tm = (android.telephony.TelephonyManager) getSystemService(TELEPHONY_SERVICE);
                if (tm != null && tm.getCallState() == android.telephony.TelephonyManager.CALL_STATE_RINGING) return true;
            }
        } catch (Exception ignored) { }
        // WhatsApp (ou autre) : un bouton « Répondre » / « Accepter » est vraiment à l'écran
        android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
        boolean sonnerie = am != null && am.getMode() == android.media.AudioManager.MODE_RINGTONE;
        if (!sonnerie && !"com.whatsapp".equals(pkgCourant)) return false;
        return ecranSonnerie();
    }

    static final String[] MOTS_REFUSER = {"refuser", "rejeter", "decline", "reject", "ignorer"};

    /** Un vrai écran d'appel entrant : il y a « Répondre » ET « Refuser » en même temps. */
    private boolean ecranSonnerie() {
        return trouverDansFenetres(MOTS_DECROCHER) != null && trouverDansFenetres(MOTS_REFUSER) != null;
    }

    private AccessibilityNodeInfo trouverDansFenetres(String[] mots) {
        java.util.List<AccessibilityNodeInfo> racines = new java.util.ArrayList<>();
        try {
            java.util.List<android.view.accessibility.AccessibilityWindowInfo> fen = getWindows();
            if (fen != null) for (android.view.accessibility.AccessibilityWindowInfo w : fen) { AccessibilityNodeInfo q = racine(w); if (q != null) racines.add(q); }
        } catch (Exception ignored) { }
        if (racines.isEmpty() && racineActive() != null) racines.add(racineActive());
        for (AccessibilityNodeInfo r : racines) {
            AccessibilityNodeInfo b = chercherMots(r, mots);
            if (b != null) return b;
        }
        return null;
    }

    private AccessibilityNodeInfo chercherMots(AccessibilityNodeInfo n, String[] mots) {
        if (n == null) return null;
        CharSequence d = n.getContentDescription() != null ? n.getContentDescription() : n.getText();
        if (d != null) {
            String t = MainActivity.norm(d.toString()).trim();
            if (t.length() < 40) for (String m : mots) if (t.contains(m)) return n;
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = chercherMots(n.getChild(i), mots);
            if (c != null) return c;
        }
        return null;
    }

    /** Le bouton qui décroche. « Répondre par message » n'en est pas un. */
    static boolean motRepondre(CharSequence d) { return motAppel(d, MOTS_DECROCHER) && !MainActivity.norm(d.toString()).contains("message"); }
    static boolean motRefuser(CharSequence d) { return motAppel(d, MOTS_REFUSER); }
    private static boolean motAppel(CharSequence d, String[] mots) {
        if (d == null) return false;
        String t = MainActivity.norm(d.toString()).trim();
        if (t.length() < 40) for (String m : mots) if (t.contains(m)) return true;
        return false;
    }

    // ------------------------------------------------------------------ décrocher WhatsApp : plusieurs moyens, l'un après l'autre, tant que ça sonne encore
    private long decrocheA = 0;
    private boolean decrocheEnCours() { return decrocheA != 0 && SystemClock.uptimeMillis() - decrocheA < 12_000; }
    private boolean telephoneSonne() {
        try {
            if (!permis(android.Manifest.permission.READ_PHONE_STATE)) return false;
            android.telephony.TelephonyManager tm = (android.telephony.TelephonyManager) getSystemService(TELEPHONY_SERVICE);
            return tm != null && tm.getCallState() == android.telephony.TelephonyManager.CALL_STATE_RINGING;
        } catch (Exception e) { return false; }
    }
    /** Ça sonne encore, pour de vrai : on ne croit pas qu'un appui a marché, on regarde. */
    private boolean whatsappSonneEncore() { return Notifs.whatsappMaintenant() == Notifs.SONNE || !enAppel() && ecranSonnerie(); }

    private void decrocherWhatsApp(final int pas) {
        final long now = SystemClock.uptimeMillis();
        if (pas > 0 && !whatsappSonneEncore()) {
            decrocheA = 0;
            sansTeteJusqua = now + 300;
            Journal.note(this, "WhatsApp ne sonne plus (" + DECROCHE_PAR[pas - 1] + ")" + (enAppel() ? " : en ligne" : ""));
            ui.postDelayed(this::majTete, 400);
            return;
        }
        sansTeteJusqua = now + 2500;                                 // la vitre s'écarte : l'appui doit arriver sur WhatsApp
        finVoile = now + 4000;
        bloqueJusqua = now + 3000;
        boolean fait = false;
        final AccessibilityNodeInfo b = pas == 0 || pas == 3 ? null : boutonRepondre();
        final boolean chezWhatsApp = b != null && String.valueOf(b.getPackageName()).startsWith("com.whatsapp");
        switch (pas) {
            case 0: fait = Notifs.repondreWhatsApp(this); break;
            case 1: case 4: fait = cliquerVraiment(b); break;
            case 2: cacherTete(); if (b != null) { toucherNoeud(b); fait = true; } break;
            case 3: { AccessibilityNodeInfo x = boutonRepondre(); fait = (x == null || !String.valueOf(x.getPackageName()).startsWith("com.whatsapp")) && Notifs.ouvrirWhatsAppQuiSonne(this); break; }      // le petit bandeau n'a pas marché : le grand écran
            case 5: cacherTete(); if (chezWhatsApp) { glisserDepuis(b); fait = true; } break;      // jamais sur le bandeau : ça le chasserait
            default:
                decrocheA = 0;
                noterSonnerie();
                vibrer(this, 1200);                                   // ça n'a pas marché : l'image s'en va, WhatsApp se voit et se touche
                appelLance = false;
                secours = true;
                cacherTete();
                majTete();
                return;
        }
        if (fait) Journal.note(this, "décrocher WhatsApp : " + DECROCHE_PAR[pas]);
        if (fait) ui.postDelayed(() -> decrocherWhatsApp(pas + 1), pas == 3 ? 1500 : 1200); else decrocherWhatsApp(pas + 1);
    }
    private static final String[] DECROCHE_PAR = {"notification", "bouton", "vrai toucher", "grand écran ouvert", "bouton du grand écran", "glissement"};

    private boolean cliquerVraiment(AccessibilityNodeInfo b) {
        AccessibilityNodeInfo c = b;
        while (c != null && !c.isClickable()) c = c.getParent();
        return c != null && c.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }
    /** « Répondre » d'une fenêtre où il y a aussi « Refuser ». Le mot exact d'abord : « Répondre » plutôt que « Glissez pour répondre ». */
    private AccessibilityNodeInfo boutonRepondre() {
        AccessibilityNodeInfo mieux = null;
        int note = 0;
        try {
            for (android.view.accessibility.AccessibilityWindowInfo w : getWindows()) {
                AccessibilityNodeInfo r = racine(w);
                if (r == null || chercherMots(r, MOTS_REFUSER) == null) continue;
                java.util.List<AccessibilityNodeInfo> l = new java.util.ArrayList<>();
                tousRepondre(r, l);
                for (AccessibilityNodeInfo n : l) {
                    int k = 1 + (n.isClickable() ? 1 : 0) + (exact(n) ? 2 : 0) + (String.valueOf(n.getPackageName()).startsWith("com.whatsapp") ? 4 : 0);
                    if (k > note) { note = k; mieux = n; }
                }
            }
        } catch (Exception ignored) { }
        return mieux;
    }
    private static CharSequence motDe(AccessibilityNodeInfo n) { return n.getContentDescription() != null ? n.getContentDescription() : n.getText(); }
    private static boolean exact(AccessibilityNodeInfo n) {
        String t = MainActivity.norm(String.valueOf(motDe(n))).trim();
        for (String m : MOTS_DECROCHER) if (t.equals(m)) return true;
        return false;
    }
    private static void tousRepondre(AccessibilityNodeInfo n, java.util.List<AccessibilityNodeInfo> l) {
        if (n == null || l.size() > 12) return;
        if (n.isVisibleToUser() && motRepondre(motDe(n))) l.add(n);
        for (int i = 0; i < n.getChildCount(); i++) tousRepondre(n.getChild(i), l);
    }
    /** Rien n'a décroché : le Journal garde seulement le nom des applications affichées et si le bouton a été vu. Jamais un nom ni un numéro. */
    private void noterSonnerie() {
        StringBuilder f = new StringBuilder();
        try { for (android.view.accessibility.AccessibilityWindowInfo w : getWindows()) { AccessibilityNodeInfo r = racine(w); if (r != null) f.append(r.getPackageName()).append(' '); } } catch (Exception ignored) { }
        AccessibilityNodeInfo b = boutonRepondre();
        Journal.note(this, "décrocher WhatsApp : RATÉ ; bouton Répondre " + (b == null ? "pas vu" : "vu dans " + b.getPackageName()) + " ; notification " + (Notifs.whatsappMaintenant() == Notifs.SONNE ? "vue" : "pas vue")
                + (Notifs.permis(this) ? "" : " (accès aux notifications NON)") + " ; fenêtres : " + f);
    }

    void decrocher() {
        if (BuildConfig.ESSAI && decrocheEnCours()) return;          // déjà en train de décrocher
        if (ouiNon != null) ouiNon.arreter();      // le micro est rendu à l'appel
        sansTeteJusqua = SystemClock.uptimeMillis() + 2500;
        appelLance = true;                         // pendant l'appel : la tête reste, toucher = raccrocher
        if (BuildConfig.ESSAI) finVoile = SystemClock.uptimeMillis() + 4000;
        bloqueJusqua = SystemClock.uptimeMillis() + 3000;
        if (BuildConfig.ESSAI && !telephoneSonne() && (Notifs.whatsapp() == Notifs.SONNE || permis(android.Manifest.permission.READ_PHONE_STATE))) { decrocheA = SystemClock.uptimeMillis(); decrocherWhatsApp(0); return; }
        // 1) bouton « Répondre » (notification WhatsApp, ou écran d'appel) : marche pour WhatsApp et souvent pour la SIM
        if (cliquerRepondre()) {
            info("décroché (bouton Répondre)");
            ui.postDelayed(() -> { if (sonne()) accepterTelephone(); }, 1200);
            return;
        }
        // 2) appel téléphone normal
        accepterTelephone();
        // 3) toujours en train de sonner : on cache la tête et on réessaie le bouton (avec glissement)
        ui.postDelayed(() -> {
            if (!sonne()) return;
            cacherTete();
            ui.postDelayed(() -> {
                AccessibilityNodeInfo bt = trouverDansFenetres(MOTS_DECROCHER);
                if (bt != null) { cliquerNoeud(bt); ui.postDelayed(() -> { if (sonne()) glisserDepuis(bt); }, 800); info("décroché (2e essai)"); }
                else { info("bouton décrocher introuvable"); }
                ui.postDelayed(() -> { if (sonne()) { secours = true; cacherTete(); } }, 2500);
                ui.postDelayed(this::majTete, 1500);
            }, 200);
        }, 1200);
    }

    private boolean cliquerRepondre() {
        AccessibilityNodeInfo bt = trouverDansFenetres(MOTS_DECROCHER);
        if (bt == null) return false;
        return cliquerNoeud(bt);
    }

    private boolean cliquerNoeud(AccessibilityNodeInfo b) {
        AccessibilityNodeInfo c = b;
        while (c != null && !c.isClickable()) c = c.getParent();
        if (c != null && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        toucherNoeud(b);
        return true;
    }

    @android.annotation.SuppressLint("MissingPermission")   // la permission est vérifiée juste dessous (permis)
    private void accepterTelephone() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26 && permis(android.Manifest.permission.ANSWER_PHONE_CALLS)) {
                final android.telecom.TelecomManager tc = (android.telecom.TelecomManager) getSystemService(TELECOM_SERVICE);
                if (tc != null) { aPart(() -> { try { tc.acceptRingingCall(); } catch (Exception ignored) { } }); info("décroché (téléphone)"); }
            }
        } catch (Exception ignored) { }
    }

    private void glisserDepuis(AccessibilityNodeInfo b) {
        android.graphics.Rect r = new android.graphics.Rect();
        try { b.refresh(); b.getBoundsInScreen(r); } catch (Exception e) { return; }
        if (r.isEmpty()) return;
        Path p = new Path();
        p.moveTo(r.centerX(), r.centerY());
        p.lineTo(r.centerX(), Math.max(0, r.centerY() - getResources().getDisplayMetrics().heightPixels * 0.35f));
        geste(p, 300);
    }

    // --- appels : raccrocher, et revenir sur la tête jaune après ---
    boolean enAppel() {
        android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
        if (am != null) {
            int m = am.getMode();
            if (m == android.media.AudioManager.MODE_IN_CALL || m == android.media.AudioManager.MODE_IN_COMMUNICATION) return true;
        }
        if (telephoneDecroche()) return true;
        return ecranAppelEnCours();
    }

    /** L'écran d'appel montre le bouton rouge « Terminer / Raccrocher » et pas de bouton « Répondre » : un appel est en cours. */
    private boolean ecranAppelEnCours() {
        if (!appelLance) return false;   // seulement un appel lancé ou décroché par l'appli
        try {
            if (ecranSonnerie()) return false;
            java.util.List<AccessibilityNodeInfo> l = new java.util.ArrayList<>();
            java.util.List<android.view.accessibility.AccessibilityWindowInfo> fen = getWindows();
            if (fen != null) for (android.view.accessibility.AccessibilityWindowInfo w : fen) {
                AccessibilityNodeInfo r = racine(w);
                if (r != null && r.getPackageName() != null && !getPackageName().contentEquals(r.getPackageName())) tousRaccrocher(r, l);
            }
            return !l.isEmpty();
        } catch (Exception e) { return false; }
    }

    private static final String[] MOTS_RACCROCHER = {"raccrocher", "raccroche", "mettre fin", "fin de l appel",
            "terminer l appel", "terminer", "fin d appel", "end call", "hang up", "fin"};

    /** Sécurité : si on n'arrive pas à raccrocher, la tête jaune s'en va pour tout le reste de l'appel. */
    static volatile boolean secours = false;

    void raccrocher() {
        info("raccrocher…");
        if (BuildConfig.ESSAI) { bloqueJusqua = SystemClock.uptimeMillis() + 1500; finVoile = SystemClock.uptimeMillis() + 9000; }
        sansTeteJusqua = SystemClock.uptimeMillis() + 6000;
        // la tête jaune doit s'écarter, sinon le doigt « virtuel » touche la tête au lieu du bouton rouge
        cacherTete();
        ui.postDelayed(this::raccrocherSuite, 250);
    }

    private void raccrocherSuite() {
        // 1) bouton rouge « Raccrocher » (WhatsApp, notification, écran d'appel)
        boolean bouton = cliquerRaccrocher() || BuildConfig.ESSAI && Notifs.raccrocher();      // appli de test : l'écran de WhatsApp n'est plus devant (bouton rond) : le bouton de sa notification
        // 2) appel normal : le téléphone sait raccrocher directement
        if (android.os.Build.VERSION.SDK_INT >= 28
                && checkSelfPermission(android.Manifest.permission.ANSWER_PHONE_CALLS) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            finAppel();
        }
        // 3) on vérifie : toujours en appel ? on cache la tête, on fait apparaître les boutons et on réessaie
        ui.postDelayed(() -> {
            if (!enAppel()) { info("raccroché" + (bouton ? " (bouton)" : " (téléphone)")); sansTeteJusqua = 0; return; }
            cacherTete();
            DisplayMetrics m = getResources().getDisplayMetrics();
            Path p = new Path();
            p.moveTo(m.widthPixels / 2f, m.heightPixels * 0.4f);
            if (!BuildConfig.ESSAI || !estAccueil(pkgCourant)) geste(p, 60);              // pas sur l'écran d'accueil : ce toucher ouvrirait une application
            ui.postDelayed(() -> {
                if (!cliquerRaccrocher() && BuildConfig.ESSAI) Notifs.raccrocher();
                ui.postDelayed(() -> {
                    if (enAppel()) {
                        // ça n'a pas marché : on ne bloque JAMAIS le téléphone, la tête jaune part
                        secours = true;
                        cacherTete();
                        info("raccrocher impossible : la tête jaune s'enlève");
                    } else info("raccroché (2e essai)");
                }, 1200);
            }, 700);
        }, 1500);
    }

    private boolean cliquerRaccrocher() {
        java.util.List<AccessibilityNodeInfo> racines = new java.util.ArrayList<>();
        try {
            java.util.List<android.view.accessibility.AccessibilityWindowInfo> fen = getWindows();
            if (fen != null) for (android.view.accessibility.AccessibilityWindowInfo w : fen) { AccessibilityNodeInfo q = racine(w); if (q != null) racines.add(q); }
        } catch (Exception ignored) { }
        if (racines.isEmpty() && racineActive() != null) racines.add(racineActive());
        java.util.List<AccessibilityNodeInfo> trouves = new java.util.ArrayList<>();
        for (AccessibilityNodeInfo r : racines) tousRaccrocher(r, trouves);
        // 1) un vrai bouton (cliquable) « Raccrocher / Terminer »
        for (AccessibilityNodeInfo n : trouves) {
            if (n.isClickable() && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        }
        // 2) juste le texte sous le bouton (WhatsApp : « Terminer ») : on touche le bouton rond juste au-dessus
        for (AccessibilityNodeInfo n : trouves) {
            android.graphics.Rect r = new android.graphics.Rect();
            n.getBoundsInScreen(r);
            if (r.isEmpty()) continue;
            float y = r.top - Math.max(r.width(), r.height() * 2) * 0.6f;
            if (y < 0) y = r.centerY();
            Path p = new Path();
            p.moveTo(r.centerX(), y);
            geste(p, 60);
            return true;
        }
        // 3) Nouvel écran d'appel WhatsApp : petits boutons en bas, sans texte.
        //    Le bouton rouge « raccrocher » est le dernier à droite de la barre du bas.
        return cliquerDernierBoutonWhatsApp();
    }

    private boolean cliquerDernierBoutonWhatsApp() {
        DisplayMetrics m = getResources().getDisplayMetrics();
        java.util.List<android.view.accessibility.AccessibilityWindowInfo> fen;
        try { fen = getWindows(); } catch (Exception e) { return false; }
        if (fen == null) return false;
        AccessibilityNodeInfo meilleur = null;
        int droite = -1;
        android.graphics.Rect b = new android.graphics.Rect();
        for (android.view.accessibility.AccessibilityWindowInfo w : fen) {
            AccessibilityNodeInfo r = racine(w);
            if (r == null || r.getPackageName() == null || !"com.whatsapp".contentEquals(r.getPackageName())) continue;
            java.util.ArrayDeque<AccessibilityNodeInfo> q = new java.util.ArrayDeque<>();
            q.add(r);
            while (!q.isEmpty()) {
                AccessibilityNodeInfo x = q.poll();
                if (x == null) continue;
                if (x.isClickable() && x.isVisibleToUser()) {
                    x.getBoundsInScreen(b);
                    boolean enBas = b.centerY() > m.heightPixels * 0.70f;
                    boolean bouton = b.width() > 0 && b.width() < m.widthPixels * 0.35f && b.height() < m.heightPixels * 0.15f;
                    if (enBas && bouton && b.centerX() > droite) { droite = b.centerX(); meilleur = x; }
                }
                for (int i = 0; i < x.getChildCount(); i++) q.add(x.getChild(i));
            }
        }
        if (meilleur == null) return false;
        if (!meilleur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) toucherNoeud(meilleur);
        info("raccrocher (bouton rouge à droite)");
        return true;
    }

    private void tousRaccrocher(AccessibilityNodeInfo n, java.util.List<AccessibilityNodeInfo> l) {
        if (n == null) return;
        CharSequence[] textes = {n.getContentDescription(), n.getText()};
        for (CharSequence d : textes) {
            if (d == null) continue;
            String t = MainActivity.norm(d.toString()).trim();
            boolean ok = false;
            for (String m : MOTS_RACCROCHER) if (m.equals("fin") || m.equals("terminer") ? t.equals(m) : t.contains(m)) ok = true;
            if (ok) { l.add(n); break; }
        }
        for (int i = 0; i < n.getChildCount(); i++) tousRaccrocher(n.getChild(i), l);
    }

    /** « Raccrocher », « Terminer », « Hang up »… */
    static boolean motRaccrocher(CharSequence d) {
        if (d == null) return false;
        String t = MainActivity.norm(d.toString()).trim();
        for (String m : MOTS_RACCROCHER) if (m.equals("fin") || m.equals("terminer") ? t.equals(m) : t.contains(m)) return true;
        return false;
    }

    private AccessibilityNodeInfo boutonRaccrocher(AccessibilityNodeInfo n) {
        if (n == null) return null;
        CharSequence d = n.getContentDescription() != null ? n.getContentDescription() : n.getText();
        if (d != null) {
            String t = MainActivity.norm(d.toString()).trim();
            for (String m : MOTS_RACCROCHER) {
                if (m.equals("fin") || m.equals("terminer") ? t.equals(m) : t.contains(m)) return n;
            }
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = boutonRaccrocher(n.getChild(i));
            if (c != null) return c;
        }
        return null;
    }

    // Après un appel (qu'elle raccroche ou l'autre personne), la tête jaune revient toute seule
    private boolean etaitEnAppel = false;
    private long vraiA = 0, sansAppelA = 0;                      // depuis quand un vrai appel est en cours ; depuis quand il n'y en a plus
    /** Un VRAI appel vient de finir. Une discussion avec Nour utilise le même réglage de son : quand elle finissait (« j'appelle… »), on croyait l'appel fini et l'image ne restait pas. */
    private boolean appelFini(boolean maintenant) {
        long now = SystemClock.uptimeMillis();
        if (maintenant) {
            sansAppelA = 0;
            if (vraiA == 0 && vraiAppel()) vraiA = now;
            if (vraiA != 0 && appelNormal()) vraiA = Math.min(vraiA, now - 2000);
            return false;
        }
        if (sansAppelA == 0) sansAppelA = now;
        if (vraiA == 0 || sansAppelA - vraiA < 1200) {           // pas un appel : la fin d'une discussion
            vraiA = 0;
            if (appelLance && prepFin == 0 && !sonne() && now - sansAppelA > 25_000) { appelLance = false; appelNormalVu = false; }      // l'appel demandé n'est jamais parti
            return false;
        }
        vraiA = 0;
        return true;
    }
    private final Runnable surveilleAppel = new Runnable() {
        @Override public void run() {
            boolean maintenant = enAppel();
            if (BuildConfig.ESSAI ? appelFini(maintenant) : etaitEnAppel && !maintenant) {
                if (BuildConfig.ESSAI) finAppelA = SystemClock.uptimeMillis();
                appelLance = false;
                appelNormalVu = false;
                secours = false;
                if (BuildConfig.ESSAI) remettreSon();
                cacherTete();
                if (BuildConfig.ESSAI) { finVoile = ferme ? 0 : SystemClock.uptimeMillis() + 6000; yeux = ferme; }
                ui.postDelayed(() -> {
                    if (enAppel() || BuildConfig.ESSAI && ferme) return;      // fermée exprès : elle ne revient pas après l'appel
                    Intent i = new Intent(AppuiWhatsApp.this, MainActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                    startActivity(i);
                }, 1500);
            }
            etaitEnAppel = maintenant;
            if (secours && !maintenant && !sonne()) secours = false;
            verifierPremierPlan();
            majTete();
            if (BuildConfig.ESSAI) { surveillerPrep(); surveillerMenu(); apresAppel(); veiller(); fermerBulle(); if (videoLance) ouvreEncore(); }
            ui.postDelayed(this, BuildConfig.ESSAI && (prepFin != 0 || ouvreA != 0 && videoLance) ? 300 : 800);
        }
    };

    // --- gestes pour les vidéos ---
    void glisser(boolean versLeHaut) {
        DisplayMetrics m = getResources().getDisplayMetrics();
        float x = m.widthPixels / 2f;
        float haut = m.heightPixels * 0.25f, bas = m.heightPixels * 0.75f;
        Path p = new Path();
        p.moveTo(x, versLeHaut ? bas : haut);
        p.lineTo(x, versLeHaut ? haut : bas);
        if (BuildConfig.ESSAI) {
            sensRate = 0;
            final int num = ++glisseNum;
            if (tiktok(pkgCourant)) demanderSuivante(versLeHaut, num, () -> glisserDerriere(p, versLeHaut, 1, num));
            else glisserDerriere(p, versLeHaut, 1, num);
            return;
        }
        geste(p, 250);
    }

    // ------------------------------------------------------------------ demander à TikTok lui-même la vidéo suivante (demande de son fils, 30 décembre 2026)
    // Le geste refait derrière la vitre se perd quand un doigt touche encore l'écran. Une demande directe à la liste des vidéos ne craint pas les doigts.
    private static boolean tiktok(String p) { return p != null && (p.equals("com.zhiliaoapp.musically") || p.equals("com.ss.android.ugc.trill")); }
    private final java.util.concurrent.ExecutorService lecteurTiktok = java.util.concurrent.Executors.newSingleThreadExecutor();      // TikTok met parfois des secondes à répondre : l'écran ne l'attend pas
    private volatile AccessibilityNodeInfo listeVideos = null;   // la liste qui a bougé la dernière fois qu'un geste a marché
    private volatile long defileA = 0, apprendJusqua = 0;

    /** sinon : TikTok n'a pas de liste sûre, ou elle n'a pas bougé ; on refait le geste, comme avant. */
    private void demanderSuivante(final boolean versLeHaut, final int num, final Runnable sinon) {
        final java.util.concurrent.atomic.AtomicInteger etat = new java.util.concurrent.atomic.AtomicInteger(0);      // 0 : on cherche, 1 : demandé, 2 : trop tard
        final long debut = SystemClock.uptimeMillis();
        ui.postDelayed(() -> { if (etat.compareAndSet(0, 2) && num == glisseNum) { Journal.note(this, "TikTok ne répond pas : je refais le geste"); sinon.run(); } }, 600);
        lecteurTiktok.execute(() -> {
            boolean ok = false;
            try {
                final AccessibilityNodeInfo l = trouverListe();
                if (l == null) { if (etat.compareAndSet(0, 2)) ui.post(() -> { if (num == glisseNum) sinon.run(); }); return; }
                if (!etat.compareAndSet(0, 1)) return;
                ok = l.performAction(versLeHaut ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
            } catch (Exception ignored) { if (!etat.compareAndSet(0, 2) && etat.get() == 2) return; }
            final boolean accepte = ok;
            ui.postDelayed(() -> {
                if (num != glisseNum) return;                                 // un autre scroll a pris la suite
                if (accepte && defileA >= debut) { Journal.note(this, "vidéo " + (versLeHaut ? "suivante" : "précédente") + " : demandée à TikTok"); return; }
                Journal.note(this, "TikTok n'a pas bougé" + (accepte ? "" : " (refusé)") + " : je refais le geste");
                sinon.run();
            }, accepte ? 700 : 0);
        });
    }
    /** La grande liste qui défile de haut en bas. Celle qui va de côté mène aux profils : jamais elle, donc au moindre doute, aucune. */
    private AccessibilityNodeInfo trouverListe() {
        final AccessibilityNodeInfo r = racineActive();
        if (r == null || r.getPackageName() == null || !tiktok(r.getPackageName().toString())) return null;
        final AccessibilityNodeInfo l = listeVideos;
        try { if (l != null && l.refresh() && l.getWindowId() == r.getWindowId() && l.isScrollable() && grande(l)) return l; } catch (Exception ignored) { }
        listeVideos = null;
        return listeHautBas(r);
    }
    private AccessibilityNodeInfo listeHautBas(AccessibilityNodeInfo n) {
        if (n == null || !n.isVisibleToUser()) return null;
        if (n.isScrollable() && grande(n) && hautBas(n)) return n;
        for (int i = 0; i < n.getChildCount(); i++) { AccessibilityNodeInfo l = listeHautBas(n.getChild(i)); if (l != null) return l; }
        return null;
    }
    private static boolean hautBas(AccessibilityNodeInfo n) {
        final AccessibilityNodeInfo.CollectionInfo c = n.getCollectionInfo();
        if (c != null && c.getRowCount() > 1 && c.getColumnCount() <= 1) return true;
        final java.util.List<AccessibilityNodeInfo.AccessibilityAction> a = n.getActionList();
        return a.contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_DOWN) || a.contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_UP);
    }
    private boolean grande(AccessibilityNodeInfo n) {
        final android.graphics.Rect b = new android.graphics.Rect();
        n.getBoundsInScreen(b);
        final DisplayMetrics m = getResources().getDisplayMetrics();
        return n.isVisibleToUser() && b.height() > 0.6f * m.heightPixels && b.width() > 0.8f * m.widthPixels;
    }
    /** Quelque chose a défilé dans TikTok. Si c'est notre geste, la liste qui a bougé est la bonne : on la retient pour la prochaine fois. */
    private void aDefile(AccessibilityEvent e) {
        if (!BuildConfig.ESSAI || e.getPackageName() == null || !tiktok(e.getPackageName().toString())) return;
        final long now = SystemClock.uptimeMillis();
        if (android.os.Build.VERSION.SDK_INT < 28) { defileA = now; return; }
        if (Math.abs(e.getScrollDeltaX()) > Math.abs(e.getScrollDeltaY())) return;                 // de côté : des photos, des onglets
        defileA = now;
        if (now > apprendJusqua || e.getScrollDeltaY() == 0) return;
        final AccessibilityEvent x = AccessibilityEvent.obtain(e);
        lecteurTiktok.execute(() -> { try { AccessibilityNodeInfo n = x.getSource(); if (n != null && n.isScrollable() && grande(n)) { listeVideos = n; apprendJusqua = 0; } } catch (Exception ignored) { } });
    }

    // --- le doigt qui scrolle pendant ou après une recherche TikTok (« Chemsou ») ---
    private volatile long rechA = 0, rechTouche = 0;             // la recherche a commencé ; sa première vidéo a été touchée
    static final long RECHERCHE_MS = 25_000, OUVRE_MS = 1500;
    void glisserDoigt(final boolean versLeHaut) {
        if (!BuildConfig.ESSAI || rechA == 0 || !tiktok(pkgCourant)) { glisser(versLeHaut); return; }
        final long now = SystemClock.uptimeMillis(), de = rechA;
        if (rechTouche == 0 && now - rechA < RECHERCHE_MS) { vibrerDoux(); Journal.note(this, "scroll pendant la recherche : la première vidéo arrive"); return; }
        cheikhGen++;                                                  // le doigt commande : Nour ne touche plus l'écran toute seule
        jouerJusqua = 0;
        final int num = ++glisseNum;
        final boolean[] dit = {false};
        final java.util.function.Consumer<Boolean> suite = liste -> {
            if (dit[0]) return;
            dit[0] = true;
            if (num != glisseNum || rechA != de || !tiktok(pkgCourant) || enAppel() || sonne()) return;
            if (!liste) { rechA = 0; glisser(versLeHaut); return; }
            Journal.note(this, "la vidéo n'était pas ouverte : je l'ouvre");
            rechTouche = SystemClock.uptimeMillis();
            final DisplayMetrics m = getResources().getDisplayMetrics();
            final Path p = new Path();
            p.moveTo(m.widthPixels * 0.25f, m.heightPixels * 0.35f);      // la première case, sous les onglets
            geste(p, 60);
        };
        ui.postDelayed(() -> {
            lecteurTiktok.execute(() -> {
                boolean l = false;
                try { AccessibilityNodeInfo r = racineActive(), o = r == null ? null : texteExact(r, "videos"); l = o != null && o.isVisibleToUser(); } catch (Exception ignored) { }
                final boolean liste = l;
                ui.post(() -> suite.accept(liste));
            });
            ui.postDelayed(() -> suite.accept(false), 900);
        }, Math.max(0, rechTouche + OUVRE_MS - now));                 // la vidéo est peut-être en train de s'ouvrir
    }

    /** Si le geste est annulé (un doigt a touché l'écran au même moment), il est refait, trois fois au plus. Un nouveau glissement remplace celui d'avant. */
    private int glisseNum = 0, sensRate = 0;
    private long rateA = 0;
    private void glisserDerriere(final Path p, final boolean versLeHaut, final int essai, final int num) {
        apprendJusqua = SystemClock.uptimeMillis() + 2500;
        geste(p, 220, fait -> {
            if (num != glisseNum) return;
            if (fait) { Journal.note(this, "glissé vers le " + (versLeHaut ? "haut" : "bas") + (essai > 1 ? " (essai " + essai + ")" : "")); return; }
            if (essai >= 3) { sensRate = versLeHaut ? 1 : -1; rateA = SystemClock.uptimeMillis(); Journal.note(this, "glissement raté trois fois"); return; }
            ui.postDelayed(() -> { if (num == glisseNum && estVideo(pkgCourant) && !enAppel() && !sonne()) glisserDerriere(p, versLeHaut, essai + 1, num); }, 160);
        });
    }

    void toucherCentre() {
        DisplayMetrics m = getResources().getDisplayMetrics();
        Path p = new Path();
        p.moveTo(m.widthPixels / 2f, m.heightPixels / 2f);
        geste(p, 60);
    }

    private void geste(Path p, long duree) {
        if (BuildConfig.ESSAI) { geste(p, duree, fait -> { if (!fait) ui.postDelayed(() -> geste(p, duree, null), 200); }); return; }      // annulé : une deuxième fois
        GestureDescription g = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, duree)).build();
        dispatchGesture(g, null, null);
    }

    /** Appli de test : refait un geste sur l'application qui est derrière la vitre. apres : a-t-il été fait en entier ? */
    private void geste(final Path p, final long duree, final java.util.function.Consumer<Boolean> apres) {
        final GestureDescription g = new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, duree)).build();
        if (tete == null) { envoyerGeste(g, duree, apres); return; }
        final android.view.View vitre = tete;
        ouvrirPassage(p, duree);
        ui.postDelayed(() -> envoyerGeste(g, duree, fait -> {
            boolean vraiment = fait && !revenu;
            if (revenu && ++passageRate >= 2 && !passageLarge) { passageLarge = true; Journal.note(this, "la vitre s'enlèvera pendant les gestes"); }
            fermerPassage(vitre);
            if (apres != null) apres.accept(vraiment);
        }), passageLarge ? 120 : 90);
    }

    private void envoyerGeste(GestureDescription g, long duree, final java.util.function.Consumer<Boolean> apres) {
        final boolean[] dit = {false};
        final java.util.function.Consumer<Boolean> fin = fait -> { if (dit[0]) return; dit[0] = true; if (apres != null) apres.accept(fait); };
        boolean parti = false;
        try {
            parti = dispatchGesture(g, new GestureResultCallback() {
                @Override public void onCompleted(GestureDescription x) { fin.accept(true); }
                @Override public void onCancelled(GestureDescription x) { fin.accept(false); }
            }, ui);
        } catch (Exception ignored) { }
        if (!parti) { ui.post(() -> fin.accept(false)); return; }
        ui.postDelayed(() -> fin.accept(false), duree + 2500);               // Android n'a rien dit : on n'attend pas pour toujours
    }

    // La vitre reste devant pendant que l'appli refait un geste : elle laisse passer les touchers juste le temps de ce geste, un tiers de seconde.
    // Avant, elle s'enlevait presque une seconde, et un toucher de maman pouvait partir dans TikTok (un profil, les commentaires…) sans que personne le voie.
    private float passageX = -9, passageY = -9;
    private long passageJusqua = 0;
    private boolean revenu = false, passageLarge = false;
    private int passageRate = 0;

    private static float[] depart(Path p) {
        Path q = new Path(p);
        q.lineTo(-1, -1);                                                     // un simple toucher n'a pas de longueur
        float[] o = new float[2];
        new android.graphics.PathMeasure(q, false).getPosTan(0, o, null);
        return o;
    }

    private void ouvrirPassage(Path p, long duree) {
        float[] o = depart(p);
        passageX = o[0];
        passageY = o[1];
        passageJusqua = SystemClock.uptimeMillis() + duree + 3000;
        revenu = false;
        if (passageLarge) {
            sansTeteJusqua = Math.max(sansTeteJusqua, SystemClock.uptimeMillis() + duree + 600);
            cacherTete();
            ui.postDelayed(this::majTete, duree + 750);
            return;
        }
        vitreTransparente(true);
    }

    private void fermerPassage(android.view.View vitre) {
        passageJusqua = 0;
        if (tete == null || tete != vitre) return;                            // la vitre a changé entre-temps : la nouvelle prend déjà les touchers
        vitreTransparente(false);
    }

    /** La vitre laisse tout passer, ou reprend les touchers. (Un petit trou dans la vitre, possible depuis Android 13, n'a pas marché sur le téléphone simulé Android 17.) */
    private void vitreTransparente(boolean oui) {
        if (tete == null || teteLp == null) return;
        if (oui) teteLp.flags |= android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE; else teteLp.flags &= ~android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        try { ((android.view.WindowManager) getSystemService(WINDOW_SERVICE)).updateViewLayout(tete, teteLp); } catch (Exception ignored) { }
    }

    /** Notre propre geste est tombé sur la vitre (elle ne laissait pas encore passer) : ce n'est pas un doigt, et il faut le refaire. */
    private boolean gesteRevenu(android.view.MotionEvent e) {
        if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN)
            revenuEnCours = SystemClock.uptimeMillis() < passageJusqua && Math.abs(e.getRawX() - passageX) < 1.5f && Math.abs(e.getRawY() - passageY) < 1.5f;
        if (revenuEnCours) revenu = true;
        return revenuEnCours;
    }
    private boolean revenuEnCours = false;

    void retour() { performGlobalAction(GLOBAL_ACTION_BACK); }

    // ================================================================== LE VOILE (appli de test)
    // On ne voit jamais une autre application s'ouvrir : l'image de Nour est posée devant elle, et ne bouge pas.
    // Le voile laisse passer tous les touchers ; ce sont les vitres invisibles (« vitre », « vitre tele ») qui les prennent.
    // Quelqu'un qui voit peut l'enlever : un toucher sur la croix (2 secondes quand ça sonne). Il revient toujours tout seul.

    /** Quelqu'un qui voit a enlevé le logo : l'application se voit et s'utilise normalement. */
    static volatile boolean yeux = false;
    /** Une application ouverte par Nour qui n'est pas une vidéo (WhatsApp, Viber). */
    static volatile String lancee = null;
    private android.view.View voile = null, voileLogo = null;
    private AppelVue voileAppel = null;
    private CroixVue croix = null;
    private android.view.WindowManager.LayoutParams voileLp = null;
    private boolean voileVu = false;                                  // son image est vraiment à l'écran
    private final java.util.ArrayList<Runnable> voileApres = new java.util.ArrayList<>();
    private volatile long prepFin = 0;                                // une application s'ouvre derrière le logo, au plus tard à cette heure
    private long prepA = 0, finVoile = 0, appelVuA = 0;
    private String prepQuoi = "", prepPkg = null;

    private boolean derriereNous() { return lancee != null && lancee.equals(pkgCourant); }

    /** Nour est à l'écran (ou le sera dès que l'écran se rallumera). */
    private boolean nourLa() {
        return MainActivity.visible || MainActivity.devant && (!allume || SystemClock.uptimeMillis() - allumeA < 1500);
    }

    private boolean doitVoiler() {
        if (!BuildConfig.ESSAI || secours || yeux) return false;
        long now = SystemClock.uptimeMillis();
        if (now < menuJusqua) return false;
        if (sonne() || appelLance && (vraiAppel() || etaitEnAppel)) { appelVuA = now; return true; }      // l'appel vient de finir : l'image reste jusqu'au retour de Nour
        if (prepFin != 0) return true;
        if (nourLa()) {                                              // Nour se dessine sous son image : pas de trou entre les deux, même si le téléphone est lent
            long vue = MainActivity.vueA;
            return voile != null && now < (vue == 0 ? MainActivity.arriveeA + 3500 : Math.max(MainActivity.arriveeA + 700, vue + 400));
        }
        if (now - appelVuA < 1500 || now < finVoile) return true;
        return dzPkg != null || videoLance && estVideo(pkgCourant) || derriereNous();
    }

    private void majVoile() {
        if (doitVoiler()) { montrerVoile(null); detailsVoile(); } else cacherVoile();
    }

    /** L'image de Nour passe devant. apres : à faire dès qu'on la voit vraiment (au plus tard une demi-seconde après). */
    private void montrerVoile(Runnable apres) {
        if (voile != null && voileVu) { if (apres != null) apres.run(); return; }
        if (apres != null) voileApres.add(apres);
        if (voile != null) return;
        ToujoursDroit racine = new ToujoursDroit(this);
        android.widget.FrameLayout dedans = new android.widget.FrameLayout(this);
        racine.setBackgroundColor(0xFF000000);
        voileLogo = Avatar.creer(this, true);
        if (voileLogo != null) dedans.addView(voileLogo);
        voileAppel = new AppelVue(this);
        dedans.addView(voileAppel);
        croix = new CroixVue(this);
        croix.placer(false, false);
        dedans.addView(croix);
        racine.addView(dedans);
        android.view.WindowManager wm = (android.view.WindowManager) getSystemService(WINDOW_SERVICE);
        android.view.WindowManager.LayoutParams lp = new android.view.WindowManager.LayoutParams(
                android.view.WindowManager.LayoutParams.MATCH_PARENT, android.view.WindowManager.LayoutParams.MATCH_PARENT,
                android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | android.view.WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                android.graphics.PixelFormat.OPAQUE);
        lp.setTitle("voile");
        lp.alpha = 0f;                                               // invisible jusqu'à sa première image : pas d'éclair noir
        if (android.os.Build.VERSION.SDK_INT >= 28) lp.layoutInDisplayCutoutMode = android.os.Build.VERSION.SDK_INT >= 30
                ? android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS : android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        if (android.os.Build.VERSION.SDK_INT >= 30) lp.setFitInsetsTypes(0);     // tout l'écran, même sous les boutons du bas (qui marchent toujours)
        boolean debout = true;
        try { debout = wm.getDefaultDisplay().getRotation() == android.view.Surface.ROTATION_0; } catch (Exception ignored) { }
        if (debout && !teleLibre()) lp.screenOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;      // la télé ne couche pas l'écran derrière Nour
        try { wm.addView(racine, lp); } catch (Exception e) {
            info("logo impossible : " + e.getClass().getSimpleName());
            voileLogo = null; voileAppel = null; croix = null;
            suiteVoile();
            return;
        }
        voile = racine;
        voileLp = lp;
        voileVu = false;
        final android.view.View moi = racine;
        Runnable vu = () -> {
            if (voile != moi || voileVu) return;
            voileVu = true;
            voileLp.alpha = 1f;
            try { wm.updateViewLayout(moi, voileLp); } catch (Exception ignored) { }
            ui.postDelayed(this::suiteVoile, 40);                    // l'autre application s'ouvre seulement quand l'image est devant
            majAppel();
            detailsVoile();
        };
        if (voileLogo != null) Avatar.quandPret(voileLogo, vu); else ui.post(vu);
        ui.postDelayed(vu, sonne() ? 150 : 500);                      // ça sonne : le nom n'attend pas le logo
    }

    private void suiteVoile() {
        java.util.List<Runnable> l = new java.util.ArrayList<>(voileApres);
        voileApres.clear();
        for (Runnable r : l) r.run();
    }

    private void cacherVoile() {
        if (voile == null) return;
        try { ((android.view.WindowManager) getSystemService(WINDOW_SERVICE)).removeView(voile); } catch (Exception ignored) { }
        voile = null; voileLogo = null; voileAppel = null; croix = null; voileLp = null;
        voileVu = false;
        suiteVoile();
    }

    /** La croix, et l'écran qui reste allumé tant qu'elle écoute la télé ou une vidéo derrière le logo. */
    private void detailsVoile() {
        if (voile == null || !voileVu) return;
        boolean appel = sonne() || vraiAppel(), video = dzPkg != null || videoLance && estVideo(pkgCourant);
        croix.placer(appel, prepFin != 0 && prepQuoi.equals("vocal") || prepFin == 0 && (appel || !nourLa() && SystemClock.uptimeMillis() > finVoile && (video || derriereNous())));
        boolean garder = video && !nourLa() && SystemClock.uptimeMillis() - sonVuA < 3 * 60_000L || avecVideo && appel && appelLance;
        int f = garder ? voileLp.flags | android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON : voileLp.flags & ~android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        if (f == voileLp.flags) return;
        voileLp.flags = f;
        try { ((android.view.WindowManager) getSystemService(WINDOW_SERVICE)).updateViewLayout(voile, voileLp); } catch (Exception ignored) { }
    }

    // ------------------------------------------------------------------ l'ancienne appli à côté
    private long finAppelA = 0;
    /** L'ancienne appli revient aussi à l'écran après un appel, si son accessibilité est encore activée : c'est Nour qui reste devant. */
    private void apresAppel() {
        if (finAppelA == 0 || ferme) return;
        if (SystemClock.uptimeMillis() - finAppelA > 8000) { finAppelA = 0; return; }
        if (!ANCIENNE.equals(pkgCourant) || MainActivity.visible || prepFin != 0 || sonne() || vraiAppel()) return;
        finAppelA = 0;
        Journal.note(this, "l'ancienne appli est passée devant après l'appel : Nour revient");
        revenirNour(null);
    }
    /** L'accessibilité de l'ancienne appli est encore activée : pendant les appels, Android montre sa dame au foulard par-dessus Nour. On ne peut que le dire au fils. */
    static boolean ancienneActive(android.content.Context c) {
        try {
            String s = android.provider.Settings.Secure.getString(c.getContentResolver(), android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            return s != null && s.contains(ANCIENNE + "/");
        } catch (Exception e) { return false; }
    }

    // ------------------------------------------------------------------ une application s'ouvre derrière le logo
    /** quoi : « whatsapp », « telephone » (un appel), « tele » ou « appli ». Le logo passe devant, puis l'application s'ouvre. */
    static void derriere(String quoi, String pkg, Runnable ouvrir) {
        final MainActivity m = MainActivity.ecran;
        if (BuildConfig.ESSAI && m != null && !quoi.equals("telephone") && MainActivity.verrouille(m)) {        // un appel normal, lui, passe par-dessus l'écran verrouillé
            m.deverrouiller(() -> derriereNour(quoi, pkg, ouvrir), () -> { videoLance = false; pasOuvert(); });
            return;
        }
        derriereNour(quoi, pkg, ouvrir);
    }
    private static void derriereNour(String quoi, String pkg, Runnable ouvrir) {
        AppuiWhatsApp s = instance;
        if (!BuildConfig.ESSAI || s == null) { ouvrir.run(); return; }
        s.preparer(quoi, pkg);
        final String phrase = aDire;
        s.montrerVoile(() -> {
            ouvrir.run();
            s.sonsMin = Integer.MAX_VALUE;
            s.sonsPlus = 0;
            if (quoi.equals("appli") && !recherche()) s.direAvantSon(phrase, SystemClock.uptimeMillis() + 3500);
        });
        s.majTete();
    }
    /** Une vidéo : dès que le téléphone a accepté de l'ouvrir (l'écran de Nour est parti), elle dit « Voilà TikTok », avant le son. */
    private void direAvantSon(final String phrase, final long limite) {
        if (phrase == null || aDire != phrase || dejaDit || ouvreA == 0 || SystemClock.uptimeMillis() > limite) return;
        MainActivity m = MainActivity.ecran;
        if (m == null || MainActivity.visible || !m.seule() || sonne() || vraiAppel()) { ui.postDelayed(() -> direAvantSon(phrase, limite), 40); return; }
        int sons = SofiaDit.autresSons(this);
        sonsMin = Math.min(sonsMin, sons);
        sonsPlus = sons > sonsMin ? sonsPlus + 1 : 0;
        if (sonsPlus > 5) { dejaDit = true; Journal.note(this, "la vidéo a déjà du son : elle ne dit pas « voilà »"); return; }
        if (SofiaDit.resteMs() > 0) { ui.postDelayed(() -> direAvantSon(phrase, limite), 40); return; }      // elle finit « Oui, j'ouvre… »
        dejaDit = true;
        m.voilaAvantVideo(phrase);
    }
    private int sonsMin = Integer.MAX_VALUE, sonsPlus = 0;       // un son de plus pendant un moment : la vidéo a démarré
    /** La phrase est déjà dite ; on garde aDire pour prévenir si, finalement, ça rate. */
    private static boolean dejaDit = false;

    private void preparer(String quoi, String pkg) {
        fermee(false);
        yeux = false;
        videoQuittee = null;
        enleverPastille();
        prepQuoi = quoi;
        prepPkg = pkg;
        prepA = SystemClock.uptimeMillis();
        rechA = 0;
        ouvreA = quoi.equals("appli") && pkg != null && estVideo(pkg) ? prepA : 0;
        ouvreSonA = 0;
        finVoile = 0;                                                // l'image reste de toute façon jusqu'à ce que ça s'ouvre ; après, la croix se montre tout de suite
        if (quoi.equals("appli")) Journal.note(this, "on ouvre " + pkg);
        prepFin = prepA + (quoi.equals("vocal") ? 60_000 : quoi.equals("whatsapp") ? 15_000 : quoi.equals("telephone") ? 10_000 : 12_000);
        pkgCourant = "";                                             // on ne confond pas avec l'application d'avant
        ui.removeCallbacks(surveilleAppel);
        ui.postDelayed(surveilleAppel, 300);                         // on regarde plus souvent pendant qu'elle s'ouvre
    }

    /** L'application est-elle arrivée ? L'appel est-il parti ? Sinon, on ne reste jamais bloqué : Nour revient et le dit. */
    private void surveillerPrep() {
        if (prepFin == 0 || prepQuoi.equals("vocal")) return;         // le message vocal a sa propre surveillance
        long now = SystemClock.uptimeMillis();
        boolean appel = prepQuoi.equals("whatsapp") || prepQuoi.equals("telephone");
        if (now - prepA > 500 && (appel ? vraiAppel() : prepPkg != null && prepPkg.equals(pkgCourant) && !MainActivity.visible)) { if (!appel) Journal.note(this, "devant en " + (now - prepA) + " ms"); prepFin = 0; majTete();
            if (appel) reussi(1500); else if (prepQuoi.equals("tele")) return;
            else if (ouvreA == 0) reussi(800);
            else if (!recherche() && SofiaDit.autresSons(this) == 0) direAvantSon(aDire, now + 300);      // si ce n'est pas déjà dit
            return;
        }
        if (now < prepFin) return;
        if (prepQuoi.equals("whatsapp") && boutonAppui && "com.whatsapp".equals(pkgCourant) && now - prepA < 40_000 && !boutonAppelVisible()) { prepFin = now + 2000; return; }      // l'appel est peut-être en train de partir
        String quoi = prepQuoi;
        annulerSansBruit();
        if (quoi.equals("tele")) { majTete(); return; }              // la télé a sa propre surveillance
        if (appel) appelLance = false;
        else { videoLance = false; lancee = null; }
        Journal.note(this, "pas parti : " + quoi + " (devant : " + pkgCourant + ")");
        revenirNour(quoi.equals("whatsapp") ? "L'appel WhatsApp n'est pas parti." : appel ? "L'appel n'est pas parti." : "L'application ne s'ouvre pas.");
    }

    // ------------------------------------------------------------------ elle parle seulement quand c'est vraiment fait
    private static String aDire = null;
    private static long aDireA = 0;
    /** La phrase à dire quand l'action demandée aura vraiment réussi (null : oublier). Rien avant ; si ça rate, le double son. */
    static void annoncer(String phrase) { aDire = instance == null ? null : phrase; dejaDit = false; aDireA = SystemClock.uptimeMillis(); }      // sans l'accessibilité, on ne peut pas savoir si ça a réussi : on ne dit rien
    static String rechercheTiktok() { return "Voilà, c'est trouvé sur TikTok, " + SofiaDit.nom + "."; }
    static String trouveCheikh() { return SofiaDit.voila(Cheikh.NOM); }
    private static boolean recherche() { return rechercheTiktok().equals(aDire) || trouveCheikh().equals(aDire); }
    private static void reussi(long attente) {
        final String t = aDire;
        aDire = null;
        if (t != null && !dejaDit && SystemClock.uptimeMillis() - aDireA < 45_000 && MainActivity.ecran != null) MainActivity.ecran.voila(t, attente);
    }
    private static void rate(String pourquoi) {
        if (aDire == null) return;
        aDire = null;
        if (MainActivity.ecran != null) MainActivity.ecran.rater(pourquoi);
    }

    private void annulerSansBruit() { aDire = null; prepFin = 0; actifJusqua = 0; boutonAppui = false; tkEtape = 0; jouerJusqua = 0; rechA = 0; }

    // ------------------------------------------------------------------ un message vocal : dans WhatsApp, choisir la personne s'il le demande, puis « Envoyer »
    private static final String[] BOUTON_ENVOYER = {"envoyer", "send", "envoyer le message", "envoyer maintenant"}, BOUTON_CHERCHER = {"rechercher", "recherche", "search", "chercher"};
    /** Où en est l'envoi. etape : 0 rien fait, 1 recherche ouverte, 2 nom écrit, 3 personne choisie. */
    private static final class Envoi { String nom; long bouge, appuye; int etape, disparu; Intent autrement; }
    static String messageEnvoye(String nom) { return "Voilà, le message vocal est envoyé à " + nom + ", " + SofiaDit.nom + "."; }
    static void envoyerVocal(String nom, Intent autrement) {
        AppuiWhatsApp s = instance;
        if (s == null) return;
        try {                                                        // les boutons de WhatsApp ont aussi un nom technique, le même dans toutes les langues
            android.accessibilityservice.AccessibilityServiceInfo f = s.getServiceInfo();
            f.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            s.setServiceInfo(f);
        } catch (Exception ignored) { }
        s.vocalParti = false;
        Envoi e = new Envoi();
        e.nom = nom;
        e.autrement = autrement;
        e.bouge = SystemClock.uptimeMillis();
        s.ui.postDelayed(() -> s.vocalSuite(e), 600);
    }
    private void vocalSuite(final Envoi e) {
        if (prepFin == 0 || !prepQuoi.equals("vocal")) {             // elle a touché l'écran, ou un appel est arrivé
            Journal.note(this, "message vocal : arrêté " + (e.appuye == 0 ? "avant" : "après") + " Envoyer");
            return;
        }
        long now = SystemClock.uptimeMillis();
        AccessibilityNodeInfo r = racineWhatsApp();
        boolean texte = r != null && brouillon(r) && (e.etape != 3 || contientId(r, "entry"));      // un texte commencé dans la discussion : on n'y touche pas
        AccessibilityNodeInfo envoyer = r == null || texte ? null : boutonEnvoyer(r);
        if (r != null && envoyer == null) envoyer = confirmer(r);
        if (e.appuye != 0) {
            // « Envoyé » seulement si WhatsApp a vraiment pris l'enregistrement et que plus rien n'attend à l'écran
            boolean attend = envoyer != null || r != null && (e.etape != 0 && chercheur(r) != null);
            e.disparu = attend ? 0 : e.disparu + 1;
            if (e.disparu >= 4 && VocalProvider.pris) {
                Journal.note(this, "message vocal envoyé (étape " + e.etape + ")");
                revenirNour(messageEnvoye(e.nom));
                return;
            }
            if (envoyer != null && now - e.appuye > 1800 && now - e.bouge < 6000) { e.appuye = now; cliquerNoeud(envoyer); }      // une deuxième confirmation
        } else if (r != null) {
            if (envoyer != null) {
                Journal.note(this, "message vocal : appui sur Envoyer (étape " + e.etape + ")");
                cliquerNoeud(envoyer);
                e.appuye = e.bouge = now;
                vocalParti = true;
            } else if (e.etape < 3 && liste(r, e.nom)) {             // « Envoyer à… » : WhatsApp demande à qui
                AccessibilityNodeInfo p = personne(r, nomExact(e.nom));
                if (p != null) { Journal.note(this, "message vocal : personne choisie dans la liste"); cliquerNoeud(p); e.etape = 3; e.bouge = now; }
                else if (e.etape == 0 && now - e.bouge > 900 && cliquer(r, BOUTON_CHERCHER, true)) { e.etape = 1; e.bouge = now; }
                else if (e.etape <= 1) {
                    AccessibilityNodeInfo c = chercheur(r);
                    if (c != null) {
                        android.os.Bundle b = new android.os.Bundle();
                        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, e.nom);
                        if (c.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)) { e.etape = 2; e.bouge = now; }
                    }
                }
            }
        }
        if (e.appuye == 0 && r == null && e.autrement != null && now - e.bouge > 4000) {      // WhatsApp ne s'est pas ouvert, ou s'est refermé : on lui demande sans désigner la personne, elle sera choisie dans la liste
            Journal.note(this, "message vocal : WhatsApp pas visible, deuxième façon");
            try { startActivity(e.autrement); } catch (Exception ignored) { }
            e.autrement = null;
            e.bouge = now;
        }
        if (now - e.bouge > (yeux ? 20_000 : e.appuye != 0 ? 8000 : 9000)) {      // quelqu'un regarde (la croix) : on lui laisse le temps de voir
            Journal.note(this, "message vocal PAS envoyé : étape " + e.etape + (e.appuye != 0 ? ", Envoyer touché" : "") + ", enregistrement " + (VocalProvider.pris ? "pris" : "pas pris")
                    + ", devant " + pkgCourant + ", écran : " + (r == null ? "WhatsApp pas visible" : squelette(r)));
            revenirNour(e.appuye != 0 ? "Je ne suis pas sûre que le message soit parti." : "Le message vocal n'est pas parti.");
            return;
        }
        ui.postDelayed(() -> vocalSuite(e), 350);
    }

    private static String idCourt(AccessibilityNodeInfo n) { String i = n.getViewIdResourceName(); return i == null ? "" : i.substring(i.indexOf('/') + 1); }
    private AccessibilityNodeInfo boutonEnvoyer(AccessibilityNodeInfo n) {
        if (n == null || !n.isVisibleToUser()) return null;
        if (!n.isEditable() && n.isEnabled()) {
            if (idCourt(n).equals("send")) return n;
            for (CharSequence c : new CharSequence[]{n.getContentDescription(), n.getText()}) if (c != null) {
                String t = MainActivity.norm(c.toString()).trim();
                for (String m : BOUTON_ENVOYER) if (t.equals(m) && (n.isClickable() || n.getParent() != null && n.getParent().isClickable())) return n;
            }
        }
        for (int i = 0; i < n.getChildCount(); i++) { AccessibilityNodeInfo x = boutonEnvoyer(n.getChild(i)); if (x != null) return x; }
        return null;
    }
    /** « Envoyer à Sabrina ? Annuler / OK » : le bouton OK, seulement si la question parle bien d'envoyer. */
    private AccessibilityNodeInfo confirmer(AccessibilityNodeInfo r) {
        if (!contientTexte(r, "annuler") && !contientTexte(r, "cancel") || !question(r)) return null;
        for (String m : new String[]{"ok", "oui", "partager", "share", "yes"}) { AccessibilityNodeInfo b = personne(r, m); if (b != null) return b; }
        return null;
    }
    private boolean question(AccessibilityNodeInfo n) {
        if (n == null) return false;
        if (n.getText() != null && MainActivity.norm(n.getText().toString()).matches(" (envoyer|partager|send|share) .+")) return true;
        for (int i = 0; i < n.getChildCount(); i++) if (question(n.getChild(i))) return true;
        return false;
    }
    /** L'écran où WhatsApp demande à qui envoyer (et pas une discussion, ni une petite question). */
    private boolean liste(AccessibilityNodeInfo r, String nom) {
        return !contientId(r, "entry") && (contientTexte(r, "envoyer a") || contientTexte(r, "send to") || contientTexte(r, "partager avec") || contientTexte(r, "transferer a")
                || contientTexte(r, "contacts frequents") || contientTexte(r, "discussions recentes") || chercheur(r) != null || personne(r, nomExact(nom)) != null)
                && !contientTexte(r, "annuler");
    }
    private boolean contientId(AccessibilityNodeInfo n, String id) {
        if (n == null) return false;
        if (idCourt(n).equals(id)) return true;
        for (int i = 0; i < n.getChildCount(); i++) if (contientId(n.getChild(i), id)) return true;
        return false;
    }
    /** Un titre ou un bouton qui dit exactement ça, avec ou sans points de suspension. */
    private boolean contientTexte(AccessibilityNodeInfo n, String mot) {
        if (n == null) return false;
        if (n.getText() != null && MainActivity.norm(n.getText().toString().replace("…", " ").replace("...", " ")).trim().equals(mot)) return true;
        for (int i = 0; i < n.getChildCount(); i++) if (contientTexte(n.getChild(i), mot)) return true;
        return false;
    }
    /** Le nom sans majuscules ni accents, mais avec toutes ses lettres, arabes aussi. */
    static String nomExact(String s) {
        return java.text.Normalizer.normalize(s.toLowerCase(java.util.Locale.FRANCE), java.text.Normalizer.Form.NFD).replaceAll("[\\p{M}\\p{Cf}]", "").replaceAll("\\s+", " ").trim();
    }
    /** La ligne de cette personne, avec exactement son nom. Un nom approchant n'est jamais choisi. */
    private AccessibilityNodeInfo personne(AccessibilityNodeInfo n, String nom) {
        if (n == null) return null;
        if (!n.isEditable() && n.getText() != null && nomExact(n.getText().toString()).equals(nom)) {
            for (AccessibilityNodeInfo c = n; c != null; c = c.getParent()) if (c.isClickable()) return c;
        }
        for (int i = 0; i < n.getChildCount(); i++) { AccessibilityNodeInfo x = personne(n.getChild(i), nom); if (x != null) return x; }
        return null;
    }
    private AccessibilityNodeInfo chercheur(AccessibilityNodeInfo n) {
        if (n == null) return null;
        if (n.isEditable() && !idCourt(n).equals("entry") && !idCourt(n).contains("caption")) return n;
        for (int i = 0; i < n.getChildCount(); i++) { AccessibilityNodeInfo x = chercheur(n.getChild(i)); if (x != null) return x; }
        return null;
    }
    /** Pour le journal : les noms techniques des morceaux de l'écran, jamais ce qui y est écrit. */
    private static String squelette(AccessibilityNodeInfo r) {
        java.util.LinkedHashSet<String> s = new java.util.LinkedHashSet<>();
        java.util.ArrayDeque<AccessibilityNodeInfo> f = new java.util.ArrayDeque<>();
        f.add(r);
        for (int k = 0; k < 400 && !f.isEmpty() && s.size() < 30; k++) {
            AccessibilityNodeInfo n = f.poll();
            String i = idCourt(n);
            if (!i.isEmpty()) s.add(i); else if (n.isEditable()) s.add("champ"); else if (n.isClickable()) s.add("bouton:" + String.valueOf(n.getClassName()).replaceAll(".*\\.", ""));
            for (int j = 0; j < n.getChildCount(); j++) if (n.getChild(j) != null) f.add(n.getChild(j));
        }
        return String.join(" ", s);
    }
    /** Un texte est déjà écrit dans la discussion : « Envoyer » enverrait ce texte, pas le vocal. */
    private boolean brouillon(AccessibilityNodeInfo n) {
        if (n == null) return false;
        if (n.isEditable() && n.getText() != null && n.getText().length() > 0 && !n.isShowingHintText()
                && !java.util.Arrays.asList("message", "ajouter une legende", "add a caption").contains(MainActivity.norm(n.getText().toString()).replaceAll("[^a-z ]", "").trim())) return true;
        for (int i = 0; i < n.getChildCount(); i++) if (brouillon(n.getChild(i))) return true;
        return false;
    }

    /** Elle touche l'écran pendant que ça s'ouvre : on arrête. Dans les 3 premières secondes, c'est sûrement sans faire exprès. */
    private boolean vocalParti = false;                              // « Envoyer » est déjà touché : trop tard pour dire « annulé »
    private void annulerPrep() {
        if (vocalParti && prepQuoi.equals("vocal")) return;
        if (SystemClock.uptimeMillis() - prepA < 3000) return;
        vibrer(this);
        annulerSansBruit();
        appelLance = false;
        videoLance = false;
        lancee = null;
        revenirNour("C'est annulé.");
    }

    /** Les boutons d'appel de la discussion WhatsApp sont là : aucun appel n'est en cours. */
    private boolean boutonAppelVisible() {
        AccessibilityNodeInfo r = racineWhatsApp();
        if (r == null) return false;
        for (String m : BOUTON_APPEL) if (!m.equals("appeler") && texteOuDescription(r, m)) return true;
        return false;
    }
    private boolean texteOuDescription(AccessibilityNodeInfo n, String mot) {
        if (n == null) return false;
        CharSequence d = n.getContentDescription() != null ? n.getContentDescription() : n.getText();
        if (d != null && MainActivity.norm(d.toString()).trim().equals(mot)) return true;
        for (int i = 0; i < n.getChildCount(); i++) if (texteOuDescription(n.getChild(i), mot)) return true;
        return false;
    }

    /** Nour revient devant. L'image reste là jusqu'à ce qu'elle soit vraiment à l'écran. phrase : à dire en arrivant, ou null. */
    private void revenirNour(String phrase) {
        prepFin = 0;
        yeux = false;
        enleverPastille();
        finVoile = SystemClock.uptimeMillis() + 6000;
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        i.putExtra(MainActivity.EXTRA_RETOUR, true);
        if (phrase != null) i.putExtra(MainActivity.EXTRA_DIRE, phrase);
        try { startActivity(i); } catch (Exception ignored) { }
        majTete();
    }

    /** L'écran de Nour vient d'arriver devant : son image par-dessus s'en va dès qu'il est dessiné, et la vitre tout de suite. */
    void nourArrive() {
        if (prepFin != 0 && !prepQuoi.equals("vocal") && MainActivity.partieA > prepA) prepFin = 0;             // on est revenu avant que l'application s'ouvre
        if (SystemClock.uptimeMillis() - fermeA < 1200) return;         // elle ne fait que passer pendant qu'on la ferme
        fermee(false);
        if (!sonne() && !vraiAppel()) yeux = false;
        lancee = null;
        videoQuittee = null;
        enleverPastille();
        bulleJusqua = SystemClock.uptimeMillis() + 15_000;
        majTete();
        ui.postDelayed(this::majTete, 750);
    }

    /** Les assistants du téléphone (Google, Gemini, Bixby) : ils arrivent avec un appui long sur le bouton du côté, souvent sans le vouloir. Le logo reste devant. */
    private static boolean assistant(String p) {
        return p.equals("com.google.android.googlequicksearchbox") || p.equals("com.google.android.apps.bard") || p.equals("com.google.android.apps.googleassistant") || p.contains("bixby");
    }

    /** Une autre application (une alarme, un réglage…) est passée devant la vidéo lancée par Nour, puis la vidéo est revenue : le logo aussi. */
    private String videoQuittee = null;
    private void videoRevenue(String p) {
        if (videoQuittee == null || videoLance || !p.equals(videoQuittee)) return;
        Journal.note(this, "la vidéo est revenue devant : le logo aussi");
        videoQuittee = null;
        horsVideo = 0;
        videoLance = true;
    }

    /** L'écran de Nour est vraiment affiché : son image par-dessus peut s'en aller. */
    void nourVue() {
        ui.postDelayed(this::majTete, 420);
        ui.postDelayed(this::majTete, 720);
    }

    // ------------------------------------------------------------------ le bouton rond derrière le logo : retour à Nour
    private java.util.Set<String> accueils = null;
    private boolean estAccueil(String p) {
        if (accueils == null) {
            accueils = new java.util.HashSet<>();
            try {
                Intent h = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
                for (android.content.pm.ResolveInfo r : getPackageManager().queryIntentActivities(h, 0))
                    if (r.activityInfo != null && !getPackageName().equals(r.activityInfo.packageName) && !"com.android.settings".equals(r.activityInfo.packageName)) accueils.add(r.activityInfo.packageName);
            } catch (Exception ignored) { }
        }
        return accueils.contains(p);
    }

    /** Le logo était devant une vidéo ou la télé, et l'accueil du téléphone arrive (bouton rond, pages) : on ne le montre pas, Nour revient. */
    private void sortieAccueil(String p) {
        if (videoQuittee != null && estAccueil(p)) videoQuittee = null;             // le téléphone est utilisé normalement
        if (voile == null || prepFin != 0 || !estAccueil(p) || sonne() || vraiAppel()) return;
        long now = SystemClock.uptimeMillis();
        if (now < finVoile) return;
        finVoile = now + 1500;
        verifierAccueil(4);
    }
    /** Le bouton des pages met un moment à s'installer : on regarde plusieurs fois, le logo reste devant pendant ce temps. */
    private void verifierAccueil(int fois) {
        ui.postDelayed(() -> {
            if (yeux || MainActivity.visible || prepFin != 0 || sonne() || vraiAppel()) return;
            if (accueilVisible()) { videoLance = false; revenirNour(null); return; }
            if (fois <= 1) return;
            finVoile = Math.max(finVoile, SystemClock.uptimeMillis() + 900);
            verifierAccueil(fois - 1);
        }, 350);
    }
    private boolean accueilVisible() {
        try {
            AccessibilityNodeInfo a = racineActive();
            if (a != null && a.getPackageName() != null && estAccueil(a.getPackageName().toString())) return true;
            for (android.view.accessibility.AccessibilityWindowInfo w : getWindows()) {
                if (w.getType() != android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                AccessibilityNodeInfo r = racine(w);
                if (r != null && r.getPackageName() != null && estAccueil(r.getPackageName().toString())) return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    // ------------------------------------------------------------------ la croix (un toucher ; 2 secondes quand ça sonne) et la pastille qui remet Nour
    private boolean tCroix = false, tJoue = false, croixLongue = false;
    private final Runnable croixTenue = this::enleverLogo;

    /** Un point touché, remis dans le sens du téléphone (l'image de Nour est toujours debout). */
    private float[] droit(android.view.MotionEvent e) {
        android.util.DisplayMetrics m = new android.util.DisplayMetrics();
        android.view.Display d = ((android.view.WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay();
        d.getRealMetrics(m);
        return ToujoursDroit.droit(e.getRawX(), e.getRawY(), m.widthPixels, m.heightPixels, d.getRotation());
    }

    /** Le doigt est posé sur la croix : ce toucher ne sert qu'à elle. Un simple toucher enlève le logo. Quand ça sonne, il faut la garder 2 secondes :
     *  sinon, un doigt posé là sans le vouloir empêcherait maman de décrocher. Pendant un appel, elle marche dès que le doigt se pose. */
    private boolean toucheCroix(android.view.MotionEvent e) {
        int a = e.getActionMasked();
        if (a == android.view.MotionEvent.ACTION_DOWN) {
            tCroix = false;
            if (croix == null || !voileVu) return false;
            float[] q = droit(e);
            if (!croix.dessus(q[0], q[1])) return false;
            if (!sonne() && vraiAppel()) return false;                 // pendant un appel, toute la zone autour de la croix est un bouton (AppelVue.zone)
            tCroix = true;
            croixLongue = sonne();
            croix.appuyer(true, croixLongue);
            if (croixLongue) ui.postDelayed(croixTenue, CroixVue.GARDER_MS);
            return true;
        }
        if (!tCroix) return false;
        boolean fini = a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL;
        if (a == android.view.MotionEvent.ACTION_UP && !croixLongue && croix != null && !horsCroix(e)) { enleverLogo(); return true; }
        if (fini || croix != null && a == android.view.MotionEvent.ACTION_MOVE && horsCroix(e)) {
            ui.removeCallbacks(croixTenue);
            if (croix != null) croix.appuyer(false, false);
        }
        if (fini) tCroix = false;
        return true;
    }
    /** La vitre s'en va pendant que le doigt est sur la croix : on ne saura pas quand il se lève, donc rien ne se passe. */
    private void lacherCroix() {
        if (!tCroix) return;
        tCroix = false;
        ui.removeCallbacks(croixTenue);
        if (croix != null) croix.appuyer(false, false);
    }
    private boolean horsCroix(android.view.MotionEvent e) { float[] q = droit(e); return !croix.dessus(q[0], q[1]); }

    private void enleverLogo() {
        tCroix = false;
        yeux = true;
        Journal.note(this, "logo enlevé avec la croix");
        dernierDoigt = SystemClock.uptimeMillis();
        vibrer(this);
        if (croix != null) croix.appuyer(false, false);
        majTete();
        mettrePastille(true);
        if (!enAppelOuSonne()) return;
        montrerEcranAppel();                                   // l'écran de Nour peut être dessous : on montre le vrai écran d'appel
        ui.postDelayed(() -> { if (yeux && enAppelOuSonne() && MainActivity.visible && MainActivity.ecran != null) MainActivity.ecran.moveTaskToBack(true); }, 700);
    }

    /** Quelqu'un a enlevé la page de Nour (« Écran normal ») : rien ne la ramène tout de suite, ni l'image ni le retour à l'accueil. Le petit rond, ou le bouton du côté, la remet. */
    void pageEnlevee() {
        yeux = true;
        videoLance = false;
        lancee = null;
        videoQuittee = null;
        finVoile = 0;
        appelVuA = 0;
        dernierDoigt = SystemClock.uptimeMillis();
        majTete();
    }

    private void remettreLogo() {
        yeux = false;
        Journal.note(this, "logo remis");
        enleverPastille();
        majTete();
        if (!doitVoiler() && !nourLa()) revenirNour(null);           // la vidéo n'est plus là (on est passé à autre chose) : Nour elle-même revient
    }

    private android.view.View pastille = null;                        // le petit rond Nour, ou un point invisible qui sent seulement les touchers
    private boolean pastilleVue = false;
    private long dernierDoigt = 0;

    private void mettrePastille(boolean visible) {
        if (pastille != null && pastilleVue == visible) return;
        enleverPastille();
        android.view.View v = visible ? new Pastille(this) : new android.view.View(this);
        float d = getResources().getDisplayMetrics().density;
        int t = visible ? Math.round(Pastille.TAILLE_DP * d) : 1;
        android.view.WindowManager.LayoutParams lp = new android.view.WindowManager.LayoutParams(t, t,
                android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | android.view.WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                android.graphics.PixelFormat.TRANSLUCENT);
        lp.setTitle("pastille");
        lp.gravity = android.view.Gravity.TOP | (visible ? android.view.Gravity.RIGHT : android.view.Gravity.LEFT);
        if (visible) { lp.x = Math.round(6 * d); lp.y = Math.round(getResources().getDisplayMetrics().heightPixels * 0.22f); }
        v.setOnTouchListener((x, e) -> {
            dernierDoigt = SystemClock.uptimeMillis();                // un toucher, n'importe où sur l'écran
            if (visible && e.getActionMasked() == android.view.MotionEvent.ACTION_UP) { vibrer(this); remettreLogo(); }
            return true;
        });
        try { ((android.view.WindowManager) getSystemService(WINDOW_SERVICE)).addView(v, lp); pastille = v; pastilleVue = visible; } catch (Exception ignored) { }
    }

    private void enleverPastille() {
        if (pastille == null) return;
        try { ((android.view.WindowManager) getSystemService(WINDOW_SERVICE)).removeView(pastille); } catch (Exception ignored) { }
        pastille = null;
    }

    // ------------------------------------------------------------------ Nour revient toute seule
    static final int RETOUR_S = 120, RETOUR_SON_S = 30 * 60;
    private long sonVuA = 0;
    private int reglage(String cle, int defaut) { return getSharedPreferences("voile", MODE_PRIVATE).getInt(cle, defaut); }      // plus court pour les essais

    /** Que faire quand une autre application est visible, sans le logo ? 0 : rien ; 1 : remettre le logo, le son continue ; 2 : Nour revient. */
    static int retourSeul(boolean croixEnlevee, boolean son, boolean occupe, long sansToucherMs, long retourMs, long retourSonMs) {
        if (occupe) return 0;                                        // un appel, un enregistrement, une alarme
        if (son) return croixEnlevee && sansToucherMs > retourSonMs ? 1 : 0;       // on ne coupe jamais une vidéo ou une musique
        return sansToucherMs > retourMs ? 2 : 0;
    }

    private void veiller() {
        long now = SystemClock.uptimeMillis();
        if (sonActif()) sonVuA = now;
        if (ferme && !nourLa()) {
            dernierDoigt = now;
            if (enAppelOuSonne() || enAppel()) return;                  // l'image sert à répondre et à raccrocher en touchant
            enleverPastille();
            if (!yeux && prepFin == 0 && now - appelVuA > 8000) { yeux = true; majTete(); }
            return;
        }
        boolean seul = allume && !nourLa() && voile == null && menuJusqua == 0;         // une autre application est visible, sans le logo
        if (!seul) {
            enleverPastille();
            dernierDoigt = now;
            if (voile != null && voileVu && prepFin == 0 && derriereNous() && !sonne() && !vraiAppel() && now - Math.max(sonVuA, MainActivity.partieA) > reglage("retour_s", RETOUR_S) * 1000L) revenirNour(null);     // WhatsApp ouvert pour rien
            return;
        }
        if (pastille == null) dernierDoigt = now;
        mettrePastille(yeux);
        int quoi = retourSeul(yeux, now - sonVuA < 5000, sonne() || vraiAppel() || autreAppel() || occupe(), now - dernierDoigt, reglage("retour_s", RETOUR_S) * 1000L, reglage("retour_son_s", RETOUR_SON_S) * 1000L);
        if (quoi == 0 || quoi == 2 && !retourAuto(this)) return;
        Journal.note(this, quoi == 1 ? "oublié : le logo revient, le son continue" : "oublié : Nour revient");
        dernierDoigt = now;
        if (quoi == 1) remettreLogo(); else revenirNour(null);
    }

    /** Un appel qui n'a pas été lancé par Nour (et ce n'est pas Nour qui parle). */
    private boolean autreAppel() {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        int m = am == null ? AudioManager.MODE_NORMAL : am.getMode();
        return m != AudioManager.MODE_NORMAL && (MainActivity.ecran == null || !MainActivity.ecran.discute());
    }

    /** Quelqu'un filme ou enregistre, ou une alarme sonne : ce n'est pas le moment de revenir. */
    private boolean occupe() {
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            for (android.media.AudioRecordingConfiguration c : am.getActiveRecordingConfigurations()) {
                int s = c.getClientAudioSource();
                if (s == android.media.MediaRecorder.AudioSource.CAMCORDER || s == android.media.MediaRecorder.AudioSource.MIC || s == android.media.MediaRecorder.AudioSource.VOICE_COMMUNICATION) return true;
            }
            for (android.media.AudioPlaybackConfiguration c : am.getActivePlaybackConfigurations())
                if (c.getAudioAttributes().getUsage() == android.media.AudioAttributes.USAGE_ALARM) return true;
        } catch (Exception ignored) { }
        return RappelService.actif();
    }

    // ------------------------------------------------------------------ l'écran s'éteint (bouton du côté, ou tout seul) : au prochain appui, Nour est là
    private volatile boolean allume = true;
    private long allumeA = 0;
    private android.content.BroadcastReceiver ecranRecepteur = null;

    private void demarrerVoile() {
        ferme = !MainActivity.visible && getSharedPreferences("voile", MODE_PRIVATE).getBoolean("ferme", false);
        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
        allume = pm == null || pm.isInteractive();
        dernierDoigt = SystemClock.uptimeMillis();
        if (ecranRecepteur != null) return;
        ecranRecepteur = new android.content.BroadcastReceiver() {
            @Override public void onReceive(android.content.Context c, Intent i) {
                if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) { allume = false; ecranEteint(); }
                else { Conversation.chauffer(getApplicationContext()); allume = true; allumeA = SystemClock.uptimeMillis(); dernierDoigt = allumeA; MainActivity.peutAllumer(true); ui.post(AppuiWhatsApp.this::majTete); }
            }
        };
        android.content.IntentFilter f = new android.content.IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(ecranRecepteur, f, android.content.Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(ecranRecepteur, f);
        } catch (Exception e) { ecranRecepteur = null; }
    }

    private void ecranEteint() {
        if (MainActivity.devant) { yeux = false; return; }           // Nour est déjà là : rien ne change (elle écoute encore, le Coran continue…)
        if (ferme || !retourAuto(this)) return;
        if (sonne() || vraiAppel() || autreAppel() || RappelService.actif()) return;
        Journal.note(this, "écran éteint : Nour revient");
        yeux = false;
        enleverPastille();
        annulerSansBruit();
        lancee = null;
        if (dzPkg != null) {                                         // la télé s'arrête
            dzGen++;
            dzEtapeN = 0;
            dzPkg = null;
            enleverDzCouche();
            faireTaire();
            if (dzParti != null) ui.post(dzParti);
        } else if (videoLance && estVideo(pkgCourant) && sonActif()) faireTaire();      // TikTok, YouTube ; jamais la musique de quelqu'un d'autre
        MainActivity.devant = true;
        try { ((android.os.PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "maman:retour").acquire(3000); } catch (Exception ignored) { }      // le temps de revenir, sans rallumer
        MainActivity.peutAllumer(false);                             // revenir ne doit pas rallumer l'écran : Android doit le savoir avant qu'on revienne
        ui.postDelayed(() -> {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            i.putExtra(MainActivity.EXTRA_RETOUR, true);
            try { startActivity(i); } catch (Exception ignored) { }
            ui.postDelayed(this::majTete, 300);
        }, 250);
    }

    /** L'écran est éteint : la télé ou la vidéo se tait, même si son application continue d'habitude en arrière-plan (la touche « pause », puis on lui prend le son). */
    private void faireTaire() {
        mediaTouche(android.view.KeyEvent.KEYCODE_MEDIA_PAUSE);
        final AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (am == null) return;
        try {
            final android.media.AudioFocusRequest r = new android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setOnAudioFocusChangeListener(f -> { }).build();
            am.requestAudioFocus(r);
            ui.postDelayed(() -> am.abandonAudioFocusRequest(r), 4000);
        } catch (Exception ignored) { }
    }

    // ------------------------------------------------------------------ les fenêtres d'Android qui ont besoin d'être vues
    /** Appui long sur le bouton du côté : le menu « Éteindre » du téléphone doit se voir et se toucher. Le logo s'écarte (au plus 30 secondes). */
    private long menuJusqua = 0, menuA = 0;
    private boolean menuVu = false;
    private void menuEteindre(CharSequence classe) {
        if (classe != null && classe.toString().toLowerCase(java.util.Locale.ROOT).contains("globalactions")) { ecarterLogo(30_000); voletAFinir = false; }
    }
    private void ecarterLogo(long auPlus) {
        Journal.note(this, "une fenêtre du téléphone s'ouvre : le logo s'écarte");
        menuVu = true;
        menuA = SystemClock.uptimeMillis();
        menuJusqua = menuA + auPlus;
        if (dzCouche != null) dzCouche.setVisibility(android.view.View.GONE);
        majTete();
    }
    /** Le menu s'ouvre (certains téléphones ne disent pas son nom : on voit seulement qu'une fenêtre du téléphone attend un geste), ou se ferme : le logo reprend sa place. */
    private void surveillerMenu() {
        long now = SystemClock.uptimeMillis();
        if (menuJusqua == 0) {
            if (voile == null || !voileVu || prepFin != 0 || now < finVoile || !allume || nourLa() || sonne() || vraiAppel()) return;
            if (!fenetreSysteme()) menuVu = false; else if (!menuVu) {                              // une seule fois par menu
                ecarterLogo(120_000);
                voletAFinir = true;
            }
            return;
        }
        boolean ouverte = fenetreSysteme();
        if (voletAFinir && !ouverte && now - menuA >= 600) {
            voletAFinir = false;
            if (now - menuA < 1800 && allume && !nourLa() && !sonne() && !vraiAppel()) { rouvrirVolet(); return; }
        }
        if (now - menuA < 1000 || now < menuJusqua && ouverte) return;
        menuJusqua = 0;
        if (dzCouche != null) dzCouche.setVisibility(android.view.View.VISIBLE);
        majTete();
    }
    /** Android a commencé à ouvrir les notifications puis les a refermées (le logo s'est écarté pendant le geste) : on les ouvre pour de bon. */
    private boolean voletAFinir = false;
    private void rouvrirVolet() {
        Journal.note(this, "notifications refermées trop tôt : on les rouvre");
        menuA = SystemClock.uptimeMillis();
        performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
    }
    private boolean fenetreSysteme() {
        try {
            for (android.view.accessibility.AccessibilityWindowInfo w : getWindows()) {
                if (w.getType() != android.view.accessibility.AccessibilityWindowInfo.TYPE_SYSTEM || !w.isFocused()) continue;
                AccessibilityNodeInfo r = racine(w);
                if (r != null && r.getPackageName() != null && "com.android.systemui".contentEquals(r.getPackageName())) return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    /** La toute première fois qu'une application prend tout l'écran, Android pose une bulle « Affichage plein écran… OK ». On appuie sur OK à la place de maman. */
    private long bulleJusqua = 0;
    private void fermerBulle() {
        if (SystemClock.uptimeMillis() > bulleJusqua) return;
        try {
            if ("confirmed".equals(android.provider.Settings.Secure.getString(getContentResolver(), "immersive_mode_confirmations"))) { bulleJusqua = 0; return; }
        } catch (Exception ignored) { }
        try {
            for (android.view.accessibility.AccessibilityWindowInfo w : getWindows()) {
                if (w.getType() != android.view.accessibility.AccessibilityWindowInfo.TYPE_SYSTEM) continue;
                AccessibilityNodeInfo r = racine(w);
                if (r == null || r.getPackageName() == null || !"android".contentEquals(r.getPackageName()) && !"com.android.systemui".contentEquals(r.getPackageName())) continue;
                java.util.List<AccessibilityNodeInfo> boutons = new java.util.ArrayList<>();
                if (!pleinEcranDit(r, boutons) || boutons.size() != 1) continue;               // le bon texte, et un seul bouton
                if (boutons.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK)) { bulleJusqua = 0; android.util.Log.i("VoileNour", "bulle « plein écran » d'Android fermée"); return; }
            }
        } catch (Exception ignored) { }
    }
    /** La fenêtre parle de « plein écran » ? On note aussi ses boutons. */
    private boolean pleinEcranDit(AccessibilityNodeInfo n, java.util.List<AccessibilityNodeInfo> boutons) {
        if (n == null) return false;
        boolean dit = false;
        if (n.isClickable()) boutons.add(n);
        for (CharSequence d : new CharSequence[]{n.getText(), n.getContentDescription()}) {
            if (d == null) continue;
            String t = MainActivity.norm(d.toString());
            if (t.contains("plein ecran") || t.contains("full screen") || t.contains("fullscreen") || d.toString().contains("ملء الشاشة")) dit = true;
        }
        for (int i = 0; i < n.getChildCount(); i++) dit |= pleinEcranDit(n.getChild(i), boutons);
        return dit;
    }

    private void arreterVoile() {
        prepFin = 0;
        yeux = false;
        cacherVoile();
        cacherTete();
        enleverPastille();
        ecouterJoue(false);
        try { if (ecranRecepteur != null) unregisterReceiver(ecranRecepteur); } catch (Exception ignored) { }
        ecranRecepteur = null;
    }

    // ------------------------------------------------------------------ la joue contre l'écran ne raccroche pas
    private boolean ecouteJoue = false, proche = false;
    private long procheA = 0;

    private void ecouterJoue(boolean oui) {
        if (oui == ecouteJoue) return;
        ecouteJoue = oui;
        proche = false;
        procheA = 0;
        SensorManager m = (SensorManager) getSystemService(SENSOR_SERVICE);
        Sensor s = m == null ? null : m.getDefaultSensor(Sensor.TYPE_PROXIMITY);
        if (s == null) return;
        if (oui) m.registerListener(this, s, SensorManager.SENSOR_DELAY_NORMAL); else m.unregisterListener(this, s);
    }
    private void pres(boolean oui) {
        if (oui && !proche) procheDepuis = SystemClock.uptimeMillis();
        if (oui || proche) procheA = SystemClock.uptimeMillis();
        proche = oui;
    }

    /** Pendant un appel à l'oreille, quelque chose est collé en haut du téléphone (ou vient de l'être) : ce toucher est la joue, pas un doigt. */
    boolean joue(android.view.MotionEvent e) {
        if (!BuildConfig.ESSAI || !vraiAppel()) return false;
        if (e != null && tropLarge(e)) return true;
        boolean oui = (proche || procheA != 0 && SystemClock.uptimeMillis() - procheA < 900) && (aLOreille() || !accessoire());       // le haut-parleur est encore allumé quand la joue arrive : elle ne doit pas raccrocher
        if (oui) android.util.Log.i("VoileNour", "la joue : toucher ignoré");
        return oui;
    }

    /** Le son sort de l'écouteur du haut : le téléphone est à l'oreille. Haut-parleur, casque ou voiture : non. */
    private boolean aLOreille() {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (getSharedPreferences("voile", MODE_PRIVATE).getBoolean("oreille", false)) return true;       // pour les essais : un téléphone sans écouteur du haut
        if (am == null || am.isSpeakerphoneOn() || am.isBluetoothScoOn() || am.isWiredHeadsetOn()) return false;
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            try {
                android.media.AudioDeviceInfo d = am.getCommunicationDevice();
                return d == null || d.getType() == android.media.AudioDeviceInfo.TYPE_BUILTIN_EARPIECE;
            } catch (Exception ignored) { }
        }
        return true;
    }

    /** Rien ne s'est ouvert : le logo n'attend plus. */
    static void pasOuvert() {
        if (!BuildConfig.ESSAI) return;
        AppuiWhatsApp s = instance;
        appelLance = false;
        lancee = null;
        if (s == null) return;
        s.annulerSansBruit();
        s.majTete();
    }

    /** Menu du fils : Nour revient toute seule devant (écran éteint, téléphone oublié). */
    static boolean retourAuto(android.content.Context c) { return c.getSharedPreferences("voile", MODE_PRIVATE).getBoolean("retour_auto", true); }
    static void retourAuto(android.content.Context c, boolean oui) { c.getSharedPreferences("voile", MODE_PRIVATE).edit().putBoolean("retour_auto", oui).apply(); }

    /** Une télé qui ne démarre pas quand l'écran reste debout : pour ce téléphone, on la laisse coucher l'écran derrière le logo. */
    private boolean teleLibre() { return getSharedPreferences("voile", MODE_PRIVATE).getBoolean("tele_libre", false); }
    private boolean teleEssai = false;
    /** La chaîne n'a pas de son alors que le logo garde l'écran debout : on recommence une fois en laissant la télé le coucher. */
    boolean essayerTeleCouchee() {
        if (teleEssai) { teleMarche(false); return false; }
        if (voile == null || voileLp == null || voileLp.screenOrientation != android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) return false;
        teleEssai = true;
        getSharedPreferences("voile", MODE_PRIVATE).edit().putBoolean("tele_libre", true).apply();
        voileLp.screenOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
        try { ((android.view.WindowManager) getSystemService(WINDOW_SERVICE)).updateViewLayout(voile, voileLp); } catch (Exception ignored) { }
        Journal.note(this, "télé sans son : deuxième essai, écran couché");
        return true;
    }
    /** Le deuxième essai a marché : on le garde pour ce téléphone. Sinon, ce n'était pas ça. */
    void teleMarche(boolean oui) {
        if (!teleEssai) return;
        teleEssai = false;
        if (!oui) getSharedPreferences("voile", MODE_PRIVATE).edit().putBoolean("tele_libre", false).apply();
    }

    // =====================================================================
    //  CORAN DANS L'APPLI « AL QURAN »
    //  1) accueil  2) trouver la sourate  3) « Écouter l'audio »  4) « Écouter »
    //  Ensuite, une couche invisible par-dessus Al Quran :
    //  toucher = pause / reprise, pouce haut = sourate suivante, pouce bas = précédente,
    //  appui long = parler.
    // =====================================================================
    private volatile String coranPkg = null;
    private volatile int coranSourate = 0;
    private volatile int coranEtape = 0;
    private long coranJusqua = 0;
    private int coranRetours = 0, coranDefil = 0;
    private boolean coranHautFait = false;
    private android.view.View couche = null;
    private android.speech.tts.TextToSpeech voix = null;

    boolean coranActif() { return coranPkg != null; }

    private void parler(String t) {
        if (BuildConfig.ESSAI) { info(t); return; }      // appli de test : une seule voix (Sofia)
        if (voix == null) {
            voix = new android.speech.tts.TextToSpeech(this, st -> {
                if (st == android.speech.tts.TextToSpeech.SUCCESS) {
                    voix.setLanguage(java.util.Locale.FRANCE);
                    voix.speak(t, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "c");
                }
            });
        } else {
            voix.speak(t, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "c");
        }
    }

    /** Ouvre la sourate n dans Al Quran et lance la récitation. L'appli doit déjà être lancée. */
    void coranOuvrir(String pkg, int n) {
        enleverCouche();
        coranPkg = pkg;
        coranSourate = n;
        coranEtape = 1;
        coranRetours = 0;
        coranDefil = 0;
        coranHautFait = false;
        coranJusqua = SystemClock.uptimeMillis() + 60000;
        getSharedPreferences("coran", MODE_PRIVATE).edit().putInt("sourate", n).apply();
        ui.removeCallbacks(coranTic);
        ui.postDelayed(coranTic, 1200);
    }

    void coranArreter() {
        coranEtape = 0;
        ui.removeCallbacks(coranTic);
        mediaTouche(android.view.KeyEvent.KEYCODE_MEDIA_PAUSE);
        enleverCouche();
        coranPkg = null;
    }

    private final Runnable coranTic = new Runnable() {
        @Override public void run() {
            if (coranEtape == 0) return;
            if (SystemClock.uptimeMillis() > coranJusqua) {
                coranEtape = 0;
                info("Coran : je n'ai pas trouvé la sourate");
                parler("Je n'arrive pas à ouvrir la sourate.");
                return;
            }
            AccessibilityNodeInfo r = racineActive();
            if (r == null || r.getPackageName() == null || !coranPkg.contentEquals(r.getPackageName())) {
                ui.postDelayed(this, 700);
                return;
            }
            etapeCoran(r);
            if (coranEtape > 0) ui.postDelayed(this, 900);
        }
    };

    private void etapeCoran(AccessibilityNodeInfo r) {
        switch (coranEtape) {
            case 1: { // revenir à l'accueil (liste des sourates)
                AccessibilityNodeInfo acc = texteExact(r, "accueil");
                if (acc != null) {
                    toucherNoeud(acc);
                    coranEtape = 2;
                    info("Coran 1/4 accueil");
                    // remonter en haut de la liste
                    AccessibilityNodeInfo liste = grandeListe(r);
                    if (liste != null) for (int i = 0; i < 40; i++) if (!liste.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) break;
                } else if (coranRetours < 4) {
                    coranRetours++;
                    performGlobalAction(GLOBAL_ACTION_BACK);
                }
                break;
            }
            case 2: { // onglet « Sourah »
                AccessibilityNodeInfo t = texteExact(r, "sourah");
                if (t != null) toucherNoeud(t);
                coranEtape = 3;
                break;
            }
            case 3: { // chercher le numéro de la sourate, en faisant glisser la liste comme un doigt
                AccessibilityNodeInfo s = numeroSourate(r, coranSourate);
                if (s == null) s = trouverSourate(r, coranSourate);
                if (s != null) {
                    toucherNoeud(s);
                    coranEtape = 4;
                    info("Coran 2/4 sourate " + coranSourate);
                    break;
                }
                if (coranDefil++ > 80) { coranJusqua = 0; break; }
                int[] vus = numerosVisibles(r);
                boolean descendre = vus[1] == 0 || vus[1] < coranSourate;   // plus grand numéro visible trop petit -> descendre
                if (vus[0] > coranSourate) descendre = false;               // plus petit visible trop grand -> remonter
                DisplayMetrics m = getResources().getDisplayMetrics();
                Path p = new Path();
                float x = m.widthPixels * 0.5f;
                float haut = m.heightPixels * 0.45f, bas = m.heightPixels * 0.80f;
                p.moveTo(x, descendre ? bas : haut);
                p.lineTo(x, descendre ? haut : bas);
                geste(p, 300);
                break;
            }
            case 4: { // « Écouter l'audio » en bas de la sourate
                AccessibilityNodeInfo b = texteExact(r, "ecouter l audio");
                if (b != null) { toucherNoeud(b); coranEtape = 5; info("Coran 3/4 écouter l'audio"); }
                break;
            }
            case 5: { // bouton vert « Écouter » de la fenêtre Audio
                AccessibilityNodeInfo b = texteExact(r, "ecouter");
                if (b != null) {
                    toucherNoeud(b);
                    coranEtape = 0;
                    info("Coran 4/4 récitation");
                    ui.postDelayed(this::mettreCouche, 1500);
                }
                break;
            }
        }
    }

    /** Le numéro de sourate (ex. « 36 ») à gauche d'une ligne de la liste, dans le bas de l'écran. */
    private AccessibilityNodeInfo numeroSourate(AccessibilityNodeInfo n, int num) {
        if (n == null) return null;
        CharSequence cs = n.getText();
        if (cs != null && cs.toString().trim().equals(String.valueOf(num))) {
            android.graphics.Rect b = new android.graphics.Rect();
            n.getBoundsInScreen(b);
            DisplayMetrics m = getResources().getDisplayMetrics();
            if (b.top > m.heightPixels * 0.30f && b.bottom < m.heightPixels * 0.90f && b.left < m.widthPixels * 0.25f) return n;
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = numeroSourate(n.getChild(i), num);
            if (c != null) return c;
        }
        return null;
    }

    /** Plus petit et plus grand numéro de sourate visibles : {min, max} (0 si aucun). */
    private int[] numerosVisibles(AccessibilityNodeInfo r) {
        int[] mm = {0, 0};
        java.util.ArrayDeque<AccessibilityNodeInfo> q = new java.util.ArrayDeque<>();
        q.add(r);
        DisplayMetrics m = getResources().getDisplayMetrics();
        android.graphics.Rect b = new android.graphics.Rect();
        while (!q.isEmpty()) {
            AccessibilityNodeInfo x = q.poll();
            if (x == null) continue;
            CharSequence cs = x.getText();
            if (cs != null && cs.toString().trim().matches("\\d{1,3}")) {
                x.getBoundsInScreen(b);
                if (b.top > m.heightPixels * 0.30f && b.left < m.widthPixels * 0.25f) {
                    int v = Integer.parseInt(cs.toString().trim());
                    if (v >= 1 && v <= 114) {
                        if (mm[0] == 0 || v < mm[0]) mm[0] = v;
                        if (v > mm[1]) mm[1] = v;
                    }
                }
            }
            for (int i = 0; i < x.getChildCount(); i++) q.add(x.getChild(i));
        }
        return mm;
    }

    /** La plus grande liste qui défile à l'écran (la liste des sourates). */
    private AccessibilityNodeInfo grandeListe(AccessibilityNodeInfo n) {
        AccessibilityNodeInfo best = null;
        java.util.ArrayDeque<AccessibilityNodeInfo> q = new java.util.ArrayDeque<>();
        q.add(n);
        int aire = 0;
        android.graphics.Rect b = new android.graphics.Rect();
        while (!q.isEmpty()) {
            AccessibilityNodeInfo x = q.poll();
            if (x == null) continue;
            if (x.isScrollable()) {
                x.getBoundsInScreen(b);
                int a = b.width() * b.height();
                if (a > aire) { aire = a; best = x; }
            }
            for (int i = 0; i < x.getChildCount(); i++) q.add(x.getChild(i));
        }
        return best;
    }

    /** Un nom de sourate (ou son numéro) visible dans la liste, pas dans le haut de l'écran. */
    private AccessibilityNodeInfo trouverSourate(AccessibilityNodeInfo n, int num) {
        if (n == null) return null;
        CharSequence cs = n.getText();
        if (cs != null) {
            String t = cs.toString();
            android.graphics.Rect b = new android.graphics.Rect();
            n.getBoundsInScreen(b);
            boolean basse = b.top > getResources().getDisplayMetrics().heightPixels * 0.30f;
            if (basse && t.length() <= 25 && !t.contains(":")) {
                String nt = MainActivity.norm(t).trim();
                boolean nomOk = !nt.matches("\\d+") && CoranLecteur.chercher(nt) == num;
                if (nomOk) return n;
            }
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = trouverSourate(n.getChild(i), num);
            if (c != null) return c;
        }
        return null;
    }

    private void mediaTouche(int code) {
        android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
        if (am == null) return;
        am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, code));
        am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, code));
    }

    // ================================================================== DZ TV
    // L'appli DZ TV (installée par le fils) : on appuie sur « PLAY TV » puis sur la chaîne.
    // Par-dessus, une couche invisible attrape le pouce de maman : glisser = chaîne suivante, toucher = arrêter.

    static java.util.function.IntConsumer dzGlisse = null;   // +1 / -1 (fil principal)
    static Runnable dzToucher = null;
    static Runnable dzEchec = null;

    private volatile String dzPkg = null, dzCible = null;
    private volatile int dzEtapeN = 0;
    private volatile long dzJusqua = 0, dzDebut = 0, dzDernierRetour = 0;
    private int dzRetours = 0, dzScroll = 0, dzRelance = 0;
    private int dzClics = 0;                                       // combien de fois on a appuyé sur la chaîne
    private long dzCliqueA = 0, dzPlayA = 0, dzCoucheApres = 0, dzVibreA = 0;
    private volatile long dzPubJusqua = 0;     // une pub « Récompense » tourne : on attend, pas de « retour »
    /** Vrai pendant que l'appli cherche ou relance la chaîne (la chaîne ne joue pas encore). */
    boolean dzOccupe() { return dzPkg != null && dzEtapeN != 0; }
    /** Après « NON » la chaîne n'a pas marché : la prochaine fois on dit « OUI » (pub une fois). */
    static boolean dzDireOui(android.content.Context c) { return c.getSharedPreferences("dztv", MODE_PRIVATE).getBoolean("oui", false); }
    static void dzMettreOui(android.content.Context c) { c.getSharedPreferences("dztv", MODE_PRIVATE).edit().putBoolean("oui", true).apply(); }
    private boolean dzNonClique = false;
    private int dzRecompenses = 0;
    boolean dzNonVientDEtreClique() { boolean b = dzNonClique; dzNonClique = false; return b; }
    private android.view.View dzCouche = null;

    boolean dzActif() { return dzPkg != null; }
    /** Appelé quand la chaîne a été trouvée et lancée dans DZ TV. */
    static Runnable dzJoue = null;
    /** Appelé dès que la liste des chaînes a laissé la place à la chaîne, avant le son. */
    static Runnable dzOuvert = null;
    private int dzHors = 0;                    // combien de regards de suite sans la liste
    private boolean dzDefile = false;
    /** Appelé quand on a quitté DZ TV soi-même (bouton rond, pages, autre appli). */
    static Runnable dzParti = null;
    /** DZ TV demande de regarder une pub (fenêtre « Récompense »). */
    static Runnable dzPub = null;
    static final String YT = "com.google.android.youtube";

    static final String BRAVE = "com.brave.browser";
    boolean appInstallee(String p) { try { return getPackageManager().getLaunchIntentForPackage(p) != null; } catch (Exception e) { return false; } }

    /** Ouvre une adresse dans une appli (Brave), avec la vitre invisible pour le pouce. */
    void appJouer(String pkg, String url) {
        enleverDzCouche();
        if (BuildConfig.ESSAI && MainActivity.visible) { preparer("tele", pkg); montrerVoile(null); }
        dzPkg = pkg;
        dzCible = null;
        dzEtapeN = 0;
        dzGrace = SystemClock.uptimeMillis() + 6000;
        final int gen = ++dzGen;
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url));
            i.setPackage(pkg);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) { info(pkg + " : " + e.getClass().getSimpleName()); }
        ui.postDelayed(() -> { if (gen == dzGen && pkg.equals(dzPkg)) { mettreDzCouche(); dzGarde(gen); } }, 2500);
        if (BuildConfig.ESSAI) majVoile();
    }

    boolean youtubeInstalle() { try { return getPackageManager().getLaunchIntentForPackage(YT) != null; } catch (Exception e) { return false; } }

    /** Direct officiel dans l'appli YouTube, avec la vitre invisible pour le pouce. */
    void ytJouer(String adresse) {
        enleverDzCouche();
        if (BuildConfig.ESSAI && MainActivity.visible) { preparer("tele", YT); montrerVoile(null); }
        dzPkg = YT;
        dzCible = null;
        dzEtapeN = 0;
        dzGrace = SystemClock.uptimeMillis() + 6000;      // le temps que YouTube s'ouvre (l'ancienne appli est encore devant)
        final int gen = ++dzGen;
        try {
            String url = adresse.startsWith("@") ? "https://www.youtube.com/" + adresse + "/live"
                                                 : "https://www.youtube.com/channel/" + adresse + "/live";
            Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url));
            i.setPackage(YT);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) { info("YouTube : " + e.getClass().getSimpleName()); }
        ui.postDelayed(() -> { if (gen == dzGen && YT.equals(dzPkg)) { mettreDzCouche(); dzGarde(gen); } }, 2500);
        if (BuildConfig.ESSAI) majVoile();
    }
    private int dzGen = 0;
    private volatile long dzGrace = 0;

    /** On a quitté DZ TV : tout s'arrête, rien ne revient. */
    private void dzAbandon(String pourquoi) {
        if (dzPkg == null) return;
        dzGen++;
        dzEtapeN = 0;
        dzPkg = null;
        enleverDzCouche();
        info("DZ TV quitté (" + pourquoi + ") : télé arrêtée");
        if (dzParti != null) ui.post(dzParti);
    }

    /** L'appli devant est-elle « à nous » (notre appli, barre du haut, clavier) ? */
    private boolean neutre(String p) {
        return BuildConfig.ESSAI && assistant(p) || p.equals(getPackageName()) || p.equals("com.android.systemui") || p.contains("inputmethod") || p.contains("honeyboard");
    }

    void dzJouer(String pkg, String bouton) {
        boolean dejaDedans = dzPkg != null && pkgDevant(pkg);
        AccessibilityNodeInfo r0 = dejaDedans ? racineActive() : null;
        boolean surListe = r0 != null && (dzNbChaines(r0) >= 2 || dzTexte(r0, "PLAY TV") != null);
        if (!BuildConfig.ESSAI || !dejaDedans) enleverDzCouche();      // déjà dans la télé : la vitre reste, un scroll fait pendant le changement n'est pas perdu
        if (BuildConfig.ESSAI && MainActivity.visible) preparer("tele", pkg);      // une nouvelle demande (changer de chaîne avec le pouce ne passe pas ici : le logo enlevé reste enlevé)
        dzPkg = pkg;
        dzCible = bouton;
        dzHors = 0; dzClics = 0; dzCliqueA = 0; dzPlayA = 0; dzCoucheApres = 0; dzVibreA = SystemClock.uptimeMillis();
        dzEtapeN = 1;
        dzDebut = SystemClock.uptimeMillis();
        dzJusqua = dzDebut + DzTv.MAX_MS;
        dzRetours = 0; dzScroll = 0; dzRelance = 0; dzRecompenses = 0;
        final int gen = ++dzGen;                              // l'ancienne recherche s'arrête
        Runnable aller = () -> {
            if (gen != dzGen) return;
            if (dejaDedans) {
                if (!surListe) performGlobalAction(GLOBAL_ACTION_BACK);      // on quitte le lecteur : retour à la liste des chaînes
            } else {
                dzOuvrir();
            }
            ui.postDelayed(() -> dzBoucle(gen), 500);
        };
        if (doitVoiler()) montrerVoile(aller); else aller.run();             // le logo est devant avant que DZ TV s'ouvre
    }

    private void dzBoucle(int gen) {
        if (gen != dzGen || dzEtapeN == 0 || dzPkg == null) return;
        // La vitre dès le début : pendant l'attente, un toucher arrête tout et elle n'appuie sur rien par erreur
        if (dzCouche == null && SystemClock.uptimeMillis() > dzCoucheApres && pkgDevant(dzPkg)) mettreDzCouche();
        if (SystemClock.uptimeMillis() - dzVibreA > 4000) { dzVibreA = SystemClock.uptimeMillis(); vibrerDoux(); }   // « ça arrive »
        dzDefile = false;
        dzEtape();
        if (gen == dzGen && dzEtapeN != 0 && dzPkg != null) ui.postDelayed(() -> dzBoucle(gen), dzDefile ? 400 : 200);
    }

    private void dzOuvrir() {
        try {
            Intent i = getPackageManager().getLaunchIntentForPackage(dzPkg);
            if (i == null) return;
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception ignored) { }
    }

    private boolean pkgDevant(String p) {
        AccessibilityNodeInfo r = racineActive();
        return r != null && r.getPackageName() != null && p.contentEquals(r.getPackageName());
    }

    private void dzEtape() {
        if (dzEtapeN == 0 || dzPkg == null) return;
        long now = SystemClock.uptimeMillis();
        if (now > dzJusqua) {
            dzEtapeN = 0;
            dzGen++;
            info("DZ TV : chaîne « " + dzCible + " » pas trouvée");
            if (dzEchec != null) ui.post(dzEchec);
            return;
        }
        AccessibilityNodeInfo r = racineActive();
        if (r == null) return;
        String p = r.getPackageName() == null ? "" : r.getPackageName().toString();
        if (!p.equals(dzPkg)) {
            if (p.equals(getPackageName())) {
                // Encore sur notre appli : DZ TV n'a pas démarré → on le relance (2 fois au plus)
                if (now - dzDebut > 5000 && now - dzDernierRetour > 4000 && dzRelance < 2) {
                    dzRelance++;
                    dzDernierRetour = now;
                    dzOuvrir();
                }
                return;
            }
            if (neutre(p)) return;                            // barre du haut, clavier : on attend
            if ((p.contains("vending") || p.contains("browser") || p.contains("chrome")) && dzRetours < 2) {
                dzRetours++;                                  // publicité qui ouvre le Play Store ou internet → retour
                dzDernierRetour = now;
                performGlobalAction(GLOBAL_ACTION_BACK);
                return;
            }
            dzAbandon("autre appli : " + p);                  // on est parti soi-même : on ne rouvre JAMAIS
            return;
        }
        // Fenêtre « Récompense » (NON / OUI)
        if (contientMot(r, "recompense")) {
            // DZ TV demande de regarder une pub : on refuse toujours. DZ TV est mis de côté un moment.
            AccessibilityNodeInfo b = dzTexte(r, "NON");
            if (b != null) cliquerNoeud(b);
            dzEtapeN = 0; dzGen++;
            info("DZ TV demande une pub → chaînes DZ TV sautées pour 1 heure");
            if (dzPub != null) ui.post(dzPub);
            return;
        }
        // Pub en cours (après « OUI ») : on attend, et on ferme dès qu'un bouton « fermer » apparaît
        if (now < dzPubJusqua && !contientMot(r, "dawla") && dzTexte(r, "PLAY TV") == null) {
            AccessibilityNodeInfo b = dzFermerPub(r);
            if (b != null) { cliquerNoeud(b); info("DZ TV : pub fermée"); }
            return;
        }
        // DZ TV fait attendre (publicité bloquée) : au début les chaînes ne répondent pas. On vérifie que la chaîne
        // s'est vraiment ouverte, sinon on rappuie toutes les 7 secondes, pendant 1 minute au plus.
        boolean liste1 = dzNbChaines(r) >= 2;
        AccessibilityNodeInfo play = dzTexte(r, "PLAY TV");
        if (dzCliqueA > 0) {
            long depuis = now - dzCliqueA;
            dzHors = !liste1 && play == null && depuis > 500 ? dzHors + 1 : 0;
            if (dzHors == 2 && dzOuvert != null) ui.post(dzOuvert);
            boolean parti = !liste1 && play == null && depuis > 1500;
            if (parti || (depuis > 2500 && sonActif())) {
                dzEtapeN = 0;
                dzGen++;
                info("DZ TV → " + dzCible + " (" + (now - dzDebut) / 1000 + " s, " + dzClics + " appui(s))");
                final int g = dzGen;
                ui.postDelayed(() -> { if (g == dzGen) { mettreDzCouche(); dzGarde(g); } }, 1500);
                if (dzJoue != null) ui.post(dzJoue);
                return;
            }
            if (depuis < DzTv.RECLIC_MS) return;
        }
        AccessibilityNodeInfo n = dzTexte(r, dzCible);
        if (n != null) {
            dzClics++;
            dzCliqueA = now;
            dzCliquer(n, dzClics % 3 == 0);
            return;
        }
        if (play == null && !liste1) play = dzTexte(r, "PLAY|JOUER");
        if (play != null) {
            if (now - dzPlayA > 4000) { dzPlayA = now; dzCliquer(play, false); }
            return;
        }
        if (liste1) {                      // la liste est là, mais pas la chaîne : on fait défiler
            AccessibilityNodeInfo liste = defilable(r);
            if (liste != null) {
                boolean ok = liste.performAction(dzScroll < 15 ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                                                               : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
                dzScroll++;
                dzDefile = true;
                if (!ok && dzScroll < 15) dzScroll = 15;    // fin de la liste : on remonte
            }
            return;
        }
        // Page vide (la liste charge) : on attend, on n'appuie pas sur « retour »
        if (!aDuTexte(r)) return;
        if (now < dzPubJusqua) return;
        // Ni « PLAY TV », ni la liste : sûrement une publicité → « retour » (2 fois au plus)
        if (now - dzDebut > 25000 && now - dzDernierRetour > 6000 && dzRetours < 2) {   // patience : DZ TV est lente
            dzRetours++;
            dzDernierRetour = now;
            performGlobalAction(GLOBAL_ACTION_BACK);
            info("DZ TV : publicité ? → retour");
        }
    }

    /** Appuie sur le bouton. geste = avec un vrai toucher (la vitre est enlevée un instant, sinon elle le prendrait). */
    private void dzCliquer(AccessibilityNodeInfo b, boolean geste) {
        AccessibilityNodeInfo c = b;
        while (c != null && !c.isClickable()) c = c.getParent();
        if (!geste && c != null && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return;
        enleverDzCouche();
        dzCoucheApres = SystemClock.uptimeMillis() + (BuildConfig.ESSAI ? 500 : 900);
        final int g = dzGen;
        ui.postDelayed(() -> { if (g == dzGen && dzPkg != null && pkgDevant(dzPkg)) toucherNoeud(b); }, 200);
    }

    /** Combien de boutons de chaînes sont à l'écran (2 ou plus = la liste est là). */
    private int dzNbChaines(AccessibilityNodeInfo n) {
        if (n == null) return 0;
        int k = DzTv.estChaine(n.getText()) || DzTv.estChaine(n.getContentDescription()) ? 1 : 0;
        for (int i = 0; i < n.getChildCount(); i++) k += dzNbChaines(n.getChild(i));
        return k;
    }

    boolean sonActif() {
        if (SofiaDit.parle()) return false;                    // c'est Sofia, pas la chaîne
        try { return ((android.media.AudioManager) getSystemService(AUDIO_SERVICE)).isMusicActive(); } catch (Exception e) { return false; }
    }

    private void vibrerDoux() {
        try {
            android.os.Vibrator v = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (v != null) v.vibrate(android.os.VibrationEffect.createOneShot(60, android.os.VibrationEffect.DEFAULT_AMPLITUDE));
        } catch (Exception ignored) { }
    }

    /** Un bouton dont le texte est exactement celui-là, ou l'un de ceux-là (séparés par |). */
    private AccessibilityNodeInfo dzTexte(AccessibilityNodeInfo n, String texte) {
        if (n == null) return null;
        if (DzTv.memeBouton(n.getText(), texte) || DzTv.memeBouton(n.getContentDescription(), texte)) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = dzTexte(n.getChild(i), texte);
            if (c != null) return c;
        }
        return null;
    }

    /** Tant que la vitre est posée : si une fenêtre, une pub ou la page « PLAY TV » revient, on enlève la vitre
     *  tout de suite (sinon l'écran est bloqué) et on recommence à chercher la chaîne. */
    private void dzGarde(int gen) {
        if (gen != dzGen || dzPkg == null || dzCouche == null) return;
        AccessibilityNodeInfo r = racineActive();
        if (YT.equals(dzPkg) || BRAVE.equals(dzPkg)) {      // YouTube / Brave : on passe la pub dès que c'est possible
            if (r != null && r.getPackageName() != null && dzPkg.contentEquals(r.getPackageName())) {
                AccessibilityNodeInfo b = dzFermerPub(r);
                if (b != null) { cliquerNoeud(b); info("YouTube : pub passée"); }
            }
            ui.postDelayed(() -> dzGarde(gen), 1500);
            return;
        }
        if (r != null && r.getPackageName() != null && dzPkg.contentEquals(r.getPackageName())
                && (contientMot(r, "recompense") || dzTexte(r, "PLAY TV") != null)) {
            enleverDzCouche();
            info("DZ TV : fenêtre ou liste revenue → on relance « " + dzCible + " »");
            dzEtapeN = 1;
            dzDebut = SystemClock.uptimeMillis();
            dzJusqua = dzDebut + DzTv.MAX_MS;
            dzClics = 0; dzCliqueA = 0; dzPlayA = 0; dzVibreA = dzDebut;
            dzRetours = 0; dzScroll = 0;
            final int g = ++dzGen;
            ui.postDelayed(() -> dzBoucle(g), 600);
            return;
        }
        ui.postDelayed(() -> dzGarde(gen), 1500);
    }

    /** Le bouton qui ferme ou passe une pub. */
    private AccessibilityNodeInfo dzFermerPub(AccessibilityNodeInfo n) {
        if (n == null) return null;
        String t = MainActivity.norm((n.getText() == null ? "" : n.getText()) + " " + (n.getContentDescription() == null ? "" : n.getContentDescription()));
        if ((n.isClickable() || n.isEnabled()) && (t.contains(" fermer") || t.contains(" close") || t.contains(" ignorer")
                || t.contains(" skip") || t.contains(" passer") || t.equals(" x "))) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = dzFermerPub(n.getChild(i));
            if (c != null) return c;
        }
        return null;
    }

    /** Secours : on enlève tout et on revient à la dame, quoi qu'il arrive. */
    private void dzSecours() {
        enleverDzCouche();
        if (dzToucher != null) ui.post(dzToucher);
        if (dzPkg != null) ui.postDelayed(this::dzQuitter, 300);
    }

    private boolean aDuTexte(AccessibilityNodeInfo n) {
        if (n == null) return false;
        CharSequence t = n.getText();
        if (t != null && t.toString().trim().length() > 0 && !"DZ TV".equalsIgnoreCase(t.toString().trim())) return true;
        for (int i = 0; i < n.getChildCount(); i++) if (aDuTexte(n.getChild(i))) return true;
        return false;
    }

    private boolean contientMot(AccessibilityNodeInfo n, String mot) {
        if (n == null) return false;
        CharSequence t = n.getText();
        if (t != null && MainActivity.norm(t.toString()).contains(mot)) return true;
        for (int i = 0; i < n.getChildCount(); i++) if (contientMot(n.getChild(i), mot)) return true;
        return false;
    }

    private AccessibilityNodeInfo defilable(AccessibilityNodeInfo n) {
        if (n == null) return null;
        if (n.isScrollable()) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = defilable(n.getChild(i));
            if (c != null) return c;
        }
        return null;
    }

    /** On quitte DZ TV : couche enlevée, lecture arrêtée, retour à la dame. */
    void dzQuitter() {
        if (dzPkg == null) return;
        dzEtapeN = 0;
        dzGen++;
        prepFin = 0;
        enleverDzCouche();
        boolean devant = pkgDevant(dzPkg);
        dzPkg = null;
        if (BuildConfig.ESSAI) finVoile = SystemClock.uptimeMillis() + 5000;  // le logo reste jusqu'au retour de Nour
        mediaTouche(android.view.KeyEvent.KEYCODE_MEDIA_PAUSE);
        if (devant) {
            performGlobalAction(GLOBAL_ACTION_BACK);
            ui.postDelayed(() -> performGlobalAction(GLOBAL_ACTION_BACK), 350);
        }
        ui.postDelayed(() -> {
            try {
                Intent i = new Intent(this, MainActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                startActivity(i);
            } catch (Exception ignored) { }
        }, devant ? 800 : 0);
    }

    private void mettreDzCouche() {
        if (dzCouche != null || dzPkg == null) return;
        if (BuildConfig.ESSAI && (sonne() || vraiAppel())) return;           // un appel passe avant : la vitre de l'appel doit rester devant
        android.view.WindowManager wm = (android.view.WindowManager) getSystemService(WINDOW_SERVICE);
        android.view.WindowManager.LayoutParams lp = new android.view.WindowManager.LayoutParams(
                android.view.WindowManager.LayoutParams.MATCH_PARENT,
                android.view.WindowManager.LayoutParams.MATCH_PARENT,
                android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                android.graphics.PixelFormat.TRANSLUCENT);
        android.view.View v = new android.view.View(this);
        v.setBackgroundColor(0x01000000);
        final android.view.GestureDetector gd = new android.view.GestureDetector(this,
                new android.view.GestureDetector.SimpleOnGestureListener() {
                    @Override public boolean onDown(android.view.MotionEvent e) { return true; }
                    @Override public boolean onSingleTapConfirmed(android.view.MotionEvent e) {
                        dzSecours();                 // la vitre s'enlève toujours : jamais bloqué
                        return true;
                    }
                    @Override public void onLongPress(android.view.MotionEvent e) {
                        dzSecours();
                    }
                    @Override public boolean onFling(android.view.MotionEvent a, android.view.MotionEvent b, float vx, float vy) {
                        if (a == null || b == null) return false;
                        // L'écran peut être couché (vidéo en 16/9) alors que maman tient le téléphone droit :
                        // on remet le geste dans le sens du téléphone. « Vers le haut » = vers le haut du téléphone.
                        float dx = b.getX() - a.getX(), dy = b.getY() - a.getY();
                        int rot = android.view.Surface.ROTATION_0;
                        try { rot = ((android.view.WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRotation(); } catch (Exception ignored) { }
                        float haut;                                   // > 0 : vers le haut du téléphone
                        if (rot == android.view.Surface.ROTATION_90) haut = -dx;
                        else if (rot == android.view.Surface.ROTATION_270) haut = dx;
                        else if (rot == android.view.Surface.ROTATION_180) haut = dy;
                        else haut = -dy;
                        if (Math.max(Math.abs(dx), Math.abs(dy)) < 120) return false;
                        if (Math.abs(haut) < 0.6f * Math.max(Math.abs(dx), Math.abs(dy))) {
                            // geste de travers : on prend quand même le plus grand mouvement
                            haut = Math.abs(dy) >= Math.abs(dx) ? -dy : (rot == android.view.Surface.ROTATION_270 ? dx : -dx);
                        }
                        final int sens = haut > 0 ? 1 : -1;
                        info(sens > 0 ? "DZ TV : chaîne suivante" : "DZ TV : chaîne précédente");
                        if (dzGlisse != null) ui.post(() -> dzGlisse.accept(sens));
                        return true;
                    }
                });
        final Runnable secours3s = this::dzSecours;
        v.setOnTouchListener((x, e) -> {
            int a = e.getActionMasked();
            if (BuildConfig.ESSAI && (volet(e) || toucheCroix(e))) { ui.removeCallbacks(secours3s); return true; }
            if (BuildConfig.ESSAI) { pouceTele(e, x, secours3s); return true; }
            if (a == android.view.MotionEvent.ACTION_DOWN) ui.postDelayed(secours3s, 3000);
            if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL) ui.removeCallbacks(secours3s);
            return gd.onTouchEvent(e);
        });
        lp.setTitle("vitre tele");
        try { wm.addView(v, lp); dzCouche = v; } catch (Exception ignored) { }
        if (tete != null) cacherTete();
        if (pastille != null) { enleverPastille(); mettrePastille(yeux); }   // elle doit rester au-dessus de la vitre
    }

    /** Devant la télé, le même scroll que sur TikTok : lent ou rapide, même avec un autre doigt posé. Toucher, ou garder le doigt posé 3 secondes : la télé s'arrête, comme avant. */
    private final Pouce pouce = new Pouce();
    private void pouceTele(android.view.MotionEvent e, android.view.View v, Runnable tenu) {
        final int a = e.getActionMasked(), i = e.getActionIndex();
        final float d = getResources().getDisplayMetrics().density;
        if (a == android.view.MotionEvent.ACTION_DOWN || a == android.view.MotionEvent.ACTION_POINTER_DOWN) {
            if (a == android.view.MotionEvent.ACTION_DOWN) pouce.debut();
            pouce.pose(e.getPointerId(i), e.getX(i), e.getY(i), e.getEventTime());
            ui.removeCallbacks(tenu);
            if (!pouce.aGlisse()) ui.postDelayed(tenu, 3000);
        } else if (a == android.view.MotionEvent.ACTION_MOVE) {
            for (int k = 0; k < e.getPointerCount(); k++) if (pouce.bouge(e.getPointerId(k), e.getX(k), e.getY(k), d)) ui.removeCallbacks(tenu);
        } else if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_POINTER_UP) {
            ui.removeCallbacks(tenu);
            int quart = 0;
            try { quart = ((android.view.WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRotation(); } catch (Exception ignored) { }
            final int quoi = pouce.leve(e.getPointerId(i), e.getX(i), e.getY(i), e.getEventTime(), d, quart, v.getWidth());
            if (quoi == Doigt.TOUCHER) dzSecours();
            else if (quoi != Doigt.RIEN) {
                info(quoi > 0 ? "DZ TV : chaîne suivante" : "DZ TV : chaîne précédente");
                if (dzGlisse != null) ui.post(() -> dzGlisse.accept(quoi));
            }
        } else if (a == android.view.MotionEvent.ACTION_CANCEL) { ui.removeCallbacks(tenu); pouce.debut(); }
    }

    private void enleverDzCouche() {
        if (dzCouche == null) return;
        lacherCroix();
        try { ((android.view.WindowManager) getSystemService(WINDOW_SERVICE)).removeView(dzCouche); } catch (Exception ignored) { }
        dzCouche = null;
    }

    /** Couche invisible par-dessus Al Quran, pour les gestes de ta mère. */
    private void mettreCouche() {
        if (couche != null || coranPkg == null) return;
        android.view.WindowManager wm = (android.view.WindowManager) getSystemService(WINDOW_SERVICE);
        android.view.WindowManager.LayoutParams lp = new android.view.WindowManager.LayoutParams(
                android.view.WindowManager.LayoutParams.MATCH_PARENT,
                android.view.WindowManager.LayoutParams.MATCH_PARENT,
                android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                android.graphics.PixelFormat.TRANSLUCENT);
        android.view.View v = new android.view.View(this);
        v.setBackgroundColor(0x01000000);
        final android.view.GestureDetector gd = new android.view.GestureDetector(this,
                new android.view.GestureDetector.SimpleOnGestureListener() {
                    @Override public boolean onDown(android.view.MotionEvent e) { return true; }
                    @Override public boolean onSingleTapConfirmed(android.view.MotionEvent e) {
                        mediaTouche(android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
                        return true;
                    }
                    @Override public void onLongPress(android.view.MotionEvent e) {
                        Intent i = new Intent(AppuiWhatsApp.this, EcouteActivity.class);
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
                        startActivity(i);
                    }
                    @Override public boolean onFling(android.view.MotionEvent a, android.view.MotionEvent b, float vx, float vy) {
                        if (a == null || b == null) return false;
                        float dy = b.getY() - a.getY();
                        if (Math.abs(dy) < 120 || Math.abs(dy) < Math.abs(b.getX() - a.getX())) return false;
                        int n = coranSourate + (dy < 0 ? 1 : -1);
                        if (n < 1 || n > 114) return true;
                        mediaTouche(android.view.KeyEvent.KEYCODE_MEDIA_PAUSE);
                        parler("Sourate " + CoranLecteur.nom(n));
                        coranOuvrir(coranPkg, n);
                        return true;
                    }
                });
        v.setOnTouchListener((x, e) -> gd.onTouchEvent(e));
        try { wm.addView(v, lp); couche = v; } catch (Exception ignored) { }
    }

    private void enleverCouche() {
        if (couche == null) return;
        try { ((android.view.WindowManager) getSystemService(WINDOW_SERVICE)).removeView(couche); } catch (Exception ignored) { }
        couche = null;
    }


    // --- appli au premier plan ---
    static final String[] APPLIS_VIDEO = {"com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.google.android.youtube"};
    private volatile String pkgCourant = "";

    private boolean estVideo(String pkg) {
        for (String p : APPLIS_VIDEO) if (p.equals(pkg)) return true;
        return false;
    }

    // --- lancer la première vidéo d'une recherche ---
    private volatile long jouerJusqua = 0;
    private volatile String jouerPkg = null;

    /** Appelé juste après l'ouverture d'une recherche TikTok / YouTube. */
    void jouerPremiere(String pkg) {
        jouerPkg = pkg;
        jouerJusqua = SystemClock.uptimeMillis() + 12000;
        // Secours : si on n'a pas trouvé la vidéo dans la liste, on touche l'endroit où est la première
        ui.postDelayed(() -> {
            if (SystemClock.uptimeMillis() > jouerJusqua || jouerPkg == null) return;
            if (!jouerPkg.equals(pkgCourant)) return;
            jouerJusqua = 0;
            rechTouche = SystemClock.uptimeMillis();
            DisplayMetrics m = getResources().getDisplayMetrics();
            Path p = new Path();
            boolean tiktok = !"com.google.android.youtube".equals(jouerPkg);
            p.moveTo(m.widthPixels * (tiktok ? 0.25f : 0.5f), m.heightPixels * (tiktok ? 0.42f : 0.30f));
            geste(p, 60);
            info("vidéo : toucher 1re case");
        }, 5000);
    }

    // --- « Regarde » : dans Gemini, appuyer sur « Live » (en bas à droite) puis sur la caméra (à côté du +) ---
    // Jamais sur le « + » ni sur « Appareil photo » (ça prend juste une photo).
    private static final String GEMINI = "com.google.android.apps.bard";
    private static final String GOOGLE = "com.google.android.googlequicksearchbox";
    private volatile int gmEtape = 0;          // 0 rien, 1 bouton Live, 2 bouton caméra
    private volatile long gmJusqua = 0;
    private volatile long gmEtape2Depuis = 0;

    void lancerGeminiCamera() {
        gmNomsMontres1 = false; gmNomsMontres2 = false;
        gmEtape = 1;
        gmJusqua = SystemClock.uptimeMillis() + 20000;
        long[] t = {1500, 2500, 3500, 4500, 5500, 6500, 7500, 8500, 9500, 11000, 13000, 15000, 17000};
        for (long d : t) ui.postDelayed(this::etapeGemini, d);
    }

    /** Fenêtres de Gemini à l'écran (l'appli, et la barre flottante). */
    private java.util.List<AccessibilityNodeInfo> racinesGemini() {
        java.util.List<AccessibilityNodeInfo> l = new java.util.ArrayList<>();
        try {
            for (android.view.accessibility.AccessibilityWindowInfo w : getWindows()) {
                AccessibilityNodeInfo r = racine(w);
                if (r != null && r.getPackageName() != null) {
                    String p = r.getPackageName().toString();
                    if (p.equals(GEMINI) || p.equals(GOOGLE)) l.add(r);
                }
            }
        } catch (Exception ignored) { }
        AccessibilityNodeInfo a = racineActive();
        if (l.isEmpty() && a != null && a.getPackageName() != null
                && (GEMINI.contentEquals(a.getPackageName()) || GOOGLE.contentEquals(a.getPackageName()))) l.add(a);
        return l;
    }

    private volatile boolean gmNomsMontres1 = false, gmNomsMontres2 = false;

    private void etapeGemini() {
        if (gmEtape == 0) return;
        long now = SystemClock.uptimeMillis();
        if (now > gmJusqua) { gmEtape = 0; return; }
        java.util.List<AccessibilityNodeInfo> rs = racinesGemini();
        if (rs.isEmpty()) return;                                  // Gemini pas encore à l'écran
        if (cameraDejaAllumee(rs)) { gmEtape = 0; info("caméra ✓"); return; }
        boolean accueil = ecranAccueilGemini(rs);
        if (gmEtape == 1) {
            if (!gmNomsMontres1) { gmNomsMontres1 = true; info("accueil=" + accueil + " · " + nomsBoutons(rs)); }
            if (accueil) {
                boolean ok = false;
                for (AccessibilityNodeInfo r : rs) if (boutonContient(r, new String[]{"live"})) { ok = true; break; }
                if (ok) info("Gemini Live ✓");
                else { toucherRatio(0.79f, 0.878f); info("Live : toucher en bas à droite"); }
                gmEtape = 2; gmEtape2Depuis = now;
                return;
            }
            // Pas l'accueil : Gemini s'est peut-être ouvert directement dans Live
            gmEtape = 2; gmEtape2Depuis = now;
            return;
        }
        if (gmEtape == 2) {
            if (accueil) {
                // Toujours sur l'accueil : Live n'a pas démarré, on réessaie une fois le bouton Live
                if (now - gmEtape2Depuis > 3000) { toucherRatio(0.79f, 0.878f); gmEtape2Depuis = now; info("Live : nouvel essai"); }
                return;
            }
            if (!dansLive(rs)) return;                             // Live pas encore prêt
            if (!gmNomsMontres2) { gmNomsMontres2 = true; info("Live · " + nomsBoutons(rs)); }
            for (AccessibilityNodeInfo r : rs) if (boutonContient(r, new String[]{"camera", "video"})) {
                gmEtape = 0; info("caméra ✓"); return;
            }
            // Secours : la caméra est le 2e bouton de la barre, à côté du +
            if (now - gmEtape2Depuis > 1500) { toucherRatio(0.333f, 0.878f); gmEtape = 0; info("caméra : toucher à côté du +"); }
        }
    }

    /** Noms des boutons de Gemini (pour régler l'appli à partir d'une capture). */
    private String nomsBoutons(java.util.List<AccessibilityNodeInfo> rs) {
        StringBuilder b = new StringBuilder();
        for (AccessibilityNodeInfo r : rs) nomsBoutons(r, b);
        String t = b.toString();
        return t.length() > 220 ? t.substring(0, 220) : t;
    }

    private void nomsBoutons(AccessibilityNodeInfo n, StringBuilder b) {
        if (n == null || b.length() > 300) return;
        CharSequence d = n.getContentDescription();
        if (d == null && n.isClickable()) d = n.getText();
        if (d != null && d.length() > 0 && d.length() < 40) b.append(d).append(" | ");
        for (int i = 0; i < n.getChildCount(); i++) nomsBoutons(n.getChild(i), b);
    }

    private void toucherRatio(float x, float y) {
        DisplayMetrics m = getResources().getDisplayMetrics();
        Path p = new Path();
        p.moveTo(m.widthPixels * x, m.heightPixels * y);
        geste(p, 60);
    }

    /** Accueil de Gemini : bouton Live, photo de profil, « Forfait », nouvelle discussion… (le texte de la case change souvent). */
    private boolean ecranAccueilGemini(java.util.List<AccessibilityNodeInfo> rs) {
        for (AccessibilityNodeInfo r : rs) if (contientTexte(r, new String[]{"essayez", "forfait", "compte", "profil", "nouvelle discussion",
                "nouveau chat", "temporaire", "celebrer", "passer a gemini", "lancer gemini live", "utiliser gemini live", "parler en direct"})) return true;
        for (AccessibilityNodeInfo r : rs) if (aBoutonLive(r)) return true;
        return false;
    }

    /** Un bouton dont la description parle de « Live » (et pas de l'arrêter) : c'est l'accueil. */
    private boolean aBoutonLive(AccessibilityNodeInfo n) {
        if (n == null) return false;
        CharSequence d = n.getContentDescription();
        if (d != null) {
            String t = MainActivity.norm(d.toString());
            if (t.contains(" live") && !(t.contains("fermer") || t.contains("terminer") || t.contains("quitter") || t.contains("arret")
                    || t.contains(" end ") || t.contains("close") || t.contains("stop"))) return true;
        }
        for (int i = 0; i < n.getChildCount(); i++) if (aBoutonLive(n.getChild(i))) return true;
        return false;
    }

    /** Dans Live : plus l'accueil, et la croix pour terminer est là (ou ça fait plus de 4 s). */
    private boolean dansLive(java.util.List<AccessibilityNodeInfo> rs) {
        if (rs.isEmpty() || ecranAccueilGemini(rs)) return false;
        for (AccessibilityNodeInfo r : rs) if (contientTexte(r, new String[]{"fermer", "terminer", "quitter", "arreter", " end ", "close", "raccrocher", "fin "})) return true;
        return SystemClock.uptimeMillis() - gmEtape2Depuis > 4000;
    }

    /** Caméra déjà allumée : le bouton « changer de caméra » ou « désactiver la caméra » est là. */
    private boolean cameraDejaAllumee(java.util.List<AccessibilityNodeInfo> rs) {
        for (AccessibilityNodeInfo r : rs) if (contientTexte(r, new String[]{"changer de camera", "retourner", "basculer", "switch camera", "flip",
                "desactiver la camera", "desactiver la video", "arreter la camera", "arreter la video", "couper la camera", "camera avant", "camera arriere"})) return true;
        return false;
    }

    /** Un texte, une description ou une indication de case contient un des mots. */
    private boolean contientTexte(AccessibilityNodeInfo n, String[] mots) {
        if (n == null) return false;
        CharSequence[] cs = {n.getContentDescription(), n.getText(), android.os.Build.VERSION.SDK_INT >= 26 ? n.getHintText() : null};
        for (CharSequence c : cs) {
            if (c == null) continue;
            String t = MainActivity.norm(c.toString());
            for (String m : mots) if (t.contains(m)) return true;
        }
        for (int i = 0; i < n.getChildCount(); i++) if (contientTexte(n.getChild(i), mots)) return true;
        return false;
    }

    /** Appuie sur un bouton (icône) dont la description contient un des mots ; jamais « + », photo, arrêter… */
    private boolean boutonContient(AccessibilityNodeInfo n, String[] mots) {
        if (n == null) return false;
        CharSequence d = n.getContentDescription();
        if (d != null) {
            String t = MainActivity.norm(d.toString());
            boolean interdit = t.contains("desactiv") || t.contains("arret") || t.contains(" off ") || t.contains("turn off")
                    || t.contains("stop") || t.contains("fermer") || t.contains("close") || t.contains("quitter") || t.contains(" end ")
                    || t.contains("terminer") || t.contains("couper") || t.contains("ecran") || t.contains("screen")
                    || t.contains("photo") || t.contains("ajouter") || t.contains("piece jointe") || t.contains("fichier")
                    || t.contains("generer") || t.contains("veo") || t.contains("creer");
            if (!interdit) for (String m : mots) if (t.contains(" " + m)) {
                AccessibilityNodeInfo c = n;
                while (c != null && !c.isClickable()) c = c.getParent();
                if (c != null && c.isEnabled() && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
                break;
            }
        }
        for (int i = 0; i < n.getChildCount(); i++) if (boutonContient(n.getChild(i), mots)) return true;
        return false;
    }

    // --- recherche dans l'appli TikTok : loupe -> texte -> Rechercher -> 1re vidéo ---
    private volatile int tkEtape = 0;          // 0 rien, 1 loupe, 2 texte, 3 bouton Rechercher
    private volatile long tkJusqua = 0;
    private volatile String tkPkg = null, tkTexte = null;

    void rechercheTiktok(String pkg, String texte) {
        tkPkg = pkg;
        tkTexte = texte;
        tkEtape = 1;
        cheikhGen++;
        rechA = SystemClock.uptimeMillis();
        rechTouche = 0;
        tkJusqua = SystemClock.uptimeMillis() + 20000;
        final String phrase = aDire;
        ui.postDelayed(() -> { if (phrase != null && aDire == phrase && tkEtape > 0) { tkEtape = 0; rate("La recherche n'a pas marché sur TikTok."); } }, 21_000);
        // Secours si la loupe n'est pas trouvée : elle est en haut à droite
        ui.postDelayed(() -> {
            if (tkEtape != 1 || !pkg.equals(pkgCourant)) return;
            DisplayMetrics m = getResources().getDisplayMetrics();
            Path p = new Path();
            p.moveTo(m.widthPixels * 0.92f, m.heightPixels * 0.065f);
            geste(p, 60);
            tkEtape = 2;
        }, 4000);
    }

    // --- « Chemsou » : ses vidéos drôles. TikTok repart de son écran d'accueil (la loupe y est), puis la recherche habituelle ---
    private int cheikhGen = 0;
    void chercherCheikh(String pkg) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) { rate(Cheikh.RATE); return; }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        rechercheTiktok(pkg, Cheikh.DROLE);
    }
    /** Elle ne voit pas : si la première est une suite de photos, on passe à la suivante. Dès qu'une vraie vidéo joue, on ne touche plus à rien. */
    private void passerPhotos(final String pkg, final int g, final int essais) {
        if (g != cheikhGen || essais <= 0 || !pkg.equals(pkgCourant)) return;
        AccessibilityNodeInfo r = racineActive();
        boolean resultats = r == null || texteExact(r, "videos") != null;
        if (!resultats && !photo(r) && sonActif()) { Journal.note(this, "Chemsou : la vidéo joue"); return; }
        if (!resultats && photo(r)) { Journal.note(this, "Chemsou : des photos, je passe à la suivante"); glisser(true); }
        ui.postDelayed(() -> passerPhotos(pkg, g, essais - 1), 1500);
    }
    private boolean photo(AccessibilityNodeInfo n) {
        if (n == null) return false;
        if (n.getText() != null && n.isVisibleToUser() && MainActivity.norm(n.getText().toString()).trim().matches("photos?")) return true;
        for (int i = 0; i < n.getChildCount(); i++) if (photo(n.getChild(i))) return true;
        return false;
    }

    private static final String[] MOTS_LOUPE = {"rechercher", "recherche", "search"};

    private void etapeTiktok(AccessibilityNodeInfo racine) {
        if (racine == null) return;
        if (tkEtape == 1) {
            if (cliquerDescription(racine, MOTS_LOUPE)) { tkEtape = 2; info("1/3 loupe ✓"); }
        } else if (tkEtape == 2) {
            AccessibilityNodeInfo champ = champTexte(racine);
            if (champ != null) {
                android.os.Bundle b = new android.os.Bundle();
                b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, tkTexte);
                champ.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
                champ.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
                // TikTok peut répondre « échec » alors que le texte est bien écrit : on continue quand même
                tkEtape = 3;
                info("2/3 texte ✓");
                ui.postDelayed(() -> { if (tkEtape == 3) validerTiktok(); }, 900);
            }
        }
    }

    /** La recherche est faite et une vidéo joue : là seulement, elle le dit. */
    private void rechercheFinie(final String phrase, final String pkg, final long limite, final int deSuite) {
        if (phrase == null || aDire != phrase) return;
        if (SystemClock.uptimeMillis() > limite && dejaDit) { aDire = null; return; }      // déjà dit : on ne se contredit pas
        if (SystemClock.uptimeMillis() > limite) { rate("La recherche n'a pas marché sur TikTok."); return; }
        final int n = pkg.equals(pkgCourant) && sonActif() ? deSuite + 1 : 0;
        if (n >= 3) { aDire = null; return; }                       // la vidéo joue : si elle n'a rien dit avant, elle ne parle pas dessus
        ui.postDelayed(() -> rechercheFinie(phrase, pkg, limite, n), 300);
    }

    /** Les résultats arrivent, rien ne joue encore : c'est le moment de le dire. */
    private void direTrouve(final String phrase, final String pkg, final long limite) {
        if (phrase == null || aDire != phrase || dejaDit || SystemClock.uptimeMillis() > limite) return;
        MainActivity m = MainActivity.ecran;
        if (m == null || !m.seule() || !pkg.equals(pkgCourant) || sonActif()) { ui.postDelayed(() -> direTrouve(phrase, pkg, limite), 80); return; }
        dejaDit = true;
        m.voilaAvantVideo(phrase);
    }

    private void validerTiktok() {
        final String phrase = aDire, app = tkPkg;
        ui.postDelayed(() -> rechercheFinie(phrase, app, SystemClock.uptimeMillis() + 12_000, 0), 3000);
        tkEtape = 0;
        final String pkg = tkPkg;
        final int g = cheikhGen;
        if (Cheikh.DROLE.equals(tkTexte)) ui.postDelayed(() -> passerPhotos(pkg, g, 7), 6500);
        AccessibilityNodeInfo r = racineActive();
        // 1) Toucher la suggestion qui est exactement le mot cherché (ex. « islam »)
        AccessibilityNodeInfo sugg = r == null || MainActivity.norm(tkTexte).trim().isEmpty() ? null : texteExact(r, MainActivity.norm(tkTexte).trim());      // un texte en arabe : rien à comparer, le bouton Rechercher
        if (sugg != null) {
            toucherNoeud(sugg);
            info("3/3 suggestion touchée");
            ui.postDelayed(() -> direTrouve(phrase, app, SystemClock.uptimeMillis() + 1500), 500);
        } else {
            // 2) Toucher le bouton rouge « Rechercher » à sa vraie place
            AccessibilityNodeInfo bouton = boutonRechercherDroite(r);
            if (bouton != null) { toucherNoeud(bouton); info("3/3 bouton touché"); ui.postDelayed(() -> direTrouve(phrase, app, SystemClock.uptimeMillis() + 1500), 500); }
            else {
                DisplayMetrics m = getResources().getDisplayMetrics();
                Path p = new Path();
                p.moveTo(m.widthPixels * 0.85f, m.heightPixels * 0.072f);
                geste(p, 60);
                info("3/3 toucher en haut à droite");
            }
        }
        // Encore un essai 1,5 s plus tard avec le bouton, si on est toujours sur la page de saisie
        ui.postDelayed(() -> {
            AccessibilityNodeInfo r2 = racineActive();
            if (r2 != null && champTexte(r2) != null && (MainActivity.norm(tkTexte).trim().isEmpty() ? texteExact(r2, "videos") == null : texteExact(r2, MainActivity.norm(tkTexte).trim()) != null)) {
                AccessibilityNodeInfo b2 = boutonRechercherDroite(r2);
                if (b2 != null) { toucherNoeud(b2); info("bouton Rechercher (2e essai)"); }
            }
        }, 1500);
        // Puis : onglet « Vidéos » des résultats (sinon TikTok peut mettre des comptes en premier),
        // et toucher la première vidéo
        ui.postDelayed(() -> {
            if (g != cheikhGen) return;
            AccessibilityNodeInfo r3 = racineActive();
            AccessibilityNodeInfo onglet = r3 == null ? null : texteExact(r3, "videos");
            if (onglet != null) {
                toucherNoeud(onglet);
                info("onglet Vidéos");
                ui.postDelayed(() -> {
                    if (!pkg.equals(pkgCourant) || g != cheikhGen) return;
                    rechTouche = SystemClock.uptimeMillis();
                    DisplayMetrics m = getResources().getDisplayMetrics();
                    android.graphics.Rect b = new android.graphics.Rect();
                    onglet.getBoundsInScreen(b);
                    // 1re vidéo de la grille : colonne de gauche, juste sous les onglets
                    float y = b.bottom + m.heightPixels * 0.17f;
                    Path p = new Path();
                    p.moveTo(m.widthPixels * 0.25f, y);
                    geste(p, 60);
                    info("1re vidéo touchée");
                }, 2000);
            } else {
                jouerPremiere(pkg);
            }
        }, 3000);
    }

    /** Touche le centre d'un élément de l'écran, comme un doigt. */
    private void toucherNoeud(AccessibilityNodeInfo n) {
        android.graphics.Rect b = new android.graphics.Rect();
        n.getBoundsInScreen(b);
        Path p = new Path();
        p.moveTo(b.exactCenterX(), b.exactCenterY());
        geste(p, 60);
    }

    /** Un texte (pas le champ de saisie) qui est exactement « mot ». */
    private AccessibilityNodeInfo texteExact(AccessibilityNodeInfo n, String mot) {
        if (n == null) return null;
        if (!n.isEditable() && n.getText() != null && MainActivity.norm(n.getText().toString()).trim().equals(mot)) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = texteExact(n.getChild(i), mot);
            if (c != null) return c;
        }
        return null;
    }

    private AccessibilityNodeInfo boutonRechercherDroite(AccessibilityNodeInfo r) {
        if (r == null) return null;
        java.util.List<AccessibilityNodeInfo> l = new java.util.ArrayList<>();
        boutonsRechercher(r, l);
        AccessibilityNodeInfo droite = null;
        int x = -1;
        android.graphics.Rect b = new android.graphics.Rect();
        for (AccessibilityNodeInfo n : l) {
            n.getBoundsInScreen(b);
            if (b.right > x) { x = b.right; droite = n; }
        }
        return droite;
    }

    private void boutonsRechercher(AccessibilityNodeInfo n, java.util.List<AccessibilityNodeInfo> l) {
        if (n == null) return;
        if (!n.isEditable()) {
            CharSequence t = n.getText() != null ? n.getText() : n.getContentDescription();
            if (t != null) {
                String x = MainActivity.norm(t.toString()).trim();
                if (x.equals("rechercher") || x.equals("search")) l.add(n);
            }
        }
        for (int i = 0; i < n.getChildCount(); i++) boutonsRechercher(n.getChild(i), l);
    }

    /** Petit message en bas de l'écran, pour voir où on en est (aide au réglage). */
    private void info(String t) {
        if (BuildConfig.ESSAI) {                 // on ne voit que Nour ; ces textes reviennent avec « Afficher les textes à l'écran (dépannage) » dans le menu du fils
            android.util.Log.i("VoileNour", t);
            if (!getSharedPreferences("ecran", MODE_PRIVATE).getBoolean("textes", false)) return;
        }
        ui.post(() -> android.widget.Toast.makeText(this, MainActivity.NOM + " : " + t, android.widget.Toast.LENGTH_SHORT).show());
    }

    private AccessibilityNodeInfo champTexte(AccessibilityNodeInfo n) {
        if (n == null) return null;
        if (n.isEditable()) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = champTexte(n.getChild(i));
            if (c != null) return c;
        }
        return null;
    }

    private boolean cliquerDescription(AccessibilityNodeInfo n, String[] mots) {
        if (n == null) return false;
        CharSequence d = n.getContentDescription();
        if (d != null) {
            String t = MainActivity.norm(d.toString()).trim();
            for (String m : mots) if (t.equals(m)) {
                AccessibilityNodeInfo c = n;
                while (c != null && !c.isClickable()) c = c.getParent();
                if (c != null && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
            }
        }
        for (int i = 0; i < n.getChildCount(); i++) if (cliquerDescription(n.getChild(i), mots)) return true;
        return false;
    }

    private boolean cliquerTexte(AccessibilityNodeInfo n, String[] mots) {
        if (n == null) return false;
        if (!n.isEditable() && n.getText() != null) {
            String t = MainActivity.norm(n.getText().toString()).trim();
            for (String m : mots) if (t.equals(m)) {
                AccessibilityNodeInfo c = n;
                while (c != null && !c.isClickable()) c = c.getParent();
                if (c != null && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
            }
        }
        for (int i = 0; i < n.getChildCount(); i++) if (cliquerTexte(n.getChild(i), mots)) return true;
        return false;
    }

    private static final String[] MOTS_VIDEO = {" vues ", " views ", "minute", "seconde", " j aime ", " likes "};
    private static final String[] MOTS_PUB = {"sponsoris", "annonce", "publicit", " ad ", "sponsored"};

    private boolean cliquerPremiereVideo(AccessibilityNodeInfo n) {
        if (n == null) return false;
        if (n.isClickable() && n.getContentDescription() != null) {
            String d = MainActivity.norm(n.getContentDescription().toString());
            boolean video = false, pub = false;
            for (String m : MOTS_VIDEO) if (d.contains(m)) { video = true; break; }
            for (String m : MOTS_PUB) if (d.contains(m)) { pub = true; break; }
            if (video && !pub && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            if (cliquerPremiereVideo(n.getChild(i))) return true;
        }
        return false;
    }

    // --- secouer le téléphone = vidéo suivante ---
    private SensorManager capteurs;
    private long dernierSecoue = 0, premierPic = 0;

    @Override
    public void onSensorChanged(SensorEvent e) {
        if (e.sensor.getType() == Sensor.TYPE_PROXIMITY) { pres(e.values[0] < Math.min(4f, e.sensor.getMaximumRange())); return; }
        if (true) return;                                   // « secouer » désactivé (demande de l'utilisateur)
        if (!estVideo(pkgCourant)) return;
        float x = e.values[0], y = e.values[1], z = e.values[2];
        double g = Math.sqrt(x * x + y * y + z * z) - SensorManager.GRAVITY_EARTH;
        if (Math.abs(g) < 9) return;                       // petit mouvement : on ignore
        long t = SystemClock.uptimeMillis();
        if (t - dernierSecoue < 1500) return;              // une seule action par secousse
        if (premierPic == 0 || t - premierPic > 700) { premierPic = t; return; }   // il faut 2 à-coups rapprochés
        premierPic = 0;
        dernierSecoue = t;
        glisser(true);
    }

    @Override public void onAccuracyChanged(Sensor s, int a) { }

    private static final String[] BOUTON_APPEL = {
            "appel vocal", "appel audio", "voice call", "audio call", "appeler"};
    private static final String[] BOUTON_CONFIRMER = {"appeler", "call", "appel"};

    private static final String[] BOUTON_VIDEO = {"appel video", "video call", "appel visio"};
    static volatile boolean avecVideo = false;

    static void demander() { demander(false); }

    static void demander(boolean video) {
        avecVideo = video;
        boutonAppui = false;
        actifJusqua = SystemClock.uptimeMillis() + 12000;
        AppuiWhatsApp s = instance;
        if (s != null) { s.ui.removeCallbacks(s.verifieAppel); s.ui.postDelayed(s.verifieAppel, 1500); }
    }

    /** Si Android ne nous a rien signalé quand la discussion s'est affichée, on regarde nous-mêmes jusqu'à trouver le bouton. */
    private final Runnable verifieAppel = new Runnable() {
        @Override public void run() {
            if (SystemClock.uptimeMillis() > actifJusqua) return;
            AccessibilityNodeInfo r = racineWhatsApp();
            if (r != null) appuyerAppel(r);
            ui.postDelayed(this, 600);
        }
    };

    private AccessibilityNodeInfo racineWhatsApp() {
        try {
            AccessibilityNodeInfo r = racineActive();
            if (r != null && r.getPackageName() != null && "com.whatsapp".contentEquals(r.getPackageName())) return r;
            java.util.List<android.view.accessibility.AccessibilityWindowInfo> fen = getWindows();
            if (fen != null) for (android.view.accessibility.AccessibilityWindowInfo w : fen) {
                r = racine(w);
                if (r != null && r.getPackageName() != null && "com.whatsapp".contentEquals(r.getPackageName())) return r;
            }
        } catch (Exception ignored) { }
        return null;
    }

    /** Appel vidéo demandé directement à WhatsApp : il reste seulement une éventuelle confirmation. */
    static void attendreConfirmation() {
        boutonAppui = true;
        actifJusqua = SystemClock.uptimeMillis() + 5000;
    }

    @Override
    protected void onServiceConnected() {
        enMarche = true;
        instance = this;
        SofiaDit.chargerNom(this);
        if (BuildConfig.ESSAI) { if (batterie != null) batterie.arreter(); batterie = new Batterie(this); batterie.demarrer(); demarrerVoile(); QuiAppelle.ecouter(this); suivreMode(); }
        ui.removeCallbacks(surveilleAppel);
        ui.post(surveilleAppel);
        capteurs = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (capteurs != null) {
            Sensor acc = capteurs.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            // secouer désactivé : on n'écoute plus l'accéléromètre
        }
    }

    @Override
    public boolean onUnbind(android.content.Intent i) {
        enMarche = false;
        instance = null;
        QuiAppelle.arreter(this);
        finirMode();
        ui.removeCallbacks(vite);
        if (batterie != null) batterie.arreter();
        batterie = null;
        ui.removeCallbacks(surveilleAppel);
        ui.removeCallbacks(verifieAppel);
        arreterVoile();
        if (ouiNon != null) ouiNon.arreter();
        if (capteurs != null) capteurs.unregisterListener(this);
        return super.onUnbind(i);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (BuildConfig.ESSAI) noterAncienne(e);
        if (e.getEventType() == AccessibilityEvent.TYPE_VIEW_SCROLLED) { aDefile(e); return; }
        if (e.getPackageName() != null && e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            String p = e.getPackageName().toString();
            if (!p.equals("com.android.systemui") && !p.equals(getPackageName()) && !(BuildConfig.ESSAI && voile != null && assistant(p))) pkgCourant = p;
            if (BuildConfig.ESSAI) { menuEteindre(e.getClassName()); sortieAccueil(p); videoRevenue(p); }
            if (estVideo(p)) dernierVideo = p;
            majTete();
            if (BuildConfig.ESSAI && p.startsWith("com.whatsapp") && QuiAppelle.ecranAppel(e.getClassName())) appelArrive();      // l'écran d'appel de WhatsApp s'ouvre : ses boutons et le nom arrivent un instant après
            // Chaîne DZ TV en cours et on part ailleurs (bouton rond, pages, autre appli) : la télé s'arrête
            if (dzPkg != null && dzEtapeN == 0 && !p.equals(dzPkg) && !neutre(p)
                    && SystemClock.uptimeMillis() > dzGrace) dzAbandon("autre appli : " + p);
            if (couche != null && coranPkg != null && !p.equals(coranPkg) && !p.equals(getPackageName())
                    && !p.equals("com.android.systemui")) {
                enleverCouche();          // on a quitté Al Quran : la couche s'en va
            }
        }
        if (tkEtape > 0 && SystemClock.uptimeMillis() < tkJusqua
                && e.getPackageName() != null && tkPkg != null && tkPkg.contentEquals(e.getPackageName())) {
            etapeTiktok(racineActive());
            return;
        }
        if (jouerPkg != null && SystemClock.uptimeMillis() < jouerJusqua
                && e.getPackageName() != null && jouerPkg.contentEquals(e.getPackageName())) {
            if (cliquerPremiereVideo(racineActive())) { jouerJusqua = 0; rechTouche = SystemClock.uptimeMillis(); info("vidéo lancée"); }
            return;
        }
        if (SystemClock.uptimeMillis() > actifJusqua) return;
        if (e.getPackageName() == null || !"com.whatsapp".contentEquals(e.getPackageName())) return;
        AccessibilityNodeInfo racine = racineActive();
        if (racine != null) appuyerAppel(racine);
    }

    /** Appuie sur « Appel vocal », puis sur « Appeler » si WhatsApp demande confirmation. */
    private void appuyerAppel(AccessibilityNodeInfo racine) {
        if (!boutonAppui) {
            if (cliquer(racine, avecVideo ? BOUTON_VIDEO : BOUTON_APPEL, true)) {
                boutonAppui = true;
                actifJusqua = SystemClock.uptimeMillis() + 5000;   // encore 5 s pour une éventuelle confirmation
            }
        } else {
            if (cliquer(racine, BOUTON_CONFIRMER, false)) actifJusqua = 0;
        }
    }

    /** Cherche un bouton par sa description (icône) ou son texte, et appuie dessus. */
    private boolean cliquer(AccessibilityNodeInfo n, String[] mots, boolean description) {
        if (n == null) return false;
        CharSequence cs = description ? n.getContentDescription() : n.getText();
        if (cs == null && description) cs = n.getText();
        if (cs != null) {
            String t = MainActivity.norm(cs.toString()).trim();
            for (String m : mots) {
                if (t.equals(m)) {
                    AccessibilityNodeInfo c = n;
                    while (c != null && !c.isClickable()) c = c.getParent();
                    if (c != null && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
                }
            }
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            if (cliquer(n.getChild(i), mots, description)) return true;
        }
        return false;
    }

    @Override
    public void onInterrupt() { }
}
