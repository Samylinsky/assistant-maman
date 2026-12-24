package fr.audit;
import android.app.*; import android.content.Intent; import android.media.*; import android.os.*;
/** Comme le vrai WhatsApp : pendant l'appel, un service visible joue le son, avec une notification et son bouton « Raccrocher ». */
public class EnCours extends Service { private AudioTrack son;
    @Override public IBinder onBind(Intent i) { return null; }
    @Override public int onStartCommand(Intent i, int f, int id) { NotificationManager n = getSystemService(NotificationManager.class); n.createNotificationChannel(new NotificationChannel("appel", "Appels", NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent p = PendingIntent.getBroadcast(this, 1, new Intent(this, Reglage.class).setAction("fr.audit.WA").putExtra("mode", "notification"), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = new Notification.Builder(this, "appel").setSmallIcon(android.R.drawable.sym_call_outgoing).setContentTitle("Samia").setContentText("Appel vocal en cours").setOngoing(true).setCategory(Notification.CATEGORY_CALL);
        if (Build.VERSION.SDK_INT >= 33) { Bundle e = new Bundle(); e.putParcelable("android.hangUpIntent", p); b.addExtras(e); }      // les nouveaux WhatsApp : le modèle « appel » d'Android
        else b.addAction(new Notification.Action.Builder(null, "Raccrocher", p).build());
        startForeground(1, b.build());
        if (son == null) try { short[] s = new short[16000]; for (int k = 0; k < s.length; k++) s[k] = (short) (120 * Math.sin(k * 0.1));
            son = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()).setAudioFormat(new AudioFormat.Builder().setSampleRate(16000).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setBufferSizeInBytes(s.length * 2).setTransferMode(AudioTrack.MODE_STATIC).build();
            son.write(s, 0, s.length); son.setLoopPoints(0, s.length, -1); son.play(); } catch (Exception e) { J.log("WHATSAPP voix impossible " + e); }
        return START_NOT_STICKY; }
    @Override public void onDestroy() { if (son != null) try { son.release(); } catch (Exception e) { } super.onDestroy(); }
}
