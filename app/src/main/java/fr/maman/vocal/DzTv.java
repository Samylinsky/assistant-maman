package fr.maman.vocal;

import java.util.Locale;

/**
 * Appli de test : les chaînes de l'appli DZ TV (installée par le fils). On utilise l'appli elle-même :
 * on appuie sur « PLAY TV » puis sur la chaîne, aucune adresse n'est copiée.
 * Aucune dépendance à Android : testé automatiquement.
 */
final class DzTv {
    private DzTv() { }

    /** identifiant du catalogue, nom dit, textes possibles du bouton, autres noms à la voix (séparés par |). */
    static final String[][] CHAINES = {
            {"tv1", "Algérie Première", "Dawla1", "dawla1|dawla 1|dawla un"},
            {"tv2", "Canal Algérie", "Dawla2", "dawla2|dawla 2|dawla deux"},
            {"tv3", "Algérie 3", "Dawla3", "dawla3|dawla 3|dawla trois"},
            {"tv4", "Tamazight", "Dawla4", "dawla4|dawla 4|dawla quatre"},
            {"tv5", "Coran TV Algérie", "Dawla5", "dawla5|dawla 5|dawla cinq|coran algerien|coran algerie"},
            {"tv6", "Jeunesse", "Dawla6", "dawla6|dawla 6|dawla six"},
            {"al24", "AL24 News", "ALG24|AL24", "alg24|al 24"},
            {"ennahar", "Ennahar", "Hanar|Nahar|Ennahar|ennahartv", "nahar|el nahar|enahar|annahar|an nahar|en nahar|nahare|nahr|naar"},
            {"elfadjr", "El Fadjr", "alfadjrtv|elfadjrtv", "el fadjr|fadjr tv|al fadjr"},
            {"berbere", "Berbère TV", "berberetv", "berbere|berbere tv"},
            {"echorouk_news", "Echorouk News", "echorouknews", "chorouk news"},
            {"echorouk", "Echorouk", "echorouktv", "chorouk|echourouk|chourouk|el chorouk|shorouk"},
            {"bahia", "Bahia", "elbahiatv", "el bahia"},
            {"elbilad", "El Bilad", "elbiladtv", "bilad"},
            {"elhayat", "El Hayat", "elhayat|elhayattv", "hayat"},
            {"elheddaf", "El Heddaf", "elheddaftv", "heddaf"},
            {"samira", "Samira TV", "samiratv", "samira tv|samira"},
            {"elwatania", "El Watania", "alwatania|elwatania", "watania|el watania"},
    };

    /** Temps laissé à DZ TV (la publicité bloquée la fait attendre avant que les chaînes marchent). */
    static final long MAX_MS = 60_000;
    static final long RECLIC_MS = 7_000;

    /** Le texte du bouton pour cette chaîne ; null si elle n'est pas dans DZ TV. */
    static String bouton(String id) {
        for (String[] c : CHAINES) if (c[0].equals(id)) return c[2];
        return null;
    }

    static String cle(String s) {
        return java.text.Normalizer.normalize(s.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD).replaceAll("[^a-z0-9]", "");
    }

    /** Le texte affiché est-il exactement l'un de ces boutons (majuscules, espaces et accents ignorés) ? */
    static boolean memeBouton(CharSequence affiche, String boutons) {
        if (affiche == null) return false;
        String a = cle(affiche.toString());
        if (a.isEmpty()) return false;
        for (String b : boutons.split("\\|")) if (a.equals(cle(b))) return true;
        return false;
    }

    /** Est-ce le bouton d'une des chaînes ? */
    static boolean estChaine(CharSequence affiche) {
        for (String[] c : CHAINES) if (memeBouton(affiche, c[2])) return true;
        return false;
    }

    /** Ajoute les noms vocaux DZ TV au catalogue, et les chaînes qui n'y sont pas. */
    static void completer(java.util.List<CatalogueTV.Entree> l) {
        for (String[] c : CHAINES) {
            CatalogueTV.Entree e = null;
            for (CatalogueTV.Entree x : l) if (x.id.equals(c[0])) e = x;
            if (e == null) {
                e = new CatalogueTV.Entree();
                e.id = c[0]; e.nomFr = c[1]; e.nomAr = ""; e.groupe = "Algérie autres chaînes";
                l.add(e);
            }
            java.util.List<String> a = new java.util.ArrayList<>(java.util.Arrays.asList(e.alias));
            for (String m : c[3].split("\\|")) if (!a.contains(m)) a.add(m);
            e.alias = a.toArray(new String[0]);
        }
    }
}
