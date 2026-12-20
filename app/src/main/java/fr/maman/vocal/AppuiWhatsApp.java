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
        Intent i = new Intent(this, EcouteActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        startActivity(i);
    };

    /** Appui long sur volume + = écouter, où que l'on soit. Appui court = monter le son, comme d'habitude. */
    @Override
    protected boolean onKeyEvent(KeyEvent e) {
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

    // --- gestes pour les vidéos ---
    void glisser(boolean versLeHaut) {
        DisplayMetrics m = getResources().getDisplayMetrics();
        float x = m.widthPixels / 2f;
        float haut = m.heightPixels * 0.25f, bas = m.heightPixels * 0.75f;
        Path p = new Path();
        p.moveTo(x, versLeHaut ? bas : haut);
        p.lineTo(x, versLeHaut ? haut : bas);
        geste(p, 250);
    }

    void toucherCentre() {
        DisplayMetrics m = getResources().getDisplayMetrics();
        Path p = new Path();
        p.moveTo(m.widthPixels / 2f, m.heightPixels / 2f);
        geste(p, 60);
    }

    private void geste(Path p, long duree) {
        GestureDescription g = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, duree)).build();
        dispatchGesture(g, null, null);
    }

    void retour() { performGlobalAction(GLOBAL_ACTION_BACK); }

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
            DisplayMetrics m = getResources().getDisplayMetrics();
            Path p = new Path();
            boolean tiktok = !"com.google.android.youtube".equals(jouerPkg);
            p.moveTo(m.widthPixels * (tiktok ? 0.25f : 0.5f), m.heightPixels * (tiktok ? 0.42f : 0.30f));
            geste(p, 60);
            info("vidéo : toucher 1re case");
        }, 5000);
    }

    // --- recherche dans l'appli TikTok : loupe -> texte -> Rechercher -> 1re vidéo ---
    private volatile int tkEtape = 0;          // 0 rien, 1 loupe, 2 texte, 3 bouton Rechercher
    private volatile long tkJusqua = 0;
    private volatile String tkPkg = null, tkTexte = null;

    void rechercheTiktok(String pkg, String texte) {
        tkPkg = pkg;
        tkTexte = texte;
        tkEtape = 1;
        tkJusqua = SystemClock.uptimeMillis() + 20000;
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

    private void validerTiktok() {
        tkEtape = 0;
        final String pkg = tkPkg;
        AccessibilityNodeInfo r = getRootInActiveWindow();
        // 1) Toucher la suggestion qui est exactement le mot cherché (ex. « islam »)
        AccessibilityNodeInfo sugg = r == null ? null : texteExact(r, MainActivity.norm(tkTexte).trim());
        if (sugg != null) {
            toucherNoeud(sugg);
            info("3/3 suggestion touchée");
        } else {
            // 2) Toucher le bouton rouge « Rechercher » à sa vraie place
            AccessibilityNodeInfo bouton = boutonRechercherDroite(r);
            if (bouton != null) { toucherNoeud(bouton); info("3/3 bouton touché"); }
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
            AccessibilityNodeInfo r2 = getRootInActiveWindow();
            if (r2 != null && champTexte(r2) != null && texteExact(r2, MainActivity.norm(tkTexte).trim()) != null) {
                AccessibilityNodeInfo b2 = boutonRechercherDroite(r2);
                if (b2 != null) { toucherNoeud(b2); info("bouton Rechercher (2e essai)"); }
            }
        }, 1500);
        // Puis : onglet « Vidéos » des résultats (sinon TikTok peut mettre des comptes en premier),
        // et toucher la première vidéo
        ui.postDelayed(() -> {
            AccessibilityNodeInfo r3 = getRootInActiveWindow();
            AccessibilityNodeInfo onglet = r3 == null ? null : texteExact(r3, "videos");
            if (onglet != null) {
                toucherNoeud(onglet);
                info("onglet Vidéos");
                ui.postDelayed(() -> {
                    if (!pkg.equals(pkgCourant)) return;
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
        ui.post(() -> android.widget.Toast.makeText(this, "Assistant Maman : " + t, android.widget.Toast.LENGTH_SHORT).show());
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

    static void demander() {
        boutonAppui = false;
        actifJusqua = SystemClock.uptimeMillis() + 12000;
    }

    @Override
    protected void onServiceConnected() {
        enMarche = true;
        instance = this;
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
        if (capteurs != null) capteurs.unregisterListener(this);
        return super.onUnbind(i);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getPackageName() != null && e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            String p = e.getPackageName().toString();
            if (!p.equals("com.android.systemui")) pkgCourant = p;
        }
        if (tkEtape > 0 && SystemClock.uptimeMillis() < tkJusqua
                && e.getPackageName() != null && tkPkg != null && tkPkg.contentEquals(e.getPackageName())) {
            etapeTiktok(getRootInActiveWindow());
            return;
        }
        if (jouerPkg != null && SystemClock.uptimeMillis() < jouerJusqua
                && e.getPackageName() != null && jouerPkg.contentEquals(e.getPackageName())) {
            if (cliquerPremiereVideo(getRootInActiveWindow())) { jouerJusqua = 0; info("vidéo lancée"); }
            return;
        }
        if (SystemClock.uptimeMillis() > actifJusqua) return;
        if (e.getPackageName() == null || !"com.whatsapp".contentEquals(e.getPackageName())) return;
        AccessibilityNodeInfo racine = getRootInActiveWindow();
        if (racine == null) return;
        if (!boutonAppui) {
            if (cliquer(racine, BOUTON_APPEL, true)) {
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
