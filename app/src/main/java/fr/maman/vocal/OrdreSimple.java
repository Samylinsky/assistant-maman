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
            {"youtube", "you tube", "youtub", "yu tube", "youtoube", "utube"}};
    private static final String[][] ARABE = {{"تيك توك", "تيكتوك", "تك توك", "تكتوك", "تيك تاك"}, {"يوتيوب", "يوتوب", "اليوتيوب"}};
    /** Les seuls mots permis autour du nom. */
    private static final java.util.Set<String> POLIS = new java.util.HashSet<>(java.util.Arrays.asList(
            ("ouvre ouvres ouvrir ouvrez ouvert lance lances lancer lancez mets met mettez mettre remets remet remettre allume allumer demarre demarrer regarder voir ecouter "
                    + "je veux voudrais veut on va vas y a au le la l les sur moi nous s il te t vous plait plais stp svp peux tu pouvez "
                    + "allez allo nour sofia oui ok bon alors euh d accord encore maintenant application appli lappli video videos des un peu "
                    + "helli hali hell halli hallili hellili haltli hatli hatili dir dirli dirili khdemli nchouf bghit nheb").split(" ")));
    private static final java.util.Set<String> POLIS_ARABES = new java.util.HashSet<>(java.util.Arrays.asList(
            "افتحي افتح حلي حليلي حل حطي حطيلي حط ديري ديريلي دير لي ليا من فضلك نحب بغيت نشوف شغلي شغل".split(" ")));

    /** « tiktok », « youtube », ou null si ce n'est pas un ordre tout simple. */
    static String appli(String phrase) {
        if (phrase == null || phrase.length() > 80 || phrase.contains("?") || phrase.contains("؟")) return null;
        String t = MainActivity.norm(phrase);
        for (String[] noms : APPLIS) {
            String r = t;
            for (int fois = 0; fois < 2; fois++) for (String m : noms) r = r.replace(" " + m + " ", " @ ");       // deux fois : « TikTok TikTok »
            if (!r.contains("@")) continue;
            for (String mot : r.trim().split(" +")) if (!mot.equals("@") && !POLIS.contains(mot)) return null;
            return arabeEnTrop(phrase, null) ? null : noms[0];
        }
        for (int i = 0; i < ARABE.length; i++) for (String m : ARABE[i]) if (phrase.contains(m)) return arabeEnTrop(phrase, m) || !t.trim().isEmpty() ? null : APPLIS[i][0];
        return null;
    }

    /** Reste-t-il des mots arabes qui ne sont pas de la politesse ? nom : à enlever d'abord. */
    private static boolean arabeEnTrop(String phrase, String nom) {
        String r = nom == null ? phrase : phrase.replace(nom, " ");
        for (String mot : r.split("[^\\p{InArabic}]+")) if (mot.length() > 1 && !mot.matches("[\\p{Punct}\\u060C\\u061B]+") && !POLIS_ARABES.contains(mot)) return true;
        return false;
    }
}
