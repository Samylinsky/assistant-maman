package fr.maman.vocal;

import android.content.Context;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Nour parle en arabe algérien par défaut (Samy, 29 décembre 2026) ; en français dès qu'on le lui demande, jusqu'à ce qu'on redemande l'arabe.
 * Dans l'application, chaque phrase garde son nom français ; ici, on trouve ce qu'elle dit vraiment. Aucune dépendance à Android dans dire() : testé automatiquement.
 */
final class Darja {
    private Darja() { }

    static volatile boolean active = false;            // lu dans les réglages à l'ouverture
    static void charger(Context c) { active = !"francais".equals(c.getSharedPreferences("conversation", Context.MODE_PRIVATE).getString("parle", "darja")); }
    static void regler(Context c, boolean darja) {
        c.getSharedPreferences("conversation", Context.MODE_PRIVATE).edit().putString("parle", darja ? "darja" : "francais").apply();
        active = darja;
    }

    static final String FILS = " قولي لوليدك.";
    // le français de l'application, puis ce qu'elle dit. {1} : un nom, dit comme il s'écrit dans le téléphone ; {elle} : « يا الحاجّة » ou le prénom choisi
    private static final String[][] PHRASES = {
            {"Oui, j'ouvre (.+)\\.", "إيه، دروك نفتحلك {1}."},
            {"Oui, je mets les chaînes algériennes\\.", "إيه، دروك نحطلك لاشان الجزائرية. استنّاي شوية."},
            {"Oui, je mets (.+)\\.", "إيه، دروك نحطلك {1}. استنّاي شوية."},
            {"Voilà, c'est ouvert, .+\\.", "هاهو تحلّ {elle}."},
            {"Voilà, j'appelle (.+), [^,]+\\.", "هاني نعيّط لـ {1}."},
            {"Voilà, le message vocal est envoyé à (.+), [^,]+\\.", "صايي، الميساج راح لـ {1}."},
            {"Voilà les chaînes algériennes, .+\\.", "هاهي لاشان الجزائرية {elle}."},
            {"Voilà le Coran, .+\\.", "هاهو القرآن {elle}."},
            {"Voilà la sourate (.+), [^,]+\\.", "هاهي سورة {1}."},
            {"Voilà, c'est trouvé sur TikTok, .+\\.", "لقيتهولك في تيك توك {elle}."},
            {"Voilà (.+), [^,]+\\.", "هاهو {1} {elle}."},
            {"C'est annulé\\.", "صايي، حبّسنا."},
            {"C'est arrêté\\.", "صايي، حبّست كلّش."},
            // ce qui n'a pas marché : pourquoi, seulement si on le sait, puis quoi faire
            {"Il n'y a pas internet\\. Réessayez dans un petit moment\\.", "الأنترنت راهي مقطوعة. استنّاي شوية وعاودي."},
            {"Il n'y a pas internet\\. Je vous écoute pour les ordres simples\\.", "الأنترنت راهي مقطوعة. قوليلي غير كلمة وحدة."},
            {"L'appel WhatsApp n'est pas parti\\.|WhatsApp n'a pas pu lancer l'appel\\.", "ما قدرتش نعيّط بالواتساب. عاودي قوليلي شكون."},
            {"L'appel n'est pas parti\\.|L'appel n'a pas marché\\.", "ما قدرتش نعيّط. عاودي قوليلي شكون."},
            {"L'appel n'est pas parti\\. Il manque une autorisation à Nour\\. Demandez à votre fils\\.|Je ne peux pas appeler\\. Il manque l'autorisation des appels\\. Demandez à votre fils\\.", "ما قدرتش نعيّط، خاصّة رخصة في التيليفون." + FILS},
            {"L'application ne s'ouvre pas\\.", "ما حبّش يتحلّ. عاودي قوليلي."},
            {"(.+) ne s'ouvre pas\\.|Je n'arrive pas à ouvrir (.+)\\.", "{1} ما حبّش يتحلّ. عاودي قوليلي."},
            {"(.+) ne peut pas reprendre\\.", "{1} ما قدرش يكمّل. عاودي قوليلي."},
            {"La recherche n'a pas marché sur TikTok\\.", "ما لقيتش في تيك توك. عاودي قوليلي."},
            {"Je ne trouve pas les vidéos de Cheikh Chemsou\\.", "ما لقيتش الفيديوهات تاع الشيخ شمسو. عاودي قوليلي."},
            {"(.+) n'est pas installé\\.", "{1} ما كانش في التيليفون." + FILS},
            {"Le message vocal n'est pas parti\\.", "الميساج ما راحش. عاودي قوليلي."},
            {"Je ne suis pas sûre que le message soit parti\\.", "ماشي متأكّدة بلّي الميساج راح."},
            {"La récitation ne se charge pas\\. Vérifiez internet\\.", "القرآن ما قدرش يبدا، الأنترنت ماشي مليحة. عاودي من بعد شوية."},
            {"La télé algérienne est désactivée dans les réglages\\. Demandez à votre fils\\.", "التلفزيون راهو محبوس في الريقلاج." + FILS},
            {"L'application de télé n'est pas installée sur ce téléphone\\. Demandez à votre fils\\.", "التلفزيون ما كانش في التيليفون." + FILS},
            {"La télé ne peut pas marcher, il manque l'autorisation d'accessibilité\\. Demandez à votre fils\\.", "ما نقدرش نحطلك التلفزيون، خاصّة رخصة في التيليفون." + FILS},
            {"L'application de télé demande de regarder une publicité\\. Réessayez dans quelques minutes\\.", "كاين إشهار في التلفزيون. عاودي من بعد خمس دقايق."},
            {"La télé ne marche pas pour le moment\\.(?: Réessayez dans quelques minutes\\.)?|Les chaînes ne marchent pas pour le moment\\. Réessayez plus tard\\.", "التلفزيون ما راهوش يمشي دروك. عاودي من بعد شوية."},
            {"(.+) n'est pas disponible pour le moment\\. Je mets la suivante\\.", "{1} ما راهيش تمشي دروك. نحطلك وحدة أخرى."},
            {"Je n'arrive pas à vous entendre, le micro ne marche pas\\. (?:Gardez le doigt sur l'écran|Appuyez) pour réessayer\\.", "ما رانيش نسمع فيك، الميكرو ما راهوش يخدم. خلّي صبعك على التيليفون وعاودي."},
            {"Je ne peux pas vous entendre\\. Il manque l'autorisation du micro\\. Demandez à votre fils\\.", "ما نقدرش نسمعك، خاصّة رخصة تاع الميكرو." + FILS},
            {"La clé Gemini ne marche pas\\. Demandez à votre fils\\.", "ما نقدرش نهدر معاك دروك، كاين حاجة لازم تتصلّح." + FILS},
            {"La conversation ne marche pas pour le moment\\. Je vous écoute pour les ordres simples\\.", "الكونيكسيون ماشي مليحة. قوليلي غير كلمة وحدة."},
            {"La conversation s'est arrêtée\\.", "تقطعت الهدرة. خلّي صبعك على التيليفون وعاودي."},
            {"Je n'ai pas compris\\. Gardez le doigt sur l'écran et recommencez\\.(?: Dites aide pour la liste\\.)?", "ما فهمتش. خلّي صبعك على التيليفون وعاودي قوليلي."},
            {"Je n'ai pas entendu\\. Gardez le doigt sur l'écran et recommencez\\.", "ما سمعتش. خلّي صبعك على التيليفون وعاودي قوليلي."},
            {"Bonjour\\. Gardez le doigt sur l'écran pour parler\\.", "السلام عليكم. خلّي صبعك على التيليفون باش تهدري معايا."},
            {"Le téléphone est verrouillé\\.|Déverrouillez le téléphone\\.", "التيليفون راهو مقفول. حلّيه ومبعد عاودي قوليلي."},
            {"Attention, tout n'a pas pu être fermé\\. Le micro est peut-être encore ouvert\\.", "بالاك الميكرو مازال محلول." + FILS},
    };
    private static final Pattern[] LUES = new Pattern[PHRASES.length];
    static { for (int i = 0; i < PHRASES.length; i++) LUES[i] = Pattern.compile(PHRASES[i][0]); }
    private static final String[][] NOMS = {{"TikTok", "تيك توك"}, {"YouTube", "يوتوب"}, {"WhatsApp", "الواتساب"}, {"Canal Algérie", "كانال ألجيري"}, {"Ennahar TV", "النهار"}, {"Echorouk TV", "الشروق"}, {"El Bilad TV", "البلاد"}, {Cheikh.NOM, "الشيخ شمسو"}};

    /** Un nom tout seul (une chaîne), dit comme les Algériens l'appellent. */
    static String nom(String n) {
        for (String[] x : NOMS) if (x[0].equals(n)) return x[1] + ".";
        return n + ".";
    }

    /** Les pannes les plus courantes : préparées d'avance, car sans internet on ne peut plus les préparer. */
    static final String SANS_INTERNET = "Il n'y a pas internet. Réessayez dans un petit moment.";
    static final String[] COURANTES = {SANS_INTERNET, "Il n'y a pas internet. Je vous écoute pour les ordres simples.", "L'appel n'est pas parti.", "L'appel WhatsApp n'est pas parti.", "L'application ne s'ouvre pas.", "TikTok ne s'ouvre pas.",
            "Le message vocal n'est pas parti.", "La télé ne marche pas pour le moment. Réessayez dans quelques minutes.", "La conversation ne marche pas pour le moment. Je vous écoute pour les ordres simples.",
            "La conversation s'est arrêtée.", "Je n'arrive pas à vous entendre, le micro ne marche pas. Gardez le doigt sur l'écran pour réessayer.", "C'est annulé.",
            "Je n'ai pas compris. Gardez le doigt sur l'écran et recommencez.", "Je n'ai pas entendu. Gardez le doigt sur l'écran et recommencez."};

    /** La phrase en arabe algérien, ou null si elle n'en a pas (elle reste en français). elle : « Hajja » ou le prénom choisi. */
    static String dire(String t, String elle) {
        if (t == null) return null;
        for (int i = 0; i < LUES.length; i++) {
            Matcher m = LUES[i].matcher(t);
            if (!m.matches()) continue;
            String r = PHRASES[i][1], n = null;
            for (int g = 1; g <= m.groupCount() && n == null; g++) n = m.group(g);
            if (n != null) {
                for (String[] x : NOMS) if (x[0].equals(n)) n = x[1];
                r = r.replace("{1}", n);
            }
            return r.replace("{elle}", "يا " + Arabe.appel(elle));
        }
        return null;
    }
    // ------------------------------------------------------------------ relire d'anciennes discussions : un ordre reste un ordre, en arabe aussi
    private static String nu(String t) { return " " + t.replaceAll("\\p{Mn}", "").replaceAll("[^\\p{L}\\p{N}]+", " ").trim() + " "; }
    private static final Pattern ORDRES = Pattern.compile(" (عيطي|عيطيلي|كلمي|كلميلي|حطي|حطيلي|افتحي|افتحيلي|حلي|حليلي|ديري|ديريلي|ابعثي|ابعثيلي|تيك توك|يوتوب|يوتيوب|لاشان|الشان|التلفزيون|الواتساب|واتساب|شمسو|شمس الدين) "),
            ANNONCES = Pattern.compile(" (نعيط|نعيطلك|نفتحلك|نحطلك|هاهو|هاهي|هاني|نبعث|نبعثلك|نبعثو|صايي) "),
            ECHECS = Pattern.compile(" (ما لقيتش|مالقيتش|ما لقيتهاش|ما لقيتوش|ما كانش|ما قدرتش|ما نقدرش|ما حبش|شكون فيهم|انا وحدة|انا واحد) ");
    static boolean ordre(String t) { return ORDRES.matcher(nu(t)).find() && t.trim().split("\\s+").length <= 10; }
    static boolean annonce(String t) { return ANNONCES.matcher(nu(t)).find(); }
    static boolean echec(String t) { return ECHECS.matcher(nu(t)).find(); }

    static boolean arabe(String t) { return t != null && t.matches("(?s).*\\p{InArabic}.*"); }
    /** La phrase arabe a-t-elle été dite en entier, et rien de plus ? L'écriture varie trop : la durée et la longueur suffisent. */
    static boolean bonne(String voulu, String entendu, double secondes) {
        int n = voulu.replaceAll("\\p{Mn}", "").length();
        return secondes >= Math.max(0.5, n / 26.0) && secondes <= 3 + n / 5.0 && entendu.replaceAll("\\p{Mn}", "").trim().length() <= n * 2 + 15;
    }

    // ------------------------------------------------------------------ les consignes données à Google
    /** Remplace, dans la consigne, tout ce qui demandait du français pour les ordres. */
    static String consigne(String c) {
        return c.replace(Conversation.ORDRE_FR, ORDRE).replace(Arabe.FIN_FR, FIN)
                .replace(Conversation.LANGUE_FR, LANGUE)
                .replace(Conversation.VOILA_FR, "une seule phrase courte en darija, par exemple « صايي، الميساج راح لـ Sabrina. » ");
    }
    static final String ORDRE = "Si tu dois parler (question, confirmation, résultat), UNE phrase courte et très simple en darija algérienne, douce et respectueuse, comme une fille d'Alger qui parle à une dame âgée : "
            + "« نعيّط لـ Sabrina بالواتساب؟ », « راهي الثلاثة تاع العشية. » « يا الحَاجَّة » une seule fois au plus. Pas de dou'a, pas de compliment, pas de question pour bavarder. ";
    static final String LANGUE = "LANGUE : tu parles TOUJOURS en darija algérienne, celle d'Alger, avec des mots de tous les jours, faciles pour une dame de 84 ans ; les mots français que toutes les familles algériennes disent (« التيليفون », « لاشان ») sont bien. "
            + "Pas d'arabe littéraire (sauf Coran et dou'as), pas l'accent marocain, égyptien ou du Golfe. Les phrases françaises écrites entre guillemets dans ces consignes et dans les réponses des outils : dis la même chose en darija, jamais en français. ";
    private static final String FIN = "Pour une COMMANDE aussi, une phrase courte en darija.";

    /** À la fin de tout : ce que son fils a demandé pour les réponses. */
    static final String REPONSES = "\n\nTES RÉPONSES (son fils l'a demandé, cette règle passe avant les autres) : sois claire et courte. "
            + "Hajja dit des mots simples : « تيك توك », « التلفزيون », « لاشان », « عيّطي لـ… », « TikTok », « télévision algérienne » : c'est un ordre, fais-le tout de suite. "
            + "Elle doit toujours comprendre ce qui se passe : si ça marche, l'application ou toi le dites en quelques mots, puis tu te tais. "
            + "Si ça ne marche pas : UNE phrase qui dit quoi, pourquoi SEULEMENT si l'outil te l'a dit (n'invente jamais une raison), et ce qu'elle peut faire : recommencer, attendre un peu, ou demander à son fils. "
            + "Si tu n'as pas compris : redemande une fois, simplement, avec ce que tu as entendu. "
            + "INTERDIT : les phrases pour rien, comme « n'hésite pas », « j'espère que tu as compris », « si tu as un autre problème », « je suis là si tu as besoin », « autre chose ? ». Quand c'est dit, tais-toi. "
            + "Si elle te raconte quelque chose ou te demande comment tu vas, tu discutes normalement avec elle, simplement. "
            + "CHANGER DE LANGUE : si elle dit « parle-moi en français » ou « parle-moi en arabe », utilise l'outil changer_langue, puis continue dans cette langue. ";

    /** Ce que l'application vient de dire avec la voix de Nour, pour que la suite se tienne. */
    static String ouverture(String dite, boolean matin) {
        if (dite == null) return "";
        if (!matin) return "\n\nTU VIENS DE LUI DEMANDER, avec ta voix : « " + dite + " » Ne la redis pas. Ses premiers mots sont la réponse : fais ce qu'elle demande.";
        return "\n\nPREMIER APPUI DU JOUR. Tu viens de lui dire, avec ta voix : « " + dite + " » Ne le redis pas. Elle va te dire comment elle va. "
                + "Réponds en UNE phrase douce à ce qu'elle a dit (si ça va : « الحمد لله » ; si quelque chose ne va pas : un mot gentil et « ربي يشافيك »). Tu n'es pas docteur : si c'est nouveau ou sérieux, dis-lui d'en parler à son fils ou au docteur. "
                + (Accueil.enPlus.isEmpty() ? "Si son fils a écrit plus haut un souci de santé et qu'elle n'en a pas parlé, demande-lui d'abord gentiment de ses nouvelles, une seule question, et écoute. " : "")
                + "Puis demande une seule fois ce qu'elle veut, par exemple : « واش تحبي؟ نحطلك تيك توك؟ ولا لاشان؟ قوليلي. » (en français si tu parles français en ce moment), et tais-toi. "
                + "Si elle demande tout de suite une action, fais-la sans parler du reste. Cette question-là est permise, une fois, seulement maintenant.";
    }
}
