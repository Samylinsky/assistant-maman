package fr.maman.vocal;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * « Chemsou » : le cheikh Chemseddine El Djazairi, sur TikTok. Elle dit un seul mot, écrit de bien des façons
 * (Chemsou, Shamsu, Cheikh Chemseddine, الشيخ شمس الدين) : c'est toujours lui.
 * « Appelle Chemsou », « arrête Chemsou » : ce n'est pas ça. Aucune dépendance à Android : testé automatiquement.
 */
final class Cheikh {
    private Cheikh() { }

    static final String OUTIL = "cheikh_chemsou", NOM = "Cheikh Chemsou";
    /** Son compte TikTok ; si on n'y arrive pas, une recherche avec son nom complet. */
    static final String COMPTE = "chemseddine_aljazairi", RECHERCHE = "الشيخ شمس الدين الجزائري";
    static final String RATE = "Je ne trouve pas les vidéos de Cheikh Chemsou.";

    private static final String UN = "(?:ch|sh|sch)[aeiou]{1,2}m+[sz]+(?:(?:oux|ous|ou|oo|ow|o|u)|(?:ou|[aeiou])?(?:l|d)?[ae]?d*[iey]+n+e?)";
    private static final Pattern LUI = Pattern.compile("(?:" + UN + ")+"), MOT = Pattern.compile(UN);
    /** Permis autour de son nom. */
    private static final Set<String> AUTOUR = new HashSet<>(Arrays.asList(("cheikh cheik cheick cheikhe chikh chik sheikh sheik shaykh shaikh cheikha check chekh chech "
            + "al el ed ad eddine et jazairi djazairi jazayri djazayri jazairy aljazairi eldjazairi eljazairi aldjazairi algerien jazzy "
            + "tiktok tik tok tic tac toc youtube special speciale officiel officielle chaine chaines compte").split(" ")));
    private static final Set<String> AUTOUR_ARABE = new HashSet<>(Arrays.asList("الشيخ شيخ الشيح الجزائري الجزايري جزائري تيك توك تيكتوك يوتيوب يوتوب فيديو فيديوهات تاع ديال في".split(" ")));

    /** Toute la phrase, c'est lui et rien d'autre. */
    static boolean demande(String phrase) {
        if (phrase == null || phrase.length() > 100) return false;
        boolean lui = false, shams = false, din = false;
        for (String mot : phrase.split("[^\\p{InArabic}]+")) {
            mot = mot.replaceAll("[\\p{Mn}\\p{Punct}\u060C\u061B\u061F\u0640]", "");
            if (mot.isEmpty()) continue;
            if (mot.matches("(?:ال)?شمسو|(?:ال)?شمسوا|شمسالدين|شمسدين")) lui = true;
            else if (mot.equals("شمس")) shams = true;
            else if (mot.equals("الدين") || mot.equals("دين")) din = true;
            else if (!AUTOUR_ARABE.contains(mot) && !OrdreSimple.poli(mot)) return false;
        }
        if (din && !shams || shams && !din) return false;
        lui |= shams;
        StringBuilder reste = new StringBuilder();
        String[] mots = MainActivity.norm(phrase).trim().split(" +");
        for (int i = 0; i < mots.length; i++) {
            String m = mots[i];
            if (m.isEmpty()) continue;
            if (m.equals("eddine") && reste.length() > 0) { reste.append(m); continue; }                    // « Chems Eddine »
            if (!AUTOUR.contains(m) && !OrdreSimple.poli(m)) reste.append(m);
        }
        return reste.length() == 0 ? lui : LUI.matcher(reste).matches();
    }

    /** Une case de la grille d'un compte TikTok (trois par ligne) ; la dernière ligne visible peut être coupée en bas. */
    static boolean estCase(int gauche, int haut, int droite, int bas, int ecran) {
        int l = droite - gauche, h = bas - haut;
        return ecran > 0 && gauche <= ecran * 0.04 && l >= ecran * 0.28 && l <= ecran * 0.36 && h >= l * 0.75 && h <= l * 2.2;
    }

    /** Une recherche avec un sujet en plus (« Chemsou ramadan ») : son vrai nom à la place du surnom, sinon on ne trouve que des vidéos d'autres pays. */
    static String recherche(String q) {
        StringBuilder b = new StringBuilder();
        boolean change = false;
        for (String mot : q.trim().split("\\s+")) {
            String n = MainActivity.norm(mot).trim();
            if (MOT.matcher(n).matches()) { change = true; mot = RECHERCHE; }
            else if (n.matches("ch?ei?c?kh?e?|chikh|sheikh|shaykh")) continue;
            if (b.length() > 0) b.append(' ');
            b.append(mot);
        }
        return change ? b.toString() : q;
    }
}
