package fr.maman.vocal;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Ce que Nour dit quand on appuie sur elle (Samy, 29 décembre 2026) : elle demande ce qu'on veut, puis un seul son « parlez ». Jamais à deviner quand parler.
 * Premier appui du jour : le salut et des nouvelles. Moins de deux minutes après : la question courte. Pendant une vidéo, la télé ou le Coran : seulement le son.
 */
final class Accueil {
    private Accueil() { }

    static final String SALAM = "Salam alaykoum, Hajja. Comment allez-vous aujourd'hui ?", QUESTION = "Que voulez-vous, Hajja ? TikTok, les chaînes algériennes, ou appeler quelqu'un ?",
            COURTE = "Que voulez-vous, Hajja ?", NAAM_HAJJA = "Naâm, Hajja ?", OUI_COURT = "Oui ?";
    static final int COMPLETE = 0, SIMPLE = 1, SON_SEUL = 2, NAAM = 3, OUI_SEUL = 4;      // gardés dans le téléphone : ne jamais changer un numéro, ajouter à la fin
    static final long RECENT_MS = 2 * 60_000L;

    /** Écrit par le fils dans le menu : ce qu'elle demande en plus le matin. Gardé dans le téléphone, jamais dans le code ni dans le journal. */
    static volatile String enPlus = "";
    static void charger(Context c) { enPlus = c.getSharedPreferences("conversation", Context.MODE_PRIVATE).getString("matin", "").trim(); }
    static String salam() { return enPlus.isEmpty() ? SALAM : SALAM + " " + enPlus; }
    static boolean matin(String t) { return t != null && t.startsWith(SALAM); }

    /** Ce qu'on envoie à la voix : en lettres arabes. null : ce n'est pas une phrase d'accueil. */
    static String enArabe(String t) {
        return matin(t) ? "السلام عليكم يا الحَاجَّة، كيراكي اليوم؟" + Arabe.famille(t.substring(SALAM.length()))
                : QUESTION.equals(t) ? "واش تحبّي يا الحَاجَّة؟ تيك توك، لاشان الجزائرية، ولّا تعيّطي لواحد؟" : COURTE.equals(t) ? "واش تحبّي يا الحَاجَّة؟" : NAAM_HAJJA.equals(t) ? "نعم، حَاجَّة؟" : OUI_COURT.equals(t) ? OUI_COURT : null;
    }
    static boolean est(String t) { return enArabe(t) != null; }
    /** La phrase telle qu'elle est vraiment dite, dans la langue du moment. */
    static String dite(String t) { return t == null ? null : Darja.active || NAAM_HAJJA.equals(t) || OUI_COURT.equals(t) ? enArabe(t) : t; }

    /** La phrase à dire, ou null : seulement le son. depuis : temps depuis le dernier appui (négatif : l'heure du téléphone a changé). */
    static String choisir(int reglage, boolean premierDuJour, long depuis, boolean occupe) {
        if (reglage == SON_SEUL || occupe) return null;
        if (premierDuJour) return salam();
        if (reglage == NAAM) return NAAM_HAJJA;
        if (reglage == OUI_SEUL) return OUI_COURT;
        return reglage == SIMPLE || depuis >= 0 && depuis < RECENT_MS ? COURTE : QUESTION;
    }

    private static SharedPreferences etat(Context c) { return c.getSharedPreferences("accueil", Context.MODE_PRIVATE); }
    static int reglage(Context c) { return c.getSharedPreferences("conversation", Context.MODE_PRIVATE).getInt("accueil", COMPLETE); }
    static void regler(Context c, int r) { c.getSharedPreferences("conversation", Context.MODE_PRIVATE).edit().putInt("accueil", r).apply(); }
    static final String[] CHOIX = {"Question complète (TikTok, chaînes, appeler)", "Question courte (« Wach thabbi ? »)", "« Oui ? », même le matin", "« Naâm, Hajja ? »", "« Oui ? » tout seul"};
    static String nomReglage(Context c) { return CHOIX[Math.max(0, Math.min(CHOIX.length - 1, reglage(c)))]; }

    /** Un appui ouvre la discussion. */
    static String pour(Context c, boolean occupe) {
        SharedPreferences p = etat(c);
        long now = System.currentTimeMillis();
        String t = choisir(reglage(c), !jour().equals(p.getString("jour", "")), now - p.getLong("vu", 0), occupe);
        Journal.note(c, t != null ? "accueil : " + (SofiaDit.gardee(c, t) ? "phrase prête" : "phrase pas encore prête") : "accueil : « oui » seul ("
                + (reglage(c) == SON_SEUL ? "réglage" : "vidéo, télé, Coran ou appel") + ")");
        return t;
    }
    /** Les deux minutes et le salut du jour ne comptent qu'à partir d'une phrase vraiment dite : sinon des appuis répétés la faisaient taire pour toujours. */
    static void dit(Context c, String t) {
        SharedPreferences.Editor e = etat(c).edit().putLong("vu", System.currentTimeMillis());
        if (matin(t)) e.putString("jour", jour());
        e.apply();
    }
    static String[] toutes() { return new String[]{QUESTION, COURTE, salam(), NAAM_HAJJA, OUI_COURT}; }
    static boolean pretes(Context c) { for (String t : toutes()) if (!SofiaDit.gardee(c, t)) return false; return true; }
    /** « Oui ? » tout seul (Samy, 30 décembre 2026 ; en français, il n'aimait pas l'accent de « نْعَمْ؟ ») : pas encore prêt, le son part tout de suite. Les autres phrases s'attendent un peu la toute première fois. */
    static boolean sansAttendre(String t) { return OUI_COURT.equals(t); }
    static boolean premierDuJour(Context c) { return !jour().equals(etat(c).getString("jour", "")); }
    /** Un seul mot : une petite demi-seconde suffit, et rien de plus que ce mot. */
    static boolean ouiBon(String entendu, double secondes) { return secondes >= 0.25 && secondes <= 3 && entendu.replaceAll("\\p{Mn}", "").trim().length() <= 10; }

    // la limite gratuite de Google peut être atteinte : six essais de suite sans rien de nouveau, puis une heure de pause
    static final int ESSAIS = 6;
    static final long PAUSE_MS = 3_600_000L;
    private static int essais = 0, manquaient = -1;
    private static long essaiA = 0;
    static boolean peutPreparer(int manquent, long now) {
        if (manquent != manquaient || now - essaiA >= PAUSE_MS) { manquaient = manquent; essais = 0; }
        if (essais >= ESSAIS) return false;
        essais++;
        essaiA = now;
        return true;
    }
    static int manquent(Context c) { int n = 0; for (String t : toutes()) if (!SofiaDit.gardee(c, t)) n++; return n; }
    private static String jour() { return java.time.LocalDate.now().toString(); }
}
