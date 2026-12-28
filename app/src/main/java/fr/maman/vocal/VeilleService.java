package fr.maman.vocal;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/** Android ne laisse le micro à Nour, écran éteint ou derrière une autre application, que si cette petite ligne reste affichée. */
public class VeilleService extends Service {
    private static volatile boolean la = false;

    static void demarrer(Context c) {
        if (la) return;
        try { c.startForegroundService(new Intent(c, VeilleService.class)); } catch (Exception ignored) { }
    }
    static void arreter(Context c) { try { c.stopService(new Intent(c, VeilleService.class)); } catch (Exception ignored) { } }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel("veille", "Nour attend son nom", NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, "veille").setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("Dites « Nour »")
                .setContentText("Rien n'est enregistré avant ce mot.")
                .setContentIntent(PendingIntent.getActivity(this, 2, new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT), PendingIntent.FLAG_IMMUTABLE))
                .setOngoing(true).build();
        try {
            if (Build.VERSION.SDK_INT >= 30) startForeground(9, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE); else startForeground(9, n);
            la = true;
        } catch (Exception e) { stopSelf(); }                    // Nour n'est pas devant : on réessaiera la prochaine fois
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() { la = false; super.onDestroy(); }
    @Override public IBinder onBind(Intent intent) { return null; }
}
