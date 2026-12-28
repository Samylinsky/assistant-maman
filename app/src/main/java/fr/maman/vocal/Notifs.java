package fr.maman.vocal;

import android.app.Notification;
import android.app.PendingIntent;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/**
 * Service presque vide : il sert à obtenir l'« accès aux notifications »,
 * qui permet de commander le lecteur de Yaqin (sourate suivante / précédente, pause).
 * Appli de test : il sait aussi raccrocher un appel WhatsApp qui n'est plus à l'écran.
 */
public class Notifs extends NotificationListenerService {
    private static volatile Notifs ici = null;

    @Override public void onListenerConnected() { ici = this; }
    @Override public void onListenerDisconnected() { ici = null; }
    @Override public void onDestroy() { ici = null; super.onDestroy(); }

    /** Les notifications affichées en ce moment (accès donné par la famille), ou rien. */
    static StatusBarNotification[] actives() {
        Notifs n = ici;
        try { StatusBarNotification[] l = n == null ? null : n.getActiveNotifications(); return l == null ? new StatusBarNotification[0] : l; } catch (Exception e) { return new StatusBarNotification[0]; }
    }
    static boolean permis(android.content.Context c) {
        String l = android.provider.Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        return l != null && l.contains(c.getPackageName() + "/");
    }

    /** Appuie sur « Raccrocher » dans la notification de l'appel WhatsApp en cours. Rien d'autre n'est lu ni gardé. */
    static boolean raccrocher() {
        Notifs n = ici;
        if (n == null) return false;
        try {
            for (StatusBarNotification s : n.getActiveNotifications()) {
                if (s == null || !s.getPackageName().startsWith("com.whatsapp")) continue;
                Notification x = s.getNotification();
                PendingIntent p = x.extras == null ? null : x.extras.getParcelable("android.hangUpIntent");
                if (p == null && x.actions != null) for (Notification.Action a : x.actions) if (AppuiWhatsApp.motRaccrocher(a.title)) p = a.actionIntent;
                if (p == null) continue;
                p.send();
                android.util.Log.i("VoileNour", "raccroché par la notification de WhatsApp");
                return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    /** Ouvre l'écran d'appel du téléphone, comme si on touchait la notification de l'appel en cours. */
    static boolean ouvrirAppel(android.content.Context c) {
        for (StatusBarNotification s : actives()) {
            if (s == null || !s.isOngoing() || s.getPackageName().startsWith("com.whatsapp")) continue;
            Notification x = s.getNotification();
            String p = s.getPackageName();
            if (x.contentIntent == null || !Notification.CATEGORY_CALL.equals(x.category) && !p.contains("incallui") && !p.contains("dialer")) continue;
            try {
                if (android.os.Build.VERSION.SDK_INT >= 34) {
                    android.app.ActivityOptions o = android.app.ActivityOptions.makeBasic();
                    o.setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                    x.contentIntent.send(c, 0, null, null, null, null, o.toBundle());
                } else x.contentIntent.send();
                return true;
            } catch (Exception ignored) { }
        }
        return false;
    }

    /** Appuie sur un bouton de la notification d'un appel en cours (haut-parleur, muet). Rien d'autre n'est lu ni gardé. */
    static boolean boutonAppel(String[] mots) {
        for (StatusBarNotification s : actives()) {
            if (s == null || !s.isOngoing()) continue;
            Notification x = s.getNotification();
            String p = s.getPackageName();
            if (x.actions == null || !Notification.CATEGORY_CALL.equals(x.category) && !p.contains("incallui") && !p.contains("dialer")) continue;
            for (Notification.Action a : x.actions) {
                if (a == null || a.title == null || a.actionIntent == null) continue;
                String t = MainActivity.norm(a.title.toString());
                for (String m : mots) if (t.contains(m)) try { a.actionIntent.send(); return true; } catch (PendingIntent.CanceledException ignored) { }
            }
        }
        return false;
    }
}
