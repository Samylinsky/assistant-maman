package fr.audit;
import android.app.*; import android.content.Intent; import android.os.Bundle; import android.widget.*;
/** Une discussion, avec les boutons d'appel en haut. mode : normal, sansbouton, confirmation, muet. */
public class Discussion extends Activity {
    @Override protected void onCreate(Bundle b) { super.onCreate(b); final String m = Reglage.mode(this); J.log("WHATSAPP discussion " + getIntent().getData() + " mode " + m);
        LinearLayout l = new LinearLayout(this); l.setOrientation(1); TextView t = new TextView(this); t.setText("Discussion avec " + getIntent().getData().getLastPathSegment()); l.addView(t);
        final boolean muet = m.equals("muet");              // les boutons arrivent tard, et Android ne prévient pas les services d'accessibilité
        final java.util.List<android.view.View> tard = new java.util.ArrayList<>();
        if (!m.equals("sansbouton")) for (String n : new String[]{"Appel vidéo", "Appel vocal"}) { ImageButton x = new ImageButton(this); x.setImageResource(android.R.drawable.ic_menu_call); x.setContentDescription(n);
            x.setOnClickListener(v -> { J.log("WHATSAPP bouton " + n);
                if (m.equals("confirmation")) new AlertDialog.Builder(this).setMessage("Passer un appel ?").setPositiveButton("Appeler", (d, w) -> { J.log("WHATSAPP confirmation"); appel(n); }).setNegativeButton("Annuler", null).show(); else appel(n); }); if (muet) tard.add(x); else l.addView(x); }
        FrameLayout dehors = new FrameLayout(this) { @Override public boolean requestSendAccessibilityEvent(android.view.View c, android.view.accessibility.AccessibilityEvent e) { return !muet && super.requestSendAccessibilityEvent(c, e); } }; dehors.addView(l);
        if (muet) new android.os.Handler(getMainLooper()).postDelayed(() -> { for (android.view.View x : tard) l.addView(x); }, 2500);
        setContentView(dehors); android.os.Handler h = new android.os.Handler(getMainLooper()); for (int k = 1; k < 9; k++) { final int n = k; h.postDelayed(() -> t.setText("Discussion · " + (n % 2 == 0 ? "en ligne" : "écrit…")), k * 700); } }   // comme la vraie : l'écran bouge un peu
    private void appel(String n) { startActivity(new Intent(this, Appel.class).putExtra("video", n.contains("vid")).putExtra("qui", getIntent().getData().getLastPathSegment())); }
}
