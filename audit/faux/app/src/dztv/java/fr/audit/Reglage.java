package fr.audit;
import android.content.*;
/** attente : ms avant que les chaînes répondent ; play : ms avant que PLAY TV s'affiche ; pub : fenêtre « Récompense » ; silence : ms avant le son. */
public class Reglage extends BroadcastReceiver {
    static android.content.SharedPreferences p(Context c) { return c.getSharedPreferences("r", 0); }
    @Override public void onReceive(Context c, Intent i) { p(c).edit().putInt("attente", i.getIntExtra("attente", 0)).putInt("play", i.getIntExtra("play", 0)).putBoolean("pub", i.getBooleanExtra("pub", false)).putInt("silence", i.getIntExtra("silence", 1500)).commit(); J.log("DZTV reglage " + p(c).getAll()); }
}
