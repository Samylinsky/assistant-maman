package fr.audit;
import android.app.*; import android.content.Intent; import android.media.*; import android.os.*; import android.widget.*;
/** Faux appel : comme le vrai WhatsApp, il joue le son de l'appel et garde une notification avec « Raccrocher ». */
public class Appel extends Activity { static Appel a; private final Handler h = new Handler(Looper.getMainLooper()); private AudioTrack son;
    @Override protected void onCreate(Bundle b) { super.onCreate(b); a = this; J.log("WHATSAPP APPEL (faux) vers " + getIntent().getStringExtra("qui") + " video=" + getIntent().getBooleanExtra("video", false));
        LinearLayout l = new LinearLayout(this); l.setOrientation(1); l.setGravity(81); TextView t = new TextView(this); t.setText("Appel en cours…"); l.addView(t);
        ImageButton x = new ImageButton(this); x.setImageResource(android.R.drawable.ic_menu_close_clear_cancel); x.setContentDescription("Raccrocher"); x.setOnClickListener(v -> { J.log("WHATSAPP bouton Raccrocher"); finish(); }); l.addView(x); setContentView(l);
        h.postDelayed(() -> { ((AudioManager) getSystemService(AUDIO_SERVICE)).setMode(AudioManager.MODE_IN_COMMUNICATION); J.log("WHATSAPP connecte"); voix(); notif(); }, 1500); }
    private void voix() { try { short[] s = new short[16000]; for (int i = 0; i < s.length; i++) s[i] = (short) (120 * Math.sin(i * 0.1));
        son = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()).setAudioFormat(new AudioFormat.Builder().setSampleRate(16000).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setBufferSizeInBytes(s.length * 2).setTransferMode(AudioTrack.MODE_STATIC).build();
        son.write(s, 0, s.length); son.setLoopPoints(0, s.length, -1); son.play(); } catch (Exception e) { J.log("WHATSAPP voix impossible " + e); } }
    private void notif() { NotificationManager n = getSystemService(NotificationManager.class); n.createNotificationChannel(new NotificationChannel("appel", "Appels", NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent p = PendingIntent.getBroadcast(this, 1, new Intent(this, Reglage.class).setAction("fr.audit.WA").putExtra("mode", "notification"), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = new Notification.Builder(this, "appel").setSmallIcon(android.R.drawable.sym_call_outgoing).setContentTitle("Samia").setContentText("Appel vocal en cours").setOngoing(true).setCategory(Notification.CATEGORY_CALL);
        if (Build.VERSION.SDK_INT >= 33) { Bundle e = new Bundle(); e.putParcelable("android.hangUpIntent", p); b.addExtras(e); }      // les nouveaux WhatsApp : le modèle « appel » d'Android
        else b.addAction(new Notification.Action.Builder(null, "Raccrocher", p).build());
        n.notify(1, b.build()); }
    @Override public void onBackPressed() { }
    @Override protected void onDestroy() { h.removeCallbacksAndMessages(null); if (son != null) try { son.release(); } catch (Exception e) { } getSystemService(NotificationManager.class).cancel(1); ((AudioManager) getSystemService(AUDIO_SERVICE)).setMode(AudioManager.MODE_NORMAL); if (a == this) a = null; J.log("WHATSAPP appel termine"); super.onDestroy(); }
}
