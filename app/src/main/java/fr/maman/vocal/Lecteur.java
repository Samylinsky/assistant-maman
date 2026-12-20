package fr.maman.vocal;

import android.content.ComponentName;
import android.content.Context;
import android.media.AudioManager;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.view.KeyEvent;

import java.util.List;

/** Commande le lecteur d'une autre appli (Yaqin) : suivante, précédente, pause, lecture. */
public class Lecteur {

    static String pkgPrefere = null;   // Yaqin

    static boolean autorise(Context c) { return controleur(c) != null || accesNotifs(c); }

    static boolean accesNotifs(Context c) {
        String s = android.provider.Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains(c.getPackageName());
    }

    static MediaController controleur(Context c) {
        try {
            MediaSessionManager m = (MediaSessionManager) c.getSystemService(Context.MEDIA_SESSION_SERVICE);
            List<MediaController> l = m.getActiveSessions(new ComponentName(c, Notifs.class));
            if (l == null || l.isEmpty()) return null;
            if (pkgPrefere != null) for (MediaController mc : l) if (pkgPrefere.equals(mc.getPackageName())) return mc;
            return l.get(0);
        } catch (Exception e) {
            return null;   // pas d'accès aux notifications
        }
    }

    static boolean joue(Context c) {
        MediaController mc = controleur(c);
        if (mc != null && mc.getPlaybackState() != null) return mc.getPlaybackState().getState() == PlaybackState.STATE_PLAYING;
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        return am != null && am.isMusicActive();
    }

    static void suivante(Context c) { MediaController mc = controleur(c); if (mc != null) mc.getTransportControls().skipToNext(); else touche(c, KeyEvent.KEYCODE_MEDIA_NEXT); }
    static void precedente(Context c) { MediaController mc = controleur(c); if (mc != null) mc.getTransportControls().skipToPrevious(); else touche(c, KeyEvent.KEYCODE_MEDIA_PREVIOUS); }
    static void pause(Context c) { MediaController mc = controleur(c); if (mc != null) mc.getTransportControls().pause(); else touche(c, KeyEvent.KEYCODE_MEDIA_PAUSE); }
    static void lecture(Context c) { MediaController mc = controleur(c); if (mc != null) mc.getTransportControls().play(); else touche(c, KeyEvent.KEYCODE_MEDIA_PLAY); }
    static void pauseOuLecture(Context c) { if (joue(c)) pause(c); else lecture(c); }

    static void touche(Context c, int code) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }
}
