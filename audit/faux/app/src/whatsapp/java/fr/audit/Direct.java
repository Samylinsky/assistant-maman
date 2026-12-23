package fr.audit;
import android.app.Activity; import android.content.Intent; import android.os.Bundle;
public class Direct extends Activity { @Override protected void onCreate(Bundle b) { super.onCreate(b); J.log("WHATSAPP demande directe " + getIntent().getType() + " " + getIntent().getData()); startActivity(new Intent(this, Appel.class).putExtra("video", String.valueOf(getIntent().getType()).contains("video")).putExtra("qui", "direct")); finish(); } }
