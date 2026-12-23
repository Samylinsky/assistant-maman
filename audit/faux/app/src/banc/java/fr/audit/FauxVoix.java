package fr.audit;
import android.media.AudioFormat; import android.speech.tts.*;
/** Remplace la voix du téléphone : note chaque phrase dite, avec sa langue, et dure le temps normal. */
public class FauxVoix extends TextToSpeechService {
    static volatile boolean arabe = true; private volatile boolean stop;
    @Override public void onCreate() { super.onCreate(); J.log("VOIX moteur"); }
    @Override protected int onIsLanguageAvailable(String l, String p, String v) {
        if (l.startsWith("ar") && !arabe) return TextToSpeech.LANG_NOT_SUPPORTED;
        return l.startsWith("fr") || l.startsWith("ar") || l.startsWith("en") ? TextToSpeech.LANG_COUNTRY_AVAILABLE : TextToSpeech.LANG_NOT_SUPPORTED;
    }
    @Override protected String[] onGetLanguage() { return new String[]{"fra", "FRA", ""}; }
    @Override protected int onLoadLanguage(String l, String p, String v) { return onIsLanguageAvailable(l, p, v); }
    @Override protected void onStop() { stop = true; J.log("VOIX coupee"); }
    @Override protected void onSynthesizeText(SynthesisRequest r, SynthesisCallback cb) {
        String t = String.valueOf(r.getCharSequenceText()); stop = false;
        J.log("VOIX [" + r.getLanguage() + "] " + t);
        cb.start(16000, AudioFormat.ENCODING_PCM_16BIT, 1);
        byte[] b = new byte[Math.min(3200, cb.getMaxBufferSize())]; long n = Math.max(300, t.length() * 45L) * 32;
        while (n > 0 && !stop) { int k = (int) Math.min(b.length, n); if (cb.audioAvailable(b, 0, k) != TextToSpeech.SUCCESS) break; n -= k; }
        cb.done();
    }
}
