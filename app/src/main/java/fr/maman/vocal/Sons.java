package fr.maman.vocal;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/** Les petits sons de l'assistante. Chacun veut toujours dire la même chose : « tu peux parler », « c'est fini », « problème ». */
final class Sons {
    private Sons() { }

    private static final int TAUX = 24000;
    static final double[] PARLE = {987.8}, FIN = {784.0, 587.3, 392.0}, ERREUR = {233.1, 0, 233.1};

    static final int PARLE_MS = 150;

    /** Tu peux parler : un seul bip. Le micro doit déjà marcher. */
    static void parle(Context c) { vibrer(c, 45); jouer("parle", PARLE, PARLE_MS, AudioAttributes.USAGE_VOICE_COMMUNICATION); }
    static final int VOCAL_MS = 300;
    /** Message vocal : la même note, plus longue. Aucune discussion n'est ouverte à ce moment-là : comme son d'appel, il sortait tout petit ; il sort maintenant comme la voix du téléphone. */
    static void parleVocal(Context c) { vibrer(c, 60); jouer("vocal", PARLE, VOCAL_MS, AudioAttributes.USAGE_MEDIA); }
    /** La discussion est fermée (ça descend). */
    static void fin(Context c) { vibrer(c, 120); jouer("fin", FIN, 120, AudioAttributes.USAGE_MEDIA); }
    /** Quelque chose n'a pas marché (deux sons graves). */
    static void erreur(Context c) { vibrer(c, 350); jouer("erreur", ERREUR, 170, AudioAttributes.USAGE_MEDIA); }

    /** Des notes rondes et douces, sans clic au début ni à la fin. 0 = silence. */
    static byte[] notes(double[] hz, int ms) {
        int n = TAUX * ms / 1000;
        byte[] b = new byte[(hz.length * n + TAUX / 20) * 2];
        for (int k = 0; k < hz.length; k++) for (int i = 0; i < n; i++) {
            double t = i / (double) TAUX, e = Math.pow(Math.sin(Math.PI * (i + 0.5) / n), 0.7), a = 2 * Math.PI * hz[k] * t;
            int v = hz[k] == 0 ? 0 : (int) (9500 * e * (Math.sin(a) + 0.25 * Math.sin(2 * a)));
            int o = (k * n + i) * 2;
            b[o] = (byte) v;
            b[o + 1] = (byte) (v >> 8);
        }
        return b;
    }

    private static void jouer(String nom, double[] hz, int ms, int usage) {
        Log.i("SonsNour", nom);
        try {
            byte[] b = notes(hz, ms);
            final AudioTrack p = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(usage).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(TAUX).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(b.length).setTransferMode(AudioTrack.MODE_STATIC).build();
            p.write(b, 0, b.length);
            p.play();
            new Handler(Looper.getMainLooper()).postDelayed(p::release, b.length * 1000L / (2 * TAUX) + 500);
        } catch (Exception ignored) { }
    }

    private static void vibrer(Context c, int ms) {
        try {
            android.os.Vibrator v = (android.os.Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null) v.vibrate(android.os.VibrationEffect.createOneShot(ms, android.os.VibrationEffect.DEFAULT_AMPLITUDE));
        } catch (Exception ignored) { }
    }
}
