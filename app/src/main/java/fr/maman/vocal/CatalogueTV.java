package fr.maman.vocal;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Catalogue TV (Pack TV) : lecture du JSON, recherche vocale, choix de la chaîne suivante.
 * Aucune dépendance à Android : tout ceci est testé automatiquement à chaque version.
 */
final class CatalogueTV {

    static final class Entree {
        String id, nomFr, nomAr, groupe, note = "";
        String[] alias = {};
        String[] flux = {};      // flux HLS / audio en https, joués par le lecteur natif
        String[] pages = {};     // pages officielles et références (jamais jouées)
        boolean perso = false;   // ajoutée par le fils dans le mode administrateur
    }

    private CatalogueTV() { }

    static List<Entree> lire(String json) throws JSONException {
        JSONArray a = new JSONObject(json).getJSONArray("chaines");
        List<Entree> l = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) l.add(entree(a.getJSONObject(i)));
        return l;
    }

    static Entree entree(JSONObject o) throws JSONException {
        Entree e = new Entree();
        e.id = o.getString("id");
        e.nomFr = o.optString("nom_fr", e.id);
        e.nomAr = o.optString("nom_ar", "");
        e.groupe = o.optString("groupe", "");
        e.note = o.optString("note", "");
        e.perso = o.optBoolean("perso", false);
        JSONArray al = o.optJSONArray("alias_vocaux");
        List<String> als = new ArrayList<>();
        if (al != null) for (int j = 0; j < al.length(); j++) als.add(al.getString(j));
        e.alias = als.toArray(new String[0]);
        List<String> f = new ArrayList<>(), p = new ArrayList<>();
        JSONArray s = o.optJSONArray("sources");
        if (s != null) for (int j = 0; j < s.length(); j++) {
            JSONObject so = s.getJSONObject(j);
            String url = so.optString("url", "");
            if ("hls_candidat_https".equals(so.optString("type")) && fluxValide(url)) f.add(url); else p.add(url);
        }
        e.flux = f.toArray(new String[0]);
        e.pages = p.toArray(new String[0]);
        return e;
    }

    static JSONObject versJson(Entree e) throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", e.id).put("nom_fr", e.nomFr).put("nom_ar", e.nomAr).put("groupe", e.groupe).put("perso", e.perso);
        JSONArray al = new JSONArray(); for (String x : e.alias) al.put(x); o.put("alias_vocaux", al);
        JSONArray s = new JSONArray();
        for (String x : e.flux) s.put(new JSONObject().put("type", "hls_candidat_https").put("url", x));
        o.put("sources", s);
        return o;
    }

    /** Seulement du https, sans identifiant dans l'adresse, sans adresse IP nue ni relais d'origine inconnue. */
    static boolean fluxValide(String url) {
        if (url == null || !url.startsWith("https://")) return false;
        String reste = url.substring(8);
        String hote = reste.split("[/?#]", 2)[0];
        if (hote.contains("@") || hote.isEmpty()) return false;
        String h = hote.split(":", 2)[0];
        if (h.matches("\\d+\\.\\d+\\.\\d+\\.\\d+")) return false;
        for (String mauvais : new String[]{"omxx.net", "alwaysdata", "work.gd", "servehttp", "iptvcat"})
            if (h.contains(mauvais)) return false;
        return true;
    }

    static String norm(String s) {
        String n = Normalizer.normalize(s.toLowerCase(Locale.FRANCE), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^a-z0-9]", " ")
                .replaceAll("\\s+", " ").trim();
        return " " + n + " ";
    }

    static boolean arabe(String s) {
        for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); if (c >= 0x0600 && c <= 0x06FF) return true; }
        return false;
    }

    /** Nom court dit à voix haute : « La Mecque », « Canal Algérie »… */
    /** « Algérie 3 / information » : à la voix, « Algérie 3 ». */
    static String nomDit(String nom) { return nom.split(" / ", 2)[0].trim(); }

    static String nomCourt(String nomFr) {
        String[] p = nomFr.split(" — ", 2);
        if (p.length == 2 && p[0].trim().matches("TV\\d+")) return p[1].trim();
        return p[0].trim();
    }

    /**
     * Trouve la chaîne demandée (français, darja en lettres latines ou arabe). Le plus long nom reconnu gagne
     * (« Echorouk News » avant « Echorouk »). « Télévision algérienne » donne Canal Algérie, ou une autre chaîne
     * algérienne permise. -1 si rien.
     */
    static int chercher(List<Entree> l, String brut, boolean[] permise) {
        if (brut == null) return -1;
        String t = norm(brut);
        int meilleur = -1, longueur = 0;
        for (int i = 0; i < l.size(); i++) {
            for (String a : l.get(i).alias) {
                int n;
                if (arabe(a)) {
                    String coeur = a.replace("حطيلي", "").trim();
                    n = !coeur.isEmpty() && brut.contains(coeur) ? coeur.length() : 0;
                } else {
                    String na = norm(a).trim();
                    n = !na.isEmpty() && t.contains(" " + na + " ") ? na.length() : 0;
                }
                if (n > longueur || (n == longueur && n > 0 && permise != null && permise[i] && (meilleur < 0 || !permise[meilleur]))) {
                    longueur = n; meilleur = i;
                }
            }
        }
        if (meilleur >= 0) return meilleur;
        if (t.contains(" algerienne ") || t.contains(" algerie ") || t.contains(" algerien ")
                || brut.contains("الجزائرية") || brut.contains("الجزائر")) {
            int premier = -1;
            for (int i = 0; i < l.size(); i++) {
                if (!l.get(i).groupe.startsWith("Algérie")) continue;
                boolean ok = permise == null || permise[i];
                if ("tv2".equals(l.get(i).id) && ok) return i;
                if (premier < 0 && ok) premier = i;
            }
            if (premier >= 0) return premier;
            for (int i = 0; i < l.size(); i++) if ("tv2".equals(l.get(i).id)) return i;
        }
        return -1;
    }

    /** « chaîne algérienne », sans dire laquelle. */
    static boolean algeriennes(String brut) {
        String t = brut == null ? "" : norm(brut).replaceAll(" (la|les|le|une|des|de|d|l|mets|met|moi|chaines?|tele|television|tv) ", "  ").replaceAll(" (la|les|le|une|des|de|d|l|mets|met|moi|chaines?|tele|television|tv) ", " ").trim();
        return t.matches("algerien(ne)?s?|algerie") || brut != null && t.isEmpty() && brut.contains("الجزائرية");
    }

    /** La prochaine chaîne permise à partir de i (i compris), dans le sens donné. -1 si aucune : jamais de boucle sans fin. */
    static int prochaine(int i, int sens, boolean[] permise) {
        int n = permise.length;
        if (n == 0) return -1;
        int s = sens >= 0 ? 1 : -1;
        for (int k = 0; k < n; k++) {
            int j = (((i + k * s) % n) + n) % n;
            if (permise[j]) return j;
        }
        return -1;
    }
}
