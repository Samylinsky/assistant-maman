package fr.maman.vocal;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Ce que Nour dit quand on appuie sur elle (Samy, 28 décembre 2026) : vibration, phrase, puis le son « parlez ».
 * Premier appui du jour : « Salam alaykoum, Hajja ». Ensuite : « Naâm, Hajja ? ». Moins de deux minutes après, ou pendant une vidéo, la télé ou le Coran : seulement le son.
 */
final class Accueil {
    private Accueil() { }

    static final String SALAM = "Salam alaykoum, Hajja.", NAAM_HAJJA = "Naâm, Hajja ?", NAAM = "Naâm ?";
    static final int AVEC_NOM = 0, SANS_NOM = 1, SON_SEUL = 2;
    static final long RECENT_MS = 2 * 60_000L;

    /** Ce qu'on envoie à la voix : en lettres arabes, sinon elle le lit à la française. */
    static String enArabe(String t) {
        return SALAM.equals(t) ? "سلام عليكم، حاجّة" : NAAM_HAJJA.equals(t) ? "نعم، حاجّة؟" : NAAM.equals(t) ? "نعم؟" : null;
    }
    static boolean est(String t) { return enArabe(t) != null; }

    /** La phrase à dire, ou null : seulement le son. depuis : temps depuis le dernier appui (négatif : l'heure du téléphone a changé). */
    static String choisir(int reglage, boolean premierDuJour, long depuis, boolean occupe) {
        if (reglage == SON_SEUL || occupe || depuis >= 0 && depuis < RECENT_MS) return null;
        return premierDuJour ? SALAM : reglage == SANS_NOM ? NAAM : NAAM_HAJJA;
    }

    /** A-t-elle dit la phrase, et rien de plus ? L'écriture varie trop (« Naam », « نعم ») : la durée et la longueur suffisent. */
    static boolean bonne(String voulu, String entendu, double secondes) {
        return secondes >= (NAAM.equals(voulu) ? 0.25 : 0.5) && secondes <= 5 && entendu.trim().length() <= voulu.length() + 12;
    }

    private static SharedPreferences etat(Context c) { return c.getSharedPreferences("accueil", Context.MODE_PRIVATE); }
    static int reglage(Context c) { return c.getSharedPreferences("conversation", Context.MODE_PRIVATE).getInt("accueil", AVEC_NOM); }
    static void regler(Context c, int r) { c.getSharedPreferences("conversation", Context.MODE_PRIVATE).edit().putInt("accueil", r).apply(); }
    static final String[] CHOIX = {"« Naâm, Hajja ? »", "« Naâm ? »", "Bip seulement"};
    static String nomReglage(Context c) { return CHOIX[Math.max(0, Math.min(2, reglage(c)))]; }

    /** Un appui ouvre la discussion. */
    static String pour(Context c, boolean occupe) {
        SharedPreferences p = etat(c);
        long now = System.currentTimeMillis();
        String t = choisir(reglage(c), !jour().equals(p.getString("jour", "")), now - p.getLong("vu", 0), occupe);
        Journal.note(c, t != null ? "accueil : " + (SofiaDit.gardee(c, t) ? "phrase prête" : "phrase pas encore prête") : "accueil : bip seul ("
                + (reglage(c) == SON_SEUL ? "réglage" : occupe ? "vidéo, télé, Coran ou appel" : "déjà dit il y a moins de 2 minutes") + ")");
        return t;
    }
    /** Les deux minutes et le salut du jour ne comptent qu'à partir d'une phrase vraiment dite : sinon des appuis répétés la faisaient taire pour toujours. */
    static void dit(Context c, String t) {
        SharedPreferences.Editor e = etat(c).edit().putLong("vu", System.currentTimeMillis());
        if (SALAM.equals(t)) e.putString("jour", jour());
        e.apply();
    }
    static boolean pretes(Context c) { return SofiaDit.gardee(c, NAAM_HAJJA) && SofiaDit.gardee(c, SALAM) && SofiaDit.gardee(c, NAAM); }
    private static String jour() { return java.time.LocalDate.now().toString(); }
}
