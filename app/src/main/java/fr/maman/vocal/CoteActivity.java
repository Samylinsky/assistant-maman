package fr.maman.vocal;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Le bouton du côté gardé appuyé, quand Nour est l'assistant du téléphone. Elle n'a pas d'écran : elle passe l'ordre et s'en va. */
public class CoteActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b == null) try { agir(); } catch (Exception e) { Journal.note(this, "bouton du côté : " + e.getClass().getSimpleName()); }
        finish();
    }

    private void agir() {
        AppuiWhatsApp s = AppuiWhatsApp.instance;
        if (s != null) { s.boutonCote(); return; }
        if (Notifs.whatsappMaintenant() == Notifs.SONNE) { AppuiWhatsApp.vibrer(this); Notifs.repondreWhatsApp(this); return; }      // sans l'accessibilité aussi, il décroche
        MainActivity m = MainActivity.ecran;                          // sans l'accessibilité : elle s'ouvre et se ferme quand même
        if (m != null && MainActivity.devant && m.occupeeAvant()) {
            AppuiWhatsApp.vibrer(this);
            m.toutFermer();
            return;
        }
        startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                .putExtra(MainActivity.EXTRA_ECOUTE, true));
    }
}
