package fr.maman.vocal;

import static org.junit.Assert.*;

import org.junit.Before;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Audit de non-régression du Pack TV : lancé par GitHub à chaque version. Un seul échec = pas d'APK.
 * (Les parcours qui demandent le vrai téléphone — son, micro, appels, écran éteint — sont listés dans le rapport.)
 */
public class NonRegressionTest {

    private List<CatalogueTV.Entree> cat;

    @Before public void lire() throws Exception {
        String json = new String(Files.readAllBytes(Paths.get("src/main/assets/catalogue.json")), StandardCharsets.UTF_8);
        cat = CatalogueTV.lire(json);
    }

    private int idx(String id) { for (int i = 0; i < cat.size(); i++) if (cat.get(i).id.equals(id)) return i; return -1; }

    @Test public void catalogueComplet() {
        assertTrue("au moins 25 chaînes", cat.size() >= 25);
        for (String id : new String[]{"makkah", "madinah", "tv1", "tv2", "tv3", "tv4", "tv5", "tv6", "tv7", "tv8", "tv9", "al24", "radio_coran_dz"})
            assertTrue("chaîne manquante : " + id, idx(id) >= 0);
        Set<String> ids = new HashSet<>();
        for (CatalogueTV.Entree e : cat) {
            assertTrue("id en double : " + e.id, ids.add(e.id));
            assertTrue("pas de nom vocal : " + e.id, e.alias.length > 0);
        }
    }

    @Test public void fluxSeulementHttpsOfficiels() {
        for (CatalogueTV.Entree e : cat)
            for (String f : e.flux) assertTrue("flux refusé : " + f, CatalogueTV.fluxValide(f));
        assertFalse(CatalogueTV.fluxValide("http://m.live.net.sa:1935/live/quran/playlist.m3u8"));
        assertFalse(CatalogueTV.fluxValide("https://185.9.2.18/chid_347/index.m3u8"));
        assertFalse(CatalogueTV.fluxValide("http://edge01.cdn.omxx.net/live/ar/dz/xx/ennahar_tv_algerie/index.m3u8"));
        assertFalse(CatalogueTV.fluxValide("https://user:pass@exemple.com/a.m3u8"));
        assertTrue(CatalogueTV.fluxValide("https://cdn-globecast.akamaized.net/live/eds/saudi_quran/hls_roku/index.m3u8"));
    }

    @Test public void pasDeFluxPirateNiPageWeb() {
        // Ennahar, Echorouk… n'ont pas de flux officiel connu : ils ne doivent avoir AUCUN flux jouable
        for (String id : new String[]{"ennahar", "echorouk", "echorouk_news", "elbilad", "elhayat", "tv1", "tv5"})
            assertEquals("flux non officiel pour " + id, 0, cat.get(idx(id)).flux.length);
    }

    @Test public void commandesVocales() {
        assertEquals(idx("makkah"), CatalogueTV.chercher(cat, "mets La Mecque", null));
        assertEquals(idx("makkah"), CatalogueTV.chercher(cat, "حطيلي مكة", null));
        assertEquals(idx("madinah"), CatalogueTV.chercher(cat, "حطيلي المدينة", null));
        assertEquals(idx("madinah"), CatalogueTV.chercher(cat, "Médine", null));
        assertEquals(idx("tv2"), CatalogueTV.chercher(cat, "mets Canal Algérie", null));
        assertEquals(idx("tv2"), CatalogueTV.chercher(cat, "télévision algérienne", null));
        assertEquals(idx("echorouk_news"), CatalogueTV.chercher(cat, "Echorouk News", null));
        assertEquals(-1, CatalogueTV.chercher(cat, "appelle Samy", null));
        // « télévision algérienne » avec Canal Algérie non permise : une autre chaîne algérienne permise
        boolean[] p = new boolean[cat.size()];
        p[idx("al24")] = true;
        assertEquals(idx("al24"), CatalogueTV.chercher(cat, "télévision algérienne", p));
    }

    @Test public void centChangementsDeChaine() {
        Random r = new Random(42);
        boolean[] p = new boolean[cat.size()];
        for (String id : new String[]{"makkah", "madinah", "tv2", "al24"}) p[idx(id)] = true;
        int i = 0;
        for (int k = 0; k < 100; k++) {
            int sens = r.nextBoolean() ? 1 : -1;
            int j = CatalogueTV.prochaine(i + sens, sens, p);
            assertTrue("chaîne non approuvée jouée", j >= 0 && p[j]);
            i = j;
        }
        assertEquals("aucune chaîne approuvée : pas de boucle", -1, CatalogueTV.prochaine(3, 1, new boolean[cat.size()]));
        assertEquals(-1, CatalogueTV.prochaine(0, 1, new boolean[0]));
    }

    @Test public void nomsDitsAVoixHauteTousDifferents() {
        Set<String> noms = new HashSet<>();
        for (CatalogueTV.Entree e : cat)
            assertTrue("deux chaînes portent le même nom à voix haute : " + CatalogueTV.nomCourt(e.nomFr), noms.add(CatalogueTV.nomCourt(e.nomFr)));
    }

    @Test public void outilsDeConversation() throws Exception {
        org.json.JSONArray f = Conversation.outils().getJSONObject(0).getJSONArray("functionDeclarations");
        Set<String> noms = new HashSet<>();
        for (int i = 0; i < f.length(); i++) assertTrue(noms.add(f.getJSONObject(i).getString("name")));
        for (String n : new String[]{"appeler", "confirmer_appel", "ouvrir_application", "chercher_youtube", "mettre_chaine",
                "lire_sourate", "regler_volume", "heure_et_date", "regarder", "terminer_conversation",
                "retenir_info", "oublier_info", "programmer_rappel", "confirmer_rappel", "lister_rappels", "supprimer_rappel"})
            assertTrue("outil manquant : " + n, noms.contains(n));
        assertTrue("la consigne doit interdire de faire semblant", Conversation.CONSIGNE.contains("JAMAIS semblant"));
        assertTrue(Conversation.CONSIGNE.contains("Hajja"));
        assertTrue("qui a créé l'appli", Conversation.CONSIGNE.contains("ton fils Kamal qui a créé"));
        assertTrue(Conversation.CONSIGNE.contains("whatsapp_video"));
    }

    @Test public void heuresDesRappels() {
        assertArrayEquals(new int[]{16, 0}, Rappels.heure("16:00"));
        assertArrayEquals(new int[]{16, 0}, Rappels.heure("16h"));
        assertArrayEquals(new int[]{8, 30}, Rappels.heure("8 h 30"));
        assertNull(Rappels.heure("25:00"));
        assertNull(Rappels.heure("bientôt"));
        assertNull(Rappels.heure(""));
        java.time.ZoneId z = java.time.ZoneId.of("Europe/Paris");
        java.time.ZonedDateTime a14h = java.time.ZonedDateTime.of(2026, 12, 22, 14, 0, 0, 0, z), a17h = a14h.withHour(17);
        Rappels.R r = new Rappels.R(); r.h = 16;
        assertEquals("aujourd'hui 16 h", a14h.withHour(16).toInstant().toEpochMilli(), Rappels.prochain(r, a14h));
        assertEquals("demain 16 h", a14h.plusDays(1).withHour(16).toInstant().toEpochMilli(), Rappels.prochain(r, a17h));
        java.time.ZonedDateTime avantEte = java.time.ZonedDateTime.of(2027, 3, 27, 17, 0, 0, 0, z);
        assertEquals("changement d'heure", avantEte.plusDays(1).withHour(16).toInstant().toEpochMilli(), Rappels.prochain(r, avantEte));
        r.date = "2026-12-22";
        assertEquals("rendez-vous passé", -1, Rappels.prochain(r, a17h));
        r.date = "n'importe quoi";
        assertEquals(-1, Rappels.prochain(r, a14h));
    }

    @Test public void souvenirs() {
        List<String> l = java.util.Arrays.asList("Hajja aime le couscous", "Son petit-fils Yacine habite à Lille");
        assertEquals(1, MainActivity.trouverSouvenir(l, "Yacine habite à Lille"));
        assertEquals(0, MainActivity.trouverSouvenir(l, "Hajja aime le couscous"));
        assertEquals(-1, MainActivity.trouverSouvenir(l, "le médecin de mardi"));
        assertEquals(-1, MainActivity.trouverSouvenir(l, ""));
        assertEquals("Son âge : 84 ans", MainActivity.profilRempli(MainActivity.PROFIL_VIDE));
    }

    @Test public void normalisationDesPhrases() {
        assertEquals(" television algerienne ", MainActivity.norm("Télévision Algérienne !"));
        assertEquals(" chaine suivante ", CatalogueTV.norm("Chaîne suivante"));
        assertEquals("La Mecque", CatalogueTV.nomCourt("La Mecque — Saudi Quran TV"));
        assertEquals("Canal Algérie", CatalogueTV.nomCourt("TV2 — Canal Algérie"));
    }
}
