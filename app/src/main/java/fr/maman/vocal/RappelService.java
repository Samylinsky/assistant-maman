package fr.maman.vocal;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;

import java.util.Locale;

/**
 * Appli de test : dit le rappel.
 *  - Sofia est en train de parler avec Hajja : c'est elle qui le dit. Si Hajja ne répond pas en 1 minute, ça sonne.
 *  - Sinon : l'écran s'allume, ça sonne, ça vibre, et la voix du téléphone le dit (marche sans internet).
 *  - Pas de réponse : encore 10 minutes après, 3 fois en tout.
 */
public class RappelService extends Service {

    private static final String OK = "fr.maman.vocal.RAPPEL_OK";
    private static RappelService instance;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private Rappels.R r;
    private int essai = 1, tours = 0;
    private boolean sonne = false, ttsPret = false;
    private TextToSpeech tts;
    private ToneGenerator bip;
    private AudioFocusRequest focus;
    private PowerManager.WakeLock veille;

    /** Un rappel est en train de sonner ? */
    static boolean actif() { return instance != null && instance.sonne; }
    static String texte() { return instance == null || instance.r == null ? "" : instance.r.quoi; }
    /** Hajja a touché l'écran : elle a entendu. */
    static void entendu() { if (instance != null) instance.finir(true); }

    @Override public int onStartCommand(Intent i, int flags, int startId) {
        instance = this;
        if (i != null && OK.equals(i.getAction())) { if (r != null) finir(true); else stopSelf(); return START_NOT_STICKY; }
        Rappels.R nouveau = null;
        try { nouveau = Rappels.R.de(new org.json.JSONObject(i.getStringExtra("rappel"))); } catch (Exception ignored) { }
        if (nouveau != null && r != null && r.id != nouveau.id) {       // deux rappels à la même heure : l'autre juste après
            Rappels.redire(this, nouveau, i.getIntExtra("essai", 1), 2);
            return START_NOT_STICKY;
        }
        if (nouveau == null) nouveau = r == null ? new Rappels.R() : r;
        r = nouveau;
        essai = i == null ? 1 : i.getIntExtra("essai", 1);
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(9, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(9, notification());
        } catch (Exception ignored) { }
        if (r.quoi.isEmpty() || (r.priere > 0 && !Prieres.preparer(r, System.currentTimeMillis()))) { finir(true); return START_NOT_STICKY; }
        if (veille == null) {
            veille = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "maman:rappel");
            veille.acquire(4 * 60_000L);
        }
        ui.removeCallbacksAndMessages(null);

        final long debut = SystemClock.uptimeMillis();
        final MainActivity a = MainActivity.ecran;
        if (a != null && a.rappelParSofia(r.priere > 0 ? r.quoi : "c'est l'heure : " + r.quoi)) {
            ui.postDelayed(() -> { if (!a.sofiaAParleDepuis(debut)) sonner(); }, 10_000);
            ui.postDelayed(() -> { if (!sonne) { if (a.hajjaAParleDepuis(debut + 3000)) finir(true); else sonner(); } }, 60_000);
            return START_NOT_STICKY;
        }
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        AppuiWhatsApp sv = AppuiWhatsApp.instance;
        if (am.getMode() == AudioManager.MODE_IN_CALL || am.getMode() == AudioManager.MODE_IN_COMMUNICATION || (sv != null && sv.enAppel())) {
            AppuiWhatsApp.vibrer(this);                                 // au téléphone : on ne coupe pas, on redit après
            Rappels.redire(this, r, essai, 3);
            finir(false);
            return START_NOT_STICKY;
        }
        sonner();
        return START_NOT_STICKY;
    }

    private Notification notification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel("rappels", "Rappels (médicaments, rendez-vous)", NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(null, null);                                        // le son est fait ici
        nm.createNotificationChannel(ch);
        PendingIntent ecran = PendingIntent.getActivity(this, 2, ouvrir(), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent ok = PendingIntent.getService(this, 2, new Intent(this, RappelService.class).setAction(OK), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "rappels")
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Rappel")
                .setContentText(r.quoi)
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(ecran)
                .setFullScreenIntent(ecran, true)
                .addAction(new Notification.Action.Builder(null, "C'est bon", ok).build())
                .build();
    }

    private Intent ouvrir() {
        return new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
    }

    private void sonner() {
        if (sonne) return;
        sonne = true;
        tours = 0;
        if (MainActivity.ecran != null) MainActivity.ecran.rappelSonne(r.quoi);
        try { startActivity(ouvrir()); } catch (Exception ignored) { }
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        AudioAttributes son = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
        try {
            int max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM);
            if (am.getStreamVolume(AudioManager.STREAM_ALARM) < max * 3 / 4) am.setStreamVolume(AudioManager.STREAM_ALARM, max * 3 / 4, 0);
        } catch (Exception ignored) { }
        try {                                                           // TikTok, télé, Coran : pause pendant le rappel
            focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(son).build();
            am.requestAudioFocus(focus);
        } catch (Exception ignored) { }
        try { bip = new ToneGenerator(AudioManager.STREAM_ALARM, 90); } catch (Exception ignored) { }
        tts = new TextToSpeech(this, s -> {
            if (s != TextToSpeech.SUCCESS || tts == null) return;
            tts.setAudioAttributes(son);
            tts.setSpeechRate(0.9f);
            ttsPret = true;
        });
        tour.run();
    }

    /** Un tour : bips + vibration, puis la phrase. 6 tours, environ 1 minute 20. */
    private final Runnable tour = new Runnable() {
        @Override public void run() {
            if (!sonne) return;
            if (tours++ >= (r.priere > 0 ? 3 : 6)) {                     // prière : dit 3 fois, sans insister
                if (r.priere == 0 && essai < Rappels.SONNERIES_MAX) Rappels.redire(RappelService.this, r, essai + 1, Rappels.REPETER_MIN);
                finir(false);
                return;
            }
            AppuiWhatsApp.vibrer(RappelService.this);
            try { if (bip != null) bip.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 1200); } catch (Exception ignored) { }
            ui.postDelayed(RappelService.this::direPhrase, 1600);
            ui.postDelayed(this, 13_000);
        }
    };

    private void direPhrase() {
        if (!sonne || !ttsPret || tts == null) return;
        try {
            tts.setLanguage(Locale.FRANCE);
            tts.speak(r.priere > 0 ? "Al-Hajja, " + r.quoi + "." : "Hajja, c'est l'heure : " + r.quoi + ".", TextToSpeech.QUEUE_FLUSH, null, "fr");
            if (!r.quoiAr.isEmpty() && tts.setLanguage(new Locale("ar")) >= TextToSpeech.LANG_AVAILABLE)
                tts.speak("يا الحاجة، " + r.quoiAr, TextToSpeech.QUEUE_ADD, null, "ar");
        } catch (Exception ignored) { }
    }

    private void finir(boolean entendu) {
        ui.removeCallbacksAndMessages(null);
        if (entendu && r != null) Rappels.annulerRedite(this, r);
        boolean garderTrace = sonne && !entendu;                        // personne n'a répondu : la notification reste pour la famille
        sonne = false;
        r = null;
        try { if (tts != null) { tts.stop(); tts.shutdown(); } } catch (Exception ignored) { }
        tts = null; ttsPret = false;
        try { if (bip != null) bip.release(); } catch (Exception ignored) { }
        bip = null;
        try { if (focus != null) ((AudioManager) getSystemService(AUDIO_SERVICE)).abandonAudioFocusRequest(focus); } catch (Exception ignored) { }
        focus = null;
        try { if (veille != null && veille.isHeld()) veille.release(); } catch (Exception ignored) { }
        veille = null;
        stopForeground(garderTrace ? STOP_FOREGROUND_DETACH : STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override public void onDestroy() { if (instance == this) instance = null; super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
