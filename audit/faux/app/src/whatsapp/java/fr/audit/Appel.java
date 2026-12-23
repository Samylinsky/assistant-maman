package fr.audit;
import android.app.Activity; import android.media.AudioManager; import android.os.*; import android.widget.*;
public class Appel extends Activity { static Appel a; private final Handler h = new Handler(Looper.getMainLooper());
    @Override protected void onCreate(Bundle b) { super.onCreate(b); a = this; J.log("WHATSAPP APPEL (faux) vers " + getIntent().getStringExtra("qui") + " video=" + getIntent().getBooleanExtra("video", false));
        LinearLayout l = new LinearLayout(this); l.setOrientation(1); l.setGravity(81); TextView t = new TextView(this); t.setText("Appel en cours…"); l.addView(t);
        ImageButton x = new ImageButton(this); x.setImageResource(android.R.drawable.ic_menu_close_clear_cancel); x.setContentDescription("Raccrocher"); x.setOnClickListener(v -> { J.log("WHATSAPP bouton Raccrocher"); finish(); }); l.addView(x); setContentView(l);
        h.postDelayed(() -> { ((AudioManager) getSystemService(AUDIO_SERVICE)).setMode(AudioManager.MODE_IN_COMMUNICATION); J.log("WHATSAPP connecte"); }, 1500); }
    @Override public void onBackPressed() { }
    @Override protected void onDestroy() { h.removeCallbacksAndMessages(null); ((AudioManager) getSystemService(AUDIO_SERVICE)).setMode(AudioManager.MODE_NORMAL); if (a == this) a = null; J.log("WHATSAPP appel termine"); super.onDestroy(); }
}
