package fr.maman.vocal;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Process;

import java.util.concurrent.LinkedBlockingQueue;

/**
 * Le haut-parleur de l'assistante. La voix attend dans une file et un fil à part la joue :
 * ni l'écran, ni la connexion à Google n'attendent jamais le son, et un toucher la fait taire tout de suite.
 */
final class VoixSortie {
    final int taux;
    private final AudioTrack piste;
    private final LinkedBlockingQueue<byte[]> file = new LinkedBlockingQueue<>();
    private final Niveau.Tete tete;
    private final Object verrou = new Object();
    private volatile boolean marche = true;
    private volatile int tour = 0;

    VoixSortie(int taux, float volume) {
        this.taux = taux;
        int min = AudioTrack.getMinBufferSize(taux, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        piste = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(new AudioFormat.Builder()
                        .setSampleRate(taux).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(Math.max(min, taux * 2 * 12 / 100))       // 0,12 seconde : elle répond vite
                .setTransferMode(AudioTrack.MODE_STREAM).build();
        piste.setVolume(volume);
        piste.play();
        tete = () -> { try { return piste.getPlaybackHeadPosition() & 0xffffffffL; } catch (Exception e) { return -1; } };
        Niveau.ouvrir(taux, tete);
        Thread f = new Thread(this::jouer, "voixSortie");
        f.start();
    }

    void ecrire(byte[] pcm) { if (marche) file.add(pcm); }

    void volume(float v) { try { piste.setVolume(v); } catch (Exception ignored) { } }

    /** Silence immédiat. */
    void vider() {
        file.clear();
        tour++;
        try { piste.pause(); } catch (Exception ignored) { }
        synchronized (verrou) {
            file.clear();
            try { piste.flush(); Niveau.vider(); piste.play(); } catch (Exception ignored) { }
        }
    }

    void fermer() {
        marche = false;
        file.clear();
        tour++;
        Niveau.fermer(tete);
        try { piste.pause(); } catch (Exception ignored) { }
        synchronized (verrou) {
            try { piste.flush(); piste.release(); } catch (Exception ignored) { }
        }
    }

    private void jouer() {
        try { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO); } catch (Exception ignored) { }
        final int bout = Math.max(2, taux * 2 / 100) & ~1;                       // un centième de seconde
        final byte[] silence = new byte[bout];
        byte[] m = null;
        int fait = 0, mien = tour;
        while (marche) {
            if (mien != tour) { m = null; mien = tour; }
            if (m == null || fait >= m.length) { m = file.poll(); fait = 0; }
            byte[] s = m == null ? silence : m;                                   // rien à dire : du silence, la piste reste prête
            int n = m == null ? bout : Math.min(bout, m.length - fait), ecrit = 0;
            synchronized (verrou) {
                if (!marche) return;
                if (mien != tour) continue;
                try { ecrit = piste.write(s, m == null ? 0 : fait, n, AudioTrack.WRITE_NON_BLOCKING); } catch (Exception e) { return; }
                if (ecrit < 0) return;
                if (ecrit > 0) Niveau.ecrire(s, m == null ? 0 : fait, ecrit);
            }
            if (m != null) fait += ecrit;
            if (ecrit < n) try { Thread.sleep(5); } catch (InterruptedException e) { return; }
        }
    }
}
