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
    /** Un appel arrive ou part : le nom est montré tout de suite, sans attendre la prochaine vérification. */
    @Override public void onNotificationPosted(StatusBarNotification s) {
        if (!BuildConfig.ESSAI || s == null || QuiAppelle.connu()) return;
        boolean wa = appel(s);
        if (wa) waLuA = 0;
        if (wa || s.isOngoing() && QuiAppelle.telephone(s.getPackageName())) AppuiWhatsApp.appelArrive();
    }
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

    // ------------------------------------------------------------------ un appel WhatsApp, d'après sa notification : Android la donne même quand son bandeau est caché sous l'image de Nour
    static final int RIEN = 0, SONNE = 1, EN_COURS = 2;
    private static volatile int waEtat = RIEN;
    private static volatile long waLuA = 0;
    /** L'appel WhatsApp en ce moment. La réponse est gardée un petit instant. */
    static int whatsapp() {
        long t = android.os.SystemClock.uptimeMillis();
        return waLuA != 0 && t - waLuA < 300 ? waEtat : whatsappMaintenant();
    }
    static int whatsappMaintenant() {
        int e = RIEN;
        for (StatusBarNotification s : actives()) e = Math.max(e, whatsapp(s) == SONNE ? 3 : whatsapp(s));      // un appel qui sonne passe avant
        waEtat = e == 3 ? SONNE : e;
        waLuA = android.os.SystemClock.uptimeMillis();
        return waEtat;
    }
    /** Cette notification est celle d'un appel WhatsApp (pas un message). */
    static boolean appel(StatusBarNotification s) { return whatsapp(s) != RIEN; }
    private static int whatsapp(StatusBarNotification s) {
        if (s == null || !s.getPackageName().startsWith("com.whatsapp")) return RIEN;
        Notification x = s.getNotification();
        try {
            if (x.extras != null && x.extras.getParcelable("android.answerIntent") != null) return SONNE;
            if (x.extras != null && x.extras.getParcelable("android.hangUpIntent") != null) return EN_COURS;
        } catch (Exception ignored) { }
        java.util.List<CharSequence> l = new java.util.ArrayList<>();
        if (x.actions != null) for (Notification.Action a : x.actions) if (a != null) l.add(a.title);
        return etat(l);
    }
    /** D'après les mots des boutons. « Répondre » tout seul, c'est un message : il faut aussi « Refuser ». */
    static int etat(java.util.List<CharSequence> boutons) {
        boolean oui = false, non = false, fin = false;
        for (CharSequence b : boutons) {
            if (AppuiWhatsApp.motRepondre(b)) oui = true;
            else if (AppuiWhatsApp.motRefuser(b)) non = true;
            else if (AppuiWhatsApp.motRaccrocher(b)) fin = true;
        }
        return oui && non ? SONNE : fin && !oui ? EN_COURS : RIEN;
    }
    /** Appuie sur « Répondre » dans la notification de l'appel WhatsApp qui sonne. */
    static boolean repondreWhatsApp(android.content.Context c) {
        for (StatusBarNotification s : actives()) {
            if (whatsapp(s) != SONNE) continue;
            Notification x = s.getNotification();
            PendingIntent p = null;
            try { p = x.extras == null ? null : x.extras.getParcelable("android.answerIntent"); } catch (Exception ignored) { }
            if (p == null && x.actions != null) for (Notification.Action a : x.actions) if (p == null && a != null && AppuiWhatsApp.motRepondre(a.title)) p = a.actionIntent;
            if (envoyer(c, p)) return true;
        }
        return false;
    }
    /** Ouvre le grand écran de l'appel WhatsApp qui sonne. */
    static boolean ouvrirWhatsAppQuiSonne(android.content.Context c) {
        for (StatusBarNotification s : actives()) {
            if (whatsapp(s) != SONNE) continue;
            Notification x = s.getNotification();
            if (envoyer(c, x.contentIntent) || envoyer(c, x.fullScreenIntent)) return true;
        }
        return false;
    }
    private static boolean envoyer(android.content.Context c, PendingIntent p) {
        if (p == null) return false;
        try {
            if (android.os.Build.VERSION.SDK_INT >= 34) {
                android.app.ActivityOptions o = android.app.ActivityOptions.makeBasic();
                o.setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                p.send(c, 0, null, null, null, null, o.toBundle());
            } else p.send();
            return true;
        } catch (Exception e) { return false; }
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
