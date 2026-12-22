package fr.maman.vocal;

import android.content.Context;
import android.content.SharedPreferences;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Appli de test : heures de prière de la mosquée Assalam (Tourcoing), rappel 10 minutes avant. Marche sans internet.
 * Jours connus : heures publiées par la mosquée. Autres jours : calcul par la position du soleil, réglé sur cette mosquée (quelques minutes d'écart possibles).
 */
class Prieres {

    static final String[] NOMS = {"Fajr", "Dohr", "Asr", "Maghrib", "Isha"};
    private static final String[] SUR = {"du Fajr", "du Dohr", "de l'Asr", "du Maghrib", "de l'Isha"};
    private static final String[] AR = {"الفجر", "الظهر", "العصر", "المغرب", "العشاء"};
    static final int AVANT_MIN = 10, ID = 900_000;
    static final ZoneId ZONE = ZoneId.of("Europe/Paris");
    private static final double LAT = 50.7236, LON = 3.1612;

    /** MM-JJ puis Fajr, lever du soleil, Dohr, Asr, Maghrib, Isha, toujours en heure d'hiver (l'heure d'été est ajoutée après). */
    private static final String[] CONNUES = {
            "12-01 07:04 08:27 12:42 14:27 16:48 18:09",
            "12-02 07:05 08:28 12:43 14:26 16:48 18:09",
            "12-03 07:07 08:30 12:43 14:26 16:47 18:08",
            "12-04 07:08 08:31 12:43 14:26 16:47 18:08",
            "12-05 07:09 08:32 12:44 14:25 16:46 18:08",
            "12-06 07:10 08:33 12:44 14:25 16:46 18:07",
            "12-07 07:11 08:35 12:45 14:25 16:46 18:07",
            "12-08 07:12 08:36 12:45 14:25 16:45 18:07",
            "12-09 07:13 08:37 12:46 14:24 16:45 18:07",
            "12-10 07:14 08:38 12:46 14:24 16:45 18:07",
            "12-11 07:15 08:39 12:47 14:24 16:45 18:07",
            "12-12 07:16 08:40 12:47 14:24 16:45 18:07",
            "12-13 07:16 08:41 12:47 14:24 16:45 18:07",
            "12-14 07:17 08:42 12:48 14:24 16:45 18:07",
            "12-15 07:18 08:43 12:48 14:24 16:45 18:08",
            "12-16 07:19 08:43 12:49 14:25 16:45 18:08",
            "12-17 07:19 08:44 12:49 14:25 16:46 18:08",
            "12-18 07:20 08:45 12:50 14:25 16:46 18:09",
            "12-19 07:21 08:45 12:50 14:25 16:46 18:09",
            "12-20 07:21 08:46 12:51 14:25 16:47 18:09",
            "12-21 07:22 08:47 12:51 14:26 16:47 18:10",
            "12-22 07:22 08:47 12:52 14:26 16:48 18:10",
            "12-23 07:23 08:48 12:52 14:27 16:48 18:11",
            "12-24 07:23 08:48 12:53 14:27 16:49 18:12",
            "12-25 07:24 08:48 12:53 14:28 16:50 18:12",
            "12-26 07:24 08:49 12:54 14:28 16:50 18:13",
            "12-27 07:24 08:49 12:54 14:29 16:51 18:14",
            "12-28 07:25 08:49 12:55 14:29 16:52 18:14",
            "12-29 07:25 08:49 12:55 14:30 16:53 18:15",
            "12-30 07:25 08:49 12:56 14:31 16:54 18:16",
            "12-31 07:25 08:49 12:56 14:32 16:55 18:17",
            "01-01 07:25 08:49 12:57 14:33 16:56 18:18",
            "01-02 07:25 08:49 12:57 14:33 16:57 18:19",
            "01-03 07:25 08:49 12:58 14:34 16:58 18:20",
            "01-04 07:25 08:49 12:58 14:35 16:59 18:21",
            "01-05 07:25 08:48 12:59 14:36 17:00 18:22",
            "01-06 07:25 08:48 12:59 14:37 17:02 18:23",
            "01-07 07:25 08:48 13:00 14:38 17:03 18:24",
            "01-08 07:24 08:47 13:00 14:39 17:04 18:25",
            "01-09 07:24 08:47 13:00 14:40 17:05 18:26",
            "01-10 07:24 08:46 13:01 14:41 17:07 18:27",
            "01-11 07:23 08:46 13:01 14:42 17:08 18:29",
            "01-12 07:23 08:45 13:02 14:43 17:10 18:30",
            "01-13 07:22 08:44 13:02 14:45 17:11 18:31",
            "01-14 07:22 08:44 13:02 14:46 17:13 18:32",
            "01-15 07:21 08:43 13:03 14:47 17:14 18:34",
            "01-16 07:21 08:42 13:03 14:48 17:16 18:35",
            "01-17 07:20 08:41 13:03 14:49 17:17 18:36",
            "01-18 07:19 08:40 13:04 14:51 17:19 18:38",
            "01-19 07:19 08:39 13:04 14:52 17:20 18:39",
            "01-20 07:18 08:38 13:04 14:53 17:22 18:40",
            "01-21 07:17 08:37 13:05 14:55 17:24 18:42",
            "01-22 07:16 08:36 13:05 14:56 17:25 18:43",
            "01-23 07:15 08:35 13:05 14:57 17:27 18:45",
            "01-24 07:14 08:34 13:05 14:59 17:28 18:46",
            "01-25 07:13 08:33 13:06 15:00 17:30 18:48",
            "01-26 07:12 08:32 13:06 15:01 17:32 18:49",
            "01-27 07:11 08:30 13:06 15:03 17:34 18:51",
            "01-28 07:10 08:29 13:06 15:04 17:35 18:52",
            "01-29 07:09 08:28 13:06 15:06 17:37 18:54",
            "01-30 07:08 08:26 13:07 15:07 17:39 18:55",
            "01-31 07:07 08:25 13:07 15:08 17:41 18:57",
    };
    private static final Map<String, int[]> TABLE = new HashMap<>();
    static {
        for (String l : CONNUES) {
            String[] p = l.split(" ");
            int[] v = new int[5];
            for (int i = 0, k = 1; k < 7; k++) if (k != 2) v[i++] = Integer.parseInt(p[k].substring(0, 2)) * 60 + Integer.parseInt(p[k].substring(3));
            TABLE.put(p[0], v);
        }
    }

    static boolean exact(LocalDate d) { return TABLE.containsKey(String.format(java.util.Locale.ROOT, "%02d-%02d", d.getMonthValue(), d.getDayOfMonth())); }

    /** Les 5 prières du jour. */
    static ZonedDateTime[] duJour(LocalDate d) {
        int[] m = TABLE.get(String.format(java.util.Locale.ROOT, "%02d-%02d", d.getMonthValue(), d.getDayOfMonth()));
        if (m == null) m = calcul(d);
        ZonedDateTime[] r = new ZonedDateTime[5];
        for (int i = 0; i < 5; i++)
            r[i] = LocalDateTime.of(d, java.time.LocalTime.MIDNIGHT).plusMinutes(m[i]).atOffset(java.time.ZoneOffset.ofHours(1)).atZoneSameInstant(ZONE);
        return r;
    }

    // ------------------------------------------------------------------ calcul (heure d'hiver, en minutes)
    static int[] calcul(LocalDate d) {
        double jd = d.toEpochDay() + 2440587.5 - LON / 360;
        double lever = angle(jd, 0.833, 7, -1), midi = 12 - soleil(jd + 0.5)[1];
        double fajr = angle(jd, 12.5, 6, -1), isha = angle(jd, 12.5, 18, 1);
        fajr = Double.isNaN(fajr) ? lever - 1.4 : Math.max(fajr, lever - 1.4);
        double maghrib = angle(jd, 0.833, 17, 1);
        if (Double.isNaN(isha)) isha = maghrib + 1.9;
        double[] h = {fajr, midi + 0.1, asr(jd), maghrib + 0.05, isha};
        int[] m = new int[5];
        for (int i = 0; i < 5; i++) m[i] = (int) Math.round((h[i] + 1 - LON / 15) * 60);
        return m;
    }

    /** Déclinaison (radians) et équation du temps (heures). */
    private static double[] soleil(double jd) {
        double n = jd - 2451545.0;
        double g = Math.toRadians((357.529 + 0.98560028 * n) % 360), q = (280.459 + 0.98564736 * n) % 360;
        double l = Math.toRadians(q + 1.915 * Math.sin(g) + 0.020 * Math.sin(2 * g)), e = Math.toRadians(23.439 - 0.00000036 * n);
        double ra = Math.toDegrees(Math.atan2(Math.cos(e) * Math.sin(l), Math.cos(l))) / 15;
        double eq = (q / 15 - ra) % 24;
        while (eq > 12) eq -= 24;
        while (eq < -12) eq += 24;
        return new double[]{Math.asin(Math.sin(e) * Math.sin(l)), eq};
    }

    private static double heure(double[] s, double alt, int sens) {
        double la = Math.toRadians(LAT);
        double c = (Math.sin(Math.toRadians(alt)) - Math.sin(s[0]) * Math.sin(la)) / (Math.cos(s[0]) * Math.cos(la));
        return 12 - s[1] + sens * Math.toDegrees(Math.acos(c)) / 15;       // NaN : le soleil ne descend pas assez
    }
    private static double angle(double jd, double sous, double debut, int sens) {
        double x = debut;
        for (int i = 0; i < 4; i++) x = heure(soleil(jd + x / 24), -sous, sens);
        return x;
    }
    private static double asr(double jd) {
        double x = 14;
        for (int i = 0; i < 4; i++) {
            double[] s = soleil(jd + x / 24);
            x = heure(s, Math.toDegrees(Math.atan(1 / (1 + Math.tan(Math.abs(Math.toRadians(LAT) - s[0]))))), 1);
        }
        return x;
    }

    // ------------------------------------------------------------------ réglages du fils
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("prieres", Context.MODE_PRIVATE); }
    /** 0 à 4 : une prière ; 5 : le redire aussi à l'heure exacte. */
    static boolean active(Context c, int i) { return prefs(c).getBoolean("p" + i, i < 5); }
    static void activer(Context c, int i, boolean oui) { prefs(c).edit().putBoolean("p" + i, oui).commit(); }

    // ------------------------------------------------------------------ prochain rappel
    /** {heure de la sonnerie, heure de la prière, numéro} ou null. actives : 6 cases. */
    static long[] prochain(ZonedDateTime maintenant, boolean[] actives) {
        long now = maintenant.toInstant().toEpochMilli(), meilleur = Long.MAX_VALUE;
        long[] r = null;
        LocalDate d = maintenant.withZoneSameInstant(ZONE).toLocalDate();
        for (int j = -1; j < 3; j++) {                                      // -1 : en été, l'Isha tombe après minuit
            ZonedDateTime[] t = duJour(d.plusDays(j));
            for (int i = 0; i < 5; i++) {
                if (!actives[i]) continue;
                long p = t[i].toInstant().toEpochMilli();
                for (int k = 0; k < (actives[5] ? 2 : 1); k++) {
                    long s = k == 0 ? p - AVANT_MIN * 60_000L : p;
                    if (s > now && s < meilleur) { meilleur = s; r = new long[]{s, p, i}; }
                }
            }
        }
        return r;
    }

    static void programmer(Context c) {
        if (!BuildConfig.ESSAI) return;
        boolean[] a = new boolean[6];
        for (int i = 0; i < 6; i++) a[i] = active(c, i);
        long[] q = prochain(ZonedDateTime.now(), a);
        if (q == null) { Rappels.annuler(c, ID); return; }
        Rappels.programmerA(c, q[0], rappel(q[1], (int) q[2]));
    }

    static Rappels.R rappel(long heure, int i) {
        Rappels.R r = new Rappels.R();
        r.id = ID; r.priere = heure; r.numero = i;
        r.quoi = "la prière " + SUR[i];
        return r;
    }

    /** La phrase au moment où elle est dite. Faux : c'est passé depuis trop longtemps, on ne dit rien. */
    static boolean preparer(Rappels.R r, long now) {
        long reste = Math.round((r.priere - now) / 60_000.0);
        if (reste < -10) return false;
        String quand = reste > 1 ? "dans " + reste + " minutes" : reste == 1 ? "dans 1 minute" : "maintenant";
        r.quoi = "c'est l'heure de la prière " + SUR[r.numero] + " " + quand;
        r.quoiAr = "صلاة " + AR[r.numero] + (reste > 1 ? " بعد " + reste + " دقايق" : reste == 1 ? " بعد دقيقة" : " دروك");
        return true;
    }

    /** Pour Sofia et pour le menu. */
    static String texte(ZonedDateTime maintenant) {
        ZonedDateTime m = maintenant.withZoneSameInstant(ZONE);
        StringBuilder s = new StringBuilder();
        for (int j = 0; j < 2; j++) {
            ZonedDateTime[] t = duJour(m.toLocalDate().plusDays(j));
            s.append(j == 0 ? "Aujourd'hui : " : " Demain : ");
            for (int i = 0; i < 5; i++) s.append(NOMS[i]).append(' ').append(hm(t[i])).append(i < 4 ? ", " : ".");
        }
        long[] q = prochainePriere(m);
        long min = (q[0] - m.toInstant().toEpochMilli() + 59_999) / 60_000;
        s.append(" Prochaine prière : ").append(NOMS[(int) q[1]]).append(" à ").append(hm(java.time.Instant.ofEpochMilli(q[0]).atZone(ZONE)))
                .append(", dans ").append(min >= 60 ? min / 60 + " h " + min % 60 + " min" : min + " min").append('.');
        return s.toString();
    }
    static String hm(ZonedDateTime t) { return String.format(java.util.Locale.ROOT, "%02d:%02d", t.getHour(), t.getMinute()); }

    private static long[] prochainePriere(ZonedDateTime m) {
        long now = m.toInstant().toEpochMilli();
        for (int j = -1; j < 3; j++) {
            ZonedDateTime[] t = duJour(m.toLocalDate().plusDays(j));
            for (int i = 0; i < 5; i++) if (t[i].toInstant().toEpochMilli() > now) return new long[]{t[i].toInstant().toEpochMilli(), i};
        }
        return new long[]{now, 0};
    }
}
