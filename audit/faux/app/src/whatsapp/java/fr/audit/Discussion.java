package fr.audit;
import android.app.*; import android.content.Intent; import android.os.Bundle; import android.widget.*;
/** Une discussion, avec les boutons d'appel en haut. mode : normal, sansbouton, confirmation. */
public class Discussion extends Activity {
    @Override protected void onCreate(Bundle b) { super.onCreate(b); final String m = Reglage.mode(this); J.log("WHATSAPP discussion " + getIntent().getData() + " mode " + m);
        LinearLayout l = new LinearLayout(this); l.setOrientation(1); TextView t = new TextView(this); t.setText("Discussion avec " + getIntent().getData().getLastPathSegment()); l.addView(t);
        if (!m.equals("sansbouton")) for (String n : new String[]{"Appel vidéo", "Appel vocal"}) { ImageButton x = new ImageButton(this); x.setImageResource(android.R.drawable.ic_menu_call); x.setContentDescription(n);
            x.setOnClickListener(v -> { J.log("WHATSAPP bouton " + n);
                if (m.equals("confirmation")) new AlertDialog.Builder(this).setMessage("Passer un appel ?").setPositiveButton("Appeler", (d, w) -> { J.log("WHATSAPP confirmation"); appel(n); }).setNegativeButton("Annuler", null).show(); else appel(n); }); l.addView(x); }
        setContentView(l); android.os.Handler h = new android.os.Handler(getMainLooper()); for (int k = 1; k < 9; k++) { final int n = k; h.postDelayed(() -> t.setText("Discussion · " + (n % 2 == 0 ? "en ligne" : "écrit…")), k * 700); } }   // comme la vraie : l'écran bouge un peu
    private void appel(String n) { startActivity(new Intent(this, Appel.class).putExtra("video", n.contains("vid")).putExtra("qui", getIntent().getData().getLastPathSegment())); }
}
