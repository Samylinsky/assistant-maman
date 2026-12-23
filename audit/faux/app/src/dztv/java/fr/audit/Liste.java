package fr.audit;
import android.app.*; import android.content.Intent; import android.os.*; import android.widget.*;
public class Liste extends Activity { static final String[] C = {"Dawla1", "Dawla2", "Dawla3", "Dawla4", "Dawla5", "Dawla6", "ALG24", "Hanar", "alfadjrtv", "berberetv", "echorouknews", "echorouktv", "elbahiatv", "elbiladtv", "elhayat", "elheddaftv", "samiratv", "alwatania"};
    @Override protected void onCreate(Bundle b) { super.onCreate(b); ScrollView s = new ScrollView(this); LinearLayout l = new LinearLayout(this); l.setOrientation(1); s.addView(l); setContentView(s); J.log("DZTV liste");
        for (String n : C) { Button x = new Button(this); x.setAllCaps(false); x.setText(n); x.setMinHeight(220); x.setOnClickListener(v -> { long a = SystemClock.uptimeMillis() - Principal.ouvert; int w = Reglage.p(this).getInt("attente", 0);
            if (Reglage.p(this).getBoolean("pub", false)) { J.log("DZTV demande une pub"); new AlertDialog.Builder(this).setTitle("Récompense").setMessage("Regarder une publicité ?").setPositiveButton("OUI", (d, k) -> J.log("DZTV pub OUI")).setNegativeButton("NON", (d, k) -> J.log("DZTV pub NON")).show(); return; }
            if (a < w) { J.log("DZTV " + n + " : pas encore (" + a + " ms)"); return; } J.log("DZTV chaine " + n + " (" + a + " ms)"); startActivity(new Intent(this, Lecteur.class).putExtra("n", n)); }); l.addView(x); } }
}
