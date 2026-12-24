package fr.audit;
import android.content.*;
/** demarre : ms avant que la vidéo ait du son ; bloque : ms pendant lesquelles TikTok est figé en s'ouvrant (gros démarrage). */
public class Reglage extends BroadcastReceiver {
    static android.content.SharedPreferences p(Context c) { return c.getSharedPreferences("r", 0); }
    @Override public void onReceive(Context c, Intent i) { p(c).edit().putInt("demarre", i.getIntExtra("demarre", 0)).putInt("bloque", i.getIntExtra("bloque", 0)).commit(); J.log("TIKTOK reglage " + p(c).getAll()); }
}
