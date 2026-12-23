package fr.audit;
import android.content.Context;
import android.media.*;
/** Un petit bruit en boucle (lecteur vidéo factice), qui respecte les règles d'Android sur le partage du son. */
final class Son {
    private AudioTrack t; private final AudioManager am; private AudioFocusRequest f; private final String qui; boolean joue = false;
    Son(Context c, String qui) { am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE); this.qui = qui; }
    void jouer() {
        if (joue) return;
        if (f != null) am.abandonAudioFocusRequest(f);
        AudioAttributes a = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build();
        f = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(a).setOnAudioFocusChangeListener(x -> {
            J.log(qui + " focus " + x);
            if (x == AudioManager.AUDIOFOCUS_LOSS || x == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) pause("focus perdu");
        }).build();
        am.requestAudioFocus(f);
        short[] s = new short[16000]; for (int i = 0; i < s.length; i++) s[i] = (short) (300 * Math.sin(i * 0.17));
        t = new AudioTrack.Builder().setAudioAttributes(a).setAudioFormat(new AudioFormat.Builder().setSampleRate(16000).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setBufferSizeInBytes(s.length * 2).setTransferMode(AudioTrack.MODE_STATIC).build();
        t.write(s, 0, s.length); t.setLoopPoints(0, s.length, -1); t.play(); joue = true; J.log(qui + " son joue");
    }
    void pause(String pourquoi) { if (!joue) return; joue = false; try { t.pause(); t.release(); } catch (Exception e) { } J.log(qui + " son en pause (" + pourquoi + ")"); }
    void fin() { pause("fermé"); if (f != null) am.abandonAudioFocusRequest(f); }
}
