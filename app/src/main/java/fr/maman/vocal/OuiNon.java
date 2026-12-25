package fr.maman.vocal;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Appli de test : pendant que ça sonne, « oui » décroche et « non » refuse.
 * Seulement le mot dit tout seul : un « oui » au milieu d'une discussion ne fait rien.
 */
class OuiNon {

    interface Suite { void dit(boolean oui); }

    /** On laisse d'abord l'autre appli dire qui appelle. */
    static final int ATTENTE_MS = 3000;
    private static final Set<String> OUI = new HashSet<>(Arrays.asList("oui", "ouais", "wi", "decroche", "decrocher", "reponds", "repondre", "allo", "accepte"));
    private static final Set<String> NON = new HashSet<>(Arrays.asList("non", "nan", "raccroche", "raccrocher", "refuse", "refuser"));
    private static final Set<String> NEUTRE = new HashSet<>(Arrays.asList("merci", "maman", "hajja", "nour", "sofia"));

    private final Context ctx;
    private final Suite suite;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private SpeechRecognizer rec;
    private boolean marche = false;
    private int candidat = 0, echecs = 0;
    private long debut = 0;

    OuiNon(Context c, Suite s) { ctx = c; suite = s; }

    /** 1 = oui, -1 = non, 0 = autre chose. */
    static int sens(String phrase) {
        String[] mots = MainActivity.norm(phrase == null ? "" : phrase).trim().split(" ");
        if (mots.length > 3) return 0;
        int oui = 0, non = 0;
        for (String m : mots) {
            if (OUI.contains(m)) oui++;
            else if (NON.contains(m)) non++;
            else if (!NEUTRE.contains(m)) return 0;
        }
        return oui > 0 && non == 0 ? 1 : non > 0 && oui == 0 ? -1 : 0;
    }

    /** Ça sonne. Peut être appelé plusieurs fois. */
    void demarrer() {
        if (marche) return;
        marche = true;
        echecs = 0;
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
                || !SpeechRecognizer.isRecognitionAvailable(ctx)) return;
        ui.postDelayed(this::ecouter, ATTENTE_MS);
    }

    /** Ça ne sonne plus : le micro est rendu tout de suite (l'appel en a besoin). */
    void arreter() {
        if (!marche && rec == null) return;
        marche = false;
        lacher();
    }

    private void lacher() {
        ui.removeCallbacksAndMessages(null);
        try { if (rec != null) rec.destroy(); } catch (Exception ignored) { }
        rec = null;
    }

    private void ecouter() {
        if (!marche) return;
        candidat = 0;
        debut = SystemClock.uptimeMillis();
        try {
            if (rec == null) {
                rec = SpeechRecognizer.createSpeechRecognizer(ctx);
                rec.setRecognitionListener(oreille);
            }
            rec.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
                    .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true));
        } catch (Exception e) { encore(1500); }
    }

    private void encore(long ms) {
        if (!marche) return;
        ui.removeCallbacksAndMessages(null);
        ui.postDelayed(this::ecouter, ms);
    }

    private void decider(int sens) {
        if (!marche || sens == 0) return;
        lacher();                               // marche reste vrai : on ne réécoute pas pendant cette sonnerie
        suite.dit(sens > 0);
    }

    private final RecognitionListener oreille = new RecognitionListener() {
        @Override public void onReadyForSpeech(Bundle b) { }
        @Override public void onBeginningOfSpeech() { }
        @Override public void onRmsChanged(float v) { }
        @Override public void onBufferReceived(byte[] x) { }
        @Override public void onEndOfSpeech() { }
        @Override public void onEvent(int t, Bundle b) { }

        /** « oui » entendu : on attend un petit moment pour être sûr qu'elle n'a rien dit d'autre après. */
        @Override public void onPartialResults(Bundle b) {
            ArrayList<String> l = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (l == null || l.isEmpty() || l.get(0) == null || l.get(0).trim().isEmpty()) return;
            int s = sens(l.get(0));
            if (s == candidat) return;
            candidat = s;
            ui.removeCallbacksAndMessages(null);
            if (s != 0) ui.postDelayed(() -> decider(s), 900);
        }

        @Override public void onResults(Bundle b) {
            ArrayList<String> l = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            int s = 0;
            if (l != null && !l.isEmpty() && l.get(0) != null) {
                s = sens(l.get(0));
                if (s == 0 && l.get(0).trim().split("\\s+").length <= 2 && l.size() > 1) s = sens(l.get(1));      // « Louis » ou « oui » ?
            }
            if (s != 0) decider(s); else encore(150);
        }

        @Override public void onError(int e) {
            if (candidat != 0) { decider(candidat); return; }
            echecs = SystemClock.uptimeMillis() - debut < 400 ? echecs + 1 : 0;
            if (echecs >= 6 || e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { lacher(); return; }     // toucher l'écran marche toujours
            if (e != SpeechRecognizer.ERROR_NO_MATCH && e != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                try { if (rec != null) rec.destroy(); } catch (Exception ignored) { }
                rec = null;
                encore(700);
            } else encore(200);
        }
    };
}
