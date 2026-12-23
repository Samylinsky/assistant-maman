package fr.audit;
import android.app.Activity; import android.os.Bundle; import android.widget.*;
/** Un écran ordinaire (réglage, formulaire) avec un bouton « Terminer ». */
public class Terminer extends Activity {
    @Override protected void onCreate(Bundle b) { super.onCreate(b); LinearLayout l = new LinearLayout(this); l.setOrientation(1); l.setGravity(17);
        TextView t = new TextView(this); t.setText("Écran ordinaire d'une autre appli"); l.addView(t);
        Button x = new Button(this); x.setText("Terminer"); x.setOnClickListener(v -> { J.log("BANC bouton Terminer clique"); t.setText("Terminé !"); }); l.addView(x); setContentView(l); }
}
