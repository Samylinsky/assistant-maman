package fr.maman.vocal;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Parcelable;
import android.provider.CallLog;
import android.service.notification.StatusBarNotification;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Appli de test : les messages reçus (SMS, et WhatsApp tant qu'ils sont dans les notifications) et les appels manqués.
 * Le texte des messages ne quitte jamais le téléphone : il n'est ni envoyé à Google, ni écrit dans le journal, ni gardé.
 */
final class Messages {
    private Messages() { }

    static final class Msg {
        String de, texte, groupe = "";
        long quand;
        boolean wa;
    }

    static final int AU_PLUS = 6;
    private static final long JOUR = 24 * 3600_000L;
    private static final String WA = "com.whatsapp";

    private static android.content.SharedPreferences prefs(Context c) { return c.getSharedPreferences("messages", Context.MODE_PRIVATE); }

    /** Jusqu'où les messages ont déjà été lus à voix haute. */
    static void lu(Context c, Msg m) {
        String k = m.wa ? "wa" : "sms";
        if (m.quand > prefs(c).getLong(k, 0)) prefs(c).edit().putLong(k, m.quand).apply();
    }

    /** Les messages pas encore lus, du plus ancien au plus récent. encore : aussi ceux qui ont déjà été lus. nom : d'un numéro vers un nom du répertoire, ou null. */
    static List<Msg> recus(Context c, boolean sms, boolean wa, boolean encore, Function<String, String> nom) {
        List<Msg> l = new ArrayList<>();
        if (sms) l.addAll(sms(c, encore, nom));
        if (wa || sms) for (Msg m : notifications(c, wa, sms)) {
            if (!encore && m.quand <= prefs(c).getLong(m.wa ? "wa" : "sms", 0)) continue;
            boolean deja = false;                              // un SMS est aussi dans les notifications : une seule fois
            for (Msg x : l) if (x.wa == m.wa && x.texte.trim().equals(m.texte.trim()) && (m.wa ? x.quand == m.quand : Math.abs(x.quand - m.quand) < 10 * 60_000L)) deja = true;
            if (!deja) l.add(m);
        }
        l.sort((x, y) -> Long.compare(x.quand, y.quand));
        return l;
    }

    private static List<Msg> sms(Context c, boolean encore, Function<String, String> nom) {
        List<Msg> l = new ArrayList<>();
        long apres = Math.max(encore ? 0 : prefs(c).getLong("sms", 0), System.currentTimeMillis() - (encore ? 7 : 3) * JOUR);
        try (Cursor q = c.getContentResolver().query(Uri.parse("content://sms/inbox"), new String[]{"address", "body", "date"}, "date > ?", new String[]{"" + apres}, "date DESC")) {
            while (q != null && q.moveToNext() && l.size() < 20) {
                Msg m = new Msg();
                String de = q.getString(0), t = q.getString(1);
                if (t == null || t.trim().isEmpty()) continue;
                m.de = expediteur(de, nom);
                m.texte = t;
                m.quand = q.getLong(2);
                l.add(m);
            }
        } catch (Exception ignored) { }
        return l;
    }

    static String expediteur(String de, Function<String, String> nom) {
        String n = de == null ? null : nom.apply(de);
        if (n != null) return n;
        return de != null && de.matches(".*\\p{L}.*") ? de : "un numéro inconnu";
    }

    /** WhatsApp, et les messages de l'application de SMS qui ne sont pas de vrais SMS (« chat », RCS). */
    private static List<Msg> notifications(Context c, boolean wa, boolean sms) {
        List<Msg> l = new ArrayList<>();
        String appliSms = null;
        try { appliSms = android.provider.Telephony.Sms.getDefaultSmsPackage(c); } catch (Exception ignored) { }
        for (StatusBarNotification s : Notifs.actives()) {
            boolean w = s.getPackageName().startsWith(WA);
            if (!(w && wa || !w && sms && s.getPackageName().equals(appliSms))) continue;
            Bundle x = s.getNotification().extras;
            Parcelable[] morceaux = x == null ? null : x.getParcelableArray("android.messages");
            if (morceaux == null || (s.getNotification().flags & android.app.Notification.FLAG_GROUP_SUMMARY) != 0) continue;
            CharSequence titre = x.getCharSequence("android.conversationTitle");
            if (titre == null) titre = x.getCharSequence("android.title");
            boolean groupe = x.getBoolean("android.isGroupConversation", false);
            for (Parcelable p : morceaux) {
                if (!(p instanceof Bundle)) continue;
                Bundle b = (Bundle) p;
                CharSequence t = b.getCharSequence("text"), de = b.getCharSequence("sender");
                if (de == null && android.os.Build.VERSION.SDK_INT >= 28) { android.app.Person q = b.getParcelable("sender_person"); if (q != null) de = q.getName(); }
                if (t == null || de == null) continue;         // sans expéditeur : c'est elle qui l'a écrit
                Msg m = new Msg();
                m.wa = w;
                m.de = nomPropre(de.toString());
                m.texte = t.toString();
                m.quand = b.getLong("time");
                if (groupe && titre != null) m.groupe = nomPropre(titre.toString());
                l.add(m);
            }
        }
        return l;
    }

    /** « Famille (3 messages) » → « Famille ». */
    static String nomPropre(String s) { return s.replaceAll("\\s*\\(\\d+ [^)]*\\)\\s*:?\\s*$", "").trim(); }

    /** Ce que la voix du téléphone annonce avant le texte. */
    static String annonce(Msg m, ZoneId z, long maintenant) {
        return (m.wa ? "Message WhatsApp de " : "SMS de ") + m.de + (m.groupe.isEmpty() ? "" : ", dans le groupe " + m.groupe) + ", " + quand(m.quand, z, maintenant) + ".";
    }

    /** Un texte que l'on peut dire : pas d'adresse internet, pas de dessins, pas trop long. */
    static String aDire(Msg m) {
        String t = m.texte.trim();
        String n = MainActivity.norm(t);
        if (m.wa && (t.startsWith("🎤") || n.startsWith(" message vocal ") || n.startsWith(" voice message "))) return "C'est un message vocal. Je ne peux pas encore l'ouvrir.";
        t = t.replaceAll("https?://\\S+", " un lien ").replaceAll("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{FE0F}\\x{200D}]", " ").replaceAll("\\s+", " ").trim();
        if (t.isEmpty()) return "Il y a seulement un petit dessin.";
        return t.length() > 700 ? t.substring(0, 700) + "… Le message est long, je m'arrête là." : t;
    }

    /** Écrit surtout en lettres arabes ? */
    static boolean arabe(String t) {
        int a = 0, l = 0;
        for (int i = 0; i < t.length(); i++) { char k = t.charAt(i); if (k >= 0x600 && k <= 0x6FF) a++; else if (Character.isLetter(k)) l++; }
        return a > l;
    }

    static String quand(long t, ZoneId z, long maintenant) {
        ZonedDateTime d = Instant.ofEpochMilli(t).atZone(z);
        LocalDate auj = Instant.ofEpochMilli(maintenant).atZone(z).toLocalDate();
        String h = "à " + d.getHour() + " h" + (d.getMinute() == 0 ? "" : " " + String.format(Locale.FRANCE, "%02d", d.getMinute()));
        if (d.toLocalDate().equals(auj)) return h;
        if (d.toLocalDate().equals(auj.minusDays(1))) return "hier " + h;
        return d.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRANCE)) + " " + h;
    }

    // ------------------------------------------------------------------ appels manqués
    /** Ce que Nour peut dire des appels manqués : un nom et une heure, jamais un numéro. */
    static String appelsManques(Context c, boolean journal, Function<String, String> nom) {
        long maintenant = System.currentTimeMillis(), dits = prefs(c).getLong("appels", 0), dernier = dits;
        ZoneId z = ZoneId.systemDefault();
        List<String> neufs = new ArrayList<>(), avant = new ArrayList<>();
        if (journal) try (Cursor q = c.getContentResolver().query(CallLog.Calls.CONTENT_URI, new String[]{CallLog.Calls.NUMBER, CallLog.Calls.DATE},
                CallLog.Calls.TYPE + " = ? AND " + CallLog.Calls.DATE + " > ?", new String[]{"" + CallLog.Calls.MISSED_TYPE, "" + (maintenant - 7 * JOUR)}, CallLog.Calls.DATE + " DESC")) {
            while (q != null && q.moveToNext()) {
                String n = q.getString(0), qui = n == null || n.isEmpty() ? null : nom.apply(n);
                long t = q.getLong(1);
                String x = (qui == null ? "un numéro qui n'est pas dans ses contacts" : qui) + " (appel normal, " + quand(t, z, maintenant) + ")";
                if (t > dits) { if (neufs.size() < 10) neufs.add(x); } else if (avant.size() < 2) avant.add(x);
                dernier = Math.max(dernier, t);
            }
        } catch (Exception ignored) { }
        for (StatusBarNotification s : Notifs.actives()) {
            if (!s.getPackageName().startsWith(WA)) continue;
            android.app.Notification n = s.getNotification();
            if (n.extras == null || (n.flags & android.app.Notification.FLAG_GROUP_SUMMARY) != 0) continue;
            CharSequence titre = n.extras.getCharSequence("android.title"), texte = n.extras.getCharSequence("android.text");
            if (!manque(titre, texte) || n.extras.getParcelableArray("android.messages") != null) continue;
            String x = titre + ", " + texte + " (WhatsApp, " + quand(s.getPostTime(), z, maintenant) + ")";
            if (s.getPostTime() > dits) neufs.add(x); else if (avant.size() < 4) avant.add(x);
            dernier = Math.max(dernier, s.getPostTime());
        }
        prefs(c).edit().putLong("appels", dernier).apply();
        String r = neufs.isEmpty() ? "Aucun nouvel appel manqué." : "Nouveaux appels manqués, du plus récent au plus ancien : " + String.join(" ; ", neufs) + ".";
        if (neufs.isEmpty() && !avant.isEmpty()) r += " Déjà dits avant : " + String.join(" ; ", avant) + ".";
        return r;
    }

    static boolean manque(CharSequence titre, CharSequence texte) {
        String t = MainActivity.norm(titre + " " + texte);
        return (t.contains(" appel") && t.contains(" manque")) || t.contains(" missed ") && t.contains(" call");
    }

    /** Un numéro qui peut recevoir un SMS : tout sauf un fixe français. */
    static boolean portable(String tel) {
        if (tel == null) return false;
        String n = tel.replaceAll("[^0-9+]", "");
        if (n.startsWith("+33")) n = "0" + n.substring(3);
        else if (n.startsWith("0033")) n = "0" + n.substring(4);
        if (n.length() < 8) return false;
        return n.startsWith("+") || n.startsWith("00") || n.startsWith("06") || n.startsWith("07");
    }
}
