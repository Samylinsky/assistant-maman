package fr.maman.vocal;

/** Appli normale : pas de logo animé (seulement dans l'appli de test). */
final class Avatar {
    static boolean fixe(android.content.Context c) { return false; }
    static void changer(android.content.Context c, android.view.View logo) { }
    static android.view.View creer(android.content.Context c, boolean calme) { return null; }
    static String diagnostic() { return ""; }
}
