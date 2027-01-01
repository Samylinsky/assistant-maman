package fr.maman.vocal;

/** Appli normale : pas de logo animé (seulement dans l'appli de test). */
final class Avatar {
    static boolean fixe(android.content.Context c) { return false; }
    static void changer(android.content.Context c, android.view.View logo) { }
    static android.view.View creer(android.content.Context c, boolean calme) { return null; }
    static void quandPret(android.view.View logo, Runnable r) { r.run(); }
    static void appel(boolean oui) { }
    static void mots(boolean oui) { }
    static void portrait(android.content.Context c, android.view.View logo) { }
    static String diagnostic() { return ""; }
    static int decor(android.content.Context c) { return 0; }
    static void decor(android.content.Context c, int choix) { }
}
