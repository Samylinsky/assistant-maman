package fr.maman.vocal;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Appli de test : la boîte noire de Nour. Ce que l'application a fait, à la seconde près, pour comprendre une panne sur le vrai téléphone.
 * Jamais ce que Hajja a dit, jamais un nom ni un numéro. Elle reste dans le téléphone ; le fils peut la lire et la copier (menu du fils).
 */
final class Journal {
    private Journal() { }

    private static final int GARDER = 400;
    private static final ExecutorService fil = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "journal"); t.setPriority(Thread.MIN_PRIORITY); t.setDaemon(true); return t; });
    private static File fichier(Context c) { return new File(c.getFilesDir(), "journal.txt"); }

    static void note(Context c, String t) {
        if (!BuildConfig.ESSAI) return;
        Log.i("VoileNour", t);
        if (c == null) return;
        final File f = fichier(c.getApplicationContext());
        final String ligne = new java.text.SimpleDateFormat("dd/MM HH:mm:ss.S", java.util.Locale.FRANCE).format(new java.util.Date()) + "  " + t + "\n";
        fil.execute(() -> {
            try (FileOutputStream o = new FileOutputStream(f, true)) { o.write(ligne.getBytes(StandardCharsets.UTF_8)); } catch (Exception ignored) { }
            if (f.length() > 90_000) try {                      // on garde seulement les dernières lignes
                List<String> l = Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);
                Files.write(f.toPath(), l.subList(Math.max(0, l.size() - GARDER), l.size()), StandardCharsets.UTF_8);
            } catch (Exception e) { f.delete(); }
        });
    }

    /** Les dernières lignes, la plus récente en premier. */
    static String lire(Context c, int combien) {
        try {
            List<String> l = Files.readAllLines(fichier(c).toPath(), StandardCharsets.UTF_8);
            StringBuilder s = new StringBuilder();
            for (int i = l.size() - 1; i >= 0 && i >= l.size() - combien; i--) s.append(l.get(i)).append('\n');
            return s.toString();
        } catch (Exception e) { return ""; }
    }
}
