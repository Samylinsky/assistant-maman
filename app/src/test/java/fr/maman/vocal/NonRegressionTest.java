package fr.maman.vocal;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

/** Audit de non-régression : lancé automatiquement par GitHub à chaque version. S'il échoue, pas d'APK. */
public class NonRegressionTest {

    @Test public void listeDesChainesPropre() {
        assertTrue("au moins 5 chaînes", Chaines.LISTE.length >= 5);
        Set<String> noms = new HashSet<>();
        for (Chaines.Chaine c : Chaines.LISTE) {
            assertTrue("nom en double : " + c.nom, noms.add(c.nom));
            assertTrue("chaîne sans adresse : " + c.nom, c.adresses.length > 0);
            assertTrue("chaîne sans mot pour la demander : " + c.nom, c.mots.length > 0);
            for (String a : c.adresses) {
                boolean https = a.startsWith("https://");
                boolean httpPermis = false;
                for (String h : Chaines.HTTP_PERMIS) if (a.startsWith("http://" + h)) httpPermis = true;
                assertTrue("adresse non sécurisée ou non autorisée : " + a, https || httpPermis);
                assertFalse("relais d'origine inconnue : " + a,
                        a.contains("omxx.net") || a.contains("alwaysdata") || a.contains("work.gd") || a.contains("servehttp")
                                || a.matches("https?://\\d+\\.\\d+\\.\\d+\\.\\d+.*"));
            }
        }
    }

    @Test public void commandesVocalesDesChaines() {
        assertEquals("La Mecque", Chaines.LISTE[Chaines.chercher(" la mecque ")].nom);
        assertEquals("Médine", Chaines.LISTE[Chaines.chercher(" medine ")].nom);
        assertTrue(Chaines.LISTE[Chaines.chercher(" television algerienne ")].nom.contains("algérienne"));
        assertEquals(-1, Chaines.chercher(" appelle samy "));
        assertEquals("Ennahar", Chaines.LISTE[Chaines.chercher(" mets ennahar ")].nom);
    }

    @Test public void normalisationDesPhrases() {
        assertEquals(" television algerienne ", MainActivity.norm("Télévision Algérienne !"));
        assertEquals(" chaine suivante ", MainActivity.norm("Chaîne suivante"));
    }
}
