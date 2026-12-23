package fr.audit;
import android.app.Activity; import android.content.Intent; import android.media.AudioManager; import android.os.Bundle; import android.widget.*;
public class Entrant extends Activity { private boolean pris = false;
    @Override protected void onCreate(Bundle b) { super.onCreate(b); setShowWhenLocked(true); setTurnScreenOn(true); J.log("WHATSAPP SONNE (faux appel entrant)"); ((AudioManager) getSystemService(AUDIO_SERVICE)).setMode(AudioManager.MODE_RINGTONE);
        LinearLayout l = new LinearLayout(this); l.setOrientation(1); l.setGravity(81); TextView t = new TextView(this); t.setText("Appel vocal WhatsApp entrant"); l.addView(t);
        Button r = new Button(this); r.setText("Refuser"); r.setOnClickListener(v -> { J.log("WHATSAPP refuse"); finish(); }); l.addView(r);
        Button o = new Button(this); o.setText("Répondre"); o.setOnClickListener(v -> { J.log("WHATSAPP decroche"); pris = true; startActivity(new Intent(this, Appel.class).putExtra("qui", "entrant")); finish(); }); l.addView(o); setContentView(l); }
    @Override protected void onDestroy() { if (!pris) ((AudioManager) getSystemService(AUDIO_SERVICE)).setMode(AudioManager.MODE_NORMAL); super.onDestroy(); }
}
