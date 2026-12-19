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
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;

/**
 * Service d'accessibilité : quand l'appli a ouvert une discussion WhatsApp pour appeler,
 * il appuie tout seul sur le bouton « Appel vocal », puis sur « Appeler » si WhatsApp demande confirmation.
 * Il ne fait rien d'autre et seulement pendant quelques secondes après une demande.
 */
public class AppuiWhatsApp extends AccessibilityService {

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
    }

    @Override
    public boolean onUnbind(android.content.Intent i) {
        enMarche = false;
        instance = null;
        return super.onUnbind(i);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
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
