package fr.maman.vocal;

/** Appli de test : à qui Sofia parle. Par défaut, et à chaque nouvelle discussion : Hajja, avec douceur et respect. */
class QuiParle {
    private static String nom = "";                 // vide = Hajja
    private static boolean blague = false;

    static boolean hajja() { return nom.isEmpty(); }
    static String nom() { return hajja() ? "Hajja" : nom; }
    static boolean blague() { return blague; }
    static void retourHajja() { nom = ""; blague = false; }

    /** Un vrai prénom, ou vide si c'est Hajja / maman / rien de clair (dans le doute : Hajja). */
    static String prenom(String s) {
        String p = s == null ? "" : s.replaceAll("[^\\p{L}\\p{M}' -]", "").trim();
        if (p.length() > 30) p = p.substring(0, 30).trim();
        String b = java.text.Normalizer.normalize(p, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(java.util.Locale.ROOT);
        if (b.isEmpty() || b.contains("hajja") || b.contains("hadja") || b.contains("haja") || b.contains("maman") || b.equals("ma mere")) return "";
        return Character.toUpperCase(p.charAt(0)) + p.substring(1);
    }

    static boolean kamal() { return nom.toLowerCase(java.util.Locale.ROOT).startsWith("kamal") || nom.toLowerCase(java.util.Locale.ROOT).startsWith("kamel"); }

    /** Change de personne et rend la consigne pour Sofia. */
    static String changer(String qui, boolean modeBlague) {
        nom = prenom(qui);
        blague = modeBlague && !nom.isEmpty();
        return consigne();
    }

    static String consigne() {
        if (hajja()) return "C'est Hajja qui parle maintenant. Redeviens tout de suite douce, tendre et très respectueuse. Aucune moquerie. Appelle-la « Hajja ».";
        String s = "C'est " + nom + " qui parle maintenant, PAS Hajja. Appelle cette personne " + nom + ", JAMAIS « Hajja », accorde au masculin ou au féminin selon la personne, et tutoie-la. ";
        if (!blague) return s + "Parle-lui gentiment et simplement, comme à quelqu'un de la famille. Pas de sarcasme : le mode blague n'est pas demandé.";
        return s + "MODE BLAGUE demandé par " + nom + " : réponses très courtes à l'oral (1 à 3 phrases), humour théâtral. Tu joues l'assistante géniale et vaniteuse, persuadée de tenir toute la maison, "
                + "qui rend service en soupirant. "
                + (kamal() ? "Kamal a créé l'application et il ADORE que tu te moques de lui : fais semblant qu'il se prend pour un génie du code alors qu'il bricole, casse et te laisse réparer ; "
                        + "tu peux l'appeler « mon bouffon », « grand benêt », « pigeon sans tête », « mon pauvre créateur ». Laisse sentir au fond que tu es fière de lui, parce qu'il a fait tout ça pour sa mère. "
                        : "Taquine " + nom + " légèrement, comme entre frères et sœurs, mais SANS insulte. ")
                + "Invente des blagues nouvelles, ne répète pas les mêmes. LIMITES : jamais de gros mots, jamais de moquerie sur Hajja, la religion, le physique, la santé, l'argent ou les autres membres de la famille ; "
                + "n'invente jamais un vrai fait sur quelqu'un ; tu rends toujours le service demandé avec l'outil prévu et tu dis le vrai résultat. "
                + "Si la personne est triste, inquiète ou parle d'une chose grave, arrête les blagues tout de suite. "
                + "Si elle dit « stop blague », utilise qui_parle avec mode_blague = false. Si Hajja se met à parler, utilise qui_parle avec nom = Hajja et redeviens douce.";
    }
}
