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

    @Test public void sauvegardeGardeLesTypes() throws Exception {
        java.util.Map<String, Object> m = new java.util.HashMap<>();
        m.put("oui", true); m.put("n", 7); m.put("quand", 1798399963123456L); m.put("texte", "é « ا »\nligne");
        org.json.JSONObject o = new org.json.JSONObject(Sauvegarde.versJson(m).toString());
        for (String k : m.keySet()) assertEquals(m.get(k), Sauvegarde.valeur(o.getJSONObject(k)));
        assertNull(Sauvegarde.valeur(null));
        assertNull(Sauvegarde.valeur(new org.json.JSONObject("{\"t\":\"i\",\"v\":\"abc\"}")));
    }

    @Test public void modeleDeSecours() throws Exception {
        for (String x : Conversation.MODELES) assertFalse("arrêté par Google", x.equals("gemini-3.1-flash-live-preview"));
        org.json.JSONArray f = Conversation.outils(Conversation.REFLECHI).getJSONObject(0).getJSONArray("functionDeclarations");
        for (int i = 0; i < f.length(); i++) assertEquals("NON_BLOCKING", f.getJSONObject(i).getString("behavior"));
        assertFalse(Conversation.outils(Conversation.MODELES[0]).getJSONObject(0).getJSONArray("functionDeclarations").getJSONObject(0).has("behavior"));
    }

    @Test public void phraseSansSilenceAutour() {
        byte[] pcm = new byte[2 * 24000];                       // 1 s, avec de la voix de 0,4 à 0,6 s
        for (int i = 9600; i < 14400; i++) pcm[2 * i + 1] = 20;
        assertEquals(2 * (4800 + 2 * 960), SofiaDit.sansBlancs(pcm).length);
        assertEquals("que du silence : on n'y touche pas", 200, SofiaDit.sansBlancs(new byte[200]).length);
    }

    @Test public void phrasesDeSofia() {
        String p = "Voilà Ennahar, Hajja. Vous pouvez écouter.";
        assertTrue(SofiaDit.bonne(p, "C'est bon Hadja, voilà Enahar, tu peux écouter.", 3.2));
        assertTrue(SofiaDit.bonne(p, "", 3.2));
        assertFalse("coupée", SofiaDit.bonne(p, "C'est bon Hajja", 1.0));
        assertFalse("vide", SofiaDit.bonne(p, "", 0.2));
        assertFalse("bavarde", SofiaDit.bonne(p, "D'accord, je vais dire la phrase que tu m'as demandée. C'est bon Hajja, voilà Ennahar, tu peux écouter. Autre chose ?", 9));
        String v = SofiaDit.voila("TikTok");
        assertEquals("Voilà TikTok, Hajja.", v);
        assertTrue(SofiaDit.bonne(v, "Voilà Tik Tok, الحاجّة.", 1.6));
        assertFalse("coupée", SofiaDit.bonne(v, "Voilà", 1.6));
        assertFalse("autre chose", SofiaDit.bonne(v, "D'accord, je le dis.", 1.6));
        assertTrue("un prénom écrit autrement", SofiaDit.bonne("Voilà, j'appelle Sabrina, Hajja.", "Voilà, j'appelle Sabrine, Hajja.", 2));
    }

    @Test public void yeuxEnContinu() {
        int[] a = new int[64], lumiere = new int[64], autre = new int[64];
        for (int i = 0; i < 64; i++) { a[i] = 40 + (i % 8) * 20; lumiere[i] = a[i] + 30; autre[i] = 40 + ((i + 4) % 8) * 20; }
        assertEquals("même endroit", 0, Yeux.change(a, a));
        assertTrue("la lumière seule ne compte pas", Yeux.change(a, lumiere) < Yeux.NOUVEAU);
        assertTrue("la caméra a tourné", Yeux.change(a, autre) >= Yeux.NOUVEAU);
        assertTrue("posée ailleurs", Yeux.nouveau(20, 1, 0));
        assertFalse("en plein mouvement : flou", Yeux.nouveau(20, 20, 1000));
        assertTrue("bouge longtemps : elle parle quand même", Yeux.nouveau(20, 20, 3500));
        assertFalse("rien de nouveau", Yeux.nouveau(3, 1, 0));
    }

    @Test public void dzTv() {
        java.util.List<CatalogueTV.Entree> l = new java.util.ArrayList<>(cat);
        DzTv.completer(l);
        assertEquals("3 chaînes ajoutées", cat.size() + 3, l.size());
        String[][] dits = {{"mets Ennahar", "ennahar"}, {"Dawla 5", "tv5"}, {"mets Echorouk News", "echorouk_news"}, {"Echorouk", "echorouk"},
                {"Samira TV", "samira"}, {"mets El Bilad", "elbilad"}, {"Berbère TV", "berbere"}, {"mets Canal Algérie", "tv2"}, {"La Mecque", "makkah"}};
        for (String[] d : dits) {
            int k = CatalogueTV.chercher(l, d[0], null);
            assertTrue(d[0], k >= 0);
            assertEquals(d[0], d[1], l.get(k).id);
        }
        Set<String> noms = new HashSet<>();
        for (CatalogueTV.Entree e : l) assertTrue("même nom : " + e.nomFr, noms.add(CatalogueTV.nomCourt(e.nomFr)));
        for (String[] c : DzTv.CHAINES) assertTrue(c[0], DzTv.memeBouton(c[2].split("\\|")[0].toUpperCase(java.util.Locale.ROOT), DzTv.bouton(c[0])));
        assertTrue(DzTv.memeBouton("Play TV", "PLAY TV"));
        assertFalse(DzTv.memeBouton("PLAY", "PLAY TV"));
        assertFalse(DzTv.memeBouton("", "PLAY TV"));
        assertFalse(DzTv.estChaine("PLAY TV"));
        assertNull(DzTv.bouton("makkah"));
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

    private static String jour(int a, int m, int j) {
        StringBuilder s = new StringBuilder();
        for (java.time.ZonedDateTime t : Prieres.duJour(java.time.LocalDate.of(a, m, j))) s.append(Prieres.hm(t)).append(' ');
        return s.toString().trim();
    }

    @Test public void heuresDePriere() {
        assertEquals("capture MAWAQIT du fils", "07:23 12:52 14:27 16:48 18:11", jour(2026, 12, 23));
        assertEquals("07:07 13:07 15:08 17:41 18:57", jour(2027, 1, 31));
        // relevé sur les pages du calendrier 2026 (heure d'hiver et heure d'été)
        assertEquals("07:05 13:07 15:10 17:42 18:58", jour(2026, 2, 1));
        assertEquals("05:17 12:58 16:17 19:16 20:30", jour(2026, 3, 28));
        assertEquals("06:15 13:58 17:18 20:18 21:32", jour(2026, 3, 29));
        assertEquals("04:00 13:55 18:09 22:07 00:04", jour(2026, 6, 22));
        assertEquals("04:39 14:00 18:01 21:36 23:08", jour(2026, 8, 1));
        assertEquals("07:10 13:37 16:07 18:40 19:53", jour(2026, 10, 24));
        assertEquals("06:11 12:37 15:06 17:38 18:51", jour(2026, 10, 25));
        assertEquals("06:42 12:38 14:40 17:05 18:22", jour(2026, 11, 14));
        assertEquals("changement d'heure 2027 : le 28 mars", "06:17 13:58 17:17 20:16 21:30", jour(2027, 3, 28));
        assertEquals("année bissextile", 5, Prieres.duJour(java.time.LocalDate.of(2028, 2, 29)).length);
        // toute l'année : 5 heures dans l'ordre, qui changent doucement
        java.time.ZonedDateTime[] v = null;
        for (java.time.LocalDate d = java.time.LocalDate.of(2027, 1, 1); d.getYear() < 2033; d = d.plusDays(1)) {
            java.time.ZonedDateTime[] t = Prieres.duJour(d);
            for (int i = 1; i < 5; i++) assertTrue(d + "", t[i].isAfter(t[i - 1]));
            if (v != null) for (int i = 0; i < 5; i++)
                assertTrue(d + " saut " + i, Math.abs(java.time.Duration.between(v[i], t[i]).toMinutes() - 1440) <= 4);
            v = t;
        }
    }

    @Test public void rappelDePriere() {
        boolean[] a = {true, true, true, true, true, false};
        java.time.ZonedDateTime n = java.time.ZonedDateTime.of(2026, 12, 23, 16, 0, 0, 0, Prieres.ZONE);
        long[] q = Prieres.prochain(n, a);
        assertEquals(n.withMinute(38).toInstant().toEpochMilli(), q[0]);
        assertEquals(3, q[2]);
        assertEquals("après l'Isha : le Fajr de demain", 0, Prieres.prochain(n.withHour(22), a)[2]);
        a[0] = false;
        assertEquals("Fajr arrêté : Dohr", 1, Prieres.prochain(n.withHour(22), a)[2]);
        assertNull(Prieres.prochain(n, new boolean[6]));
        Rappels.R r = Prieres.rappel(q[1], 3);
        assertTrue(Prieres.preparer(r, q[0]));
        assertEquals("c'est l'heure de la prière du Maghrib dans 10 minutes", r.quoi);
        assertFalse("trop tard : rien", Prieres.preparer(r, q[1] + 20 * 60_000L));
    }

    /** Ça sonne : « oui » décroche, « non » refuse, seulement si le mot est dit tout seul. */
    @Test public void ouiNon() {
        for (String x : new String[]{"oui", "Oui", "oui oui", "ouais", "décroche", "décroche maman", "Allô"}) assertEquals(x, 1, OuiNon.sens(x));
        for (String x : new String[]{"non", "Non merci", "non non", "raccroche", "refuse"}) assertEquals(x, -1, OuiNon.sens(x));
        for (String x : new String[]{"", null, "appel de Sabrina", "oui je vais venir demain", "non", "oui non", "mais non enfin", "tu viens"})
            if (!"non".equals(x)) assertEquals(x, 0, OuiNon.sens(x));
    }

    /** L'hologramme passe par les 4 coins, sans sauter. */
    @Test public void hologrammeDesAppels() {
        Set<String> coins = new HashSet<>();
        float[] v = AppelVue.position(0);
        for (long t = 0; t <= 4L * AppelVue.ALLER_MS; t += 10) {
            float[] o = AppelVue.position(t);
            assertTrue(o[0] >= 0 && o[0] <= 1 && o[1] >= 0 && o[1] <= 1);
            assertTrue("saut à " + t, Math.abs(o[0] - v[0]) < 0.02 && Math.abs(o[1] - v[1]) < 0.02);
            if (t % AppelVue.ALLER_MS == 0) coins.add(Math.round(o[0]) + "" + Math.round(o[1]));
            v = o;
        }
        assertEquals(4, coins.size());
    }

    /** La télé plus faible que la voix proche ne passe plus ; la voix proche passe toujours, et on ne reste jamais sourd. */
    @Test public void voixProche() {
        Proche p = new Proche();
        for (int i = 0; i < 20; i++) assertTrue(p.ecouter(10, false, true));                  // rien appris : tout passe
        for (int i = 0; i < 10; i++) assertTrue(p.ecouter(2000, false, true));
        for (int i = 0; i < 10; i++) p.ecouter(400, false, false);                              // la fin de la traîne
        for (int i = 0; i < 100; i++) assertFalse(p.ecouter(400, i % 2 == 0, false));          // la télé, longtemps
        assertTrue(p.ecouter(1200, false, false));                                             // sa voix, plus douce
        for (int i = 0; i < 10; i++) p.ecouter(400, true, false);
        assertFalse(p.ecouter(1500, true, false));                                             // un choc pendant que Nour parle
        assertTrue(p.ecouter(1500, true, false));                                              // une vraie voix la coupe
        for (int i = 0; i < 10; i++) p.ecouter(5, false, true);
        boolean passe = false;
        for (int i = 0; i <= Proche.DOUTE; i++) passe |= p.ecouter(300, false, true);            // elle répond de plus loin
        assertTrue(passe);
        // la télé d'abord, puis sa voix : sa voix devient la référence
        Proche q = new Proche();
        for (int i = 0; i < 10; i++) q.ecouter(i % 3 == 0 ? 20 : 400, false, true);
        for (int i = 0; i < 15; i++) assertTrue(q.ecouter(2000, false, true));
        for (int i = 0; i < 8; i++) q.ecouter(400, false, false);
        assertFalse(q.ecouter(400, false, false));
        // le début du mot n'est pas perdu
        byte[] faible = new byte[3200], fort = new byte[3200];
        for (int i = 0; i < 1600; i++) { short a = (short) (i % 2 == 0 ? 300 : -300), b = (short) (a * 7); faible[2 * i] = (byte) a; faible[2 * i + 1] = (byte) (a >> 8); fort[2 * i] = (byte) b; fort[2 * i + 1] = (byte) (b >> 8); }
        assertEquals(1, q.filtrer(faible, 3200, false, false).size());
        assertEquals(0, q.filtrer(faible, 3200, false, false).get(0)[1]);
        assertEquals(3, q.filtrer(fort, 3200, false, false).size());
    }

    /** Pendant un appel : en haut et en bas, un toucher ne raccroche jamais ; au milieu, il raccroche. */
    @Test public void boutonsDesAppels() {
        for (float h : new float[]{640, 800, 915}) {
            for (float x = 0; x <= 360; x += 5) {
                for (float y = 0; y < AppelVue.HAUT; y += 5) assertTrue(AppelVue.zone(x, y, 360, h) != AppelVue.RACCROCHER);
                for (float y = h - AppelVue.BAS; y <= h; y += 5) assertTrue(AppelVue.zone(x, y, 360, h) != AppelVue.RACCROCHER);
            }
            assertEquals(AppelVue.RACCROCHER, AppelVue.zone(180, h / 2 - 20, 360, h));
            assertEquals(AppelVue.IMAGE, AppelVue.zone(38, 74, 360, h));
            assertEquals(AppelVue.HAUT_PARLEUR, AppelVue.zone(300, 80, 360, h));
            assertEquals(AppelVue.HAUT_PARLEUR, AppelVue.zone(90, h - 160, 360, h));
            assertEquals(AppelVue.MICRO, AppelVue.zone(270, h - 160, 360, h));
            assertEquals(AppelVue.IMAGE, AppelVue.zone(180, h - 64, 360, h));
        }
    }

    /** Prière : exactement 3 fois « bip bip », doux, en 2 secondes. */
    @Test public void bipsDePriere() {
        short[] s = Bips.son();
        assertEquals(Bips.TAUX * Bips.DUREE_MS / 1000, s.length);
        int max = 0, fin = -1;
        java.util.List<Integer> debuts = new java.util.ArrayList<>();
        for (int i = 0; i < s.length; i++) {
            max = Math.max(max, Math.abs(s[i]));
            if (Math.abs(s[i]) < 300) continue;
            if (fin < 0 || i - fin > Bips.TAUX / 20) debuts.add(i * 100 / Bips.TAUX);     // plus de 0,05 s de silence : un autre bip
            fin = i;
        }
        assertEquals("6 bips : " + debuts, 6, debuts.size());
        for (int k = 0; k < 6; k += 2) assertTrue("« bip bip » bien groupés", debuts.get(k + 1) - debuts.get(k) < 30);
        for (int k = 2; k < 6; k += 2) assertTrue("un silence entre deux", debuts.get(k) - debuts.get(k - 1) > 40);
        assertTrue("doux : " + max, max > 32767 / 5 && max < 32767 * 2 / 5);
        assertTrue("commence et finit en silence", debuts.get(0) >= 15 && s.length - fin > Bips.TAUX / 10);
        assertTrue("pas de voix demandée à Sofia", Conversation.CONSIGNE.contains("bip bip"));
    }

    @Test public void tasbih() throws Exception {
        assertArrayEquals(new int[][]{{0, 33}, {1, 33}, {2, 34}}, Tasbih.programme("", 0, 34));
        assertArrayEquals(new int[][]{{0, 33}, {1, 33}, {2, 33}}, Tasbih.programme(" on fait le tasbih ", 0, 33));
        assertArrayEquals(new int[][]{{3, 100}}, Tasbih.programme("Astaghfirullah", 0, 34));
        assertArrayEquals(new int[][]{{4, 50}}, Tasbih.programme("la ilaha illallah", 50, 34));
        assertArrayEquals(new int[][]{{5, 10}}, Tasbih.programme("salat sur le prophete", 0, 34));
        // le compte se fait dans le son : ici 3 phrases séparées par 1 seconde de silence
        java.nio.ByteBuffer t = java.nio.ByteBuffer.allocate(24000 * 2 * 6).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        int[] force = {6000, 0, 9000, 0, 6000, 0};
        int[] duree = {24000, 24000, 30000, 24000, 24000, 18000};
        for (int k = 0; k < 6; k++) for (int i = 0; i < duree[k]; i++) t.putShort((short) (i % 2 == 0 ? force[k] : -force[k]));
        assertEquals(3, Tasbih.compter(t.array(), 3));
        assertEquals("elle n'en a dit que 2", 2, Tasbih.compter(java.util.Arrays.copyOf(t.array(), 24000 * 2 * 3), 3));
        assertEquals("sans silence : on garde la demande", 3, Tasbih.compter(java.util.Arrays.copyOf(t.array(), 24000 * 2), 3));
        // les paquets tombent juste : 33 = 11 x 3, 34 = 11 x 3 + 1
        for (int total : new int[]{33, 34, 100}) {
            int fait = 0, tours = 0;
            while (fait < total) { fait += Tasbih.paquet(0, total - fait); tours++; }
            assertEquals(total, fait);
            assertEquals((total + 2) / 3, tours);
        }
        assertEquals(1, Tasbih.paquet(5, 10));
    }

    @Test public void quiParle() {
        QuiParle.retourHajja();
        assertTrue(QuiParle.hajja());
        for (String x : new String[]{"", null, "hadja", "Maman", "la Hajja", "???"}) { QuiParle.changer(x); assertTrue("doute = Hajja : " + x, QuiParle.hajja()); }
        String k = QuiParle.changer("kamal");
        assertEquals("Kamal", QuiParle.nom());
        assertTrue(k.contains("JAMAIS « Hajja »"));
        for (String x : new String[]{k, Conversation.CONSIGNE}) { assertFalse(x.contains("bouffon")); assertFalse(x.toLowerCase().contains("mode blague")); }
        QuiParle.retourHajja();
        assertEquals("Hajja", QuiParle.nom());
    }

    @Test public void outilsDeSofia() throws Exception {
        org.json.JSONArray f = Conversation.outils().getJSONObject(0).getJSONArray("functionDeclarations");
        Set<String> noms = new HashSet<>();
        for (int i = 0; i < f.length(); i++) assertTrue("en double", noms.add(f.getJSONObject(i).getString("name")));
        for (String n : new String[]{"regarder", "arreter_regarder", "tasbih", "qui_parle", "retenir_parler", "heures_priere", "appeler", "confirmer_appel"}) assertTrue(n, noms.contains(n));
        assertFalse(f.toString().contains("blague"));
    }

    @Test public void normalisationDesPhrases() {
        assertEquals(" television algerienne ", MainActivity.norm("Télévision Algérienne !"));
        assertEquals(" chaine suivante ", CatalogueTV.norm("Chaîne suivante"));
        assertEquals("La Mecque", CatalogueTV.nomCourt("La Mecque — Saudi Quran TV"));
        assertEquals("Canal Algérie", CatalogueTV.nomCourt("TV2 — Canal Algérie"));
    }

    private static byte[] ton(int n, int force) {
        byte[] b = new byte[n * 2];
        for (int i = 0; i < n; i++) { int v = (int) (force * Math.sin(i * 0.05)); b[2 * i] = (byte) v; b[2 * i + 1] = (byte) (v >> 8); }
        return b;
    }

    /** Le logo suit la voix qu'on ENTEND, pas celle qui attend dans la file. */
    @Test public void niveauSuitLaVoix() {
        long[] lu = {0};
        Niveau.Tete tete = () -> lu[0], autre = () -> 18000;
        Niveau.ouvrir(24000, tete);
        byte[] rien = new byte[24000], voix = ton(12000, 9000);
        Niveau.ecrire(tete, rien, 0, rien.length);                // une demi-seconde de silence, puis de voix
        for (int i = 0; i < voix.length; i += 482) Niveau.ecrire(tete, voix, i, Math.min(482, voix.length - i));
        assertEquals(0f, Niveau.maintenant(), 0f);
        lu[0] = 18000;
        assertTrue(Niveau.maintenant() > 0.5f && Niveau.maintenant() <= 1f);
        lu[0] = 48000;                                            // plus rien d'écrit : silence
        assertEquals(0f, Niveau.maintenant(), 0f);
        lu[0] = 18000;
        Niveau.vider(autre);                                      // un ancien haut-parleur qui se ferme ne dérange pas le nouveau
        Niveau.fermer(autre);
        Niveau.ecrire(autre, voix, 0, voix.length);
        assertTrue(Niveau.maintenant() > 0.5f);
        Niveau.vider(tete);                                       // un toucher la fait taire
        lu[0] = 0;
        assertEquals(0f, Niveau.maintenant(), 0f);
        Niveau.fermer(tete);
    }

    /** Une voix douce anime le logo presque autant qu'une voix forte ; le bruit de fond, pas du tout. */
    @Test public void niveauVoixDouce() {
        long[] lu = {12000};
        Niveau.Tete tete = () -> lu[0];
        Niveau.ouvrir(24000, tete);
        Niveau.ecrire(tete, ton(24000, 60), 0, 48000);
        assertEquals(0f, Niveau.maintenant(), 0f);
        for (int i = 0; i < 15; i++) Niveau.ecrire(tete, ton(24000, 1800), 0, 48000);
        lu[0] = 24000 * 15;
        assertTrue("douce : " + Niveau.maintenant(), Niveau.maintenant() > 0.35f);
        Niveau.fermer(tete);
    }

    /** Le prénom apparaît quand elle parle, tient pendant les petites pauses, puis tout revient au repos. */
    @Test public void logoParleEtRevient() {
        LogoEtat e = new LogoEtat();
        for (int i = 0; i < 120; i++) e.avancer(1 / 60f, 0f, true);
        assertTrue(e.ecoute > 0.9f && e.fusion == 0f && !e.parle());
        float avant = 0;
        for (int i = 0; i < 180; i++) {
            float n = i % 60 < 40 ? (float) Math.abs(Math.sin(i * 0.3)) : 0f;    // des syllabes et des pauses d'un tiers de seconde
            e.avancer(1 / 60f, n, true);
            assertTrue("saut", Math.abs(e.fusion - avant) < 0.03f && e.voix >= 0f && e.voix <= 1f);
            avant = e.fusion;
        }
        assertEquals(1f, e.fusion, 0f);
        assertTrue(e.syllabes[3] < 3f && e.syllabes[0] <= e.syllabes[1]);
        for (int i = 0; i < 300; i++) e.avancer(1 / 60f, 0f, false);
        assertTrue(e.fusion == 0f && e.parole == 0f && e.voix < 0.01f && !e.vif() && e.repos() > 1f);
    }

    /** Un téléphone en retard : le logo reste calé sur la voix, il ne se met pas au ralenti. */
    @Test public void logoRattrapeLeRetard() {
        LogoEtat vite = new LogoEtat(), lent = new LogoEtat();
        for (int i = 0; i < 120; i++) vite.avancer(1 / 60f, 0.7f, true);
        for (int i = 0; i < 8; i++) lent.avancer(0.25f, 0.7f, true);
        assertEquals(vite.fusion, lent.fusion, 0.01f);
        assertEquals(vite.t, lent.t, 0.01f);
        assertEquals(vite.voix, lent.voix, 0.05f);
    }

    /** Une semaine sans arrêt : les angles restent petits, donc précis, et le logo avance toujours. */
    @Test public void logoUneSemaine() {
        LogoEtat e = new LogoEtat();
        for (int i = 0; i < 7 * 24 * 3600 * 2; i++) e.avancer(0.5f, 0f, false);
        assertTrue(e.angle <= LogoEtat.TOUR_ANGLE && e.phase <= LogoEtat.TOUR_PHASE && e.courant <= LogoEtat.TOUR_COURANT && e.t < 3700f);
        float a = e.angle;
        e.avancer(1 / 60f, 0f, false);
        assertNotEquals(a, e.angle, 1e-6f);
    }

    private static LogoRythme rythme(int cote) { LogoRythme r = new LogoRythme(); r.ecran(cote); return r; }
    private static int images(LogoRythme r, float ms, int combien) {
        for (int i = 0; i < combien; i++) { if (r.arrete()) return i; r.image(ms * (r.finesse() / 1080f) * (r.finesse() / 1080f), 1000L); }
        return combien;
    }

    /** Un téléphone rapide garde la plus belle image ; un moyen l'allège ; un très lent arrête le mouvement en moins de 3 secondes. */
    @Test public void logoNeRalentitJamaisLeTelephone() {
        LogoRythme s23 = rythme(1080);
        assertTrue(s23.finesse() == 340 && !s23.pret());         // il commence petit, caché derrière le logo fixe
        images(s23, 4f, 30);                                      // une demi-seconde plus tard, il est au plus fin
        assertTrue("s23 : " + s23.finesse(), s23.finesse() == 1080 && s23.pret());
        images(s23, 4f, 5000);
        assertTrue(s23.finesse() == 1080 && !s23.lent() && !s23.arrete());

        LogoRythme moyen = rythme(1080);
        images(moyen, 25f, 5000);
        assertTrue("moyen : " + moyen.finesse(), moyen.finesse() < 1080 && moyen.finesse() >= 450 && !moyen.arrete());
        assertTrue(25f * moyen.finesse() * moyen.finesse() / (1080f * 1080f) <= LogoRythme.PERMIS);

        LogoRythme faible = rythme(1080);
        images(faible, 150f, 5000);
        assertTrue(faible.finesse() == 340 && faible.lent() && !faible.arrete());

        LogoRythme sansCarte = rythme(1080);
        int n = images(sansCarte, 900f, 5000);
        assertTrue("arrêt après " + n, sansCarte.arrete() && n < 8);
        assertFalse(sansCarte.reessayer(400_000L));               // il ne peut pas : on n'insiste pas

        LogoRythme occupe = rythme(1080);
        images(occupe, 300f, 5000);
        assertTrue(occupe.arrete());
        assertFalse(occupe.reessayer(60_000L));                   // pas tout de suite
        assertTrue(occupe.reessayer(400_000L));                   // le téléphone était peut-être seulement occupé
        assertFalse(occupe.arrete());

        LogoRythme logiciel = rythme(1080);                       // pas de carte graphique : jamais d'animation
        logiciel.jamais();
        assertTrue(logiciel.arrete());
        assertFalse(logiciel.reessayer(100_000_000L));
        logiciel.recommencer();                                   // sauf si le fils le rallume lui-même dans le menu
        assertTrue(!logiciel.arrete() && !logiciel.pret() && logiciel.finesse() == 340);
    }

    /** Un ralentissement passager : l'image s'allège, puis redevient belle toute seule, sans hésiter sans fin. */
    @Test public void logoRetrouveSaFinesse() {
        for (int[] x : new int[][]{{1440, 1440}, {1080, 1080}, {720, 810}}) {      // jamais plus fin que l'écran
            LogoRythme e = rythme(x[0]);
            images(e, 0.5f, 200);
            assertEquals(x[1], e.finesse());
        }
        LogoRythme r = rythme(1080);
        images(r, 40f, 100);
        assertTrue(r.finesse() < 1080);
        images(r, 3f, 3000);
        assertEquals(1080, r.finesse());
        int changements = 0, avant = r.finesse();
        for (int k = 0; k < 40; k++) { images(r, k % 2 == 0 ? 14f : 6f, 700); if (r.finesse() != avant) { changements++; avant = r.finesse(); } }
        assertTrue("trop de changements : " + changements, changements <= 10);
        // une mauvaise matinée est vite oubliée : plus tard, l'image redevient belle
        LogoRythme h = rythme(1080);
        images(h, 3f, 200);
        for (int k = 0; k < 5; k++) { for (int i = 0; i < 24; i++) h.image(12f, 1000L); images(h, 1f, 400); }
        assertEquals(810, h.finesse());                           // il n'hésite plus : il est remonté quatre fois
        assertTrue(h.aise());
        for (int i = 0; i < 2000; i++) h.image(1f, 1000L + 11 * 60_000L);
        assertEquals(1080, h.finesse());
        assertFalse("déjà au plus fin", h.aise());
    }

    /** Le bip ne revient pas dans le micro ; une vraie voix passe. */
    @Test public void echoDuBip() {
        assertTrue(Conversation.echo(ton(1600, 300), 3200));
        assertFalse(Conversation.echo(ton(1600, 6000), 3200));
    }

    /** « Tu peux parler » : une seule sonnette, sans trou au milieu, qui monte. « Ça n'a pas marché » : deux coups séparés, plus graves. */
    @Test public void sonnetteEtRefus() {
        assertTrue(Sons.PARLE[1] > Sons.PARLE[0]);
        assertEquals(1, coups(Sons.sonnette(Sons.PARLE_MS)));
        assertEquals(1, coups(Sons.sonnette(Sons.VOCAL_MS)));
        assertEquals(2, coups(Sons.refus()));
    }
    private static int coups(byte[] b) {
        int n = 0;
        boolean dedans = false;
        for (int o = 0; o + 960 <= b.length; o += 960) {                        // 20 ms
            boolean son = force(java.util.Arrays.copyOfRange(b, o, o + 960)) > 300;
            if (son && !dedans) n++;
            dedans = son;
        }
        return n;
    }

    /** Les petits sons : courts, sans clic, jamais trop forts. */
    @Test public void petitsSons() {
        for (byte[] b : new byte[][]{Sons.sonnette(Sons.PARLE_MS), Sons.sonnette(Sons.VOCAL_MS), Sons.notes(Sons.FIN, 120), Sons.refus()}) {
            int max = 0, avant = 0, saut = 0;
            for (int i = 0; i < b.length; i += 2) {
                int v = (short) ((b[i] & 0xff) | (b[i + 1] << 8));
                max = Math.max(max, Math.abs(v)); saut = Math.max(saut, Math.abs(v - avant)); avant = v;
            }
            assertTrue(max > 5000 && max < 16000);
            assertTrue("clic " + saut, saut < 5000);
            assertEquals(0, avant);
        }
        assertTrue(Conversation.toutFerme());
    }

    /** Avant la télé, TikTok ou un appel : elle finit toujours sa phrase. */
    @Test public void elleFinitSaPhrase() {
        assertFalse(Conversation.annonceFinie(6000, 1500, 2000, 4000, 0));       // longue phrase, après 6 secondes : on attend encore
        assertTrue(Conversation.annonceFinie(9000, 1500, 2000, 0, 100));         // finie
        assertFalse(Conversation.annonceFinie(3000, 1500, -200, 0, 800));        // petit trou au milieu
        assertTrue(Conversation.annonceFinie(6000, 1500, -200, 0, 3000));        // Google n'a pas dit « fini »
        assertFalse(Conversation.annonceFinie(1000, -500, -200, 0, 1000));       // elle n'a pas encore commencé
        assertTrue(Conversation.annonceFinie(5000, -500, -200, 0, 4500));        // elle ne dira rien
        assertTrue(Conversation.annonceFinie(31000, 1500, -1, 5000, 0));         // jamais bloqué
        assertTrue(SofiaDit.bonne("Voilà Canal Algérie, Hajja. Vous pouvez écouter.", "C'est bon, c'est ouvert. Voilà Canal Algérie, vous pouvez écouter.", 4));
    }

    /** Batterie : 30, 15 et 7 %, une fois chacun ; rien la nuit ni en charge ; une dernière fois à 21 h. */
    @Test public void batterie() {
        assertEquals(0, Batterie.decider(31, false, 100, 10, false));
        assertEquals(30, Batterie.decider(30, false, 100, 10, false));
        assertEquals(0, Batterie.decider(28, false, 30, 10, false));
        assertEquals(15, Batterie.decider(15, false, 30, 10, false));
        assertEquals(7, Batterie.decider(5, false, 100, 10, false));
        assertEquals(0, Batterie.decider(5, false, 7, 10, false));
        assertEquals(0, Batterie.decider(5, true, 100, 10, false));
        assertEquals(0, Batterie.decider(5, false, 100, 23, false));
        assertEquals(0, Batterie.decider(5, false, 100, 7, false));
        assertEquals(30, Batterie.decider(25, false, 30, 21, false));
        assertEquals(0, Batterie.decider(25, false, 30, 21, true));
        int fois = 0, dit = 100;
        for (int n = 100; n >= 1; n--) { int s = Batterie.decider(n, false, dit, 14, false); if (s > 0) { fois++; dit = s; } }
        assertEquals(3, fois);
        assertFalse(Batterie.phrase(30, 30).contains("Hajja"));
    }

    // ------------------------------------------------------------------ version 36 : décor vivant et logo toujours devant
    /** Le décor : la lumière se lève, le message arrive vite la première fois, puis rarement, et jamais pendant un appel. */
    @Test public void decorMessageCache() {
        float e = 2.144f;
        for (int graine = 0; graine < 20; graine++) {
            LogoScene s = new LogoScene(graine);
            for (int i = 0; i < 120; i++) s.avancer(1 / 60f, 9f, false, e);
            assertEquals(0f, s.aube(), 0f);                          // tant que le logo n'est pas montré : rien ne bouge
            s.lever();
            float premier = -1, fin = -1, deuxieme = -1;
            for (int i = 0; i < 60 * 200; i++) {
                boolean avant = s.message >= 0f;
                s.avancer(1 / 60f, 9f, false, e);
                if (!avant && s.message >= 0f) { if (premier < 0) premier = i / 60f; else if (deuxieme < 0) deuxieme = i / 60f; }
                if (avant && s.message < 0f && fin < 0) fin = i / 60f;
            }
            assertEquals(1f, s.aube(), 0f);
            assertTrue("premier " + premier, premier > 10 && premier < 20);
            assertEquals(LogoScene.MESSAGE_S, fin - premier, 0.2f);
            assertTrue("deuxieme " + deuxieme, deuxieme - fin > 90 && deuxieme - fin < 110);
        }
        LogoScene.appel = true;
        LogoScene s = new LogoScene(1);
        s.toutDeSuite();
        for (int i = 0; i < 60 * 60; i++) s.avancer(1 / 60f, 9f, true, e);
        assertTrue(s.message < 0f);
        LogoScene.appel = false;
        for (int i = 0; i < 60 * 60; i++) s.avancer(1 / 60f, 0f, true, e);      // elle parle ou elle écoute tout le temps : pas de message non plus
        assertTrue(s.message < 0f);
    }

    /** Une heure de comètes : toujours assez de place dans les tableaux, jamais un nombre faux. */
    @Test public void decorCometes() {
        float[] r = new float[Math.max(LogoScene.RUBAN_MAX, LogoScene.POUDRE_MAX) * LogoScene.CHAMPS], c = new float[8];
        int vues = 0;
        for (float e : new float[]{1.6f, 2.144f, 2.3f}) {
            LogoScene s = new LogoScene(5);
            s.toutDeSuite();
            for (int i = 0; i < 20 * 1200; i++) {
                s.avancer(0.05f, 9f, i % 2 == 0, e);
                for (int k = 0; k < 4; k++) {
                    int n = k < 2 ? s.ruban(r, k == 0, e) : s.poudre(r, k == 2, e);
                    vues += n > 0 ? 1 : 0;
                    for (int j = 0; j < n * LogoScene.CHAMPS; j++) if (Float.isNaN(r[j]) || Float.isInfinite(r[j])) fail("nombre faux");
                }
                s.reflets(c, e);
                assertTrue(c[2] >= c[6]);
            }
        }
        assertTrue(vues > 1000);
    }

    /** Le tour de Nour commence et finit hors de l'écran, et passe bien autour du logo. */
    @Test public void decorTourDeNour() {
        float e = 2.144f;
        for (int sens : new int[]{-1, 1}) for (int tours : new int[]{0, 1}) {
            LogoScene.Comete c = LogoScene.tour(sens, tours, 0f, 1f);
            float[] p = new float[2];
            c.place(1f, e, p);
            assertTrue("fin " + p[1], p[1] < 0);
            float bas = 0;
            for (float u = 0; u <= 1f; u += 0.005f) {
                c.place(u, e, p);
                assertTrue(Math.hypot(p[0] - 0.5, p[1] - LogoScene.CENTRE * e) > LogoScene.RAYON - 0.001);       // jamais sur le visage du logo
                bas = Math.max(bas, p[1] / e);
            }
            assertTrue("bas " + bas, bas > 0.66f && bas < 0.68f);
        }
    }

    /** Le téléphone tenu penché longtemps : le décor revient au milieu. */
    @Test public void decorPenche() {
        LogoScene s = new LogoScene(1);
        s.penche(0, 5, 0.06f);
        for (int i = 0; i < 10; i++) s.penche(3, 5, 0.06f);
        for (int i = 0; i < 30; i++) s.glisser(1 / 60f);
        assertTrue(s.inclX > 0.4f && s.inclX <= 1f);
        for (int i = 0; i < 400; i++) s.penche(3, 5, 0.06f);
        for (int i = 0; i < 60; i++) s.glisser(1 / 60f);
        assertEquals(0f, s.inclX, 0.02f);
    }

    /** L'écran couché par la télé : un doigt sur la croix est toujours vu au bon endroit. */
    @Test public void logoToujoursDebout() {
        float l = 1080, h = 2340, x = 990, y = 200;                   // un point sur le téléphone tenu droit
        float[] d = ToujoursDroit.droit(x, y, l, h, 0);
        assertArrayEquals(new float[]{x, y}, d, 0f);
        assertArrayEquals(new float[]{x, y}, ToujoursDroit.droit(y, l - x, h, l, 1), 0f);
        assertArrayEquals(new float[]{x, y}, ToujoursDroit.droit(l - x, h - y, l, h, 2), 0f);
        assertArrayEquals(new float[]{x, y}, ToujoursDroit.droit(h - y, x, h, l, 3), 0f);
    }

    /** Nour revient toute seule, mais ne coupe jamais une vidéo, une musique, un appel ou un enregistrement. */
    @Test public void retourTouteSeule() {
        long deux = 120_000, trente = 30 * 60_000;
        assertEquals(0, AppuiWhatsApp.retourSeul(false, false, false, 60_000, deux, trente));
        assertEquals(2, AppuiWhatsApp.retourSeul(false, false, false, 121_000, deux, trente));
        assertEquals(2, AppuiWhatsApp.retourSeul(true, false, false, 121_000, deux, trente));
        assertEquals(0, AppuiWhatsApp.retourSeul(false, true, false, 5 * trente, deux, trente));        // musique lancée par quelqu'un qui voit : on n'y touche pas
        assertEquals(0, AppuiWhatsApp.retourSeul(true, true, false, 29 * 60_000, deux, trente));
        assertEquals(1, AppuiWhatsApp.retourSeul(true, true, false, 31 * 60_000, deux, trente));        // la croix, puis 30 minutes sans toucher : le logo, et le son continue
        assertEquals(0, AppuiWhatsApp.retourSeul(true, false, true, 5 * trente, deux, trente));
    }

    @Test public void motsPourRaccrocher() {
        for (String m : new String[]{"Raccrocher", "Terminer", "Mettre fin à l'appel", "Hang up", "End call", "Fin"}) assertTrue(m, AppuiWhatsApp.motRaccrocher(m));
        for (String m : new String[]{"Répondre", "Haut-parleur", "Fin de semaine", "Terminer la mise à jour", "Enfin", ""}) assertFalse(m, AppuiWhatsApp.motRaccrocher(m));
        assertFalse(AppuiWhatsApp.motRaccrocher(null));
    }

    // ------------------------------------------------------------------ version 37 : ne plus perdre un mot, et un doigt comme sur TikTok
    /** Deux syllabes courtes (« tik-tok »), avec le bruit d'une pièce, comme le micro les donne. */
    private static byte[] motCourt(double force, double bruit, int avantMs, int apresMs) {
        java.util.Random r = new java.util.Random(5);
        int av = 16 * avantMs, n = av + 16 * 330 + 16 * apresMs;
        byte[] b = new byte[n * 2];
        double p = 0;
        for (int i = 0; i < n; i++) {
            p = 0.9 * p + r.nextGaussian();
            double x = p * bruit / 2.3, t = (i - av) / 16.0;                 // en ms depuis le début du mot
            for (double[] s : new double[][]{{0, 110}, {190, 330}}) if (t >= s[0] && t < s[1]) {
                double e = Math.sin(Math.PI * (t - s[0]) / (s[1] - s[0])), v = 0;
                for (int h = 1; h < 14; h++) v += Math.sin(2 * Math.PI * 187 * h * t / 1000) / (1 + 0.15 * h);
                x += force * e * v / 1.6;
            }
            int v = (int) Math.max(-32768, Math.min(32767, x));
            b[2 * i] = (byte) v;
            b[2 * i + 1] = (byte) (v >> 8);
        }
        return b;
    }
    private static java.util.List<Integer> ecouter(Oreille o, byte[] b) {
        java.util.List<Integer> l = new java.util.ArrayList<>();
        for (int i = 0; i + 3200 <= b.length; i += 3200) { int q = o.ajouter(java.util.Arrays.copyOfRange(b, i, i + 3200), 3200); if (q == Oreille.FINI || q == Oreille.BRUIT) l.add(q); }
        return l;
    }
    private static int finis(java.util.List<Integer> l) { return java.util.Collections.frequency(l, Oreille.FINI); }

    /** Le micro s'ouvre et elle parle aussitôt, dans une pièce totalement silencieuse (beaucoup de téléphones enlèvent tout le bruit) : c'était la panne du vrai téléphone. */
    @Test public void oreilleEntendDansUnSilenceParfait() {
        for (double bruit : new double[]{0, 1, 2, 4, 20}) for (int avant : new int[]{0, 60, 200, 700, 3000}) {
            Oreille o = new Oreille();
            assertEquals("bruit " + bruit + ", " + avant + " ms avant", 1, finis(ecouter(o, motCourt(2500, bruit, avant, 2000))));
        }
    }

    /** Un « oui » a presque la même force du début à la fin : ce n'est pas un ventilateur pour autant. */
    @Test public void oreilleEntendUnOuiTenu() {
        byte[] b = new byte[16000 * 2 * 3];
        for (int i = 16000; i < 16000 + 3520; i++) { double v = 0; for (int h = 1; h < 10; h++) v += Math.sin(2 * Math.PI * 210 * h * i / 16000) / h; int x = (int) (2500 * v); b[2 * i] = (byte) x; b[2 * i + 1] = (byte) (x >> 8); }
        b[2] = 1;
        assertEquals(1, finis(ecouter(new Oreille(), b)));
    }

    @Test public void voletDesNotifications() {
        Volet v = new Volet();
        assertEquals(Volet.RIEN, v.doigt(0, 500, 20, 3));
        assertEquals(Volet.RIEN, v.doigt(2, 500, 60, 3));
        assertEquals(Volet.OUVRIR, v.doigt(2, 510, 200, 3));
        assertEquals(Volet.PRIS, v.doigt(2, 510, 400, 3));
        assertEquals(Volet.PRIS, v.doigt(1, 510, 600, 3));
        assertEquals(Volet.RIEN, v.doigt(0, 500, 700, 3));                        // une vidéo qu'on fait descendre
        assertEquals(Volet.RIEN, v.doigt(2, 500, 1500, 3));
        assertEquals(Volet.RIEN, v.doigt(0, 500, 20, 3));                         // un simple toucher tout en haut
        assertEquals(Volet.RIEN, v.doigt(1, 503, 26, 3));
        v.doigt(0, 500, 20, 3);
        assertEquals(Volet.OUVRIR, v.doigt(3, 500, 80, 3));                       // Android a pris le geste
    }

    @Test public void oreilleEntendUnMotCourt() {
        for (double[] c : new double[][]{{3000, 20}, {900, 20}, {450, 15}, {1500, 150}, {1200, 300}, {3000, 700}}) {
            Oreille o = new Oreille();
            assertEquals("voix " + c[0] + " bruit " + c[1], 1, finis(ecouter(o, motCourt(c[0], c[1], 1500, 2000))));
            int debut = (int) (o.debut() / 32);
            assertTrue("début " + debut, debut <= 1500 && debut > 1100);        // jamais coupé, avec un peu de silence devant
            assertTrue("durée " + o.dureeMs(), o.dureeMs() >= 330 && o.dureeMs() < 1000);
            assertEquals(o.dureeMs() * 32, o.dernier().length);
        }
    }

    @Test public void oreilleNePrendPasLeBruitPourUneVoix() {
        for (double bruit : new double[]{0, 20, 150, 500, 1200}) assertEquals("bruit " + bruit, 0, finis(ecouter(new Oreille(), motCourt(0, bruit, 3000, 3000))));
        byte[] chocs = motCourt(0, 25, 2000, 3000);                             // un ongle qui tape l'écran, quatre fois
        for (int k = 0; k < 4; k++) for (int i = 0; i < 480; i++) { int o = (32000 + k * 5000 + i) * 2, v = (int) (6000 * Math.exp(-i / 90.0) * Math.sin(i * 0.7)); chocs[o] = (byte) v; chocs[o + 1] = (byte) (v >> 8); }
        assertFalse(ecouter(new Oreille(), chocs).contains(Oreille.FINI));
        byte[] tele = motCourt(0, 900, 6000, 9000);                             // un bruit qui ne s'arrête jamais
        assertFalse(ecouter(new Oreille(), tele).contains(Oreille.FINI));
    }

    private static String source(String nom) throws Exception { return new String(Files.readAllBytes(Paths.get("src/main/java/fr/maman/vocal/" + nom)), StandardCharsets.UTF_8); }

    /** Nour 90 : « Oui ? » à la place de la sonnette, partout ; le micro ne l'entend pas ; jamais juste après une question. */
    @Test public void ouiALaPlaceDuBip() throws Exception {
        String c = source("Conversation.java"), m = source("MainActivity.java");
        assertFalse(m.contains("Sons.parleVocal("));
        assertEquals("une seule façon de le dire, une fois connectée (et la deuxième chance après un bruit)", 2, c.split("[^d] tuPeuxParler\\(\\);", -1).length - 1);
        assertFalse("jamais avant Google", c.contains("bipTot"));
        assertFalse(SofiaDit.jouvre("TikTok").startsWith("Oui"));
        assertFalse(SofiaDit.jeMets("Coran").startsWith("Oui"));
        int a = c.indexOf("private void tuPeuxParler("), f = c.indexOf("private void sonnette(");
        String t = c.substring(a, f);
        assertTrue("micro fermé avant le son", t.indexOf("ouiJusqua = Math.max") > 0 && t.indexOf("ouiJusqua = Math.max") < t.indexOf("hp.ecrire(oui)"));
        assertTrue("question d'abord", t.indexOf("seule)") < t.indexOf("hp.ecrire(oui)"));
    }

    /** Nour 91 : elle discute normalement, et les ordres restent des ordres. */
    @Test public void discussionEtOrdres() throws Exception {
        for (String x : new String[]{Conversation.CONSIGNE, Darja.consigne(Conversation.CONSIGNE)}) {
            assertTrue(x.contains(Conversation.DISCUTER));
            assertTrue(x.contains("UNE COMMANDE"));
            assertFalse(x.contains("une ou deux à la fois"));
        }
        assertFalse(Conversation.ENTRE_EUX.contains("AU MOINDRE DOUTE"));
        assertTrue(source("Conversation.java").contains("getInt(SILENCE, 30)"));
        assertNull("parler de TikTok ne l'ouvre pas", OrdreSimple.appli("Qu'est-ce que les gens regardent sur TikTok"));
        assertEquals("tiktok", OrdreSimple.appli("Mets TikTok").toLowerCase());
        assertFalse(Conversation.inutile(29_000, 29_000, false, 30_000));
        assertTrue(Conversation.inutile(31_000, 31_000, false, 30_000));
    }

    /** Nour 95 : la photo couvre toujours le cercle, les yeux sont à leur place, et elle ne quitte pas le téléphone. */
    @Test public void photoAuMilieuDuCercle() throws Exception {
        for (int[] t : new int[][]{{852, 1846}, {1600, 1200}, {1200, 1600}, {300, 300}}) for (float k : new float[]{0, 0.5f, 3, 1000}) for (float x : new float[]{-9000, 0, 9000}) {
            float[] p = Portrait.borner(k, x, x, t[0], t[1]);
            assertTrue(p[1] <= 0.01f && p[1] + t[0] * p[0] >= Portrait.COTE - 0.1f);
            assertTrue(p[2] <= Portrait.HAUT + 0.01f && p[2] + t[1] * p[0] >= Portrait.BAS - 0.1f);
        }
        float[] p = Portrait.surLesYeux(430, 712, 92, 852, 1846);
        assertEquals(512, 430 * p[0] + p[1], 1);
        assertEquals(400, 712 * p[0] + p[2], 1);
        assertTrue(source("Portrait.java").contains("getNoBackupFilesDir"));
        assertFalse(source("Portrait.java").contains("Journal."));
        assertFalse(java.util.Arrays.asList(Sauvegarde.FICHIERS).contains("portrait"));
    }

    /** Nour 96 : l'image déjà complète, et les lettres d'or qui arrivent et repartent. */
    @Test public void imageCompleteEtLettresDOr() throws Exception {
        int[] px = new int[100 * 90];
        for (int y = 0; y < 90; y++) for (int x = 0; x < 100; x++) if (Math.hypot(x - 52, y - 44) <= 40) px[y * 100 + x] = 0xFF102030;
        assertArrayEquals("le rond exact", new float[]{12, 4, 81}, Portrait.cadre(px, 100, 90), 0.01f);
        java.util.Arrays.fill(px, 0xFFFFFFFF);
        float[] r = Portrait.cadre(px, 100, 90);
        assertTrue(r[2] < 90 && r[2] > 87 && Math.abs(r[0] + r[2] / 2 - 50) < 0.01f);

        LettresOr o = new LettresOr();
        o.la = true;
        int phrases = 0, noms = 0;
        boolean arrivees = false;
        for (int i = 0; i < 30 * 200; i++) {
            o.avancer(1 / 30f, false, false);
            if (o.k >= LettresOr.FIN && o.o == 0f) { if (!arrivees) { arrivees = true; if (o.quoi == LettresOr.PHRASE) phrases++; else noms++; } } else arrivees = false;
        }
        assertTrue(phrases >= 1 && noms > 2 * phrases);
        while (o.k < LettresOr.FIN || o.o > 0f) o.avancer(1 / 30f, false, false);
        for (int i = 0; i < 30 * 60; i++) o.avancer(1 / 30f, true, false);
        assertTrue("rien ne commence pendant que Nour parle", o.visible() && !o.bouge());
        for (int i = 0; i < 20; i++) o.avancer(1 / 30f, false, true);
        for (int i = 0; i < 30 * 60; i++) { o.avancer(1 / 30f, false, true); assertFalse("un appel : la place est au nom", o.visible()); }
        assertFalse(source("Portrait.java").contains("Journal."));
    }

    /** Nour 94 : le nom dès la première sonnerie : Android prévient (numéro, notification, sonnerie), et le nom est dessiné entier dès la première image. */
    @Test public void nomDesLaPremiereSonnerie() throws Exception {
        assertTrue(source("QuiAppelle.java").contains("AppuiWhatsApp.appelArrive();"));
        assertTrue(source("Notifs.java").contains("onNotificationPosted"));
        assertTrue(source("AppuiWhatsApp.java").contains("addOnModeChangedListener"));
        assertFalse(source("NomDore.java").contains("clipRect"));
        assertTrue(QuiAppelle.telephone("com.samsung.android.incallui"));
        assertFalse(QuiAppelle.telephone("com.whatsapp"));
        assertTrue(QuiAppelle.ecranAppel("com.whatsapp.calling.ui.VoipActivityV2"));
        assertFalse(QuiAppelle.ecranAppel("com.whatsapp.Conversation"));
    }

    /** Nour 93 : le nom de la personne pendant un appel. */
    @Test public void nomPendantLAppel() {
        for (String x : new String[]{"Camille", "Camille Sœurette", "Frérot", "أمينة", "Dr Camille", "Camille ❤️"}) assertEquals("tel qu'il est écrit", x, QuiAppelle.propre(" " + x + "\n"));
        for (String x : new String[]{null, "", "WhatsApp", "Appel entrant", "Appel vocal entrant", "Appel vidéo WhatsApp", "Appel en cours", "Incoming voice call", "02:13", "1:02:13"}) assertNull(x, QuiAppelle.propre(x));
        assertEquals("06 12 34 56 78", QuiAppelle.propre("+33612345678"));
        assertEquals("06 12 34 56 78", QuiAppelle.joli("0612345678"));
        assertEquals("+213 555 00 00 00", QuiAppelle.joli("+213 555 00 00 00"));
        assertTrue(QuiAppelle.caseDuNom("com.whatsapp:id/name"));
        assertFalse(QuiAppelle.caseDuNom("com.whatsapp:id/call_status"));
        // l'hologramme ne passe jamais sur le nom, et le nom ne touche aucun bouton
        for (boolean appel : new boolean[]{false, true}) assertTrue(AppelVue.debutChemin(appel, true) >= AppelVue.HAUT + AppelVue.NOM);
        assertEquals(56, AppelVue.debutChemin(false, false));
        for (int y = AppelVue.HAUT; y < AppelVue.HAUT + AppelVue.NOM; y++) assertEquals(AppelVue.RACCROCHER, AppelVue.zone(180, y, 360, 800));
        assertArrayEquals(new String[]{"Camille"}, NomDore.lignes("Camille", String::length, 3));
        assertArrayEquals(new String[]{"Jean-Baptiste", "de La Fontaine"}, NomDore.lignes("Jean-Baptiste de La Fontaine", String::length, 15));
    }

    /** Le petit « bip » est effacé du micro, mais plus jamais le début de ce qu'elle dit. */
    @Test public void lebipNEffacePasLaVoix() {
        byte[] bip24 = Sons.sonnette(Sons.PARLE_MS), bip = new byte[9600];         // le même son, à 16 kHz
        for (int i = 0; i < 4800; i++) { int o = i * 3 / 2 * 2; if (o + 1 < bip24.length) { bip[2 * i] = bip24[o]; bip[2 * i + 1] = bip24[o + 1]; } }
        double avant = force(bip);
        Oreille.sansBip(bip, bip.length);
        assertTrue("reste " + force(bip) / avant, force(bip) < 0.3 * avant);
        for (double f : new double[]{350, 1000, 3000}) {
            byte[] v = motCourt(f, 15, 0, 100), w = v.clone();
            Oreille.sansBip(w, w.length);
            assertArrayEquals("voix " + f, v, w);
        }
    }
    private static double force(byte[] b) { double s = 0; for (int i = 0; i + 1 < b.length; i += 2) { double x = (short) ((b[i] & 0xff) | (b[i + 1] << 8)); s += x * x; } return Math.sqrt(s / (b.length / 2)); }

    @Test public void doigtCommeSurTikTok() {
        assertEquals(Doigt.HAUT, Doigt.juger(2, -45, 90));                       // petit coup de pouce
        assertEquals(Doigt.HAUT, Doigt.juger(5, -28, 70));
        assertEquals(Doigt.BAS, Doigt.juger(-10, 60, 150));
        assertEquals(Doigt.HAUT, Doigt.juger(10, -330, 900));                    // lentement
        assertEquals(Doigt.HAUT, Doigt.juger(170, -220, 300));                   // de travers
        assertEquals(Doigt.TOUCHER, Doigt.juger(0, 0, 80));
        assertEquals(Doigt.TOUCHER, Doigt.juger(6, -14, 60));                    // un toucher un peu glissé
        assertEquals(Doigt.TOUCHER, Doigt.juger(20, 35, 700));                   // un doigt qui tremble
        assertEquals(Doigt.RIEN, Doigt.juger(200, 40, 200));                     // de côté
        assertTrue(Doigt.auBord(3, 1080, 2.75f));
        assertTrue(Doigt.auBord(1075, 1080, 2.75f));
        assertFalse(Doigt.auBord(60, 1080, 2.75f));
    }

    /** « TikTok » tout seul est un ordre ; en parler n'en est pas un. */
    @Test public void ordresToutSimples() {
        for (String p : new String[]{"TikTok", "Tik Tok.", "tic tac", "TIK TOK !", "Ouvre-moi TikTok s'il te plaît", "Ouvre-moi TikTok s’il te plaît", "mets-moi TikTok", "je voudrais regarder TikTok", "تيك توك", "حطيلي تيك توك", "Nour, ouvre TikTok", "TikTok TikTok"})
            assertEquals(p, "tiktok", OrdreSimple.appli(p));
        assertEquals("youtube", OrdreSimple.appli("Ouvre YouTube"));
        for (String p : new String[]{null, "", "Arrête TikTok", "J'aime pas TikTok", "Je n’aime pas TikTok", "C'est quoi TikTok ?", "Hier ma fille regardait TikTok toute la soirée", "TikTok chats", "ferme TikTok", "bonjour", "ما نحبش تيك توك", "le tic tac de l'horloge", "appelle Samy", "YouTube recette couscous", "Coran", "WhatsApp Samy"})
            assertNull(p, OrdreSimple.appli(p));
    }

    /** Les ordres qui partent sans attendre Google : la télé, les chaînes par leur nom, le Coran, WhatsApp. */
    @Test public void ordresSansAttendre() {
        java.util.List<CatalogueTV.Entree> l = new java.util.ArrayList<>();
        DzTv.completer(l);
        java.util.List<String> noms = new java.util.ArrayList<>(java.util.Arrays.asList("La Mecque"));
        for (CatalogueTV.Entree e : l) {                       // dans le vrai catalogue, le nom de la chaîne fait partie de ses noms à la voix
            e.alias = (String.join("|", e.alias) + "|" + e.nomFr).split("\\|");
            noms.addAll(java.util.Arrays.asList(e.alias));
        }
        for (String p : new String[]{"chaîne algérienne", "Les chaînes algériennes", "mets-moi la chaîne algérienne s'il te plaît", "télé algérienne", "la télévision algérienne"})
            assertEquals(p, OrdreSimple.ALGERIENNES, OrdreSimple.tele(p, noms));
        for (String p : new String[]{"télévision", "mets la télé", "La télévision s'il te plaît"}) assertEquals(p, "", OrdreSimple.tele(p, noms));
        String[][] chaines = {{"Nahar", "ennahar"}, {"mets la chaîne Nahar", "ennahar"}, {"Ennahar", "ennahar"}, {"El Bilad", "elbilad"}, {"Echorouk", "echorouk"}, {"Canal Algérie", "tv2"}, {"chaîne Samira", "samira"}};
        for (String[] c : chaines) {
            String n = OrdreSimple.tele(c[0], noms);
            assertNotNull(c[0], n);
            assertEquals(c[0], c[1], l.get(CatalogueTV.chercher(l, n, null)).id);
        }
        assertEquals("la mecque", OrdreSimple.tele("La Mecque", noms));
        for (String p : new String[]{null, "", "chaîne", "Samira", "Bahia", "appelle Samira", "arrête la télé", "éteins la télévision", "la télé est trop forte", "Algérie", "oui", "la chaîne suivante", "TikTok"})
            assertNull(p, OrdreSimple.tele(p, noms));
        assertEquals("whatsapp", OrdreSimple.commande("Ouvre WhatsApp", noms)[2]);
        assertEquals("coran", OrdreSimple.commande("Mets le Coran", noms)[0]);
        for (String p : new String[]{null, "WhatsApp vidéo", "un WhatsApp", "arrête le Coran", "Coran sourate Yassine", "appelle Kamal", "bonjour", "oui"}) assertNull(p, OrdreSimple.commande(p, noms));
        assertTrue(CatalogueTV.algeriennes("chaîne algérienne"));
        assertTrue(CatalogueTV.algeriennes("les chaînes algériennes"));
        assertFalse(CatalogueTV.algeriennes("Canal Algérie"));
        assertFalse(CatalogueTV.algeriennes("Nahar"));
        assertFalse(CatalogueTV.algeriennes(""));
    }

    /** Nour 60 : une main qui frôle, ou des gens qui parlent entre eux, ne la font ni s'ouvrir ni parler. */
    @Test public void neSeDeclenchePasPourRien() {
        assertFalse("frôlé", Doigt.expres(80, -1));
        assertTrue("un vrai appui", Doigt.expres(300, -1));
        assertTrue("deux petits touchers", Doigt.expres(80, 600));
        assertFalse("deux frôlements éloignés", Doigt.expres(80, 5000));
        for (String p : new String[]{"TikTok", "Nour, tu es là ?", "Mets la télé", "appelle mon fils", "Oui"}) assertTrue(p, Conversation.pourNour(p));
        for (String p : new String[]{"", "je suis passé hier chez ton frère", "tu veux du café papa", "il fait froid dehors aujourd'hui"}) assertFalse(p, Conversation.pourNour(p));
        assertFalse(Conversation.inutile(10_000, 10_000, false, 15_000));
        assertTrue("silence", Conversation.inutile(16_000, 16_000, false, 15_000));
        assertFalse("elle parle encore", Conversation.inutile(16_000, 500, true, 15_000));
        assertTrue("des voix sans fin", Conversation.inutile(31_000, 500, true, 15_000));
    }

    /** Nour 61 : le menu du fils s'ouvre même si Google envoie le mot en morceaux. */
    @Test public void motAdministrateur() {
        for (String p : new String[]{"Administrateur.", "admini" + "strateur", "admini strateur", "mode admin", "Nour, administrateur"}) assertTrue(p, OrdreSimple.admin(p));
        for (String p : new String[]{null, "", "admini", "je vais à l'administration", "TikTok"}) assertFalse("" + p, OrdreSimple.admin(p));
    }

    /** Nour 63 : un contact dont Google écrit le nom un peu autrement. */
    @Test public void contactEcritAutrement() {
        String f = MainActivity.norm("Frérot");
        for (String p : new String[]{"Fréro", "frérots", "Frero", "mon frérot", "Freraud"}) assertTrue(p, MainActivity.proximite(MainActivity.norm(p), f, true) > 0.8);
        assertTrue("chiffre collé", MainActivity.proximite(MainActivity.norm("frérot"), MainActivity.norm("Frérot2"), true) > 0.8);
        for (String p : new String[]{"", "docteur", "maman", "frère"}) assertFalse(p, MainActivity.proximite(MainActivity.norm(p), f, false) > 0.8);
        // Nour 64 : « œ », et un prénom suivi d'un surnom
        assertEquals(" soeurette ", MainActivity.norm("Sœurette"));
        String s = MainActivity.norm("Camille Sœurette");
        for (String p : new String[]{"Camille Serette", "Camille Soeurette", "sœurette"}) assertTrue(p, MainActivity.proximite(MainActivity.norm(p), s, true) > 0.8);
        assertFalse("une autre Camille", MainActivity.proximite(MainActivity.norm("Camille Serette"), MainActivity.norm("Camille Voisine"), true) > 0.8);
        assertTrue("la fiche n'a que le surnom", MainActivity.proximite(MainActivity.norm("Camille Serette"), MainActivity.norm("Sœurette"), false) > 0.8);
    }

    /** Nour 65 : la réponse à « laquelle ? », et une personne qui a deux fiches. */
    @Test public void choisirUnContact() {
        for (String p : new String[]{"Sœurette", "Camille Serette", "la première", "celle qui a le surnom"}) {
            assertTrue(p, Conversation.pourNour(p, true));
            assertFalse("sans question : " + p, Conversation.pourNour(p, false));
        }
        assertFalse(Conversation.pourNour("", true));
        assertFalse("une conversation", Conversation.pourNour("je suis passé hier chez ton frère et il m'a dit que", true));
        assertTrue(Conversation.demandeReponse("Contact trouvé. Demande à Hajja de confirmer."));
        assertFalse(Conversation.demandeReponse("Appel en cours de lancement."));
        assertTrue(MainActivity.fixe("01 02 03 04 05"));
        assertTrue(MainActivity.fixe("+33 3 00 00 00 00"));
        for (String n : new String[]{"06 00 00 00 00", "+33 7 00 00 00 00", "+213 5 00 00 00 00", "", null}) assertFalse(String.valueOf(n), MainActivity.fixe(n));
        MainActivity.Contact a = fiche("Camille Sœurette", "600000001", 5), b = fiche("CamilleSœurette", "600000001", -1), c = fiche("Camille Voisine", "600000002", 6);
        assertEquals("même numéro", 1, MainActivity.personnes(java.util.Arrays.asList(b, a)).size());
        assertSame("celle qui a WhatsApp", a, MainActivity.personnes(java.util.Arrays.asList(b, a)).get(0));
        assertEquals("deux vraies personnes", 2, MainActivity.personnes(java.util.Arrays.asList(a, b, c)).size());
        MainActivity.Contact d = fiche("Camille maison", "300000003", -1);
        d.tel = "0300000003";
        assertEquals("sans la ligne fixe", 1, MainActivity.personnes(java.util.Arrays.asList(d, a)).size());
    }
    /** Nour 67 : même prénom, deuxième mot différent, même court : jamais la même personne. */
    @Test public void nomsBienSepares() {
        String[] fiches = {"Camille Sœurettes", "Camille Okhtiii", "Camillefixe"};
        String[][] dits = {{"Camille Serette", "Camille sœurette"}, {"Camille Orté", "Camille Okhti"}, {"Camille fixe", "Camille Pix"}};
        for (int i = 0; i < dits.length; i++) for (String d : dits[i]) for (int k = 0; k < fiches.length; k++) {
            double p = MainActivity.proximite(MainActivity.norm(d), MainActivity.norm(fiches[k]), true);
            assertEquals(d + " / " + fiches[k] + " : " + p, i == k, p > MainActivity.NOM_ENTIER);
        }
        assertEquals("camille serette", MainActivity.nomComplet("Camille", "Appelle Camille Serette."));
        assertEquals("Camille", MainActivity.nomComplet("Camille", "Appelle Camille."));
        assertEquals("Camille Voisine", MainActivity.nomComplet("Camille Voisine", "Appelle Camille Voisine demain"));
    }
    /** Nour 66 : un ancien échec ne doit pas empêcher d'essayer encore. */
    @Test public void anciensEchecsOublies() {
        java.util.List<String> l = MainActivity.sansEchecs(java.util.Arrays.asList("Hajja : appelle frérot", "La dame : Je ne peux pas appeler Frérot. Quelle personne voulez-vous appeler ?",
                "La dame : Je ne trouve pas ce contact.", "La dame : Il est 15 heures.", "Hajja : je ne trouve pas mes lunettes"));
        assertEquals(java.util.Arrays.asList("Hajja : appelle frérot", "La dame : Il est 15 heures.", "Hajja : je ne trouve pas mes lunettes"), l);
    }
    private static MainActivity.Contact fiche(String nom, String fin, long wa) {
        MainActivity.Contact c = new MainActivity.Contact();
        c.nom = nom; c.cle = MainActivity.norm(nom); c.tel = "0" + fin; c.waId = wa;
        c.fins.add(fin);
        return c;
    }

    /** Nour 68 : ce qu'elle dit quand on appuie. */
    @Test public void accueil() {
        long longtemps = 3_600_000, recent = 60_000;
        assertEquals(Accueil.SALAM, Accueil.choisir(Accueil.COMPLETE, true, longtemps, false));
        assertEquals(Accueil.QUESTION, Accueil.choisir(Accueil.COMPLETE, false, longtemps, false));
        assertEquals(Accueil.COURTE, Accueil.choisir(Accueil.SIMPLE, false, longtemps, false));
        assertEquals(Accueil.NAAM_HAJJA, Accueil.choisir(Accueil.NAAM, false, longtemps, false));
        assertNull("bip seulement", Accueil.choisir(Accueil.SON_SEUL, true, longtemps, false));
        assertEquals("moins de deux minutes", Accueil.COURTE, Accueil.choisir(Accueil.COMPLETE, false, recent, false));
        assertNull("pendant une vidéo ou un appel", Accueil.choisir(Accueil.COMPLETE, true, longtemps, true));
        assertEquals("نعم، حَاجَّة؟", Accueil.enArabe(Accueil.NAAM_HAJJA));
        assertTrue(Darja.bonne("واش تحبّي يا الحاجّة؟", "واش تحبي يا الحاجة؟", 1.8));
        assertFalse("bavarde", Darja.bonne("واش تحبّي يا الحاجّة؟", "واش تحبي يا الحاجة؟ راني هنا باش نعاونك في كل حاجة تحبيها اليوم وغدوة", 3));
        assertFalse("vide", Darja.bonne("واش تحبّي يا الحاجّة؟", "", 0.1));
        Accueil.enPlus = "ومليح؟";
        try { assertTrue(Accueil.matin(Accueil.salam())); assertTrue(Accueil.enArabe(Accueil.salam()).endsWith("اليوم؟ ومليح؟")); } finally { Accueil.enPlus = ""; }
        assertNull(Accueil.enArabe(SofiaDit.ouvert()));
    }

    /** Nour 87 : « Oui ? » tout seul, cinquième choix du menu. */
    @Test public void ouiToutSeul() {
        long longtemps = 3_600_000, recent = 60_000;
        assertEquals(5, Accueil.CHOIX.length);
        assertArrayEquals("les numéros déjà enregistrés ne bougent pas", new int[]{0, 1, 2, 3, 4}, new int[]{Accueil.COMPLETE, Accueil.SIMPLE, Accueil.SON_SEUL, Accueil.NAAM, Accueil.OUI_SEUL});
        assertTrue(Accueil.CHOIX[3].contains("Hajja"));
        assertFalse(Accueil.CHOIX[4].contains("Hajja"));
        assertEquals(Accueil.OUI_COURT, Accueil.choisir(Accueil.OUI_SEUL, false, longtemps, false));
        assertEquals(Accueil.OUI_COURT, Accueil.choisir(Accueil.OUI_SEUL, false, recent, false));
        assertEquals("le salam du matin", Accueil.salam(), Accueil.choisir(Accueil.OUI_SEUL, true, longtemps, false));
        assertNull("vidéo, télé, Coran, appel : le bip", Accueil.choisir(Accueil.OUI_SEUL, false, longtemps, true));
        assertTrue("préparée d'avance", java.util.Arrays.asList(Accueil.toutes()).contains(Accueil.OUI_COURT));
        boolean avant = Darja.active;
        try {
            for (boolean d : new boolean[]{true, false}) {
                Darja.active = d;
                assertEquals("Oui ?", SofiaDit.envoyee(Accueil.OUI_COURT));
                assertTrue("très court", SofiaDit.bonne(Accueil.OUI_COURT, "Oui ?", 0.35));
                assertTrue(SofiaDit.bonne(Accueil.OUI_COURT, "Oui.", 0.9));
                assertFalse("vide", SofiaDit.bonne(Accueil.OUI_COURT, "", 0.1));
                assertFalse("bavarde", SofiaDit.bonne(Accueil.OUI_COURT, "Oui, comment puis-je vous aider ?", 2.2));
            }
        } finally { Darja.active = avant; }
        assertTrue("jamais d'attente", Accueil.sansAttendre(Accueil.OUI_COURT));
        assertFalse(Accueil.sansAttendre(Accueil.NAAM_HAJJA));
        for (int i = 0; i < Accueil.ESSAIS; i++) assertTrue(Accueil.peutPreparer(1, 1000 + i));
        assertFalse("pas en boucle", Accueil.peutPreparer(1, 2000));
        assertTrue("une heure après", Accueil.peutPreparer(1, 2000 + Accueil.PAUSE_MS));
    }

    /** Nour 84 : le bouton du haut-parleur de Samsung, relevé dans le Journal du téléphone. */
    @Test public void boutonHp() {
        String eteint = MainActivity.norm("Désactivé, HP, Touche"), allume = MainActivity.norm("Activé, HP, Touche");
        assertTrue(SonAppel.hp(eteint));
        assertTrue(SonAppel.hp(allume));
        assertEquals(Boolean.FALSE, SonAppel.etatBouton(eteint));
        assertEquals(Boolean.TRUE, SonAppel.etatBouton(allume));
        assertNull(SonAppel.etatBouton(MainActivity.norm("Haut-parleur")));
        for (String s : new String[]{"Désactivé, Muet, Touche", "Désactivé, Bluetooth, Touche", "Ajouter un appel, Touche", "Ouvrir le clavier, Touche", "Fin", "Plus, Touche"})
            assertFalse(s, SonAppel.hp(MainActivity.norm(s)));
    }

    /** Nour 83 : devant la télé, un scroll lent compte, et la main qui tient le téléphone ne gêne pas. */
    @Test public void pouceDevantLaTele() {
        Pouce p = new Pouce();
        p.debut();
        p.pose(0, 500, 1500, 0);
        assertTrue(p.bouge(0, 505, 1200, 3));
        assertEquals("lent", Doigt.HAUT, p.leve(0, 505, 1100, 1500, 3, 0, 1080));
        p.debut();
        p.pose(0, 900, 1900, 0);                                                 // la main qui tient
        p.pose(1, 400, 1000, 500);
        assertEquals(Doigt.BAS, p.leve(1, 410, 1300, 700, 3, 0, 1080));
        assertEquals("la main se lève après", Doigt.RIEN, p.leve(0, 902, 1903, 2500, 3, 0, 1080));
        p.debut();
        p.pose(0, 500, 900, 0);
        assertEquals(Doigt.TOUCHER, p.leve(0, 503, 902, 90, 3, 0, 1080));
        p.debut();
        p.pose(0, 5, 900, 0);
        assertEquals("au bord", Doigt.RIEN, p.leve(0, 5, 902, 90, 3, 0, 1080));
        assertEquals("écran couché", Doigt.HAUT, Pouce.tourne(-150, 5, 300, 1));
        assertEquals("écran couché, autre sens", Doigt.HAUT, Pouce.tourne(150, 5, 300, 3));
        assertEquals("à l'envers", Doigt.HAUT, Pouce.tourne(5, 150, 300, 2));
    }

    /** Nour 82 : à chaque changement de chaîne, seulement son nom. */
    @Test public void nomDesChaines() {
        assertEquals("Algérie 3", CatalogueTV.nomDit("Algérie 3 / information"));
        assertEquals("Samira TV", CatalogueTV.nomDit("Samira TV"));
        java.util.Set<String> avant = SofiaDit.nomsSeuls;
        boolean darja = Darja.active;
        try {
            SofiaDit.nomsSeuls = new java.util.HashSet<>(java.util.Arrays.asList("Algérie 3.", "Ennahar TV."));
            Darja.active = false;
            assertEquals("Ennahar TV.", SofiaDit.dits("Ennahar TV."));
            assertTrue(SofiaDit.bonne("Algérie 3.", "Algérie trois.", 0.7));
            assertFalse("vide", SofiaDit.bonne("Algérie 3.", "", 0.1));
            assertFalse("bavarde", SofiaDit.bonne("Algérie 3.", "D'accord, voici la chaîne Algérie trois pour vous.", 3));
            Darja.active = true;
            assertEquals("النهار.", SofiaDit.dits("Ennahar TV."));
            assertEquals("Algérie 3.", SofiaDit.dits("Algérie 3."));
        } finally { SofiaDit.nomsSeuls = avant; Darja.active = darja; }
    }

    /** Nour 81 : un appel WhatsApp qui sonne, un appel en cours et un simple message ne se confondent jamais. */
    @Test public void appelWhatsAppReconnu() {
        assertEquals(Notifs.SONNE, Notifs.etat(java.util.Arrays.<CharSequence>asList("Refuser", "Répondre")));
        assertEquals(Notifs.SONNE, Notifs.etat(java.util.Arrays.<CharSequence>asList("Decline", "Answer")));
        assertEquals("un message", Notifs.RIEN, Notifs.etat(java.util.Arrays.<CharSequence>asList("Répondre", "Marquer comme lu")));
        assertEquals(Notifs.EN_COURS, Notifs.etat(java.util.Arrays.<CharSequence>asList("Raccrocher")));
        assertEquals(Notifs.RIEN, Notifs.etat(new java.util.ArrayList<>()));
        assertTrue(AppuiWhatsApp.motRepondre("Accepter"));
        assertFalse(AppuiWhatsApp.motRepondre("Répondre par message"));
        assertFalse(AppuiWhatsApp.motRepondre(null));
        assertFalse(AppuiWhatsApp.motRepondre("Refuser"));
    }

    /** Nour 80 : « Hajja » part toujours avec ses voyelles, quelle que soit la façon dont son fils l'a écrit. */
    @Test public void hajjaBienEcrit() {
        assertEquals("الحَاجَّة", Arabe.HAJJA);
        assertEquals("Hajja", Arabe.nom(Arabe.HAJJA));
        for (String x : new String[]{"Hajja", "hajja", "Hadja", "HADJA", "Haja", "Haddja", "el Hadja", "El-Hajja", "ya hadja", "الحاجة", "يا الحاجّة", "Hajjah"}) assertEquals(x, "Hajja", Arabe.titre(x));
        assertEquals("Hajja Camille", Arabe.titre("Hadja Camille"));
        for (String x : new String[]{"Camille", "Hajar", "Khadija", "Hadjar"}) assertEquals(x, Arabe.titre(x));
        assertEquals(Arabe.HAJJA + " Camille", Arabe.appel("Hajja Camille"));
        assertEquals("Camille", Arabe.appel("Camille"));
        assertEquals("On l'appelle " + Arabe.HAJJA + ", elle aime le thé.", Arabe.famille("On l'appelle Hadja, elle aime le thé."));
        assertEquals("Hajja Camille est sa voisine", Arabe.famille("Hajja Camille est sa voisine"));
        boolean avant = Darja.active;
        try {
            for (boolean d : new boolean[]{true, false}) {
                Darja.active = d;
                for (String n : new String[]{"Hajja", "Hajja Camille"}) {
                    SofiaDit.nom = n;
                    assertTrue(n, SofiaDit.envoyee(SofiaDit.voila("TikTok")).contains("يا " + Arabe.HAJJA));
                    assertTrue(n, SofiaDit.envoyee(Accueil.COURTE).contains("يا " + Arabe.HAJJA));
                }
            }
        } finally { Darja.active = avant; SofiaDit.nom = "Hajja"; }
        for (String t : Accueil.toutes()) assertFalse(t, Accueil.enArabe(t).contains("حاجّ"));
    }

    /** Nour 71 : un ancien ordre n'est plus relu à Google, une vraie discussion oui. */
    @Test public void anciensOrdresOublies() {
        java.util.List<String> l = MainActivity.sansOrdres(java.util.Arrays.asList(
                "--- lundi ---", "Hajja : Mets TikTok.", "La dame : Oui, j'ouvre TikTok.",
                "--- mardi 10 h ---", "Hajja : Appelle Camille Voisine", "La dame : Voulez-vous appeler Camille Voisine sur WhatsApp ?", "Hajja : Camille Sœurette", "La dame : Je l'appelle ?", "Hajja : Oui",
                "--- mardi 11 h ---", "Hajja : Hier j'ai mangé un bon couscous avec mes petits-enfants", "La dame : Ça devait être délicieux. Qui était là ?", "Hajja : Mes deux petites-filles, elles ont ri tout le repas",
                "Hajja : chaîne algérienne"));
        assertEquals(java.util.Arrays.asList("--- mardi 11 h ---", "Hajja : Hier j'ai mangé un bon couscous avec mes petits-enfants", "La dame : Ça devait être délicieux. Qui était là ?",
                "Hajja : Mes deux petites-filles, elles ont ri tout le repas"), l);
        assertTrue(Conversation.AVANT.contains("JAMAIS"));
    }

    /** Le dialogue demandé : « j'ouvre », « voilà », avec le prénom choisi dans l'application. */
    @Test public void dialogueAvecPrenom() {
        assertEquals("J'ouvre TikTok.", SofiaDit.jouvre("TikTok"));
        try {
            SofiaDit.nom = "Prénom";
            assertEquals("Voilà, c'est ouvert, Prénom.", SofiaDit.ouvert());
            assertTrue("le prénom écrit autrement", SofiaDit.bonne(SofiaDit.ouvert(), "Voilà, c'est ouvert, Prenon.", 1.6));
            assertFalse("coupée", SofiaDit.bonne(SofiaDit.ouvert(), "Voilà", 1.6));
        } finally { SofiaDit.nom = "Hajja"; }
    }

    /** Messages reçus et appels manqués : ce que la voix dit, et rien de plus. */
    @Test public void messagesLus() {
        java.time.ZoneId z = java.time.ZoneId.of("Europe/Paris");
        long m = java.time.ZonedDateTime.of(2026, 12, 24, 15, 0, 0, 0, z).toInstant().toEpochMilli();
        assertEquals("à 14 h 05", Messages.quand(m - 55 * 60_000L, z, m));
        assertEquals("hier à 15 h", Messages.quand(m - 24 * 3600_000L, z, m));
        assertEquals("mardi 22 décembre à 15 h", Messages.quand(m - 48 * 3600_000L, z, m));
        Messages.Msg x = new Messages.Msg();
        x.wa = true; x.de = "Samia"; x.quand = m; x.texte = "Coucou 😀 regarde https://exemple.fr/a?b=1 à demain";
        assertEquals("Coucou regarde un lien à demain", Messages.aDire(x));
        assertEquals("Message WhatsApp de Samia, à 15 h.", Messages.annonce(x, z, m));
        x.texte = "🎤 Message vocal (0:12)";
        assertTrue(Messages.aDire(x).contains("message vocal"));
        x.texte = "👍";
        assertTrue(Messages.aDire(x).contains("dessin"));
        assertTrue(Messages.arabe("راني في الدار"));
        assertFalse(Messages.arabe("je suis à la maison"));
        assertEquals("Famille", Messages.nomPropre("Famille (3 messages)"));
        assertTrue(Messages.manque("Samia", "Appel vocal manqué"));
        assertFalse(Messages.manque("Samia", "Tu me manques"));
        for (String t : new String[]{"06 39 98 00 01", "+33639980001", "0033739980001", "+213551000000"}) assertTrue(t, Messages.portable(t));
        for (String t : new String[]{"03 20 00 00 00", "+33320000000", "3639", null}) assertFalse("" + t, Messages.portable(t));
        assertEquals("un numéro inconnu", Messages.expediteur("+33639980009", n -> null));
        assertEquals("MaBanque", Messages.expediteur("MaBanque", n -> null));
    }

    /** Retrouver un objet : la gauche et la droite restent justes si le téléphone est couché, et Nour ne se parle pas dessus. */
    @Test public void retrouverUnObjet() {
        assertEquals(0, Yeux.tenu(350, 90));
        assertEquals(90, Yeux.tenu(80, 0));
        assertEquals(270, Yeux.tenu(275, 0));
        assertEquals("entre deux", 90, Yeux.tenu(45, 90));
        assertEquals("à plat", 270, Yeux.tenu(-1, 270));
        assertTrue(Conversation.guider(3000, 1000, 5000, 0));
        assertFalse("Nour parle encore", Conversation.guider(3000, 1000, 5000, 400));
        assertFalse("Hajja parle", Conversation.guider(3000, 1000, 500, 0));
        assertFalse("pas encore répondu", Conversation.guider(3000, 4000, 5000, 0));
        assertFalse("trop tôt", Conversation.guider(1000, 1000, 5000, 0));
        assertTrue(Conversation.guideObjet("ses lunettes", 0).contains("« ses lunettes »"));
    }

    /** Les bips : plus vite quand on vise et quand on approche, silence si l'objet n'est pas vu, jamais pris pour une voix. */
    @Test public void radarObjet() {
        int coin = Radar.rythme(0.1, 0.1, 0.05), vise = Radar.rythme(0.5, 0.5, 0.05), pres = Radar.rythme(0.5, 0.5, 0.4);
        assertTrue(coin + " > " + vise + " > " + pres, coin > vise && vise > pres && pres >= Radar.BIP_MS * 2);
        assertEquals(0, Radar.rythme(1.6, 0.5, 0.2));
        assertNull(Radar.lirePlace("{\"vu\": false}"));
        assertNull(Radar.lirePlace("{\"vu\": true, \"box_2d\": [500, 500, 400, 600]}"));
        Radar.Place p = Radar.lirePlace("{\"vu\": true, \"box_2d\": [400, 100, 600, 300]}");
        assertEquals(0.2, p.x, 1e-6);
        assertEquals(0.5, p.y, 1e-6);
        assertEquals("à gauche", Radar.ou(p.x, p.y, p.grand));
        // debout : tourner à gauche (autour du haut, sens positif) ramène l'objet vers le milieu ; lever le téléphone le fait descendre
        assertTrue(Radar.maintenant(p, 0, 0.2, true)[0] > p.x);
        assertTrue(Radar.maintenant(p, 0.2, 0, true)[1] > p.y);
        // couché, tourné d'un quart dans le sens de l'horloge : le côté droit de l'écran est en bas, donc le haut est l'axe -x
        assertEquals(1, Radar.redresser(-1, 0, 90)[1], 1e-9);
        assertEquals(1, Radar.redresser(0, 1, 90)[0], 1e-9);
        byte[] w = new byte[3200];
        for (int i = 0; i < 1600; i++) { int v = (int) (6000 * Math.sin(2 * Math.PI * Radar.NOTE[0] * i / 16000)); w[2 * i] = (byte) v; w[2 * i + 1] = (byte) (v >> 8); }
        Oreille.sansBip(w, w.length, Radar.NOTE);
        for (int i = 0; i < w.length; i += 2) assertTrue(Math.abs((short) ((w[i] & 0xff) | (w[i + 1] << 8))) <= 1);
    }

    /** Les mots arabes partent chez Gemini en lettres arabes ; les noms des contacts ne changent pas. */
    @Test public void arabeEcritEnArabe() {
        assertEquals("« Oui يا الحَاجَّة ? »", Arabe.ecrire("« Oui, Hajja ? »"));
        assertEquals("Demande à الحَاجَّة de confirmer.", Arabe.ecrire("Demande à Hajja de confirmer."));
        assertEquals("contact : Hajja Fatima", Arabe.ecrire("contact : Hajja Fatima"));
        assertEquals("On continue plus tard, إن شاء الله.", Arabe.ecrire("On continue plus tard, inch'Allah."));
        assertEquals("Appelle Barkane", Arabe.ecrire("Appelle Barkane"));
        assertEquals("Hajja", Arabe.nom("الحاجّة"));
        assertEquals("Hajja", Arabe.nom("الحاجة"));
        String c = Arabe.ecrire(Conversation.CONSIGNE + Arabe.CONSIGNE);
        assertFalse(c.contains("Hajja"));
        assertFalse(c.matches("(?is).*(choukran|hamdoullah|ybarek|labess|dou'a).*"));
        QuiParle.changer(Arabe.nom("الحاجّة"));
        assertTrue(QuiParle.hajja());
    }

    /** Nour 77 : loin de l'oreille, haut-parleur ; à l'oreille, l'écouteur ; une main qui passe ne change rien. */
    @Test public void hautParleurSelonOreille() {
        assertEquals(SonAppel.HAUT_PARLEUR, SonAppel.voulu(false, 0, 1500));
        assertEquals(SonAppel.OREILLE, SonAppel.voulu(true, 900, 0));
        assertEquals("une main qui passe", SonAppel.ATTENDRE, SonAppel.voulu(true, 200, 0));
        assertEquals("elle le change de main", SonAppel.ATTENDRE, SonAppel.voulu(false, 0, 200));
        assertTrue(SonAppel.accessoire(android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET));
        assertTrue(SonAppel.accessoire(android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO));
        assertTrue(SonAppel.accessoire(android.media.AudioDeviceInfo.TYPE_HEARING_AID));
        assertFalse(SonAppel.accessoire(android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER));
        assertFalse(SonAppel.accessoire(android.media.AudioDeviceInfo.TYPE_BUILTIN_EARPIECE));
    }

    /** Nour 76 : volume + et − ne servent qu'au son ; Nour ne demande même plus à les recevoir. */
    @Test public void boutonsDuSonLibres() throws Exception {
        String x = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/essai/res/xml/appui_whatsapp.xml")), "UTF-8");
        assertFalse(x.contains("FilterKeyEvents"));
        assertTrue(x.contains("canPerformGestures=\"true\""));
        assertTrue(x.contains("canRetrieveWindowContent=\"true\""));
    }

    /** Nour 73 : ses petites phrases en arabe algérien, et en français si on le demande. */
    @Test public void phrasesEnDarja() {
        assertEquals("دروك نفتحلك تيك توك.", Darja.dire(SofiaDit.jouvre("TikTok"), "Hajja"));
        assertEquals("هاني نعيّط لـ Camille Voisine.", Darja.dire("Voilà, j'appelle Camille Voisine, Hajja.", "Hajja"));
        assertEquals("هاهو تيك توك يا الحَاجَّة.", Darja.dire(SofiaDit.voila("TikTok"), "Hajja"));
        assertNull(Darja.dire("Une phrase inconnue.", "Hajja"));
        for (String t : Darja.COURANTES) { String d = Darja.dire(t, "Hajja"); assertNotNull(t, d); assertFalse(t, d.contains("{")); }
        for (String t : new String[]{AppuiWhatsApp.rechercheTiktok(), AppuiWhatsApp.messageEnvoye("Camille"), SofiaDit.ouvert()}) assertNotNull(t, Darja.dire(t, SofiaDit.nom));
        assertEquals("en français", SofiaDit.jouvre("TikTok"), SofiaDit.dits(SofiaDit.jouvre("TikTok")));
        try {
            Darja.active = true;
            assertEquals("دروك نفتحلك تيك توك.", SofiaDit.dits(SofiaDit.jouvre("TikTok")));
            assertTrue(SofiaDit.dits(Accueil.QUESTION).startsWith("واش"));
        } finally { Darja.active = false; }
        String c = Darja.consigne(Conversation.CONSIGNE + Conversation.EN_PLUS + Arabe.CONSIGNE);
        for (String x : new String[]{Conversation.ORDRE_FR, Conversation.LANGUE_FR, Conversation.VOILA_FR, Arabe.FIN_FR}) assertFalse(x, c.contains(x));
        assertTrue(c.contains(Darja.ORDRE) && c.contains(Darja.LANGUE));
        assertTrue(Darja.ouverture("x", true).contains("JOUR"));
        assertEquals("", Darja.ouverture(null, false));
    }
    @Test public void chemsou() {
        for (String p : new String[]{"Chemsou", "chemsou.", "Shamsou", "Shemsou", "Shamsu", "Chamsou", "Cheikh Chemsou", "Mets-moi Chemsou s'il te plaît", "je veux voir Cheikh Chemsou", "TikTok Chemsou", "Chemsou ?", "Chemsou Chemsou",
                "Cheikh Chemseddine", "Cheikh Chems Eddine", "Sheikh Chemsdine", "Shaykh Shams al-Din al-Jazairi", "Shaykh Shams al-Din al-Jazairi et Sheikh Chemsdine", "Cheikh Chemseddine El Djazairi", "check Shamsin",
                "شمسو", "الشيخ شمسو", "الشيخ شمس الدين", "الشيخ شمس الدين الجزائري", "حطيلي الشيخ شمسو", "شَمْسو"}) {
            assertTrue(p, Cheikh.demande(p));
            assertEquals(p, Cheikh.OUTIL, OrdreSimple.commande(p, new java.util.ArrayList<>())[0]);
            assertTrue(p, Conversation.pourNour(p));
        }
        for (String p : new String[]{null, "", "appelle Chemsou", "WhatsApp Chemsou", "envoie un message à Chemsou", "arrête Chemsou", "j'aime pas Chemsou", "TikTok", "Cheikh", "chemise", "Samsung", "chanson", "la chaîne algérienne", "Coran", "oui",
                "عيطي لشمسو", "عيطي شمسو", "الشيخ", "الشمس", "الدين", "تيك توك"})
            assertFalse(p, Cheikh.demande(p));
        assertEquals(Cheikh.RECHERCHE + " ramadan", Cheikh.recherche("Cheikh Chemsou ramadan"));
        assertEquals("recette couscous", Cheikh.recherche("recette couscous"));
        assertTrue(Darja.dire(SofiaDit.jeMets(Cheikh.NOM), "Hajja").contains("الشيخ شمسو"));
        assertTrue(Darja.dire(Cheikh.RATE, "Hajja").contains("شمسو"));
    }

    @Test public void ordresEnArabe() {
        java.util.List<String> n = java.util.Arrays.asList("Ennahar TV");
        assertEquals(OrdreSimple.ALGERIENNES, OrdreSimple.tele("لاشان الجزائرية", n));
        assertEquals(OrdreSimple.ALGERIENNES, OrdreSimple.tele("حطيلي التلفزيون.", n));
        assertNull(OrdreSimple.tele("واش راكي اليوم", n));
        assertNull(OrdreSimple.tele("ما نحبش التلفزيون", n));
        assertEquals("tiktok", OrdreSimple.appli("تيك توك"));
    }
    @Test public void anciensOrdresEnArabe() {
        java.util.List<String> l = MainActivity.sansOrdres(MainActivity.sansEchecs(java.util.Arrays.asList("--- lundi ---", "Hajja : عيّطي لـ Camille Voisine بالواتساب من فضلك دروك", "La dame : نعيّط لـ Camille Voisine؟", "Hajja : إيه",
                "La dame : ما لقيتش Camille في التيليفون.", "--- mardi ---", "Hajja : اليوم كليت كسكسي مليح بزاف مع وليداتي في الدار", "La dame : بصحتك")));
        assertEquals(java.util.Arrays.asList("--- mardi ---", "Hajja : اليوم كليت كسكسي مليح بزاف مع وليداتي في الدار", "La dame : بصحتك"), l);
    }

    /** Nour 78 : plus rien n'attend le mot « Nour ». Le micro ne s'ouvre que si on la touche, avec le bouton du côté, ou avec son icône. */
    @Test public void nAttendPlusSonNom() throws Exception {
        for (String f : new String[]{"src/main/java/fr/maman/vocal/Veille.java", "src/main/java/fr/maman/vocal/VeilleService.java", "src/main/java/fr/maman/vocal/MotNour.java", "src/main/assets/nour"}) assertFalse(f, Files.exists(Paths.get(f)));
        assertFalse(new String(Files.readAllBytes(Paths.get("src/main/AndroidManifest.xml")), StandardCharsets.UTF_8).contains("VeilleService"));
        assertFalse(new String(Files.readAllBytes(Paths.get("build.gradle")), StandardCharsets.UTF_8).contains("onnxruntime"));
    }

    /** Nour 88 : les phrases inutiles sont parties, en français et en arabe ; les alertes utiles restent. */
    @Test public void moinsDePhrases() throws Exception {
        String m = new String(Files.readAllBytes(Paths.get("src/main/java/fr/maman/vocal/MainActivity.java")), StandardCharsets.UTF_8);
        for (String x : new String[]{"Il n'y a pas internet", "Pas de connexion internet", "dire(\"Pas d'internet", "La conversation ne marche pas", "et recommencez", "pour réessayer", "dire(\"C'est arrêté", "dire(\"Coran arrêté", "dire(\"D'accord", "Je regarde encore"}) assertFalse(x, m.contains(x));
        assertEquals("Pas d'internet.", Darja.SANS_INTERNET);
        String micro = "Je n'arrive pas à vous entendre, le micro ne marche pas.";
        assertTrue(m.contains(micro));
        for (String x : new String[]{micro, Darja.SANS_INTERNET, "Je n'ai pas compris.", "Je n'ai pas entendu.", "La conversation s'est arrêtée."}) {
            assertTrue("préparée d'avance : " + x, java.util.Arrays.asList(Darja.COURANTES).contains(x));
            assertFalse(x, Darja.dire(x, "Hajja").contains("خلّي صبعك"));
        }
        assertEquals("ما فهمتش.", Darja.dire("Je n'ai pas compris. Dites aide pour la liste.", "Hajja"));
        assertTrue("très court, mais gardé", Darja.bonne("ما فهمتش.", "ما فهمتش.", 0.8));
        assertTrue("appel raté", m.contains("L'appel n'a pas marché.") && java.util.Arrays.asList(Darja.COURANTES).contains("L'appel n'est pas parti."));
    }

    /** Nour 78 : un petit toucher ne l'ouvre plus, donc aucune phrase ne dit encore « touchez l'écran et recommencez ». */
    @Test public void phrasesDisentDeGarderLeDoigt() throws Exception {
        String m = new String(Files.readAllBytes(Paths.get("src/main/java/fr/maman/vocal/MainActivity.java")), StandardCharsets.UTF_8);
        for (String x : new String[]{"Touchez l'écran et ", "Touchez l'écran pour réessayer", "Touchez l'écran pour parler avec moi"}) assertFalse(x, m.contains(x));
        String bonjour = "Bonjour. Gardez le doigt sur l'écran pour parler.";
        assertTrue(m.contains(bonjour));
        assertTrue(Darja.dire(bonjour, "Hajja").contains("خلّي صبعك"));
        for (String x : Darja.COURANTES) assertFalse("elle n'attend plus qu'on l'appelle", Darja.dire(x, "Hajja").contains("عيّطيلي"));
    }

    /** Une fausse horloge, et une page de Nour où il ne se passe rien. */
    private static final class FauxEcran implements Appui.Ecran {
        boolean calme = true;
        int ouvertures = 0;
        long maintenant = 0, quand = 0;
        Runnable attend = null;
        final Appui appui = new Appui(this);
        @Override public boolean rienEnCours() { return calme; }
        @Override public void dans(Runnable r, long ms) { attend = r; quand = maintenant + ms; }
        @Override public void annuler(Runnable r) { attend = null; }
        @Override public void ouvrir() { ouvertures++; calme = false; }      // une discussion commence
        void passe(long ms) {
            maintenant += ms;
            if (attend != null && maintenant >= quand) { Runnable r = attend; attend = null; r.run(); }
        }
        boolean pose(float x, float mm, long ms) { return appui.premier(0, x, 1200, mm, 1080, D, ms); }
        static final float D = 2.8125f;
    }

    /** Nour 78 : un doigt gardé posé une ou deux secondes l'ouvre. Rien d'autre ne l'ouvre par erreur. */
    @Test public void doigtGardePose() {
        final float d = FauxEcran.D;
        FauxEcran e = new FauxEcran();
        assertTrue(e.pose(540, 8, 1000)); e.passe(990);
        assertEquals("0,99 seconde : pas encore", 0, e.ouvertures);
        e.passe(20);
        assertEquals("une seconde : elle s'ouvre, le doigt encore posé", 1, e.ouvertures);
        assertTrue(e.appui.ouverte());
        e.passe(3000);
        assertEquals("on lève le doigt : elle ne se referme pas", Appui.RIEN, e.appui.fini());
        assertEquals("une seule fois", 1, e.ouvertures);

        assertFalse("elle parle : un petit toucher fait comme avant", e.pose(540, 8, 1000)); e.passe(100);
        assertEquals(Appui.AVANT, e.appui.fini());

        e = new FauxEcran();                                        // réglé sur deux secondes
        e.pose(540, 8, 2000); e.passe(1900); assertEquals(Appui.COURT, e.appui.fini());
        e.pose(540, 8, 2000); e.passe(2000); assertEquals(1, e.ouvertures);

        e = new FauxEcran();                                        // deux petits touchers, comme dans le journal du 30 décembre 2026
        for (int k = 0; k < 6; k++) { e.pose(540, 8, 1000); e.passe(90); assertEquals(Appui.COURT, e.appui.fini()); e.passe(150); }
        e.passe(5000); assertEquals(0, e.ouvertures);

        e.pose(540, 8, 1000); e.appui.bouge(0, 560, 1230, 9, d); e.passe(1000); assertEquals("un doigt qui tremble", 1, e.ouvertures);

        e = new FauxEcran();
        e.pose(540, 8, 1000); e.appui.bouge(0, 540, 1200 + 60 * d, 8, d); e.passe(3000); assertEquals("il glisse", 0, e.ouvertures); assertEquals(Appui.RIEN, e.appui.fini());
        e.pose(540, 40, 1000); e.passe(3000); assertEquals("une paume", 0, e.ouvertures); e.appui.fini();
        e.pose(540, 9, 1000); e.appui.bouge(0, 540, 1200, 40, d); e.passe(3000); assertEquals("la main se pose", 0, e.ouvertures); e.appui.fini();
        e.pose(30, 8, 1000); e.passe(3000); assertEquals("la main qui tient le téléphone", 0, e.ouvertures);
        e.appui.pose(1, 500, 900, 8, 1080, d, 1000); e.passe(500); e.appui.leve(0); e.passe(500);
        assertEquals("l'autre main appuie, une seconde à elle", 1, e.ouvertures);

        e = new FauxEcran();
        e.pose(540, 8, 1000); e.passe(500); e.calme = false; e.passe(600);
        assertEquals("un appel arrive sous le doigt : il passe avant", 0, e.ouvertures);
        assertEquals("et ce doigt ne le décroche pas", Appui.RIEN, e.appui.fini());

        e = new FauxEcran(); e.calme = false;
        e.pose(540, 8, 1000); e.passe(200); e.calme = true;
        assertEquals("la discussion s'est finie toute seule sous le doigt : elle ne se rouvre pas", Appui.RIEN, e.appui.fini());

        e = new FauxEcran();
        e.pose(540, 8, 1000); e.passe(500); e.appui.annule(); e.passe(3000);
        assertEquals("le geste ouvre les notifications", 0, e.ouvertures);
    }

    // ------------------------------------------------------------------ version 85 : « Nour vivante » autour du logo
    /** Le décor suit l'heure du téléphone, ou reste celui du menu. */
    @Test public void decorSuitLHeure() {
        for (int h = 0; h < 24; h++) assertEquals(h + " h", h >= 5 && h < 9 ? "Aube de Fajr" : h >= 9 && h < 17 ? "Jardin turquoise" : h >= 17 && h < 20 ? "Nuit d'or" : "Pleine lune", DecorModele.choisir(DecorModele.SELON_HEURE, h).nom);
        for (int k = 1; k <= 5; k++) for (int h = 0; h < 24; h++) assertEquals(k, DecorModele.choisir(k, h).n);
        for (DecorModele m : DecorModele.TOUS) {
            String e = m.entete();
            assertTrue(e, e.startsWith("#define MODELE " + m.n + "\n") && !e.contains("NaN") && !e.contains(",0") && e.matches("(#define [A-Z]+ [^#]+\n)+"));
            for (int x : m.surprises) assertTrue(m.nom, x == DecorModele.BALEINE || x == DecorModele.MAMAN ? m.a("baleine") && !m.a("dauphin") : x == DecorModele.DAUPHINS ? m.a("dauphin") : x == DecorModele.TORTUES ? m.a("tortue") : x != DecorModele.RAIES || m.a("raie"));
        }
    }

    /** Tous les fichiers du décor sont là : une image oubliée, et l'ancien décor reviendrait. */
    @Test public void decorFichiers() throws Exception {
        String s = new String(Files.readAllBytes(Paths.get("src/essai/java/fr/maman/vocal/DecorPeintre.java")), StandardCharsets.UTF_8);
        Set<String> noms = new HashSet<>();
        java.util.regex.Matcher q = java.util.regex.Pattern.compile("\"((?:decor|logo)/[A-Za-z_-]+\\.[a-z]+)\"").matcher(s);
        while (q.find()) noms.add(q.group(1));
        assertTrue("" + noms.size(), noms.size() > 55);
        for (DecorModele m : DecorModele.TOUS) {
            for (String x : new String[]{"fond", "mecque", "lampes", "foule", "priere", "balcon", "homme"}) noms.add("decor/" + x + m.n + (x.equals("fond") ? ".jpg" : x.equals("lampes") ? ".png" : ".webp"));
            for (String x : m.images) { noms.add("decor/" + x + ".webp"); if (x.equals("baleine") || x.equals("dauphin")) noms.add("decor/relief_" + x + ".webp"); }
        }
        for (String n : noms) assertTrue(n, Files.size(Paths.get("src/essai/assets/" + n)) > 40);
    }

    /** Les programmes de la carte graphique : rien de ce que certains téléphones refusent, ou dessinent de travers. */
    @Test public void decorCarteGraphique() throws Exception {
        int n = 0;
        try (java.nio.file.DirectoryStream<java.nio.file.Path> d = Files.newDirectoryStream(Paths.get("src/essai/assets/decor"), "*.{frag,vert}")) {
            for (java.nio.file.Path p : d) {
                String nom = p.getFileName().toString(), s = new String(Files.readAllBytes(p), StandardCharsets.UTF_8).replaceAll("//[^\n]*", "");
                n++;
                assertTrue(nom + " : un accent hors des commentaires", s.matches("[\\x00-\\x7F]*"));
                assertFalse(nom + " : la puissance 2 d'un nombre négatif", s.matches("(?s).*pow\\([^;]*, 2\\.0\\).*"));
                if (nom.endsWith(".vert")) continue;
                assertTrue(nom, s.contains("precision "));
                if (s.contains("texture2D(")) assertTrue(nom + " : une image lue sans précision tremble", s.trim().startsWith("#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;"));
            }
        }
        assertTrue("" + n, n > 25);
    }

    /** Les 99 noms d'Allah : complets, dans l'ordre, chacun avec son sens. */
    @Test public void lesQuatreVingtDixNeufNoms() {
        assertEquals(99, NomsAllah.TOUS.length);
        Set<String> vus = new HashSet<>();
        for (String[] n : NomsAllah.TOUS) { assertEquals(2, n.length); assertTrue(n[0], n[0].length() > 3 && n[1].length() > 3 && vus.add(n[0])); }
        assertEquals("Allah", NomsAllah.TOUS[0][0]);
        assertEquals("Ar-Rahmân", NomsAllah.TOUS[1][0]);
        assertEquals("As-Saboûr", NomsAllah.TOUS[98][0]);
        assertTrue(NomsAllah.paire(90) && NomsAllah.TOUS[90][0].equals("Ad-Dârr") && NomsAllah.TOUS[91][0].equals("An-Nâfi'"));
        for (int p : NomsAllah.PAIRES) assertTrue(p < 98 && !NomsAllah.paire(p + 1));
    }

    private static final class Vie {
        final LogoScene scene = new LogoScene(3);
        final DecorMonde M;
        final double e;
        final boolean[] noms = new boolean[99];
        int dos = 0, sauts = 0, tableaux = 0;
        Vie(DecorModele m, double e, long graine) { M = new DecorMonde(new Hasard(graine)); M.habiter(m); this.e = e; M.lieux.placer(e, m); scene.lever(); }
        void pas(double dt, double repos, boolean calme, boolean appel) {
            boolean avant = M.ardoises.occupe();
            if (avant) scene.patienter(4f);
            scene.avancer((float) dt, (float) repos, calme, (float) e);
            M.avancer(dt, scene, repos, calme, appel);
            if (!avant && M.ardoises.occupe()) tableaux++;
        }
        /** Les règles des Noms, sur ce qui part vraiment vers la carte graphique. */
        void regarder(boolean calme, boolean sages) {
            final float[] T = M.ardoises.table;
            int n = M.ardoises.points();
            boolean[] grands = new boolean[99];
            for (int k = 0; k < n; k += 6) {
                int b = k * 10;
                for (int j = 0; j < 60; j++) if (Float.isNaN(T[b + j]) || Float.isInfinite(T[b + j])) fail("nombre faux");
                double gx = (T[b] + T[b + 20]) / 2, gy = (T[b + 1] + T[b + 21]) / 2;
                for (int j = 0; j < 6; j++) assertTrue("une ardoise touche l'eau", M.lieux.haut < DecorArdoises.HAUT_MIN || T[b + 10 * j + 1] < M.lieux.hy * e);
                if (T[b + 4] < 0.5f || T[b + 7] < 0.05f) continue;
                dos++;
                int nom = Math.round(T[b + 5]);
                noms[nom] = true;
                assertFalse("un mot, une croix ou un appel passe sur un Nom", sages);
                double dx = (T[b + 10] + T[b + 50]) / 2 - gx, dy = (T[b + 11] + T[b + 51]) / 2 - gy, du = Math.signum(T[b + 12] - T[b + 2]), haut = (T[b + 21] - T[b + 1]) * Math.signum(T[b + 23] - T[b + 3]), ouvert = Math.hypot(dx, dy) / (2 * DecorArdoises.POINTE * T[b + 8]);
                assertTrue("un Nom à l'envers", haut >= 0 && dx * du >= -1e-6);
                if (ouvert > 0.25) assertTrue("un Nom penché", Math.abs(Math.atan2(dy * du, dx * du)) < 0.35);
                if (calme) for (int j = 0; j < 6; j++) assertTrue("la croix sur un Nom", Math.hypot(T[b + 10 * j] - DecorArdoises.CROIX_X, T[b + 10 * j + 1] - DecorArdoises.CROIX_Y) > 0.044);
                if (T[b + 8] > 0.06) grands[nom] = true;
            }
            for (int p : NomsAllah.PAIRES) if (M.ardoises.nbGrands == 2 || grands[p] || grands[p + 1]) { if (grands[p] != grands[p + 1]) assertTrue("un Nom sans l'autre", M.ardoises.grands[0].o < 1 || M.ardoises.grands[1].o < 1); }
        }
        void foule() {
            DecorModele m = M.modele;
            double c = Math.cos(-m.rot), s = Math.sin(-m.rot);
            for (DecorTawaf.Gens g : M.tawaf.gens) {
                double x = g.x * c - g.y * s, y = g.x * s + g.y * c;
                assertFalse(Double.isNaN(x + y + g.dir));
                assertFalse("quelqu'un dans la Kaaba", Math.abs(x) < DecorModele.KX / 2 + 0.15 && Math.abs(y) < DecorModele.KY / 2 + 0.15);
                assertFalse("quelqu'un dans le Hijr", x > DecorModele.KX / 2 && x < DecorModele.HIJR_DX && Math.abs(y) < DecorModele.HIJR_R * DecorModele.HIJR_KY * 0.99
                        || x >= DecorModele.HIJR_DX && Math.hypot((x - DecorModele.HIJR_DX) / DecorModele.HIJR_KX, y / DecorModele.HIJR_KY) < DecorModele.HIJR_R * 0.99);
            }
            int n = M.tawaf.points(M.lieux, 0, 0);
            for (int i = 0; i < n * DecorTawaf.CHAMPS; i++) if (Float.isNaN(M.tawaf.table[i])) fail("nombre faux");
        }
    }

    /** De longues minutes dans chaque décor : les Noms toujours droits, entiers et jamais dans l'eau, personne dans la Kaaba, aucune surprise pendant que Nour parle ou pendant la prière. */
    @Test public void decorVitLongtemps() {
        for (DecorModele m : DecorModele.TOUS) for (double e : new double[]{2.144, 1.78}) {
            Vie v = new Vie(m, e, 40 + m.n);
            double repos = 9, dt = 1 / 20.0;
            boolean[] saute = new boolean[3];
            int prieres = 0;
            for (int i = 0; i < 20 * 60 * 9; i++) {
                double t = i * dt;
                boolean parle = t % 70 > 60;
                repos = parle ? 0 : repos + dt;
                int mode = v.M.tawaf.mode;
                v.pas(dt, repos, false, false);
                if (mode == DecorTawaf.RANGS && v.M.tawaf.mode == DecorTawaf.PRIERE) prieres++;
                for (int k = 0; k < v.M.sauteurs.length; k++) {
                    boolean oui = v.M.sauteurs[k].vivante;
                    if (oui && !saute[k]) { v.sauts++; assertTrue("une surprise pendant que Nour parle", repos > 2); assertFalse("un saut pendant la prière", v.M.tawaf.calme()); }
                    saute[k] = oui;
                }
                if (i % 4 == 0) v.regarder(false, false);
                if (i % 20 == 0) v.foule();
            }
            int n = 0;
            for (boolean x : v.noms) if (x) n++;
            assertEquals("tous les Noms sont passés", 99, n);
            assertTrue(m.nom + " " + v.sauts, v.sauts > 0);
            assertTrue(prieres > 0 && v.tableaux > 10);
        }
    }

    /** Rien n'est posé sur un Nom : pendant que les mots du haut sont visibles, ou pendant un appel, les ardoises ne montrent que l'étoile. */
    @Test public void rienSurUnNom() {
        for (int quoi = 0; quoi < 3; quoi++) for (int g = 0; g < 6; g++) {          // 0 les mots du haut, 1 un appel, 2 la croix par-dessus une autre application
            Vie v = new Vie(DecorModele.TOUS[g % 5], 2.144, 90 + g);
            boolean calme = quoi == 2;
            for (int i = 0; i < 20 * (30 + 17 * g); i++) v.pas(0.05, 9, false, false);      // à n'importe quel moment d'un tableau
            try {
                LogoScene.mots = quoi == 0;
                int avant = v.tableaux;
                for (int i = 0; i < 20 * 240; i++) {
                    v.pas(0.05, 9, calme, quoi == 1);
                    if (i > 20 * 6) v.regarder(calme, !calme);
                }
                if (calme) assertTrue("elles continuent, sans passer sous la croix", v.tableaux > avant + 3); else assertEquals("plus aucun tableau", avant, v.tableaux);
            } finally { LogoScene.mots = false; }
        }
    }

    /** Des écrans de toutes les formes, le téléphone qui rame, le réveil : jamais un nombre faux. */
    @Test public void decorToutesFormes() {
        for (double e : new double[]{0.46, 0.8, 1.0, 1.33, 1.6, 2.0, 2.44}) for (DecorModele m : DecorModele.TOUS) {
            Vie v = new Vie(m, e, 7);
            Random h = new Random(m.n);
            float[] r = new float[42000];
            for (int i = 0; i < 900; i++) {
                v.pas(h.nextInt(9) == 0 ? 0.5 : 0.03 + 0.2 * h.nextFloat(), 9, i % 300 > 200, false);
                if (i % 97 == 0) for (int k = 0; k < 9; k++) { boolean la = k != DecorModele.BALEINE && k != DecorModele.MAMAN || v.M.sauteurs.length > 1; if (la) v.M.lancer(k, v.scene); }
                if (i == 500) v.M.reveil();
                v.regarder(i % 300 > 265, false);      // le temps que les ardoises rentrent
                int n = v.M.poissons.lueurs(r, v.M.lieux, v.scene.t) * 6, q = v.M.colombes.points(v.M.lieux) * 6;
                for (int k = 0; k < n; k++) assertFalse(Float.isNaN(r[k]));
                for (int k = 0; k < q; k++) assertFalse(Float.isNaN(v.M.colombes.table[k]));
                for (DecorVie.Sauteur s : v.M.sauteurs) if (s.vivante) for (double[] p : s.dos) assertFalse(Double.isNaN(p[0] + p[1] + p[2] + p[3]));
                assertTrue(v.M.eau.nb <= DecorVie.Eau.GOUTTES);
                assertTrue(v.M.nageurs.liste.size() <= 3 && v.M.lanternes.liste.size() <= 40 && v.M.apparitions.liste.size() <= 6);
            }
            assertTrue("sur un écran trop court, pas de Nom illisible", v.M.lieux.haut >= DecorArdoises.HAUT_MIN || v.tableaux == 0);
        }
    }

    /** La lumière se retire dans le logo, l'autre décor se lève ; la pluie d'étoiles ; les ardoises font attendre le message. */
    @Test public void decorLumiere() {
        LogoScene s = new LogoScene(2);
        s.toutDeSuite();
        s.avancer(0.02f, 9f, false, 2.1f);
        assertEquals(1f, s.aube(), 0f);
        int n = 0;
        while (!s.coucher(1 / 60f)) { s.avancer(1 / 60f, 9f, false, 2.1f); n++; }
        assertTrue("" + n, n > 45 && n < 100);
        assertEquals(0f, s.aube(), 0f);
        s.lever();
        for (int i = 0; i < 200; i++) s.avancer(1 / 60f, 9f, false, 2.1f);
        assertEquals(1f, s.aube(), 0f);
        for (int i = 0; i < 60 * 60; i++) { s.patienter(4f); s.avancer(1 / 60f, 9f, false, 2.1f); assertTrue(s.message < 0f); }
        s.pluieEtoiles(9f);
        float[] r = new float[LogoScene.RUBAN_MAX * LogoScene.CHAMPS];
        int plus = 0;
        for (int i = 0; i < 500; i++) { s.patienter(4f); s.avancer(1 / 60f, 9f, false, 2.1f); plus = Math.max(plus, s.ruban(r, false, 2.1f)); }
        assertTrue("plusieurs étoiles filantes à la fois", plus > 2 * 92);
        LogoEtat e = new LogoEtat();
        float avant = 0;
        for (int i = 0; i < 60 * 600; i++) { e.avancer(1 / 60f, 0f, false); assertTrue("le halo ne saute pas", e.halo >= avant && e.halo - avant < 0.01f); avant = e.halo; }
    }
}
