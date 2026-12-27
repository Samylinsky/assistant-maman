package fr.maman.vocal;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Les réglages de Nour dans un fichier choisi par le fils (téléphone ou Drive), pour les remettre après une réinstallation.
 * Le fichier contient la clé Gemini et ce que la famille a écrit : l'application ne l'envoie nulle part elle-même.
 */
final class Sauvegarde {
    private Sauvegarde() { }

    static final int CREER = 71, OUVRIR = 72;
    static final String NOM = "Nour-reglages.json";
    /** Pas gardés : les pannes du moment, les compteurs de messages, le salut du jour. */
    static final String[] FICHIERS = {"batterie", "chaines", "conversation", "coran", "dztv", "ecran", "ia", "prieres", "rappels", "tasbih", "tv_admin", "voile", "voix"};
    private static final long JOUR = 24 * 3600_000L;

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("sauvegarde", Context.MODE_PRIVATE); }

    // ------------------------------------------------------------------ sans Android : testé automatiquement
    static JSONObject versJson(Map<String, ?> valeurs) throws JSONException {
        JSONObject o = new JSONObject();
        for (Map.Entry<String, ?> e : valeurs.entrySet()) {
            Object v = e.getValue();
            String type = v instanceof Boolean ? "b" : v instanceof Integer ? "i" : v instanceof Long ? "l" : v instanceof String ? "s" : null;
            if (type != null) o.put(e.getKey(), new JSONObject().put("t", type).put("v", type.equals("l") ? String.valueOf(v) : v));
        }
        return o;
    }
    /** La valeur, dans son vrai type ; null si elle est illisible. */
    static Object valeur(JSONObject o) {
        if (o == null) return null;
        try {
            switch (o.optString("t")) {
                case "b": return o.getBoolean("v");
                case "i": return o.getInt("v");
                case "l": return Long.parseLong(o.getString("v"));
                case "s": return o.getString("v");
                default: return null;
            }
        } catch (Exception e) { return null; }
    }

    // ------------------------------------------------------------------ le fichier
    private static String tout(Context c) throws JSONException {
        JSONObject f = new JSONObject();
        for (String n : FICHIERS) {
            Map<String, ?> m = new java.util.HashMap<>(c.getSharedPreferences(n, Context.MODE_PRIVATE).getAll());
            if (n.equals("conversation")) m.remove("memoire");               // ce qui vient d'être dit n'est pas un réglage
            f.put(n, versJson(m));
        }
        return new JSONObject().put("nour", 1).put("reglages", f).toString();
    }

    static boolean ecrire(Context c, Uri u) {
        try {
            byte[] b = tout(c).getBytes(StandardCharsets.UTF_8);
            try (OutputStream o = c.getContentResolver().openOutputStream(u, "wt")) {
                if (o == null) return false;
                o.write(b);
            }
            retenir(c, u);
            prefs(c).edit().putLong("faite", System.currentTimeMillis()).apply();
            return true;
        } catch (Exception e) { return false; }
    }

    /** Remet les réglages. Le fichier est lu en entier avant de toucher à quoi que ce soit. */
    static boolean lire(Context c, Uri u) {
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            try (InputStream i = c.getContentResolver().openInputStream(u)) {
                if (i == null) return false;
                byte[] b = new byte[8192];
                int n;
                while ((n = i.read(b)) > 0) { o.write(b, 0, n); if (o.size() > 5_000_000) return false; }
            }
            JSONObject t = new JSONObject(o.toString("UTF-8"));
            JSONObject f = t.optJSONObject("reglages");
            if (t.optInt("nour") != 1 || f == null) return false;
            for (String n : FICHIERS) {
                JSONObject x = f.optJSONObject(n);
                if (x == null) continue;
                SharedPreferences.Editor e = c.getSharedPreferences(n, Context.MODE_PRIVATE).edit();
                for (java.util.Iterator<String> k = x.keys(); k.hasNext(); ) {
                    String cle = k.next();
                    Object v = valeur(x.optJSONObject(cle));
                    if (v instanceof Boolean) e.putBoolean(cle, (Boolean) v);
                    else if (v instanceof Integer) e.putInt(cle, (Integer) v);
                    else if (v instanceof Long) e.putLong(cle, (Long) v);
                    else if (v instanceof String) e.putString(cle, (String) v);
                }
                e.commit();
            }
            retenir(c, u);
            prefs(c).edit().putLong("faite", System.currentTimeMillis()).apply();
            return true;
        } catch (Exception e) { return false; }
    }

    private static void retenir(Context c, Uri u) {
        try {
            c.getContentResolver().takePersistableUriPermission(u, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION | android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (Exception ignored) { }
        prefs(c).edit().putString("uri", u.toString()).apply();
    }

    static boolean existe(Context c) { return prefs(c).contains("uri"); }

    /** Une fois par jour, le même fichier est mis à jour, sans rien demander. */
    static void chaqueJour(Context ctx) {
        final Context c = ctx.getApplicationContext();
        final String u = prefs(c).getString("uri", "");
        if (u.isEmpty() || System.currentTimeMillis() - prefs(c).getLong("faite", 0) < JOUR) return;
        if (c.getSharedPreferences("ia", Context.MODE_PRIVATE).getString("cle", "").isEmpty()) return;      // rien à garder : on n'écrase pas une bonne sauvegarde
        new Thread(() -> { if (!ecrire(c, Uri.parse(u))) Journal.note(c, "la sauvegarde des réglages n'a pas pu être mise à jour"); }).start();
    }
}
