package fr.maman.vocal;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioRecordingConfiguration;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * « Nour, ouvre TikTok », sans toucher le téléphone. Demande de son fils (28 décembre 2026).
 * Le mot est reconnu dans le téléphone (MotNour). Avant le mot : rien n'est gardé, rien ne part chez Google.
 * Après le mot : Nour vient devant et reçoit ce qui a été dit depuis, sans rien perdre.
 * Le micro est rendu pendant un appel, une discussion, une vidéo, la télé, le Coran, ou quand une autre application enregistre.
 */
final class Veille {
    private Veille() { }

    /** Le micro déjà ouvert, et ce qui a été dit depuis le mot. */
    static final class Reprise {
        final AudioRecord micro;
        final byte[] son;
        Reprise(AudioRecord m, byte[] s) { micro = m; son = s; }
        void fermer() { rendre(micro); }
    }

    static final int NON = 0, OUI = 1, STRICTE = 2;
    /** Notes choisies en mesurant (voir REPRISE.md). */
    static final float SEUIL_APPRIS = 0.995f, SEUIL_STRICT = 0.998f;
    private static final int TOUR_MS = 700, GARDE_MS = 8000;

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static Context ctx;
    private static volatile Thread fil = null;
    private static volatile AudioRecord micro = null;
    private static ByteArrayOutputStream suite = null;          // ce qui est dit depuis le mot
    private static volatile boolean entendu = false, donner = false;
    private static volatile long entenduA = 0, refusA = 0;
    private static boolean enRoute = false, dejaDit = false;

    static int reglage(Context c) { return c.getSharedPreferences("veille", Context.MODE_PRIVATE).getInt("mode60", NON); }      // éteinte au départ : elle se déclenchait sur les voix de la maison (28 décembre 2026)
    static String nomReglage(Context c) { int m = reglage(c); return m == NON ? "non" : m == STRICTE ? "oui, moins sensible" : "oui"; }
    static void changer(Context c) {
        c.getSharedPreferences("veille", Context.MODE_PRIVATE).edit().putInt("mode60", reglage(c) == NON ? STRICTE : reglage(c) == STRICTE ? OUI : NON).apply();
        if (reglage(c) == NON) { fermer(); VeilleService.arreter(c); } else demarrer(c);
    }

    /** Appelé quand Nour est devant, ou quand l'accessibilité démarre. Sans danger si c'est déjà en route. */
    static void demarrer(Context c) {
        if (!BuildConfig.ESSAI) return;
        ctx = c.getApplicationContext();
        if (MainActivity.visible && reglage(ctx) != NON && permis()) VeilleService.demarrer(ctx);
        if (enRoute) return;
        enRoute = true;
        main.postDelayed(tour, 1500);
    }

    private static boolean permis() { return ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED; }

    private static final Runnable tour = new Runnable() {
        @Override public void run() {
            main.postDelayed(this, TOUR_MS);
            if (entendu) { if (SystemClock.uptimeMillis() - entenduA > GARDE_MS) { Journal.note(ctx, "« Nour » entendu, mais l'écran n'est pas venu"); fermer(); } return; }
            boolean veut = !apprend && reglage(ctx) != NON && permis() && libre();
            if (veut && fil == null && SystemClock.uptimeMillis() - refusA > 5000) ouvrir();
            else if (!veut && fil != null) fermer();
        }
    };

    /** Le téléphone est au calme : personne d'autre n'a besoin du micro, et il ne joue aucun son. */
    private static boolean libre() {
        MainActivity m = MainActivity.ecran;
        if (AppuiWhatsApp.instance == null && !MainActivity.visible) return false;      // sans l'accessibilité, Nour ne pourrait pas venir devant
        if (m != null && !m.auCalme() || SofiaDit.parle()) return false;
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (am.getMode() != AudioManager.MODE_NORMAL || am.isMusicActive()) return false;
        AudioRecord mien = micro;
        try {
            for (AudioRecordingConfiguration c : am.getActiveRecordingConfigurations()) {
                if (mien != null && c.getClientAudioSessionId() == mien.getAudioSessionId()) continue;
                int s = c.getClientAudioSource();
                if (s == MediaRecorder.AudioSource.MIC || s == MediaRecorder.AudioSource.CAMCORDER || s == MediaRecorder.AudioSource.VOICE_COMMUNICATION
                        || s == MediaRecorder.AudioSource.VOICE_RECOGNITION || s == MediaRecorder.AudioSource.UNPROCESSED) return false;
            }
        } catch (Exception ignored) { }
        return true;
    }

    private static byte[] lire(String nom) throws java.io.IOException {
        try (InputStream i = ctx.getAssets().open(nom)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[65536];
            for (int n; (n = i.read(b)) > 0; ) o.write(b, 0, n);
            return o.toByteArray();
        }
    }

    @android.annotation.SuppressLint("MissingPermission")      // vérifiée par permis()
    private static void ouvrir() {
        final AudioRecord m;
        try {
            m = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, Oreille.TAUX, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Oreille.TAUX * 4);
            m.startRecording();
            if (m.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) { rendre(m); refusA = SystemClock.uptimeMillis(); return; }
        } catch (Exception e) { refusA = SystemClock.uptimeMillis(); return; }
        micro = m;
        entendu = donner = false;
        suite = null;
        if (!dejaDit) { dejaDit = true; Journal.note(ctx, "elle attend son nom"); }
        final float seuil = reglage(ctx) == STRICTE ? SEUIL_STRICT : voixApprise(ctx) ? SEUIL_APPRIS : SEUIL_STRICT;      // sans sa voix apprise, jamais le réglage facile
        Thread t = new Thread(() -> ecouter(m, seuil), "veille");
        fil = t;
        t.start();
    }

    // ------------------------------------------------------------------ apprendre sa voix : cinq fois « Nour »
    static final int FOIS = 5;
    private static volatile boolean apprend = false;
    private static java.io.File fichier(Context c) { return new java.io.File(c.getFilesDir(), "voix_nour.bin"); }
    static boolean voixApprise(Context c) { return fichier(c).exists(); }
    static void oublierVoix(Context c) { fermer(); fichier(c).delete(); mot = null; }

    private static float[][] siens(Context c) {
        try (java.io.DataInputStream i = new java.io.DataInputStream(new java.io.BufferedInputStream(new java.io.FileInputStream(fichier(c))))) {
            float[][] v = new float[i.readInt()][];
            for (int k = 0; k < v.length; k++) { v[k] = new float[i.readInt()]; for (int j = 0; j < v[k].length; j++) v[k][j] = i.readFloat(); }
            return v;
        } catch (Exception e) { return null; }
    }

    /** Un bip, elle dit « Nour », cinq fois. Seuls des chiffres sont gardés, dans le téléphone. pas : le numéro à dire ; fin : combien ont été bien entendus. */
    @android.annotation.SuppressLint("MissingPermission")      // vérifiée par permis()
    static void apprendre(final Context c, final java.util.function.IntConsumer pas, final java.util.function.IntConsumer fin) {
        ctx = c.getApplicationContext();
        if (apprend || !permis()) { fin.accept(0); return; }
        apprend = true;
        fermer();
        new Thread(() -> {
            java.util.List<float[]> bons = new java.util.ArrayList<>();
            AudioRecord m = null;
            try {
                Thread.sleep(400);                               // l'écoute d'avant finit de se fermer
                charger();
                m = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, Oreille.TAUX, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Oreille.TAUX * 4);
                m.startRecording();
                byte[] b = new byte[MotNour.PAS * 2];
                short[] s = new short[MotNour.PAS];
                for (int essai = 0; essai < FOIS + 3 && bons.size() < FOIS; essai++) {
                    final int numero = bons.size() + 1;
                    main.post(() -> { pas.accept(numero); Sons.parleVocal(ctx); });
                    float mieux = 0;
                    float[] trait = null;
                    for (int k = 0; k < 40; k++) {               // 3,2 secondes ; les 0,7 premières sont le bip
                        int n = 0;
                        while (n < b.length) { int r = m.read(b, n, b.length - n); if (r <= 0) throw new java.io.IOException("micro " + r); n += r; }
                        for (int i = 0; i < s.length; i++) s[i] = (short) ((b[2 * i] & 0xff) | (b[2 * i + 1] << 8));
                        float note = mot.ajouter(s);
                        if (k > 9 && note > mieux && mot.dernier() != null) { mieux = note; trait = mot.dernier().clone(); }
                    }
                    if (mieux >= 0.15f) bons.add(trait);        // en dessous, ce n'était sans doute pas le mot
                }
                if (bons.size() >= 3) {
                    java.io.File f = fichier(ctx), tmp = new java.io.File(f.getPath() + ".tmp");
                    try (java.io.DataOutputStream o = new java.io.DataOutputStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(tmp)))) {
                        o.writeInt(bons.size());
                        for (float[] v : bons) { o.writeInt(v.length); for (float x : v) o.writeFloat(x); }
                    }
                    if (!tmp.renameTo(f)) bons.clear();
                }
            } catch (Throwable e) { Journal.note(ctx, "apprendre sa voix : " + e.getClass().getSimpleName()); bons.clear(); }
            if (m != null) rendre(m);
            Journal.note(ctx, "apprendre sa voix : " + bons.size() + " « Nour » bien entendus");
            final int n = bons.size();
            main.post(() -> { apprend = false; fin.accept(n); });
        }, "apprendreNour").start();
    }

    private static synchronized void charger() throws Exception {
        if (mot == null) mot = new MotNour(lire("nour/mel.onnx"), lire("nour/emb.onnx"), lire("nour/nour.bin"));
        mot.siens(siens(ctx));
        mot.proche = reglage(ctx) == STRICTE ? MotNour.PROCHE_STRICT : MotNour.PROCHE;
        mot.vider();
    }

    private static volatile MotNour mot = null;                          // un seul, gardé : l'ouvrir prend un moment
    private static void ecouter(AudioRecord m, float seuil) {
        byte[] b = new byte[MotNour.PAS * 2], avant = new byte[b.length], avant2 = new byte[b.length];
        short[] s = new short[MotNour.PAS];
        long presqueA = 0;
        try {
            charger();
            while (micro == m && !donner) {
                int n = 0;
                while (n < b.length && micro == m) { int k = m.read(b, n, b.length - n); if (k <= 0) throw new java.io.IOException("micro " + k); n += k; }
                if (n < b.length) break;
                if (entendu) { synchronized (Veille.class) { if (suite != null) suite.write(b, 0, n); } continue; }
                for (int i = 0; i < s.length; i++) s[i] = (short) ((b[2 * i] & 0xff) | (b[2 * i + 1] << 8));
                final float note = mot.ajouter(s);
                long now = SystemClock.uptimeMillis();
                if (note >= seuil) {
                    synchronized (Veille.class) {
                        suite = new ByteArrayOutputStream();
                        suite.write(avant, 0, n);               // l'ordre commence souvent collé au mot
                        suite.write(b, 0, n);
                    }
                    entenduA = now;
                    entendu = true;
                    main.post(() -> appelee(m, note));
                } else if (note > 0.6f && now - presqueA > 20_000) {
                    presqueA = now;
                    Journal.note(ctx, "presque « Nour » (" + Math.round(note * 100) + " sur 100) : elle ne vient pas");
                }
                byte[] x = avant2; avant2 = avant; avant = x;
                System.arraycopy(b, 0, avant, 0, n);
            }
        } catch (Throwable e) {
            if (micro != m) return;                             // fermé exprès
            refusA = SystemClock.uptimeMillis();
            Journal.note(ctx, "elle n'attend plus son nom : " + e.getClass().getSimpleName());
            if (mot == null) refusA += 3600_000L;               // ce téléphone ne sait pas le faire : inutile d'essayer sans arrêt
            main.post(() -> { if (micro == m) fermer(); });
        }
    }

    /** Le mot a été dit. Fil principal. */
    private static void appelee(AudioRecord m, float note) {
        if (micro != m || !entendu) return;
        if (!libre()) { fermer(); return; }                     // un son du téléphone vient de démarrer, ou un appel arrive : ce n'était pas elle
        Journal.note(ctx, "« Nour » entendu (" + Math.round(note * 100) + " sur 100)");
        Sons.senti(ctx);
        MainActivity e = MainActivity.ecran;
        if (e != null && MainActivity.visible) { e.parNom(false); return; }
        AppuiWhatsApp sv = AppuiWhatsApp.instance;
        if (sv == null) { fermer(); return; }
        MainActivity.peutAllumer(true);
        try {
            sv.startActivity(new Intent(sv, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_NO_ANIMATION)
                    .putExtra(MainActivity.EXTRA_NOM, true));
        } catch (Exception x) { fermer(); }
    }

    /** Nour prend la suite : le micro, et tout ce qui a été dit depuis le mot. null si ce n'est plus la peine. */
    static Reprise prendre() {
        final AudioRecord m = micro;
        final Thread t = fil;
        if (m == null || t == null || !entendu) return null;
        donner = true;
        try { t.join(300); } catch (InterruptedException ignored) { }
        byte[] s;
        synchronized (Veille.class) { s = suite == null ? new byte[0] : suite.toByteArray(); suite = null; }
        micro = null;
        fil = null;
        entendu = donner = false;
        return new Reprise(m, s);
    }

    /** Rend le micro tout de suite. */
    static void fermer() {
        final AudioRecord m = micro;
        final Thread t = fil;
        micro = null;
        fil = null;
        entendu = donner = false;
        synchronized (Veille.class) { suite = null; }
        if (m == null) return;
        try { m.stop(); } catch (Exception ignored) { }
        new Thread(() -> {                                        // le toucher n'attend pas
            if (t != null) try { t.join(500); } catch (InterruptedException ignored) { }
            try { m.release(); } catch (Exception ignored) { }
        }, "veilleFin").start();
    }

    private static void rendre(AudioRecord m) {
        try { m.stop(); } catch (Exception ignored) { }
        try { m.release(); } catch (Exception ignored) { }
    }
}
