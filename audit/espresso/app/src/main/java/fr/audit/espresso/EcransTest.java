package fr.audit.espresso;

import static androidx.test.espresso.Espresso.*;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.*;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.junit.Assert.*;

import android.app.Activity;
import android.content.*;
import android.util.Log;
import android.view.View;
import androidx.test.espresso.accessibility.AccessibilityChecks;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.android.apps.common.testing.accessibility.framework.*;
import com.google.android.apps.common.testing.accessibility.framework.integrations.espresso.AccessibilityValidator;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class EcransTest {
    static void log(String s) { Log.i("AUDIT", s); }
    private Activity a; private boolean essai;
    private final AccessibilityValidator v = AccessibilityChecks.enable().setRunChecksFromRootView(true).setThrowExceptionForErrors(false);

    @Before public void ouvrir() throws Exception {
        essai = InstrumentationRegistry.getInstrumentation().getTargetContext().getPackageName().endsWith("essai");
        a = InstrumentationRegistry.getInstrumentation().startActivitySync(new Intent().setClassName(InstrumentationRegistry.getInstrumentation().getTargetContext(), "fr.maman.vocal.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        Thread.sleep(3500);
    }
    @After public void fermer() throws Exception { if (a != null) InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> a.finish()); Thread.sleep(800); }

    private void commande(String s) throws Exception {
        final Intent i = new Intent().setClassName(a, "fr.maman.vocal.MainActivity").putStringArrayListExtra("commande", new ArrayList<>(Collections.singletonList(s))).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> a.startActivity(i)); Thread.sleep(2500);
    }
    /** Contrôles d'accessibilité de Google (contraste, taille, noms) sur la vue donnée. */
    private void controler(String ecran, View racine) {
        int[] n = {0};
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            for (AccessibilityViewCheckResult r : v.checkAndReturnResults(racine)) {
                String t = String.valueOf(r.getType()); if (!t.equals("ERROR") && !t.equals("WARNING")) continue; n[0]++;
                View w = r.getView(); String q = w == null ? "?" : w.getClass().getSimpleName() + " « " + (w instanceof android.widget.TextView ? ((android.widget.TextView) w).getText() : w.getContentDescription()) + " »";
                log("ATF " + ecran + " | " + t + " | " + r.getSourceCheckClass().getSimpleName() + " | " + q + " | " + r.getMessage(Locale.FRENCH));
            }
        });
        log("ATF " + ecran + " | TOTAL | " + n[0]);
    }
    private void controlerDialogue(String nom) { final View[] w = {null}; onView(isRoot()).inRoot(isDialog()).check((x, e) -> { if (e != null) throw e; w[0] = x; }); controler(nom, w[0]); }

    @Test public void t1_ecranPrincipal() {
        onView(withContentDescription("Touchez l'écran pour parler")).check(matches(isDisplayed()));
        onView(withText("Écran normal")).check(matches(isDisplayed()));
        controler("écran principal", a.getWindow().getDecorView());
    }
    @Test public void t2_actionCliquer() throws Exception {      // ce que TalkBack envoie quand on tape deux fois
        final boolean[] r = new boolean[3];
        onView(withContentDescription("Touchez l'écran pour parler")).check((w, e) -> { r[0] = w.isClickable(); r[1] = w.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK, null); r[2] = w.isImportantForAccessibility(); });
        Thread.sleep(2500); log("CLIC cliquable=" + r[0] + " action_acceptee=" + r[1] + " visible_talkback=" + r[2]);
    }
    @Test public void t3_menuFils() throws Exception {
        commande("administrateur"); controlerDialogue("menu chaînes");
        if (!essai) return;
        for (String x : new String[]{"Heures de prière", "Qui est Hajja ?", "Ce que Sofia a retenu", "Comment Sofia parle (corrections)", "Rappels (médicaments, rendez-vous)", "Ajouter une chaîne", "À propos"}) {
            try {
                onView(withText("Sofia et rappels")).inRoot(isDialog()).perform(click()); Thread.sleep(700); if (x.startsWith("Heures")) controlerDialogue("menu Sofia");
                onData(org.hamcrest.Matchers.is(x)).inRoot(isDialog()).perform(click()); Thread.sleep(900); controlerDialogue(x); log("MENU " + x + " ok"); androidx.test.espresso.Espresso.pressBack(); Thread.sleep(500);
            } catch (Throwable e) { log("MENU " + x + " ECHEC " + e.getClass().getSimpleName() + " " + String.valueOf(e.getMessage()).split("\n")[0]); }
            commande("administrateur");
        }
    }
    @Test public void t4_mortParRecreation() throws Exception {    // Android peut détruire puis recréer l'écran
        for (int i = 0; i < 6; i++) { InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> a.recreate()); Thread.sleep(1500); }
        log("RECREATION 6 fois ok");
    }
}
