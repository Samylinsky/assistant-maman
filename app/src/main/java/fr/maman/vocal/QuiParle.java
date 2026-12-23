package fr.maman.vocal;

/** Appli de test : à qui Sofia parle. Par défaut, et à chaque nouvelle discussion : Hajja. */
class QuiParle {
    private static String nom = "";                 // vide = Hajja

    static boolean hajja() { return nom.isEmpty(); }
    static String nom() { return hajja() ? "Hajja" : nom; }
    static void retourHajja() { nom = ""; }

    /** Un vrai prénom, ou vide si c'est Hajja / maman / rien de clair (dans le doute : Hajja). */
    static String prenom(String s) {
        String p = s == null ? "" : s.replaceAll("[^\\p{L}\\p{M}' -]", "").trim();
        if (p.length() > 30) p = p.substring(0, 30).trim();
        String b = java.text.Normalizer.normalize(p, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(java.util.Locale.ROOT);
        if (b.isEmpty() || b.contains("hajja") || b.contains("hadja") || b.contains("haja") || b.contains("maman") || b.equals("ma mere")) return "";
        return Character.toUpperCase(p.charAt(0)) + p.substring(1);
    }

    /** Change de personne et rend la consigne pour Sofia. */
    static String changer(String qui) { nom = prenom(qui); return consigne(); }

    static String consigne() {
        if (hajja()) return "C'est Hajja qui parle maintenant. Sois douce, tendre et très respectueuse, et appelle-la « Hajja ».";
        return "C'est " + nom + " qui parle maintenant, PAS Hajja. Appelle cette personne " + nom + ", JAMAIS « Hajja », accorde au masculin ou au féminin selon la personne, et tutoie-la. "
                + "Parle-lui gentiment et simplement, comme à quelqu'un de la famille. Pas de sarcasme, pas de moquerie. Si Hajja se met à parler, utilise qui_parle avec nom = Hajja.";
    }
}
