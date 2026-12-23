package fr.audit;
import android.app.Activity; import android.os.Bundle; import android.widget.TextView;
public class Accueil extends Activity { @Override protected void onCreate(Bundle b) { super.onCreate(b); TextView t = new TextView(this); t.setText("WhatsApp : liste des discussions"); setContentView(t); J.log("WHATSAPP accueil"); } }
