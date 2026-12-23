package fr.audit;
import android.app.Activity; import android.os.*; import android.widget.*;
public class Lecteur extends Activity { private Son s; private final Handler h = new Handler(Looper.getMainLooper());
    @Override protected void onCreate(Bundle b) { super.onCreate(b); s = new Son(this, "DZTV"); setContentView(new TextView(this)); J.log("DZTV lecteur " + getIntent().getStringExtra("n")); h.postDelayed(() -> { J.log("DZTV image et son partis " + getIntent().getStringExtra("n")); s.jouer(); }, Reglage.p(this).getInt("silence", 1500)); }
    @Override protected void onDestroy() { h.removeCallbacksAndMessages(null); s.fin(); J.log("DZTV lecteur ferme"); super.onDestroy(); }
}
