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
    /** PARLE : les deux notes de la sonnette, qui monte (Oreille les efface du micro). */
    static final double[] PARLE = {659.3, 987.8}, FIN = {784.0, 587.3, 392.0};
    private static final double REFUS = 330;

    static final int PARLE_MS = 300;

    /** Tu peux parler : une seule sonnette, claire, qui monte. Le micro doit déjà marcher. */
    static void parle(Context c) { vibrer(c, 45); jouer("parle", sonnette(PARLE_MS), AudioAttributes.USAGE_VOICE_COMMUNICATION); }
    /** Le même son, par le haut-parleur de la voix de Nour : celui qu'on entend toujours. Seul, il partait pendant que le téléphone changeait de haut-parleur, et on ne sentait que la vibration. */
    static byte[] parlePourVoix(Context c) {
        vibrer(c, 45);
        byte[] s = sonnette(PARLE_MS), b = new byte[TAUX * REVEIL_MS / 1000 * 2 + s.length];      // un peu de silence d'abord : le haut-parleur se réveille
        System.arraycopy(s, 0, b, b.length - s.length, s.length);
        return b;
    }
    static final int REVEIL_MS = 80;
    /** Pour le journal : ce qu'on peut entendre. */
    static String volumes(Context c) {
        try {
            android.media.AudioManager am = (android.media.AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            int v = android.media.AudioManager.STREAM_VOICE_CALL, m = android.media.AudioManager.STREAM_MUSIC;
            android.media.AudioDeviceInfo d = android.os.Build.VERSION.SDK_INT >= 31 ? am.getCommunicationDevice() : null;
            return "voix " + am.getStreamVolume(v) + "/" + am.getStreamMaxVolume(v) + ", média " + am.getStreamVolume(m) + "/" + am.getStreamMaxVolume(m)
                    + (d == null ? "" : ", sortie " + (d.getType() == android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER ? "haut-parleur" : "n° " + d.getType()));
        } catch (Exception e) { return "inconnu"; }
    }
    static final int VOCAL_MS = 420;
    /** Message vocal : la même sonnette, plus longue. Aucune discussion n'est ouverte à ce moment-là : comme son d'appel, il sortait tout petit ; il sort maintenant comme la voix du téléphone. */
    static void parleVocal(Context c) { vibrer(c, 60); jouer("vocal", sonnette(VOCAL_MS), AudioAttributes.USAGE_MEDIA); }
    /** La discussion est fermée (ça descend). */
    static void fin(Context c) { vibrer(c, 120); jouer("fin", notes(FIN, 120), AudioAttributes.USAGE_MEDIA); }
    /** Ça n'a pas marché : deux coups graves et secs, et deux vibrations. */
    static void erreur(Context c) {
        try {
            android.os.Vibrator v = (android.os.Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null) v.vibrate(android.os.VibrationEffect.createWaveform(new long[]{0, 160, 100, 160}, -1));
        } catch (Exception ignored) { }
        jouer("erreur", refus(), AudioAttributes.USAGE_MEDIA);
    }
    /** Le doigt a bien été senti : une toute petite vibration, sans aucun son. */
    static void senti(Context c) { vibrer(c, 30); }
    /** Le doigt est resté posé assez longtemps : une vibration plus nette, Nour s'ouvre. */
    static void ouvre(Context c) { vibrer(c, 70); }

    /** La sonnette : une note courte, puis une plus haute qui s'éteint doucement, collées l'une à l'autre. */
    static byte[] sonnette(int ms) {
        int n = TAUX * ms / 1000, passe = n * 3 / 10, bord = TAUX / 125;
        byte[] b = new byte[(n + TAUX / 20) * 2];
        double phase = 0;
        for (int i = 0; i < n; i++) {
            phase += 2 * Math.PI * (i < passe ? PARLE[0] : PARLE[1]) / TAUX;
            double e = Math.min(1, i / (double) bord) * Math.min(1, (n - i) / (4.0 * bord));
            if (i > passe) e *= Math.exp(-1.6 * (i - passe) / (n - passe));
            poser(b, i, 13500 * e * (Math.sin(phase) + 0.2 * Math.sin(2 * phase)));
        }
        return b;
    }

    /** Le refus : deux fois la même note grave, un peu râpeuse pour qu'un petit haut-parleur la rende bien. */
    static byte[] refus() {
        int coup = TAUX * 150 / 1000, vide = TAUX * 90 / 1000, bord = TAUX / 100;
        byte[] b = new byte[(2 * coup + vide + TAUX / 20) * 2];
        for (int k = 0; k < 2; k++) for (int i = 0; i < coup; i++) {
            double a = 2 * Math.PI * REFUS * i / TAUX, e = Math.min(1, Math.min(i, coup - i) / (double) bord);
            poser(b, k * (coup + vide) + i, 8000 * e * (Math.sin(a) + 0.6 * Math.sin(2 * a) + 0.4 * Math.sin(3 * a)));
        }
        return b;
    }

    private static void poser(byte[] b, int i, double x) {
        int v = (int) x;
        b[2 * i] = (byte) v;
        b[2 * i + 1] = (byte) (v >> 8);
    }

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

    private static void jouer(String nom, byte[] b, int usage) {
        Log.i("SonsNour", nom);
        try {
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
