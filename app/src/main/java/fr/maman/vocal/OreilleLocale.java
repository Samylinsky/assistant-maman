package fr.maman.vocal;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * La reconnaissance vocale du téléphone lui-même, sans internet : elle écoute la même voix que Google, en même temps que lui.
 * Elle ne sert qu'aux ordres tout simples (« TikTok », « Nahar ») : ils partent sans attendre Google.
 * Elle n'ouvre pas de micro : on lui passe le son. Si le téléphone ne sait pas le faire, rien ne change, Google fait tout comme avant.
 */
final class OreilleLocale {
    interface Suite {
        /** Ce que le téléphone a compris, le plus probable d'abord. fini : la phrase est terminée. */
        void compris(List<String> textes, boolean fini);
    }

    private static final byte[] FIN = new byte[0];
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static volatile boolean impossible = false;         // ce téléphone ne sait pas le faire : on n'insiste pas avant le prochain démarrage
    private static boolean langueDemandee = false;

    private final Context ctx;
    private final Suite suite;
    private final LinkedBlockingQueue<byte[]> file = new LinkedBlockingQueue<>();
    private volatile boolean fermee = false;
    private boolean terminee = false;
    private SpeechRecognizer rec;
    private ParcelFileDescriptor lire, ecrire;

    private OreilleLocale(Context c, Suite s) { ctx = c; suite = s; }

    /** Rend null si le téléphone n'a pas cette reconnaissance. */
    static OreilleLocale ouvrir(Context c, Suite s) {
        if (!BuildConfig.ESSAI || impossible || android.os.Build.VERSION.SDK_INT < 33 || bloquee(c)) return null;
        try { if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(c)) { impossible = true; Journal.note(c, "ce téléphone ne reconnaît pas la voix sans internet"); return null; } }
        catch (Exception e) { return null; }
        return new OreilleLocale(c, s);
    }

    private static android.content.SharedPreferences pref(Context c) { return c.getSharedPreferences("oreille_locale", Context.MODE_PRIVATE); }
    private static boolean bloquee(Context c) { return pref(c).getInt("genes", 0) >= 3; }
    /** Le micro a été coupé pendant qu'elle écoutait : on s'en passe jusqu'au prochain démarrage, et pour toujours à la troisième fois. */
    void gene() {
        if (fermee) return;
        impossible = true;
        pref(ctx).edit().putInt("genes", pref(ctx).getInt("genes", 0) + 1).apply();
        Journal.note(ctx, "la reconnaissance du téléphone gêne peut-être le micro : je m'en passe");
        fermer();
    }

    /** Fil principal. noms : les mots attendus (applications, chaînes). */
    void demarrer(ArrayList<String> noms) {
        if (fermee || android.os.Build.VERSION.SDK_INT < 33) return;
        try {
            ParcelFileDescriptor[] tuyau = ParcelFileDescriptor.createPipe();
            lire = tuyau[0];
            ecrire = tuyau[1];
            final Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
                    .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.getPackageName())
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, lire)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, android.media.AudioFormat.ENCODING_PCM_16BIT)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, Oreille.TAUX)
                    .putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, noms);
            rec = SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx);
            rec.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle b) { }
                @Override public void onBeginningOfSpeech() { }
                @Override public void onRmsChanged(float v) { }
                @Override public void onBufferReceived(byte[] b) { }
                @Override public void onEndOfSpeech() { }
                @Override public void onEvent(int t, Bundle b) { }
                @Override public void onPartialResults(Bundle b) { rendre(b, false); }
                @Override public void onResults(Bundle b) { rendre(b, true); fermer(); }
                @Override public void onError(int e) { erreur(e, i); }
            });
            rec.startListening(i);
            Thread t = new Thread(this::verser, "oreilleLocale");
            t.setDaemon(true);
            t.start();
        } catch (Exception e) {
            impossible = true;
            Journal.note(ctx, "reconnaissance du téléphone impossible : " + e.getClass().getSimpleName());
            fermer();
        }
    }

    private void rendre(Bundle b, boolean fini) {
        if (fermee || terminee) return;
        List<String> l = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (fini) terminee = true;
        if (l != null && !l.isEmpty()) suite.compris(l, fini);
    }

    private void erreur(int e, Intent i) {
        if (fermee) return;
        Journal.note(ctx, "reconnaissance du téléphone : erreur " + e);
        if (e == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE && !langueDemandee) {      // le français n'est pas encore dans le téléphone : Android le télécharge, une fois, avec le wifi
            if (CoranLecteur.wifi(ctx)) {
                langueDemandee = true;
                try { if (android.os.Build.VERSION.SDK_INT >= 33) rec.triggerModelDownload(i); } catch (Exception ignored) { }
                Journal.note(ctx, "je demande au téléphone de télécharger le français");
            }
        } else if (e == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) impossible = true;
        fermer();
    }

    /** Fil du micro : ne bloque jamais. */
    void son(byte[] b, int n) { if (!fermee && file.size() < 200) file.add(java.util.Arrays.copyOf(b, n)); }
    /** Le mot est fini : le téléphone rend sa réponse. */
    void motFini() { if (!fermee) file.add(FIN); }

    private void verser() {
        final ParcelFileDescriptor p = ecrire;
        if (p == null) return;
        try (OutputStream o = new ParcelFileDescriptor.AutoCloseOutputStream(p)) {
            while (!fermee) {
                byte[] b = file.take();
                if (b == FIN) break;
                o.write(b);
            }
        } catch (Exception ignored) { }                          // la reconnaissance est partie : Google continue seul
    }

    void fermer() {
        if (fermee) return;
        fermee = true;
        file.clear();
        file.add(FIN);
        main.post(() -> {
            try { if (rec != null) rec.destroy(); } catch (Exception ignored) { }
            rec = null;
            try { if (lire != null) lire.close(); } catch (Exception ignored) { }
        });
    }
}
