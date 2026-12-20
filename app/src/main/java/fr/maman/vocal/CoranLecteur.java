package fr.maman.vocal;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.MediaPlayer;

/**
 * Récitation du Coran, sourate par sourate (Mishary Alafasy), sans publicité.
 * Source : cdn.islamic.network (alquran.cloud), un fichier mp3 par sourate.
 */
public class CoranLecteur {

    private static final String URL = "https://cdn.mp3quran.net/audio/maher-muaiqly/r1/%03d.mp3";   // Maher Al Meaqli (mp3quran)

    /** Noms des 114 sourates (index 1 à 114), avec d'autres façons de les dire après « | ». */
    static final String[] SOURATES = {"",
            "fatiha|fatiha fatha l ouverture", "baqara|bakara la vache", "imran|al imran", "nisa|les femmes", "maida|la table",
            "anam|les bestiaux", "araf", "anfal", "tawba|tauba repentir", "yunus|younous jonas",
            "hud|houd", "yusuf|youssef joseph", "rad|tonnerre", "ibrahim|abraham", "hijr",
            "nahl|abeilles", "isra|voyage nocturne", "kahf|kahef caverne", "maryam|marie meryem", "taha|ta ha",
            "anbiya|prophetes", "hajj|haj pelerinage", "muminun|mouminoun croyants", "nur|nour lumiere", "furqan|fourqane",
            "shuara|chouara poetes", "naml|fourmis", "qasas|kassas recit", "ankabut|ankabout araignee", "rum|roum",
            "luqman|loukmane", "sajda|sajdah prosternation", "ahzab|coalises", "saba", "fatir|fatir createur",
            "yasin|yassine yasine ya sin", "saffat", "sad|saad", "zumar|zoumar", "ghafir",
            "fussilat|foussilat", "shura|choura", "zukhruf|zoukhrouf", "dukhan|doukhane fumee", "jathiya",
            "ahqaf", "muhammad|mohammed", "fath|fat-h victoire", "hujurat|houjourat", "qaf|kaf",
            "dhariyat|dariyat", "tur|tour", "najm|etoile", "qamar|kamar lune", "rahman|rahmane",
            "waqia|wakia evenement", "hadid|fer", "mujadila", "hashr|hachr", "mumtahana",
            "saff|rang", "jumua|joumoua vendredi", "munafiqun|mounafikoun hypocrites", "taghabun", "talaq|divorce",
            "tahrim", "mulk|moulk royaute", "qalam|kalam", "haqqa|hakka", "maarij",
            "nuh|nouh noe", "jinn|djinn", "muzzammil|mouzammil", "muddaththir|moudathir", "qiyama|kiyama resurrection",
            "insan|homme", "mursalat", "naba|nouvelle", "naziat", "abasa",
            "takwir", "infitar", "mutaffifin", "inshiqaq", "buruj|bourouj",
            "tariq|tarik", "ala|el ala tres haut", "ghashiya", "fajr|aube", "balad|cite",
            "shams|chams soleil", "layl|lail nuit", "duha|douha", "sharh|charh inshirah", "tin|figuier",
            "alaq|adherence", "qadr|kadr destin", "bayyina|preuve", "zalzala|zilzal tremblement", "adiyat",
            "qaria|karia fracas", "takathur|takathour", "asr|temps", "humaza|houmaza", "fil|elephant",
            "quraysh|qoraich kouraich", "maun|maoun", "kawthar|kaouthar kawsar", "kafirun|kafiroun", "nasr|secours",
            "masad|lahab tabbat", "ikhlas|iklas", "falaq|falak", "nas|annas les hommes"};

    private static MediaPlayer lecteur;
    private static int sourate = 0;
    private static Context ctx;
    /** Appelé si la sourate ne peut pas se charger (pas d'internet…). */
    static Runnable surErreur = null;
    static String derniereErreur = "";

    static boolean existe() { return lecteur != null; }

    static boolean enLecture() {
        try { return lecteur != null && lecteur.isPlaying(); } catch (Exception e) { return false; }
    }

    static int derniere(Context c) {
        SharedPreferences p = c.getSharedPreferences("coran", Context.MODE_PRIVATE);
        return p.getInt("sourate", 1);
    }

    static String nom(int n) {
        String s = SOURATES[n].split("\\|")[0];
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** Joue la sourate n (1 à 114). Quand elle finit, la suivante commence. */
    static void jouer(Context c, int n) {
        ctx = c.getApplicationContext();
        arreter();
        sourate = n;
        ctx.getSharedPreferences("coran", Context.MODE_PRIVATE).edit().putInt("sourate", n).apply();
        lecteur = new MediaPlayer();
        lecteur.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
        try {
            lecteur.setDataSource(String.format(java.util.Locale.ROOT, URL, n));
            lecteur.setOnPreparedListener(MediaPlayer::start);
            lecteur.setOnCompletionListener(mp -> { if (sourate < 114) jouer(ctx, sourate + 1); });
            lecteur.setOnErrorListener((mp, what, extra) -> {
                derniereErreur = "erreur " + what + "/" + extra;
                arreter();
                if (surErreur != null) surErreur.run();
                return true;
            });
            lecteur.prepareAsync();
        } catch (Exception e) {
            derniereErreur = e.getClass().getSimpleName();
            arreter();
            if (surErreur != null) surErreur.run();
        }
    }

    static void pause() {
        try { if (lecteur != null && lecteur.isPlaying()) lecteur.pause(); } catch (Exception ignored) { }
    }

    static void reprendre() {
        try { if (lecteur != null) lecteur.start(); } catch (Exception ignored) { }
    }

    static void arreter() {
        if (lecteur != null) {
            try { lecteur.release(); } catch (Exception ignored) { }
            lecteur = null;
        }
    }

    /** Son plus bas pendant que l'appli écoute ou parle. */
    static void baisser(boolean bas) {
        try { if (lecteur != null) lecteur.setVolume(bas ? 0.15f : 1f, bas ? 0.15f : 1f); } catch (Exception ignored) { }
    }

    static int sourateCourante() { return sourate; }

    /** Trouve la sourate dans ce qui a été dit : un numéro (« 36 ») ou un nom (« yassine »). 0 si rien. */
    static int chercher(String dit) {
        String t = dit.trim();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\b(\\d{1,3})\\b").matcher(t);
        if (m.find()) {
            int n = Integer.parseInt(m.group(1));
            if (n >= 1 && n <= 114) return n;
        }
        // on enlève « sourate » et les articles arabes (al, an, ar, as, at, ach, ad, az, el)
        t = (" " + t + " ").replaceAll(" (sourate|surah|sura|sourat|la|le|l|de|du) ", " ")
                .replaceAll(" (al|an|ar|as|at|ach|ash|ad|adh|az|el|ad|a) ", " ").trim();
        if (t.isEmpty()) return 0;
        int meilleur = 0;
        double best = 0.6;
        for (int n = 1; n <= 114; n++) {
            for (String nom : SOURATES[n].replace("|", " ").split(" ")) {
                if (nom.length() < 3 || nom.equals("les") || nom.equals("des")) continue;
                double r = MainActivity.ressemble(t.replace(" ", ""), nom);
                if (nom.length() <= 4 && r < 0.85) continue;      // noms courts (nas, fil, tin…) : il faut presque pareil
                if (r > best) { best = r; meilleur = n; }
            }
            // noms en deux mots (« al imran », « ta ha », « ya sin »…)
            String[] parts = SOURATES[n].split("\\|");
            for (String p : parts) {
                double r = MainActivity.ressemble(t, p);
                if (r > best) { best = r; meilleur = n; }
            }
        }
        return meilleur;
    }
}
