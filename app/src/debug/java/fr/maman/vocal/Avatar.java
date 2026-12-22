package fr.maman.vocal;

/** Appli normale : pas de visage animé (le visage Duix est seulement dans l'appli de test). */
final class Avatar {
    interface Etat { void texte(String t); }
    static android.view.View creer(android.app.Activity a, Etat e) { return null; }
    static boolean pret() { return false; }
    static void preparer() { }
    static void pousser(byte[] pcm, int taux) { }
    static void finir() { }
    static void couper() { }
    static void volume(float v) { }
    static String diagnostic() { return ""; }
    static void surveiller(android.view.TextureView v) { }
}
