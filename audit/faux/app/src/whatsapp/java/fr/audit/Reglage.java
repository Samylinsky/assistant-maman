package fr.audit;
import android.content.*;
public class Reglage extends BroadcastReceiver {
    static String mode(Context c) { return c.getSharedPreferences("r", 0).getString("mode", "normal"); }
    @Override public void onReceive(Context c, Intent i) { String m = i.getStringExtra("mode"); if ("notification".equals(m)) { J.log("WHATSAPP raccroche par la notification"); if (Appel.a != null) Appel.a.finish(); return; } c.getSharedPreferences("r", 0).edit().putString("mode", m).commit(); J.log("WHATSAPP mode " + m); if ("raccroche".equals(m) && Appel.a != null) Appel.a.finish(); }
}
