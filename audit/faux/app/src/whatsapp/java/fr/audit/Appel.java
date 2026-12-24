package fr.audit;
import android.app.*; import android.content.Intent; import android.media.*; import android.os.*; import android.widget.*;
/** Faux appel ; EnCours joue le son de l'appel et garde la notification avec « Raccrocher ». */
public class Appel extends Activity { static Appel a; private final Handler h = new Handler(Looper.getMainLooper());
    @Override protected void onCreate(Bundle b) { super.onCreate(b); a = this; J.log("WHATSAPP APPEL (faux) vers " + getIntent().getStringExtra("qui") + " video=" + getIntent().getBooleanExtra("video", false));
        LinearLayout l = new LinearLayout(this); l.setOrientation(1); l.setGravity(81); TextView t = new TextView(this); t.setText("Appel en cours…"); l.addView(t);
        ImageButton x = new ImageButton(this); x.setImageResource(android.R.drawable.ic_menu_close_clear_cancel); x.setContentDescription("Raccrocher"); x.setOnClickListener(v -> { J.log("WHATSAPP bouton Raccrocher"); finish(); }); l.addView(x); setContentView(l);
        h.postDelayed(() -> { ((AudioManager) getSystemService(AUDIO_SERVICE)).setMode(AudioManager.MODE_IN_COMMUNICATION); J.log("WHATSAPP connecte"); startForegroundService(new Intent(this, EnCours.class)); }, 1500); }
    @Override public void onBackPressed() { }
    @Override protected void onDestroy() { h.removeCallbacksAndMessages(null); stopService(new Intent(this, EnCours.class)); ((AudioManager) getSystemService(AUDIO_SERVICE)).setMode(AudioManager.MODE_NORMAL); if (a == this) a = null; J.log("WHATSAPP appel termine"); super.onDestroy(); }
}
