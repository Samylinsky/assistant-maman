package fr.maman.vocal;

import android.accessibilityservice.AccessibilityService;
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
    }

    @Override
    public boolean onUnbind(android.content.Intent i) {
        enMarche = false;
        return super.onUnbind(i);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (SystemClock.uptimeMillis() > actifJusqua) return;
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
