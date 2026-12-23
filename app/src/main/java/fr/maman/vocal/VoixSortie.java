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
    private long ecrits = 0;                           // échantillons donnés à la piste depuis le dernier vidage (sous verrou)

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
                .setBufferSizeInBytes(Math.max(min, taux * 2 * 16 / 100))       // 0,16 seconde d'avance
                .setTransferMode(AudioTrack.MODE_STREAM).build();
        piste.setVolume(volume);
        piste.play();
        tete = this::position;
        Niveau.ouvrir(taux, tete);
        new Thread(this::jouer, "voixSortie").start();
    }

    /** Ce qui est déjà sorti du haut-parleur, en échantillons depuis le dernier vidage. */
    private long position() {
        try { return piste.getPlaybackHeadPosition() & 0xffffffffL; } catch (Exception e) { return 0; }
    }

    void ecrire(byte[] pcm) { if (marche) file.add(pcm); }

    void volume(float v) { try { piste.setVolume(v); } catch (Exception ignored) { } }

    /** Silence immédiat. */
    void vider() {
        file.clear();                                  // d'abord la file, puis le tour : un morceau déjà pris porte l'ancien numéro, il sera oublié
        tour++;
        try { piste.pause(); } catch (Exception ignored) { }
        synchronized (verrou) {
            if (!marche) return;
            try { piste.flush(); ecrits = 0; Niveau.vider(tete); piste.play(); } catch (Exception ignored) { }
        }
    }

    void fermer() {
        marche = false;
        file.clear();
        Niveau.fermer(tete);
        try { piste.pause(); } catch (Exception ignored) { }
        synchronized (verrou) {
            try { piste.flush(); piste.release(); } catch (Exception ignored) { }
        }
    }

    private void jouer() {
        try { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO); } catch (Exception ignored) { }
        final int bout = taux / 100 * 2;                                         // un centième de seconde
        final byte[] silence = new byte[bout];
        byte[] m = null;
        int fait = 0, mien = tour;
        while (marche) {
            if (mien != tour) { m = null; mien = tour; }                         // on vient de la faire taire : le reste de la phrase est oublié
            if (m == null || m.length - fait < 2) { m = file.poll(); fait = 0; }
            int voulu = m == null ? bout : Math.min(bout, (m.length - fait) & ~1), donne = 0;
            if (voulu > 0) synchronized (verrou) {
                if (!marche) return;
                if (mien != tour) continue;
                // Rien à dire : juste un peu de silence d'avance, la piste reste prête et la prochaine phrase part sans attendre
                long lu = position();
                if (m != null || lu == 0 || ecrits - lu < taux * 6L / 100) {
                    byte[] s = m == null ? silence : m;
                    int debut = m == null ? 0 : fait;
                    try { donne = piste.write(s, debut, voulu, AudioTrack.WRITE_NON_BLOCKING); } catch (Exception e) { return; }
                    if (donne < 0) return;
                    if (donne > 0) { Niveau.ecrire(tete, s, debut, donne); ecrits += donne / 2; }
                }
            }
            if (m != null) fait += donne;
            if (donne < voulu) try { Thread.sleep(8); } catch (InterruptedException e) { return; }
        }
    }
}
