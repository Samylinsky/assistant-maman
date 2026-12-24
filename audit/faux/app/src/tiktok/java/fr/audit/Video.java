package fr.audit;
import android.app.Activity; import android.os.Bundle; import android.view.*; import android.widget.*;
/** Fait défiler de fausses vidéos ; note chaque geste ; loupe → texte → Rechercher → onglet Vidéos. */
public class Video extends Activity {
    private Son son; private int n = 1; private float y0, x0; private TextView t; private FrameLayout f;
    @Override protected void onCreate(Bundle b) { super.onCreate(b); son = new Son(this, "TIKTOK"); J.log("TIKTOK ouvert"); try { Thread.sleep(Reglage.p(this).getInt("bloque", 0)); } catch (InterruptedException e) { } fil(); }
    private final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper()); private final Runnable demarre = () -> son.jouer();
    private void fil() { f = new FrameLayout(this); t = new TextView(this); t.setTextSize(30); t.setGravity(17); t.setText("Vidéo " + n); f.addView(t, new FrameLayout.LayoutParams(-1, -1));
        ImageView l = new ImageView(this); l.setImageResource(android.R.drawable.ic_menu_search); l.setContentDescription("Rechercher"); l.setClickable(true); l.setOnClickListener(v -> { J.log("TIKTOK loupe"); saisie(); });
        f.addView(l, new FrameLayout.LayoutParams(150, 150, Gravity.TOP | Gravity.END)); setContentView(f); }
    private void saisie() { LinearLayout h = new LinearLayout(this); EditText e = new EditText(this); h.addView(e, new LinearLayout.LayoutParams(0, -2, 1)); TextView r = new TextView(this); r.setText("Rechercher"); r.setPadding(30, 40, 30, 40); r.setClickable(true);
        r.setOnClickListener(v -> { J.log("TIKTOK cherche « " + e.getText() + " »"); LinearLayout q = new LinearLayout(this); q.setOrientation(1); TextView o = new TextView(this); o.setText("Vidéos"); o.setPadding(40, 60, 40, 60); o.setClickable(true); o.setOnClickListener(w -> J.log("TIKTOK onglet Videos")); q.addView(o); TextView p = new TextView(this); p.setText("Résultat 1"); p.setMinHeight(900); p.setMinWidth(500); p.setClickable(true); p.setOnClickListener(w -> { J.log("TIKTOK premiere video choisie"); fil(); }); q.addView(p); setContentView(q); }); h.addView(r); setContentView(h); }
    @Override public boolean dispatchTouchEvent(MotionEvent e) { if (e.getAction() == 0) { y0 = e.getY(); x0 = e.getX(); } else if (e.getAction() == 3) J.log("TIKTOK geste annule"); else if (e.getAction() == 1) { float d = e.getY() - y0; if (Math.abs(d) > 300) { n += d < 0 ? 1 : -1; if (t != null) t.setText("Vidéo " + n); J.log("TIKTOK glisse " + (d < 0 ? "suivante" : "precedente") + " -> video " + n); return true; }
            J.log("TIKTOK toucher en " + (int) x0 + "," + (int) y0); if (y0 > 700 && y0 < 1700) { J.log("TIKTOK toucher centre"); if (son.joue) son.pause("toucher"); else son.jouer(); } } return super.dispatchTouchEvent(e); }
    @Override protected void onResume() { super.onResume(); J.log("TIKTOK devant"); int d = Reglage.p(this).getInt("demarre", 0); if (d == 0) son.jouer(); else h.postDelayed(demarre, d); }
    @Override protected void onPause() { super.onPause(); J.log("TIKTOK plus devant"); h.removeCallbacks(demarre); son.pause("quitté"); }
    @Override protected void onDestroy() { son.fin(); super.onDestroy(); }
}
