package fr.maman.vocal;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.util.Log;

import java.time.LocalDateTime;
import java.util.Locale;

/** Prévient à voix haute quand la batterie est faible, et quand le téléphone est bien branché. Marche partout, même sans internet. */
final class Batterie extends BroadcastReceiver {
    static final int[] SEUILS = {30, 15, 7};
    static final int RIEN = 0, CHARGE = 1;             // sinon : le seuil à annoncer
    static final String EN_CHARGE = "C'est bon, le téléphone est en charge.";

    private final AppuiWhatsApp service;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextToSpeech tts;
    private boolean ttsPret = false;
    private int niveau = 100;
    private Boolean branche = null;                    // null : on vient de démarrer, on ne dit rien

    Batterie(AppuiWhatsApp s) { service = s; }

    static boolean active(Context c) { return c.getSharedPreferences("batterie", Context.MODE_PRIVATE).getBoolean("oui", true); }
    static void changer(Context c) { c.getSharedPreferences("batterie", Context.MODE_PRIVATE).edit().putBoolean("oui", !active(c)).apply(); }

    void demarrer() {
        try { service.registerReceiver(this, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)); } catch (Exception ignored) { }
        tts = new TextToSpeech(service, s -> ttsPret = s == TextToSpeech.SUCCESS);
        ui.postDelayed(tour, 60_000);
    }

    void arreter() {
        ui.removeCallbacksAndMessages(null);
        try { service.unregisterReceiver(this); } catch (Exception ignored) { }
        try { if (tts != null) tts.shutdown(); } catch (Exception ignored) { }
        tts = null;
    }

    /** L'heure avance même si la batterie ne bouge pas (21 h, fin de la nuit). */
    private final Runnable tour = new Runnable() { @Override public void run() { regarder(); ui.postDelayed(this, 5 * 60_000); } };

    @Override public void onReceive(Context c, Intent i) {
        int n = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), m = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        if (n < 0 || m <= 0) return;
        niveau = n * 100 / m;
        final boolean b = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        if (branche == null) { branche = b; if (b) garder(100, null); }
        else if (b != branche) {
            branche = b;
            ui.removeCallbacks(brancheSur);
            if (b) { garder(100, null); ui.postDelayed(brancheSur, 1500); return; }      // un câble mal mis va et vient : on attend un peu
        }
        regarder();
    }

    private final Runnable brancheSur = new Runnable() { @Override public void run() { if (branche != null && branche && active(service)) dire(EN_CHARGE, 0); } };

    private void regarder() {
        if (branche == null || !active(service)) return;
        android.content.SharedPreferences p = service.getSharedPreferences("batterie", Context.MODE_PRIVATE);
        LocalDateTime t = LocalDateTime.now();
        String jour = t.toLocalDate().toString();
        int s = decider(niveau, branche, p.getInt("dit", 100), t.getHour(), jour.equals(p.getString("soir", "")));
        if (s == RIEN) return;
        garder(s, t.getHour() == 21 ? jour : null);
        dire(phrase(niveau, s), 0);
    }

    private void garder(int dit, String soir) {
        android.content.SharedPreferences.Editor e = service.getSharedPreferences("batterie", Context.MODE_PRIVATE).edit().putInt("dit", dit);
        if (soir != null) e.putString("soir", soir);
        e.apply();
    }

    /** Le seuil à annoncer maintenant, ou RIEN. dit : le plus bas déjà annoncé depuis la dernière charge. La nuit (22 h à 8 h) : silence. */
    static int decider(int niveau, boolean branche, int dit, int heure, boolean ditCeSoir) {
        if (branche || heure >= 22 || heure < 8) return RIEN;
        int s = RIEN;
        for (int x : SEUILS) if (niveau <= x) s = x;
        if (s == RIEN) return RIEN;
        return s < dit || heure == 21 && !ditCeSoir ? s : RIEN;      // 21 h : une dernière fois avant la nuit
    }

    static String phrase(int niveau, int seuil) {
        if (seuil >= 30) return "Votre batterie est à " + niveau + " pour cent. Veuillez la recharger.";
        if (seuil >= 15) return "La batterie est faible, " + niveau + " pour cent. Il faut recharger le téléphone maintenant, avant qu'il s'éteigne.";
        return "Attention, batterie à " + niveau + " pour cent. Le téléphone va bientôt s'éteindre. Branchez-le tout de suite.";
    }

    private void dire(final String t, final int essai) {
        if (branche != null && branche && !t.equals(EN_CHARGE)) return;                       // branché entre-temps
        final boolean pret = ttsPret || SofiaDit.clip(t) != 0;
        if (service.enAppelOuSonne() || !pret) { if (essai < 120) ui.postDelayed(() -> dire(t, essai + 1), pret ? 15_000 : 1000); return; }      // pendant un appel : après
        MainActivity m = MainActivity.ecran;
        if (m != null && m.direDansLaDiscussion(t)) { Log.i("SonsNour", "batterie discussion"); return; }
        Log.i("SonsNour", "batterie voix");
        if (SofiaDit.clip(t) != 0) {                                                            // en algérien, même sans internet
            if (SofiaDit.parle() && essai < 120) { ui.postDelayed(() -> dire(t, essai + 1), 3000); return; }
            if (SofiaDit.direClip(service, t, AudioAttributes.USAGE_ALARM) > 0) return;
        }
        if (!ttsPret) return;
        try {
            tts.setLanguage(Locale.FRANCE);
            tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            android.media.AudioManager am = (android.media.AudioManager) service.getSystemService(Context.AUDIO_SERVICE);
            final android.media.AudioFocusRequest q = new android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()).build();
            am.requestAudioFocus(q);
            tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, "batterie");
            ui.postDelayed(() -> am.abandonAudioFocusRequest(q), 9000);
        } catch (Exception ignored) { }
    }
}
