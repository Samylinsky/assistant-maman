package fr.maman.vocal;

/**
 * « TikTok », « ouvre-moi TikTok s'il te plaît » : un ordre tout simple, sans rien d'autre dans la phrase.
 * Quand Google a bien entendu mais ne fait rien, l'application l'exécute elle-même.
 * Au moindre doute (« j'aime pas TikTok », « arrête TikTok », « hier, sur TikTok… ») : ce n'est pas un ordre.
 * Aucune dépendance à Android : testé automatiquement.
 */
final class OrdreSimple {
    private OrdreSimple() { }

    private static final String[][] APPLIS = {
            {"tiktok", "tik tok", "tic tac", "tic toc", "tiktoc", "tictoc", "tik tak", "tiktak", "tick tock", "ticktock", "titok", "titoc", "tic tok", "tik toc", "tictac", "tik tock", "tiktock", "tic tock"},
            {"youtube", "you tube", "youtub", "yu tube", "youtoube", "utube"},
            {"whatsapp", "whats app", "what s app", "watsapp", "wattsapp", "whatsap", "watsap", "ouatsap", "ouatsapp"}};
    private static final String[][] ARABE = {{"تيك توك", "تيكتوك", "تك توك", "تكتوك", "تيك تاك"}, {"يوتيوب", "يوتوب", "اليوتيوب"}, {"واتساب", "واتس اب", "الواتساب"}};
    /** « WhatsApp vidéo », « un WhatsApp » : c'est un appel ou un message, pas l'application. */
    private static final java.util.Set<String> PAS_WHATSAPP = new java.util.HashSet<>(java.util.Arrays.asList("video", "videos", "un", "des", "ecouter", "voir", "regarder"));
    /** Les seuls mots permis autour du nom. */
    private static final java.util.Set<String> POLIS = new java.util.HashSet<>(java.util.Arrays.asList(
            ("ouvre ouvres ouvrir ouvrez ouvert lance lances lancer lancez mets met mettez mettre remets remet remettre allume allumer demarre demarrer regarder voir ecouter "
                    + "je veux voudrais veut on va vas y a au le la l les sur moi nous s il te t vous plait plais stp svp peux tu pouvez "
                    + "allez allo nour sofia oui ok bon alors euh d accord encore maintenant application appli lappli video videos des un peu "
                    + "helli hali hell halli hallili hellili haltli hatli hatili dir dirli dirili khdemli nchouf bghit nheb").split(" ")));
    private static final java.util.Set<String> POLIS_ARABES = new java.util.HashSet<>(java.util.Arrays.asList(
            "افتحي افتح حلي حليلي حل حطي حطيلي حط ديري ديريلي دير لي ليا من فضلك نحب بغيت نشوف شغلي شغل".split(" ")));

    static boolean poli(String mot) { return POLIS.contains(mot) || POLIS_ARABES.contains(mot); }

    /** « tiktok », « youtube », ou null si ce n'est pas un ordre tout simple. */
    static String appli(String phrase) {
        if (phrase == null || phrase.length() > 80 || phrase.contains("?") || phrase.contains("؟")) return null;
        String t = MainActivity.norm(phrase);
        for (String[] noms : APPLIS) {
            String r = t;
            for (int fois = 0; fois < 2; fois++) for (String m : noms) r = r.replace(" " + m + " ", " @ ");       // deux fois : « TikTok TikTok »
            if (!r.contains("@")) continue;
            for (String mot : r.trim().split(" +")) if (!mot.equals("@") && (!POLIS.contains(mot) || noms[0].equals("whatsapp") && PAS_WHATSAPP.contains(mot))) return null;
            return arabeEnTrop(phrase, null) ? null : noms[0];
        }
        for (int i = 0; i < ARABE.length; i++) for (String m : ARABE[i]) if (phrase.contains(m)) return arabeEnTrop(phrase, m) || !t.trim().isEmpty() ? null : APPLIS[i][0];
        return null;
    }

    private static final java.util.Set<String> TELE = new java.util.HashSet<>(java.util.Arrays.asList("chaine chaines chene chenes tele teles television televisions tv de du d en".split(" ")));
    /** Aussi un prénom ou un mot de tous les jours : seulement avec « chaîne » ou « télé » devant. */
    private static final java.util.Set<String> AMBIGU = new java.util.HashSet<>(java.util.Arrays.asList("samira bahia maher hayat jeunesse qatar one bilad medine medina recitants".split(" ")));
    private static final java.util.Set<String> TELE_ARABE = new java.util.HashSet<>(java.util.Arrays.asList(
            "لاشان الشان ليشان التلفزيون تلفزيون التلفزة التليفزيون تليفزيون الجزائرية جزائرية الجزائر دزاير الدزيرية القنوات قنوات القناة قناة".split(" ")));
    static final String ALGERIENNES = "chaîne algérienne";

    /** « chaîne algérienne », « Nahar », « mets la télé » : le nom à donner à l'outil de la télé ("" = la dernière chaîne), ou null. noms : ceux des chaînes. */
    static String tele(String phrase, Iterable<String> noms) {
        if (phrase != null && phrase.length() <= 60 && !phrase.contains("?") && !phrase.contains("؟")) {      // « حطيلي لاشان الجزائرية » : rien d'autre dans la phrase
            boolean ecran = false, autre = MainActivity.norm(phrase).trim().length() > 0;
            for (String mot : phrase.split("[^\\p{InArabic}]+")) {
                mot = mot.replaceAll("[\\p{Mn}\\p{Punct}\u060C\u061B]", "");
                if (mot.isEmpty()) continue;
                if (TELE_ARABE.contains(mot)) ecran = true; else if (!POLIS_ARABES.contains(mot)) autre = true;
            }
            if (ecran && !autre) return ALGERIENNES;
        }
        if (phrase == null || phrase.length() > 80 || phrase.contains("?") || arabeEnTrop(phrase, null)) return null;
        String t = MainActivity.norm(phrase);
        boolean tele = false, ecran = false;
        for (String mot : t.trim().split(" +")) {
            if (mot.startsWith("tele") || mot.equals("tv")) ecran = true;
            if (mot.length() > 2 && TELE.contains(mot) || mot.equals("tv")) tele = true;
        }
        String reste = utile(t);
        if (reste.isEmpty()) return ecran ? "" : null;
        if (tele && reste.matches("(algerien|algerienne|algerie)s?( (algerien|algerienne|algerie)s?)*")) return ALGERIENNES;
        for (String nom : noms) {
            String n = MainActivity.norm(nom), u = utile(n);
            if (u.isEmpty() || !u.equals(reste) || !t.contains(n)) continue;
            return !tele && AMBIGU.contains(u) ? null : n.trim();
        }
        return null;
    }
    private static String utile(String t) {
        StringBuilder b = new StringBuilder();
        for (String mot : t.trim().split(" +")) if (!POLIS.contains(mot) && !TELE.contains(mot)) b.append(b.length() == 0 ? "" : " ").append(mot);
        return b.toString();
    }

    /** « administrateur » : le menu du fils. Google l'envoie parfois en morceaux (« admini », « strateur »), ou l'écrit un peu autrement. */
    static boolean admin(String phrase) {
        if (phrase == null || phrase.length() > 60) return false;
        String t = MainActivity.norm(phrase), colle = t.replace(" ", "");
        return colle.contains("administrateur") || colle.contains("administratrice") || t.contains(" mode admin ") || colle.equals("admin");
    }

    /** Un ordre tout simple : {outil, nom du réglage, valeur}, ou null. */
    static String[] commande(String phrase, Iterable<String> chaines) {
        if (Cheikh.demande(phrase)) return new String[]{Cheikh.OUTIL, "nom", Cheikh.NOM};
        String a = appli(phrase);
        if (a != null) return new String[]{"ouvrir_application", "nom", a};
        String c = tele(phrase, chaines);
        if (c != null) return new String[]{"mettre_chaine", "nom", c};
        if (phrase != null && !phrase.contains("?") && !arabeEnTrop(phrase, null) && MainActivity.norm(phrase).contains(" coran ")) {
            for (String mot : MainActivity.norm(phrase).trim().split(" +")) if (!mot.equals("coran") && !POLIS.contains(mot)) return null;
            return new String[]{"coran", "action", "reprendre"};
        }
        return null;
    }

    /** Reste-t-il des mots arabes qui ne sont pas de la politesse ? nom : à enlever d'abord. */
    private static boolean arabeEnTrop(String phrase, String nom) {
        String r = nom == null ? phrase : phrase.replace(nom, " ");
        for (String mot : r.split("[^\\p{InArabic}]+")) if (mot.length() > 1 && !mot.matches("[\\p{Punct}\\u060C\\u061B]+") && !POLIS_ARABES.contains(mot)) return true;
        return false;
    }
}
