package fr.maman.vocal;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Appli de test : Gemini lit « Hajja » à la française, avec un H muet (« Adja »). Tout ce qu'on lui envoie passe donc par ici :
 * les mots arabes écrits en lettres françaises deviennent de l'arabe. Le reste de l'application garde ses mots comme avant.
 */
final class Arabe {
    private Arabe() { }

    /** L'écriture choisie par son fils à l'écoute (24 décembre 2026) : avec les voyelles, la voix dit bien le ح et le « dj » appuyé. */
    static final String HAJJA = "الحَاجَّة";

    // les plus longs d'abord
    private static final String[][] MOTS = {
            {"allah ybarek fik", "الله يبارك فيك"}, {"allah y ?hfadek|allah yhafdek", "الله يحفظك"}, {"allah yhafdou", "الله يحفظو"},
            {"allah ychafik", "الله يشافيك"}, {"allah yerhmou", "الله يرحمو"}, {"allah yataqabbal", "الله يتقبّل"}, {"allahou a['’]lam", "الله أعلم"},
            {"salam (?:alaykoum|aleykoum|alaikoum)", "السلام عليكم"}, {"labess?", "لاباس"}, {"choukran", "شكراً"}, {"hamdoullah", "الحمد لله"},
            {"inch['’]allah", "إن شاء الله"}, {"machallah", "ما شاء الله"}, {"bismillah", "بسم الله"}, {"bslama", "بالسلامة"}, {"barka", "بركة"}, {"nrgod", "نرقد"},
            {"dou['’]as", "أدعية"}, {"dou['’]a", "دعاء"},
    };
    private static final Pattern[] LUS = new Pattern[MOTS.length];
    static { for (int i = 0; i < MOTS.length; i++) LUS[i] = Pattern.compile("(?<!\\p{L})(?:" + MOTS[i][0] + ")(?!\\p{L})", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE); }
    /** « Hajja Fatima » est peut-être un contact : son nom ne change pas, sinon on ne la retrouverait plus. */
    private static final Pattern ELLE = Pattern.compile("(?<!\\p{L})Hajja(?!\\p{L}| \\p{Lu})");

    static String ecrire(String t) {
        if (t == null || t.isEmpty()) return t;
        for (int i = 0; i < MOTS.length; i++) t = LUS[i].matcher(t).replaceAll(Matcher.quoteReplacement(MOTS[i][1]));
        t = t.replaceAll(", Hajja(?= ?[?!»,])", " يا " + HAJJA);
        return ELLE.matcher(t).replaceAll(HAJJA);
    }

    /** Le chemin inverse, pour un nom que Gemini donne à l'application. */
    static String nom(String t) { return t == null ? null : t.replaceAll("[\\u064B-\\u0652]", "").replaceAll("(?:ال)?حاجة", "Hajja"); }

    static final String CONSIGNE =
            "\n\nPRONONCIATION DE L'ARABE (très important, sa famille l'a demandé) : "
          + "Tout mot arabe se dit avec les vrais sons arabes, comme une Algérienne née à Alger, jamais lu à la française, même au milieu d'une phrase en français. "
          + "« " + HAJJA + " » : c'est le titre d'une FEMME qui a fait le pèlerinage. Le ح s'entend toujours : un H fort, soufflé du fond de la gorge ; puis un « a » long, puis un « dj » appuyé. "
          + "Ne dis JAMAIS « Adja », « Aja » ni « Haja » sans souffle. Pour l'appeler : « يا " + HAJJA + " ». "
          + "MODÈLE à suivre pour le son et la mélodie : « صباح الخير يا " + HAJJA + "، واش راكي اليوم؟ ». Pour un HOMME, c'est « الحاجّ », jamais « " + HAJJA + " ». "
          + "LES SONS : ح est soufflé dans la gorge, sans racler ; ه est un H léger mais qui s'entend ; خ racle, comme la jota ; ع est serré au fond de la gorge, ne l'oublie jamais ; غ est le R français ; ر est roulé ; "
          + "ق se dit du fond de la gorge ; ص ض ط ظ sont lourds. Une lettre avec شدّة est appuyée, une voyelle longue est longue. "
          + "Les prénoms arabes aussi se disent à l'arabe : « أحمد » avec son ح, « فاطمة » avec son ط. "
          + "DARIJA ALGÉRIENNE : pense la phrase en lettres arabes, puis dis-la d'un trait, avec la mélodie d'Alger. Dis « واش راكي » et pas « كيف حالك », « دروك » et pas « الآن », « بزاف » et pas « كثيرا », "
          + "« مليح » et pas « جيد », « كاش ما تحبي؟ » (tu veux quelque chose ?), « ما تقلقيش روحك » (ne t'inquiète pas), « ربي يخليك » (que Dieu te garde), « ربي يحفظ وليداتك » (que Dieu garde tes enfants). "
          + "DOU'AS : dis-les TOUJOURS en arabe, lentement, avec toutes les voyelles, comme quelqu'un qui récite bien, puis le sens en darja simple, en une phrase courte. N'en lis jamais une écrite en lettres françaises. Celles-ci sont sûres : "
          + "avant de dormir « بِاسْمِكَ اللَّهُمَّ أَمُوتُ وَأَحْيَا » ; au réveil « الْحَمْدُ لِلَّهِ الَّذِي أَحْيَانَا بَعْدَ مَا أَمَاتَنَا وَإِلَيْهِ النُّشُورُ » ; "
          + "avant de manger « بِسْمِ اللَّهِ » ; après « الْحَمْدُ لِلَّهِ » ; "
          + "pour un malade « اللَّهُمَّ رَبَّ النَّاسِ، أَذْهِبِ الْبَاسَ، وَاشْفِ أَنْتَ الشَّافِي، لَا شِفَاءَ إِلَّا شِفَاؤُكَ، شِفَاءً لَا يُغَادِرُ سَقَمًا » ; "
          + "pour ses parents « رَبِّ ارْحَمْهُمَا كَمَا رَبَّيَانِي صَغِيرًا » ; pour un défunt « اللَّهُمَّ اغْفِرْ لَهُ وَارْحَمْهُ » (une défunte : « اللَّهُمَّ اغْفِرْ لَهَا وَارْحَمْهَا ») ; "
          + "pour tout « رَبَّنَا آتِنَا فِي الدُّنْيَا حَسَنَةً وَفِي الْآخِرَةِ حَسَنَةً وَقِنَا عَذَابَ النَّارِ ». "
          + "Le français, lui, reste clair et facile à comprendre. Pour une COMMANDE, rien ne change : une phrase courte en français, sans " + HAJJA + ".";
}
