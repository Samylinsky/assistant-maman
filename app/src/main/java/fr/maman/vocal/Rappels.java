package fr.maman.vocal;

import android.annotation.SuppressLint;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/** Appli de test : les rappels (médicaments, rendez-vous). Gardés dans le téléphone, ils sonnent sans internet. */
class Rappels {

    static final String ACTION = "fr.maman.vocal.RAPPEL";
    static final int REPETER_MIN = 10, SONNERIES_MAX = 3;

    static class R {
        int id, h, m, numero;
        long priere = 0;                // heure de la prière (ms) ; 0 = rappel ordinaire
        String quoi = "", quoiAr = "";
        String date = "";               // vide = tous les jours, sinon AAAA-MM-JJ

        JSONObject json() throws org.json.JSONException {
            return new JSONObject().put("id", id).put("h", h).put("m", m).put("quoi", quoi).put("ar", quoiAr).put("date", date).put("priere", priere).put("numero", numero);
        }
        static R de(JSONObject o) {
            R r = new R();
            r.id = o.optInt("id"); r.h = o.optInt("h"); r.m = o.optInt("m");
            r.quoi = o.optString("quoi", ""); r.quoiAr = o.optString("ar", ""); r.date = o.optString("date", ""); r.priere = o.optLong("priere", 0); r.numero = o.optInt("numero", 0);
            return r;
        }
        String phrase() {
            return quoi + ", " + (date.isEmpty() ? "tous les jours" : "le " + date) + " à " + h + " h " + (m < 10 ? "0" : "") + m;
        }
    }

    // ------------------------------------------------------------------ calculs (testés automatiquement)
    /** « 16:00 », « 16h », « 8 h 30 » → {16, 0}. null si ce n'est pas une heure. */
    static int[] heure(String s) {
        java.util.regex.Matcher x = java.util.regex.Pattern.compile("^\\s*(\\d{1,2})\\s*(?:[:hH]\\s*(\\d{1,2})?)?\\s*$").matcher(s == null ? "" : s);
        if (!x.find()) return null;
        int h = Integer.parseInt(x.group(1)), m = x.group(2) == null ? 0 : Integer.parseInt(x.group(2));
        return h > 23 || m > 59 ? null : new int[]{h, m};
    }

    /** Prochaine sonnerie (ms), ou -1 si la date est passée ou illisible. */
    static long prochain(R r, ZonedDateTime maintenant) {
        try {
            ZoneId z = maintenant.getZone();
            LocalTime t = LocalTime.of(r.h, r.m);
            LocalDate jour = r.date.isEmpty() ? maintenant.toLocalDate() : LocalDate.parse(r.date);
            ZonedDateTime q = ZonedDateTime.of(jour, t, z);
            if (!q.isAfter(maintenant)) {
                if (!r.date.isEmpty()) return -1;
                q = ZonedDateTime.of(jour.plusDays(1), t, z);
            }
            return q.toInstant().toEpochMilli();
        } catch (Exception e) { return -1; }
    }

    // ------------------------------------------------------------------ liste gardée dans le téléphone
    private static android.content.SharedPreferences prefs(Context c) { return c.getSharedPreferences("rappels", Context.MODE_PRIVATE); }

    static synchronized List<R> liste(Context c) {
        List<R> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("liste", "[]"));
            for (int i = 0; i < a.length(); i++) l.add(R.de(a.getJSONObject(i)));
        } catch (Exception ignored) { }
        return l;
    }

    private static void garder(Context c, List<R> l) {
        JSONArray a = new JSONArray();
        try { for (R r : l) a.put(r.json()); } catch (Exception ignored) { }
        prefs(c).edit().putString("liste", a.toString()).commit();
    }

    /** Ajoute et programme. Faux si l'heure est déjà passée ou si le téléphone refuse. */
    static synchronized boolean ajouter(Context c, R r) {
        if (prochain(r, ZonedDateTime.now()) < 0) return false;
        int n = prefs(c).getInt("numero", 0) + 1;
        prefs(c).edit().putInt("numero", n).commit();
        r.id = n;
        if (!programmer(c, r)) return false;
        List<R> l = liste(c);
        l.add(r);
        garder(c, l);
        return true;
    }

    static synchronized void supprimer(Context c, int id) {
        List<R> l = liste(c);
        l.removeIf(r -> r.id == id);
        garder(c, l);
        annuler(c, id);
    }

    static boolean programmerA(Context c, long quand, R r) { return alarme(c, quand, intention(c, r, 1, false)); }

    static void annuler(Context c, int id) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        R vide = new R(); vide.id = id;
        am.cancel(intention(c, vide, 1, false));
        am.cancel(intention(c, vide, 1, true));
    }

    /** Après un redémarrage, une mise à jour ou un changement d'heure : on reprogramme tout. */
    static void programmerTout(Context c) {
        Prieres.programmer(c);
        for (R r : liste(c)) if (prochain(r, ZonedDateTime.now()) < 0) supprimer(c, r.id); else programmer(c, r);
    }

    static boolean programmer(Context c, R r) {
        long quand = prochain(r, ZonedDateTime.now());
        return quand > 0 && alarme(c, quand, intention(c, r, 1, false));
    }

    /** Elle n'a pas répondu (ou elle est au téléphone) : on redira dans quelques minutes. */
    static void redire(Context c, R r, int essai, int minutes) {
        alarme(c, System.currentTimeMillis() + minutes * 60_000L, intention(c, r, essai, true));
    }

    static void annulerRedite(Context c, R r) {
        ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(intention(c, r, 1, true));
    }

    private static PendingIntent intention(Context c, R r, int essai, boolean redite) {
        Intent i = new Intent(c, RappelReceiver.class).setAction(ACTION);
        try { i.putExtra("rappel", r.json().toString()); } catch (Exception ignored) { }
        i.putExtra("essai", essai).putExtra("redite", redite);
        return PendingIntent.getBroadcast(c, r.id * 2 + (redite ? 1 : 0), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Alarme « réveil » : elle sonne à l'heure même si le téléphone est en veille. */
    @SuppressLint({"ScheduleExactAlarm", "MissingPermission"})      // permissions dans src/essai/AndroidManifest.xml
    private static boolean alarme(Context c, long quand, PendingIntent p) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) return false;
            PendingIntent voir = PendingIntent.getActivity(c, 3, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(quand, voir), p);
            return true;
        } catch (Exception e) { return false; }
    }
}
