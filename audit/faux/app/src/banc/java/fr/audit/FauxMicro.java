package fr.audit;
import android.content.Intent; import android.os.*; import android.speech.*; import java.util.*;
/** Remplace la reconnaissance vocale : rend la phrase (ou l'erreur) choisie par le test. */
public class FauxMicro extends RecognitionService {
    static final ArrayDeque<Intent> file = new ArrayDeque<>();
    private final Handler h = new Handler(Looper.getMainLooper()); private Runnable r;
    @Override protected void onStartListening(Intent i, Callback c) {
        J.log("MICRO ecoute " + i.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE));
        Intent x = file.poll();
        final int delai = x == null ? 3000 : x.getIntExtra("delai", 800), err = x == null ? SpeechRecognizer.ERROR_NO_MATCH : x.getIntExtra("erreur", 0);
        final String t = x == null ? null : x.getStringExtra("texte");
        try { c.readyForSpeech(new Bundle()); } catch (RemoteException e) { }
        if (x != null && x.getBooleanExtra("muet", false)) { J.log("MICRO ne repond jamais"); return; }
        r = () -> { try {
            if (err != 0 || t == null) { J.log("MICRO erreur " + err); c.error(err); return; }
            Bundle b = new Bundle(); ArrayList<String> l = new ArrayList<>(Arrays.asList(t.split("\\|"))); b.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, l);
            J.log("MICRO rend " + l); c.beginningOfSpeech(); c.endOfSpeech(); c.results(b);
        } catch (RemoteException e) { J.log("MICRO " + e); } };
        h.postDelayed(r, delai);
    }
    @Override protected void onCancel(Callback c) { J.log("MICRO annule"); if (r != null) h.removeCallbacks(r); }
    @Override protected void onStopListening(Callback c) { J.log("MICRO arrete"); }
}
