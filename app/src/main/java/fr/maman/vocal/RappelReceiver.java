package fr.maman.vocal;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Appli de test : reçoit l'heure du rappel, et reprogramme tout après un redémarrage. */
public class RappelReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (i == null || i.getAction() == null) return;
        if (!Rappels.ACTION.equals(i.getAction())) { Rappels.programmerTout(c); return; }
        try {
            Rappels.R r = Rappels.R.de(new org.json.JSONObject(i.getStringExtra("rappel")));
            if (!i.getBooleanExtra("redite", false)) {
                if (r.priere > 0) Prieres.programmer(c);             // la prière suivante
                else if (r.date.isEmpty()) Rappels.programmer(c, r);      // demain à la même heure
                else Rappels.supprimer(c, r.id);                    // une seule fois
            }
        } catch (Exception ignored) { }
        c.startForegroundService(new Intent(c, RappelService.class)
                .putExtra("rappel", i.getStringExtra("rappel")).putExtra("essai", i.getIntExtra("essai", 1)));
    }
}
