package fr.maman.vocal;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Écoute « par-dessus » l'appli ouverte (TikTok, YouTube…), après un appui long sur volume +.
 * Écran transparent : on ne quitte pas l'appli en cours.
 *  - « Suivant », « Précédent », « Pause », « Retour » : gestes sur l'appli en cours
 *  - tout le reste (« TikTok chats », « WhatsApp Sabrina »…) : envoyé à l'écran principal
 */
public class EcouteActivity extends Activity {

    private TextToSpeech tts;
    private SpeechRecognizer rec;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean fini = false;
    private String dernierPartiel = null;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        tts = new TextToSpeech(this, st -> {
            if (st == TextToSpeech.SUCCESS) {
                tts.setLanguage(Locale.FRANCE);
                tts.speak("Oui ?", TextToSpeech.QUEUE_FLUSH, null, "oui");
            } else {
                ui.post(this::ecouter);
            }
        });
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { }
            @Override public void onDone(String id) { if ("oui".equals(id)) ui.post(EcouteActivity.this::ecouter); }
            @Override public void onError(String id) { if ("oui".equals(id)) ui.post(EcouteActivity.this::ecouter); }
        });
    }

    private void ecouter() {
        if (fini) return;
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { terminer(); return; }
        rec = SpeechRecognizer.createSpeechRecognizer(this);
        rec.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle p) { }
            @Override public void onBeginningOfSpeech() { }
            @Override public void onRmsChanged(float v) { }
            @Override public void onBufferReceived(byte[] x) { }
            @Override public void onEndOfSpeech() { }
            @Override public void onPartialResults(Bundle p) {
                ArrayList<String> x = p.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (x != null && !x.isEmpty() && x.get(0) != null && !x.get(0).trim().isEmpty()) dernierPartiel = x.get(0);
            }
            @Override public void onEvent(int t, Bundle p) { }
            @Override public void onError(int err) {
                if (dernierPartiel != null) { ArrayList<String> r = new ArrayList<>(); r.add(dernierPartiel); traiter(r); }
                else terminer();
            }
            @Override public void onResults(Bundle r) {
                ArrayList<String> res = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (res != null) res.removeIf(x -> x == null || x.trim().isEmpty());
                if ((res == null || res.isEmpty()) && dernierPartiel != null) { res = new ArrayList<>(); res.add(dernierPartiel); }
                if (res == null || res.isEmpty()) { terminer(); return; }
                traiter(res);
            }
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR");
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        dernierPartiel = null;
        rec.startListening(i);
    }

    private void traiter(ArrayList<String> res) {
        String t = MainActivity.norm(res.get(0));
        final AppuiWhatsApp s = AppuiWhatsApp.instance;
        if (t.contains(" stop ") || t.contains(" arrete ") || t.contains(" silence ")) {
            android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null && am.isMusicActive()) {
                am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE));
                am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE));
                terminer();
                return;
            }
        }
        Runnable geste = null;
        if (s != null) {
            if (t.contains(" suivant") || t.contains(" suivante") || t.contains(" prochaine") || t.contains(" apres ")) {
                geste = () -> s.glisser(true);
            } else if (t.contains(" precedent") || t.contains(" precedente") || t.contains(" avant ")) {
                geste = () -> s.glisser(false);
            } else if (t.contains(" pause ") || t.contains(" stop ") || t.contains(" lecture ")
                    || t.contains(" play ") || t.contains(" reprendre ") || t.contains(" continue ")) {
                geste = s::toucherCentre;
            } else if (t.contains(" retour ") || t.contains(" reviens ") || t.contains(" revenir ")) {
                geste = s::retour;
            }
        }
        if (geste != null) {
            terminer();
            ui.postDelayed(geste, 600);   // on laisse l'appli en dessous reprendre la main
            return;
        }
        // Le reste : l'écran principal s'en occupe (appels, WhatsApp, recherches, applis…)
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        i.putStringArrayListExtra(MainActivity.EXTRA_COMMANDE, res);
        startActivity(i);
        terminer();
    }

    private void terminer() {
        if (fini) return;
        fini = true;
        finish();
        overridePendingTransition(0, 0);
    }

    @Override
    protected void onDestroy() {
        if (rec != null) rec.destroy();
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }
}
