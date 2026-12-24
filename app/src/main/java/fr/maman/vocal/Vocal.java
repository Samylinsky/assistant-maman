package fr.maman.vocal;

import android.content.Context;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.SystemClock;

import java.io.File;

/** Appli de test : enregistre un message vocal dans le téléphone, au même format que ceux de WhatsApp. */
final class Vocal {
    static final int MAX_MS = 180_000, TROP_COURT_MS = 1000;
    final File fichier;
    private MediaRecorder r;
    private long debut = 0;

    Vocal(Context c) {
        File[] vieux = VocalProvider.dossier(c).listFiles();
        if (vieux != null) for (File f : vieux) if (System.currentTimeMillis() - f.lastModified() > 3600_000L) f.delete();
        fichier = new File(VocalProvider.dossier(c), "vocal-" + System.currentTimeMillis() + (Build.VERSION.SDK_INT >= 29 ? ".ogg" : ".m4a"));
    }

    boolean demarrer(Context c, Runnable plein) {
        try {
            r = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(c) : new MediaRecorder();
            r.setAudioSource(MediaRecorder.AudioSource.MIC);
            if (Build.VERSION.SDK_INT >= 29) {
                r.setOutputFormat(MediaRecorder.OutputFormat.OGG);
                r.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS);
                r.setAudioSamplingRate(48000);
                r.setAudioEncodingBitRate(32000);
            } else {
                r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                r.setAudioSamplingRate(44100);
                r.setAudioEncodingBitRate(64000);
            }
            r.setAudioChannels(1);
            r.setMaxDuration(MAX_MS);
            r.setOutputFile(fichier.getAbsolutePath());
            r.setOnInfoListener((m, quoi, x) -> { if (quoi == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) plein.run(); });
            r.prepare();
            r.start();
            debut = SystemClock.uptimeMillis();
            return true;
        } catch (Exception e) {
            jeter();
            return false;
        }
    }

    /** Rend vrai si le message est bon à envoyer. */
    boolean arreter() {
        boolean ok = debut != 0 && SystemClock.uptimeMillis() - debut >= TROP_COURT_MS;
        try { if (r != null) r.stop(); } catch (Exception e) { ok = false; }
        try { if (r != null) r.release(); } catch (Exception ignored) { }
        r = null;
        ok = ok && fichier.length() > 500;
        if (!ok) fichier.delete();
        return ok;
    }

    void jeter() { arreter(); fichier.delete(); }
}
