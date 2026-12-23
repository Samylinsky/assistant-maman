package fr.maman.vocal;

/** Appli normale : pas de logo animé (seulement dans l'appli de test). */
final class Avatar {
    static final int VIVANT = 0, FIXE = 1;
    static int mode(android.content.Context c) { return VIVANT; }
    static void changer(android.content.Context c, android.view.View logo) { }
    static android.view.View creer(android.content.Context c, boolean calme) { return null; }
    static String diagnostic() { return ""; }
}
