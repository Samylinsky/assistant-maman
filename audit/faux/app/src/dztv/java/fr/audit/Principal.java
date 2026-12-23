package fr.audit;
import android.app.Activity; import android.content.Intent; import android.os.*; import android.widget.*;
public class Principal extends Activity { static long ouvert = 0;
    @Override protected void onCreate(Bundle b) { super.onCreate(b); ouvert = SystemClock.uptimeMillis(); J.log("DZTV ouverte"); FrameLayout f = new FrameLayout(this); setContentView(f);
        new Handler(Looper.getMainLooper()).postDelayed(() -> { Button x = new Button(this); x.setText("PLAY TV"); x.setOnClickListener(v -> { J.log("DZTV PLAY TV"); startActivity(new Intent(this, Liste.class)); }); f.addView(x, new FrameLayout.LayoutParams(-2, -2, 17)); J.log("DZTV bouton PLAY TV affiche"); }, Reglage.p(this).getInt("play", 0)); }
}
