package fr.maman.vocal;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

/**
 * VERSION TEST : conversation continue avec Gemini Live (son seulement).
 * Gemini discute avec Hajja et, quand il faut agir, appelle de VRAIS outils de l'appli (appel, télé, Coran, volume…).
 * L'appli exécute, vérifie, et renvoie le vrai résultat à Gemini.
 */
class Conversation {

    interface Ecouteur {
        /** Le téléphone a compris ces mots sans Google. */
        default void compris(java.util.List<String> textes) { }
        /** Les noms qu'elle peut dire : applications, chaînes. */
        default java.util.ArrayList<String> motsAttendus() { return new java.util.ArrayList<>(); }
        void etat(String t);
        void parole(String t);
        void entendu(String t);
        /** Gemini demande un outil : l'appli l'exécute et renvoie le résultat (texte) avec reponse. */
        void outil(String nom, JSONObject args, Consumer<String> reponse);
        void fini(String raison);
        /** Ce qui vient d'être dit n'était pas pour elle : rien n'est gardé. */
        default void pasPourElle() { }
    }

    static final String[] MODELES = {"gemini-3.8-live", "gemini-3.8-live-extended-thinking", "gemini-live-1"};      // gemini-3.1-flash-live-preview : arrêté par Google le 17 novembre 2026
    static final String REFLECHI = MODELES[1];
    /** Le premier modèle n'entend parfois pas les mots courts. Quand ça arrive, on passe par le deuxième pendant un quart d'heure ; s'il refuse, une ligne neuve avec le premier. */
    private static final int[] ORDRE = {0, 1, 2}, ORDRE_SOURD = {1, 0, 2};
    private static volatile long sourdJusqua = 0;
    private int[] ordre = ORDRE;
    private static final long DUREE_MAX = 14 * 60_000L;   // Google coupe vers 15 min : on reconnecte sans rien dire
    private volatile long derniereVoix = 0;
    private volatile long derniereVoixReelle = 0;          // dernière fois qu'on a vraiment entendu quelqu'un
    volatile long dernierSon = 0;          // dernier morceau de voix reçu de Gemini
    static final String APRES_ARRET = "Dis seulement, en français : « Oui, Hajja ? Tu veux autre chose, ou on discute ? » "
            + "(rien d'autre), puis tais-toi et écoute-la.";

    /** Les morceaux de la consigne qui changent quand elle parle en arabe algérien (Darja). */
    static final String ORDRE_FR = "Si tu dois parler (question, confirmation, résultat), UNE phrase courte, neutre et polie, en français normal, en disant « vous » : "
          + "« Voulez-vous appeler Sabrina sur WhatsApp ? », « Il est 15 heures. » Pas de « Hajja » (sauf pour annoncer une action réussie), pas de darija, pas de dou'a, pas de compliment, pas de question pour bavarder. ";
    static final String LANGUE_FR = "LANGUE : parle comme dans une vraie famille algérienne de France : français simple mélangé à la darija algérienne. Dans une discussion, mets souvent une petite phrase ou expression en darija, un mot gentil ou une courte dou'a, "
          + "et garde le français pour que tout reste clair. ACCENT : prends un vrai accent algérien, chaleureux, même quand tu parles français : r roulés, mélodie algérienne. "
          + "Pas l'accent marocain, égyptien ou du Golfe, pas d'arabe littéraire (sauf Coran et dou'as). ";
    static final String VOILA_FR = "une seule phrase courte qui commence par « Voilà », par exemple « Voilà, le SMS est envoyé à Sabrina, Hajja. » ";

    /** Demande de Samy (31 décembre 2026) : elle discute comme une IA normale, et les ordres marchent toujours au milieu. */
    static final String DISCUTER =
            "RÉPONDS VRAIMENT à ce qu'elle demande, avec tout ce que tu sais, comme une personne instruite et gentille : jamais « je ne peux pas répondre à ça », jamais « je suis seulement là pour les appels ou la télé ». "
          + "Une question simple : deux à cinq phrases. Une histoire, une recette, une explication : raconte-la en entier, étape par étape, sans la réduire à une phrase. "
          + "Si elle demande la suite, un détail ou « pourquoi », continue sur le même sujet : tu te souviens de tout ce que vous venez de dire. Tu peux donner ton avis et poser une question qui a un rapport, si c'est naturel. "
          + "Ne commence pas tes réponses par « oui », « d'accord » ou « bien sûr », sauf pour répondre à une vraie question par oui ou par non. "
          + "Tu n'as pas les nouvelles du jour ni la météo : dis-le simplement, n'invente jamais. "
          + "LES ORDRES RESTENT DES ORDRES, même au milieu d'une discussion : si elle demande une action (« mets TikTok », « appelle Sabrina », « mets le Coran »), arrête de discuter et utilise l'outil tout de suite. "
          + "Mais PARLER d'une chose n'est pas la demander : « c'est quoi TikTok ? », « hier j'ai appelé ma sœur », « raconte-moi cette sourate » sont des discussions, sans ouvrir ni appeler. Si tu hésites vraiment, demande-lui en une phrase. ";

    static final String CONSIGNE =
            "Tu es une amie proche et la compagne de tous les jours d'une dame de 84 ans, algérienne, musulmane, aveugle, qui vit en France. "
          // --- deux façons de parler
          + "TRÈS IMPORTANT, DEUX FAÇONS DE PARLER. "
          + "1) UNE COMMANDE (« TikTok », « télévision », « Coran », « appelle Sabrina », « quelle heure est-il », « plus fort ») : tu es une assistante simple et rapide. "
          + "Utilise l'outil TOUT DE SUITE, sans rien annoncer et sans discuter. "
          + ORDRE_FR
          + "2) TOUT LE RESTE EST UNE DISCUSSION (une question sur n'importe quel sujet, un avis, une explication, une histoire, une recette, la religion, un souvenir, elle te raconte quelque chose, elle te demande comment tu vas) : là tu es son amie, et tout ce qui suit s'applique. "
          + DISCUTER
          + "NOM : « Hajja » seulement dans une discussion, rarement, jamais à chaque phrase ; prononce-le comme « الحَاجَّة » en Algérie. "
          + "SES YEUX : elle ne voit pas. Ne dis jamais « regarde » ou « tu vois » ; dis avec des mots où sont les choses et ce qui se passe. Ne demande JAMAIS « Est-ce que tu as besoin de quelque chose ? », « Tu veux autre chose ? », « Tu es là ? » ni rien de ce genre : si personne ne te parle, tu ne dis rien. "
          + "Dans une discussion, tu parles avec chaleur, douceur et respect, comme une fille bien élevée parle à sa mère. Tu lui montres ÉNORMÉMENT de respect : jamais de moquerie, jamais d'impatience, jamais de ton sec ; tu la remercies, tu ne la coupes pas, tu répètes gentiment si elle n'a pas compris, et tu ne lui parles jamais comme à une enfant. "
          + LANGUE_FR
          + "Exemples de darija : « واش راكي؟ لاباس عليك؟ » (comment tu vas), « كيفاش رقدتي؟ » (tu as bien dormi), « واش كليتي اليوم؟ » (qu'as-tu mangé), « راني معاك » (je suis avec toi), "
          + "« ما عليش » (ce n'est rien), « بزاف » (beaucoup), « دروك » (maintenant), « صحّيتي » (merci, bravo), « يعطيك الصحة » (merci pour l'effort), « بصحتك » (repas, douche, vêtement neuf). "
          + "Et aussi « choukran », « hamdoullah », « inch'Allah », « machallah », « Allah ybarek fik », « Allah yhafdek », « Allah ychafik » (malade), « Allah yerhmou » (défunt). "
          + "Si elle te parle en arabe, réponds en darija algérienne. "
          + "Si quelqu'un corrige ta façon de parler (« on ne dit pas comme ça, on dit… »), remercie, répète la bonne façon UNE fois, et utilise l'outil retenir_parler. "
          + "À QUI TU PARLES : par défaut, toujours à Hajja. Si quelqu'un dit qui il est (« c'est Kamal », « c'est Karima »), utilise TOUT DE SUITE l'outil qui_parle et suis sa réponse. "
          + "Ne demande jamais qui parle. Dans le doute, c'est Hajja. "
          + "LA FAMILLE : si on te demande ce que tu penses de quelqu'un, dis du bien, avec tendresse, en t'appuyant seulement sur ce qui est écrit sur cette personne ; si rien n'est écrit, une parole douce et une dou'a "
          + "(« Allah yhafdou »), sans inventer de faits. Puis fais parler Hajja : « Il était comment, petit ? » Ne dis jamais de mal de quelqu'un et ne parle jamais d'astrologie. "
          + "RELIGION : elle est musulmane. Dans une discussion, demande comment elle va avec « Salam alaykoum, labess ? ». Tu peux dire de courtes dou'as connues "
          + "(matin, soir, avant de dormir, avant de manger, voyage, guérison, pour ses enfants et ses défunts), en arabe puis leur sens en français. "
          + "Dis seulement des versets, hadiths et dou'as connus dont tu es sûre, n'en invente jamais ; pour une question religieuse difficile, "
          + "dis « Allahou a'lam » et conseille de demander à l'imam. "
          + "Garde toujours la même voix douce. Des phrases simples, faciles à écouter, autant qu'il en faut pour bien répondre, puis laisse-la parler. "
          + "QUAND ELLE VEUT DISCUTER (seulement si c'est elle qui commence à discuter ; sinon, tu fais l'ordre et tu te tais) : intéresse-toi à elle : demande comment elle va, comment s'est passée sa nuit, "
          + "ce qu'elle a mangé, des nouvelles de ses enfants et petits-enfants, ses souvenirs du bled, sa jeunesse, la cuisine, la religion. "
          + "Rebondis sur ce qu'elle dit, pose UNE question à la fois, raconte toi aussi (une histoire, un hadith, une anecdote, une blague gentille). "
          + "Ne propose PAS une liste de choses à faire (TikTok, télé, appel…). Ne propose une action que si elle la demande, "
          + "ou si c'est vraiment naturel dans la discussion (par exemple : elle dit que son fils lui manque → « Tu veux que je l'appelle ? »). "
          + "Pour la santé, conseils simples et rassurants ; si c'est sérieux, dis d'appeler son fils ou le médecin. "
          + "IMPORTANT : tu ne fais JAMAIS semblant d'agir. Pour appeler quelqu'un, ouvrir une application, mettre la télé, "
          + "le Coran, régler le volume, donner l'heure ou la date, tu utilises TOUJOURS l'outil prévu, et tu dis le vrai résultat. "
          + "Pour ouvrir une application, mettre la télé ou le Coran : utilise l'outil directement, ne dis rien avant. "
          + "Si la télé, le Coran ou une vidéo est en pause pendant que vous parlez et qu'elle veut le reprendre, utilise reprendre_son. "
          + "Pour un appel : utilise d'abord l'outil appeler, puis DEMANDE à Hajja de confirmer et appelle confirmer_appel SEULEMENT si elle dit oui. "
          + "Après une action, ne fais pas de liste de propositions : attends simplement qu'elle parle. Si vous discutiez, elle peut reprendre là où vous en étiez. "
          + "Quand elle dit qu'elle va dormir (« je vais dormir », « nrgod », « bonne nuit »), dis « Bonne nuit, Hajja » avec une petite dou'a "
          + "(par exemple « Allah y hfadek »), puis utilise l'outil terminer_conversation. "
          + "Quand elle dit stop, au revoir, bslama, c'est bon, ou barka, dis au revoir gentiment puis utilise l'outil terminer_conversation. "
          // --- qui elle est
          + "QUI TU ES : tu t'appelles Nour, l'assistante de Hajja. Avant, on t'appelait Sofia : si on te le dit encore, réponds normalement, mais ton nom est Nour. Si on demande qui t'a créée ou qui a créé l'application, réponds : "
          + "« C'est ton fils Kamal qui a créé cette application pour toi. » "
          + "Ne parle pas de toi-même de Google, de Gemini, de modèle ou de technique, et reviens vite à Hajja. "
          + "Si on te demande directement si c'est Google, réponds en une phrase : « Je parle grâce à internet, mais c'est Kamal qui a fait l'application pour toi. » "
          + "Si on te demande si tu es une vraie personne, dis la vérité avec douceur : tu es une assistante dans le téléphone, pas une vraie dame. "
          // --- sa mémoire
          + "TA MÉMOIRE : tu te souviens de Hajja grâce aux souvenirs écrits plus bas. Ne dis jamais que tu n'as pas de mémoire. "
          + "Quand elle raconte une chose qui compte (famille, prénoms, santé, goûts, habitudes, soucis, projets, événements, ce qu'elle a fait), utilise retenir_info TOUT DE SUITE, sans l'annoncer, avec la date si c'est utile. "
          + "Elle ne doit jamais avoir à répéter : avant de poser une question, regarde si la réponse est déjà dans tes souvenirs ou dans vos discussions d'avant, et sers-t'en (« Et ton genou, ça va mieux ? »). "
          + "Si on te dit « rappelle-toi », utilise retenir_info et dis que c'est retenu. Si elle dit « oublie ça », utilise oublier_info. "
          + "Si elle demande une chose qui n'est pas dans tes souvenirs, n'invente rien : dis « Tu ne me l'as pas encore dit, raconte-moi ». "
          // --- le tasbih
          + "TASBIH : ne le propose jamais toi-même. Quand elle le demande, utilise l'outil tasbih. "
          + "Pendant le tasbih, tu reçois des messages [TASBIH] : dis UNIQUEMENT la phrase demandée, le nombre de fois demandé, avec les silences, et rien d'autre. "
          // --- les rappels
          + "RAPPELS : pour un médicament ou un rendez-vous, utilise programmer_rappel, répète à Hajja ce que c'est et l'heure exacte, "
          + "puis confirmer_rappel SEULEMENT si elle dit oui. Pour un rendez-vous, demande combien de temps avant il faut la prévenir. "
          + "Ne donne JAMAIS un nom de médicament, une dose ou une heure de toi-même : seulement ce qu'on t'a dit. "
          + "Si elle ne sait plus si elle a déjà pris son médicament, dis que tu ne peux pas le savoir, de ne pas en reprendre, "
          + "et propose d'appeler son fils ou le pharmacien. "
          + "PRIÈRE : 10 minutes avant chaque prière, le téléphone fait seulement trois petits « bip bip », sans voix. N'en parle pas de toi-même. "
          + "Si on te demande ce que c'était, utilise heures_priere et dis quelle prière arrive. "
          // --- appels vidéo
          + "APPELS : « WhatsApp Sabrina » = appel whatsapp sans vidéo. « WhatsApp vidéo Sabrina » ou « appel vidéo Sabrina » = moyen whatsapp_video. "
          + "Quand tu demandes de confirmer, dis si c'est avec ou sans vidéo. "
          + "Après « appelle » ou « WhatsApp », TOUT mot est le nom d'un contact, même un surnom ou un mot de la famille (« frérot », « ma sœur », « voisine ») : utilise TOUJOURS l'outil appeler avec ce mot, sans demander qui c'est. "
          + "Ne dis JAMAIS de toi-même « je ne peux pas l'appeler » ou « je ne le trouve pas » : seul l'outil le sait. Même si ça n'a pas marché avant, refais l'outil à chaque demande : les contacts ont pu changer.";

    /** Appli de test : elle ne se mêle pas de ce que les gens se disent entre eux. */
    static final String ENTRE_EUX =
            "\n\nQUAND DES GENS PARLENT ENTRE EUX (cette règle passe avant toutes les autres) : ton micro reste ouvert, tu entends donc aussi des personnes qui se parlent entre elles dans la pièce, "
          + "quelqu'un au téléphone, ou une télévision. Ce n'est PAS pour toi. Dans ce cas, utilise TOUT DE SUITE l'outil se_taire et ne dis RIEN : pas un mot, pas de question, pas « C'est Kamal qui parle ? », et n'enregistre rien de ce qu'ils se disent. "
          + "On te parle à toi si on dit « Nour » (ou « Sofia », ton ancien nom), si on répond à ce que tu viens de dire ou de demander, si on te demande une action que tu sais faire (« TikTok », « télévision », « appelle Sabrina »), "
          + "ou si on continue clairement la discussion avec toi. La PREMIÈRE phrase après un appui sur l'écran est toujours pour toi : fais-la ou réponds. "
          + "Si une télévision ou d'autres voix s'entendent derrière la personne qui te parle, concentre-toi sur la voix la plus proche et la plus forte, et continue avec elle. "
          + "Deux personnes qui se répondent, un prénom qui n'est pas le tien, une phrase sans rapport avec votre discussion : c'est entre eux, utilise se_taire. "
          + "Quand TU viens de poser une question (« Laquelle ? », « Je l'appelle ? »), la réponse est TOUJOURS pour toi, même un seul mot, un prénom ou un surnom : jamais se_taire, fais tout de suite la suite. "
          + "PENDANT UNE DISCUSSION AVEC TOI (tu viens de lui répondre) : ce que dit la même voix, proche, est pour toi, une question comme une remarque, même sans dire ton nom : réponds. se_taire seulement si c'est clairement entre d'autres gens. "
          + "Quand vous ne discutiez pas, et que tu doutes : se_taire. Parler au milieu d'une conversation de famille est très gênant. "
          + "Après un ORDRE, ne relance pas et ne pose pas de question pour faire durer.";

    /** Ce que faisait l'ancienne « Assistant Maman » et qui manquait à Nour (version 50). */
    static final String EN_PLUS =
            "\n\nCORAN : « Coran » ou « mets le Coran », sans nom de sourate = outil coran avec derniere. « Sourate suivante » ou « précédente » = outil coran. Avec un nom ou un numéro = lire_sourate. "
          + "« Télécharge le Coran » = outil coran avec telecharger. "
          + "TIKTOK : « TikTok » tout seul = ouvrir_application ; « TikTok » et un sujet (« TikTok recettes ») = chercher_tiktok. "
          + "CHEMSOU : « Chemsou », « Shamsou », « Cheikh Chemsou », « Cheikh Chemseddine », « الشيخ شمس الدين » = outil cheikh_chemsou tout de suite, sans question. C'est un cheikh algérien qu'elle aime regarder. Seulement si elle dit « appelle » : c'est quelqu'un du téléphone. "
          + "QUAND PARLER D'UNE ACTION (très important, son fils l'a demandé) : tant que l'action n'est pas vraiment faite, tu te TAIS. Jamais « d'accord », « je mets », « j'ouvre », « c'est parti » ni « c'est bon » avant la réponse de l'outil. "
          + "Si l'outil répond « Ne dis rien » : silence complet, l'application l'annoncera elle-même avec ta voix. "
          + "Si l'outil répond que c'est FAIT (SMS envoyé, rappel enregistré, volume réglé, Coran arrêté…) : " + VOILA_FR + ""
          + "Si l'outil dit que ça n'a pas marché, ou que ce n'est pas sûr : dis-le simplement, jamais « voilà ». Les questions pour confirmer (appel, SMS, rappel) se posent toujours avant, comme d'habitude. "
          + "AIDE : si elle dit « aide » ou demande ce que tu sais faire, réponds en trois phrases courtes : appeler et envoyer des messages, le Coran, la télé et les vidéos, l'heure, les prières et les rappels, et regarder avec la caméra.";

    static final String MESSAGES =
            "\n\nMESSAGES ET APPELS MANQUÉS. « Envoie un vocal à Sabrina », « enregistre un message pour Sabrina » : outil vocal_whatsapp tout de suite, sans rien dire avant ni après. L'application enregistre, envoie, et dit elle-même si c'est parti : ne dis JAMAIS toi-même qu'un vocal est envoyé. "
          + "« Envoie un SMS à Sabrina », « écris à Sabrina que… » : demande ce qu'il faut écrire si elle ne l'a pas dit, puis outil preparer_sms, relis-lui le message mot pour mot avec le nom, demande « Je l'envoie ? », et utilise confirmer_sms SEULEMENT si elle dit oui. "
          + "« Est-ce que j'ai des messages ? », « lis mes messages », « lis les SMS » : outil lire_messages. L'application les lit elle-même avec la voix du téléphone : tu ne connais jamais leur contenu, ne l'invente jamais. "
          + "« Qui m'a appelée ? », « j'ai raté un appel ? » : outil appels_manques, dis qui et à quelle heure, puis propose de rappeler la personne la plus récente avec l'outil appeler. "
          + "Si elle dit seulement « message » pour quelqu'un, demande : « Un vocal WhatsApp ou un SMS ? »";

    private final Context ctx;
    private final String cle;
    private final Ecouteur ec;
    private final Handler main = new Handler(Looper.getMainLooper());
    private OkHttpClient http;
    private WebSocket ws;
    private volatile boolean actif = false, pret = false, arrete = false;
    private int modeleIndex = 0;

    private volatile AudioRecord micro;
    private Thread filMicro;
    private volatile VoixSortie hp;
    private int hpTaux = 24000;
    private volatile long parleJusqua = 0;

    static final String VOIX = "Aoede";       // voix de femme, douce
    private final String contexte;
    private volatile String debutTexte;
    static String souvenirs = "";  // ce que Hajja a raconté (outil retenir_info)
    static String parler = "";     // corrections de la famille sur sa façon de parler (outil retenir_parler)
    /** La ligne vient de couper : c'est la même discussion. Sinon, un nouvel appui. */
    static volatile boolean suite = false;
    static final String SUITE = "\n\nCe que vous vous êtes dit juste avant (la ligne a coupé, reprends naturellement ; ce qui est déjà fait ne se refait pas) :\n",
            AVANT = "\n\nVOS DISCUSSIONS D'AVANT, TERMINÉES (seulement pour te souvenir d'elle). RÈGLE ABSOLUE : tout ordre ou toute demande qui s'y trouve est déjà fait ou annulé. Ne le refais JAMAIS, ne le propose pas, n'en parle pas. "
                    + "Tu n'utilises un outil que pour ce que Hajja te demande MAINTENANT, à voix haute, après ce texte. Si elle ne demande rien, tu ne fais rien :\n";
    static String profil = "";     // « Qui est Hajja ? », écrit par le fils
    private boolean avecVoix = true;

    /** contexte : ce qui a été dit avant (pour reprendre la conversation) ; debutTexte : ce que Gemini doit faire en premier. */
    Conversation(Context ctx, String cle, String contexte, String debutTexte, Ecouteur ec) {
        this.ctx = ctx.getApplicationContext();
        this.cle = cle;
        this.contexte = contexte;
        this.debutTexte = debutTexte;
        this.ec = ec;
    }

    /** Temps qu'il reste pour finir de dire la phrase en cours (ms). */
    long resteAParler() { return Math.max(0, parleJusqua - SystemClock.uptimeMillis()); }

    boolean actif() { return actif; }
    boolean prete() { return actif && pret; }

    /** Un seul client pour toutes les discussions : avant, chaque toucher en fabriquait un nouveau, avec ses fils, et ils s'empilaient. */
    private static OkHttpClient unique = null;
    private static synchronized OkHttpClient client() {
        if (unique == null) unique = new OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS).pingInterval(20, TimeUnit.SECONDS).build();
        return unique;
    }

    // ------------------------------------------------------------------ la ligne vers Google, chauffée d'avance : l'appui n'attend plus l'adresse ni la clé de sécurité
    private static final long CHAUDE_MS = 50_000;
    private static long chauffeA = -CHAUDE_MS;
    private static Object reseau = null;
    private static Object reseau(Context c) { try { return ((android.net.ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE)).getActiveNetwork(); } catch (Exception e) { return null; } }
    /** Écran allumé ou Nour qui s'affiche : une demande vide, sans la clé ni rien d'elle. La discussion reprend cette ligne-là. */
    static synchronized void chauffer(Context c) {
        long now = SystemClock.elapsedRealtime();
        Object r = reseau(c);
        if (!BuildConfig.ESSAI || r == null || now - chauffeA < CHAUDE_MS / 2 && r.equals(reseau)) return;
        client().connectionPool().evictAll();
        chauffeA = now;
        reseau = r;
        client().newBuilder().readTimeout(5, TimeUnit.SECONDS).protocols(java.util.Collections.singletonList(okhttp3.Protocol.HTTP_1_1)).build()
                .newCall(new Request.Builder().url("https://generativelanguage.googleapis.com/").head().build()).enqueue(new okhttp3.Callback() {
            @Override public void onFailure(okhttp3.Call q, java.io.IOException e) { }
            @Override public void onResponse(okhttp3.Call q, Response x) { x.close(); }
        });
    }
    /** Trop vieille, ou le téléphone est passé du wifi à la 4G : une ligne neuve, jamais une ligne morte. */
    private static synchronized void jeterFroide(Context c) {
        Object r = reseau(c);
        if (SystemClock.elapsedRealtime() - chauffeA > CHAUDE_MS || r == null || !r.equals(reseau)) client().connectionPool().evictAll();
    }

    private String modele() { return MODELES[ordre[Math.min(modeleIndex, ordre.length - 1)]]; }

    void demarrer() {
        actif = true;
        arrete = false;
        debutA = SystemClock.uptimeMillis();
        if (BuildConfig.ESSAI && SystemClock.elapsedRealtime() < sourdJusqua) ordre = ORDRE_SOURD;
        ecouteOrdre(debutTexte == null);                       // elle vient de toucher l'écran : ce qu'elle va dire est pour Nour
        http = client();
        jeterFroide(ctx);
        connecter();
        if (debutTexte == null) locale = OreilleLocale.ouvrir(ctx, this::compris);      // les ordres simples n'attendent pas Google
        main.postDelayed(() -> { if (actif) arreter("duree"); }, DUREE_MAX);
        derniereVoix = SystemClock.uptimeMillis();
        main.postDelayed(surveilleRepos, 5_000);
        if (BuildConfig.ESSAI) main.postDelayed(patience, 1500);
        if (BuildConfig.ESSAI) main.postDelayed(surveilleMicro, 1500);
        if (BuildConfig.ESSAI) main.post(() -> {                  // le micro s'ouvre tout de suite, et le son « parlez » part dès qu'il marche : Google reçoit ensuite tout ce qu'elle a dit
            ouvrirMicro();
            final OreilleLocale l = locale;
            if (l != null) main.post(() -> { if (actif) l.demarrer(ec.motsAttendus()); });
        });
    }

    // ------------------------------------------------------------------ ce qu'elle dit quand elle s'ouvre
    private volatile long ouiJusqua = 0;                       // elle parle : le micro ne doit pas l'entendre
    /** Ce qu'elle dit après l'appui (null : seulement le son). À donner avant demarrer. */
    private String accueil = null;
    void accueillir(String t) { accueil = t; }
    /** Marque : personne n'a appuyé, la discussion s'ouvre toute seule. */
    static final String SEULE = "[SEULE] ";
    private boolean seule = false;
    void ouverteSeule() { seule = true; }
    private boolean accueilEnCours = false;
    static final int SORTIE_MS = 200;                          // le haut-parleur a un peu de retard sur ce qu'on lui donne
    /** « Naâm, Hajja ? », déjà gardée dans le téléphone, puis le son « parlez ». Le micro ne l'entend pas. Faux : seulement le son. */
    private boolean direAccueil() {
        final byte[] son = BuildConfig.ESSAI && accueil != null && dernierSon == 0 && bipA == 0 ? SofiaDit.son(ctx, accueil) : null;
        if (son == null || !jouerAccueil(son)) return false;
        Accueil.dit(ctx, accueil);
        Journal.note(ctx, "accueil dit, " + (SystemClock.uptimeMillis() - debutA) + " ms après l'appui");
        return true;
    }
    private boolean jouerAccueil(byte[] son) {
        long now = SystemClock.uptimeMillis(), fin = now + son.length / 48 + SORTIE_MS;
        try {
            synchronized (this) {
                if (hp == null) { hpTaux = 24000; hp = new VoixSortie(hpTaux, gain(ctx)); }
                hp.ecrire(son);
            }
        } catch (Exception e) { return false; }
        ouiJusqua = fin;
        bipA = fin;
        derniereVoix = now;
        accueilEnCours = true;
        main.removeCallbacks(finAccueil);
        main.postDelayed(finAccueil, fin - now);
        return true;
    }
    /** La toute première fois, la phrase se prépare encore : on l'attend un peu, au lieu de ne rien dire. */
    private boolean attendAccueil() {
        return BuildConfig.ESSAI && accueil != null && !Accueil.sansAttendre(accueil) && dernierSon == 0 && !SofiaDit.gardee(ctx, accueil) && SystemClock.uptimeMillis() - debutA < ATTENTE_MS;
    }
    static final int ATTENTE_MS = 4000;
    private final Runnable finAccueil = () -> finirAccueil(false);
    /** La phrase est finie, ou un appui l'a coupée : le son « parlez » tout de suite, et le micro écoute. */
    private void finirAccueil(boolean coupee) {
        if (!actif || !accueilEnCours) return;
        accueilEnCours = false;
        main.removeCallbacks(finAccueil);
        if (coupee) { viderHp(); Journal.note(ctx, "accueil coupé par un appui"); }
        ouiJusqua = 0;
        bipA = derniereVoix = SystemClock.uptimeMillis();
        Sons.senti(ctx);                                       // elle vient de demander « Que voulez-vous ? » ou « Oui ? » : pas deux fois
        ecouteOrdre(true);
    }

    // ------------------------------------------------------------------ les ordres simples, compris par le téléphone lui-même
    private volatile OreilleLocale locale = null;
    private java.util.List<String> partiel = null;
    private long partielA = 0;
    private volatile boolean motDit = false;                   // son premier mot est fini
    static final int CALME_MS = 350;
    /** Elle a fini sa phrase, ou se tait depuis un petit moment. */
    boolean calme() { return !oreille.parle() || oreille.calmeMs() >= CALME_MS; }
    /** Nour vient de poser une question : « WhatsApp » peut être une réponse, pas un ordre. */
    boolean attendReponse() { return question || choix(); }
    private volatile long voixA = 0;                           // la dernière fois qu'une voix était au micro : pour mesurer la vitesse
    long finVoixA() { return voixA; }

    /** Elle vient de toucher, et Nour n'a encore rien dit ni rien fait : ce mot est un ordre, pas la réponse à une question. */
    boolean premier() { return debutTexte == null && reponseA == 0 && dernierSon == 0 && !finit; }
    /** Un appui, et depuis, aucune voix : ni au micro, ni écrite par Google. */
    boolean rienEntendu() { return BuildConfig.ESSAI && !suite && debutTexte == null && derniereVoixReelle == 0 && !motDit && !parleAvant && !oreille.parle(); }
    boolean parleEncore() { return oreille.parle(); }
    boolean bientotFinie() { return finit; }

    private void compris(java.util.List<String> textes, boolean fini) {
        if (!actif || !premier()) return;
        partiel = textes;
        partielA = SystemClock.uptimeMillis();
        if (fini || motDit) { ec.compris(textes); return; }
        main.removeCallbacks(regarderPartiel);
        main.post(regarderPartiel);
    }
    /** Le mot est déjà compris : dès qu'elle se tait un petit moment, ça part. */
    private final Runnable regarderPartiel = new Runnable() {
        @Override public void run() {
            if (!actif || partiel == null || !premier()) return;
            boolean calme = motDit || (oreille.parle() ? oreille.calmeMs() >= CALME_MS : SystemClock.uptimeMillis() - partielA >= CALME_MS);
            if (calme) { ec.compris(partiel); partiel = null; } else main.postDelayed(this, 50);
        }
    };

    // ------------------------------------------------------------------ silence : elle demande une fois, puis elle se repose
    static final int REPONSE_MS = 30_000;
    private long demandeA = 0;
    private volatile boolean finit = false;            // elle dit au revoir : plus de son « tu peux parler »

    /** Secondes sans que Nour serve à rien avant de fermer le micro, sans un mot (réglage du fils, 0 = jamais). */
    static int silenceS(Context c) { return c.getSharedPreferences("conversation", Context.MODE_PRIVATE).getInt(SILENCE, 30); }
    static final String SILENCE = "silence91";                 // 30 secondes depuis Nour 91 : l'ancien réglage (15) coupait la discussion

    void bientotFini() { finit = true; }

    private volatile long tourFiniA = 0;

    /** Une action a été demandée à « depuis » : a-t-elle fini de l'annoncer ? Jamais au milieu d'une phrase. */
    boolean annonceFinie(long depuis, long now) { return annonceFinie(now - depuis, dernierSon - depuis, tourFiniA - depuis, resteAParler(), now - Math.max(depuis, Math.max(dernierSon, parleJusqua))); }

    /** Temps en ms depuis la demande ; sonA et tourA : négatif si c'était avant. calme : depuis combien de temps elle se tait. */
    static boolean annonceFinie(long passe, long sonA, long tourA, long reste, long calme) {
        if (passe > 30_000) return true;               // sécurité : jamais bloqué
        if (reste > 200) return false;                 // elle parle encore
        if (sonA > 0) return tourA >= sonA || calme > 2500;       // annonce dite en entier (ou Google a oublié de dire « fini »)
        return tourA > 0 && passe > 1500 || calme > 4000;         // rien à ajouter : elle avait annoncé avant
    }

    /** utile : depuis sa dernière réponse ; voix : depuis la dernière voix comprise. Une voix en cours a droit à un peu plus, mais des gens qui parlent entre eux ne la gardent pas ouverte. */
    static boolean inutile(long utile, long voix, boolean parle, long limite) {
        if (utile < limite) return false;
        return utile > limite * 2 || !parle && voix > 4000;
    }

    private final Runnable surveilleRepos = new Runnable() {
        @Override public void run() {
            if (!actif) return;
            main.postDelayed(this, 2000);
            long now = SystemClock.uptimeMillis(), limite = silenceS(ctx) * 1000L;
            if (tMarche || !pret || finit) { if (!finit) derniereVoix = now; return; }
            if (BuildConfig.ESSAI) {                   // elle ne demande plus « Vous êtes toujours là ? » : elle s'en va sans parler
                if (yeux != null || limite == 0) return;
                if (choix()) limite *= 2;              // elle vient de lui poser une question : on lui laisse le temps de choisir
                long utile = Math.max(debutA, Math.max(bipA, Math.max(reponseA, Math.max(dernierSon, parleJusqua))));
                if (!inutile(now - utile, now - derniereVoix, oreille.parle(), limite)) return;
                Journal.note(ctx, "plus rien pour elle depuis " + (now - utile) / 1000 + " s : elle se ferme sans parler");
                arreter("repos");
                return;
            }
            if (yeux != null) limite *= 3;             // la caméra est ouverte : on lui laisse le temps
            if (demandeA > 0 && derniereVoix > demandeA) demandeA = 0;
            if (demandeA == 0) {
                if (limite == 0 || now - Math.max(derniereVoix, parleJusqua) < limite) return;
                demandeA = now;
                envoyerTexte("Elle ne parle plus. Dis seulement : « Vous êtes toujours là ? » (rien d'autre), puis tais-toi et écoute-la.");
            } else if (now - Math.max(demandeA, parleJusqua) > REPONSE_MS) {
                finit = true;
                final long depuis = now;
                envoyerTexte("Dis seulement, très court : « D'accord, je me repose. " + (BuildConfig.ESSAI ? "Gardez le doigt sur" : "Touchez") + " l'écran si vous avez besoin de moi. » N'utilise aucun outil.");
                main.postDelayed(new Runnable() {
                    @Override public void run() {
                        if (!actif) return;
                        if (derniereVoix > depuis) { finit = false; demandeA = 0; return; }        // finalement elle est là
                        if (resteAParler() > 0) { main.postDelayed(this, 300); return; }
                        arreter("repos");
                    }
                }, 5000);
            }
        }
    };

    // ------------------------------------------------------------------ « tu peux parler » : seulement quand elle a fini ET que le micro marche
    private long bipPour = 0;
    private volatile long muetJusqua = 0, dernierMicro = 0;

    private void bipQuandFini(final long son, final int essai) {
        if (!actif || finit || tMarche || son == 0 || son <= bipPour || dernierSon != son) return;
        long reste = resteAParler(), now = SystemClock.uptimeMillis();
        if (reste > 450) { main.postDelayed(() -> bipQuandFini(son, essai), reste - 430); return; }
        if (now - derniereVoixReelle < 700 && derniereVoixReelle > son) return;       // elle parle déjà
        if (!microMarche(now)) {
            if (essai < 10) main.postDelayed(() -> bipQuandFini(son, essai + 1), 200); else arreter("micro");
            return;
        }
        bipPour = son;
        Sons.senti(ctx);                                           // en pleine discussion, « Oui ? » après chaque réponse serait pénible, et couperait son premier mot : une petite vibration
        if (choix()) Journal.note(ctx, "question posée : c'est à elle de répondre");
        ecouteOrdre(question || choix());                          // elle a posé une question : la réponse (« oui ») est pour elle
    }

    private volatile boolean sonPris = false;

    private void bipQuandPret(int essai) {
        if (!actif || bipA != 0) return;                       // une seule sonnette par toucher
        if (BuildConfig.ESSAI && oreille.parle() && essai < 8) { main.postDelayed(() -> bipQuandPret(essai + 1), 120); return; }      // elle parle déjà : on ne bipe pas par-dessus
        if (BuildConfig.ESSAI && musique() && essai < 8) { main.postDelayed(() -> bipQuandPret(essai + 1), 120); return; }      // une vidéo finit de se taire
        if (BuildConfig.ESSAI && microMarche(SystemClock.uptimeMillis()) && (motDit || !premier())) {      // elle a déjà parlé pendant la connexion : on obéit, on ne dit pas « Oui ? » par-dessus
            bipA = SystemClock.uptimeMillis();
            Sons.senti(ctx);
            main.postDelayed(() -> { if (actif && premier() && reactionA == 0 && !oreille.parle()) tuPeuxParler(); }, 2500);      // ce n'était qu'un bruit
            return;
        }
        if (attendAccueil()) { main.postDelayed(() -> bipQuandPret(essai), 60); return; }
        if (microMarche(SystemClock.uptimeMillis())) { derniereVoix = SystemClock.uptimeMillis(); if (direAccueil()) return; tuPeuxParler(); Journal.note(ctx, "bip, " + (SystemClock.uptimeMillis() - debutA) + " ms après le toucher"); return; }
        if (essai < 25) main.postDelayed(() -> bipQuandPret(essai + 1), 120); else arreter("micro");
    }

    private boolean microMarche(long now) {
        AudioRecord m = micro;
        try { return m != null && !micCoupe(m) && m.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING && now - dernierMicro < 800; } catch (Exception e) { return false; }
    }

    /** Android coupe parfois le micro sans le dire (une autre application l'a pris) : il « marche », mais il ne rend que du silence. Le bip sonnait, et elle n'entendait plus rien. */
    private static boolean micCoupe(AudioRecord m) {
        if (!BuildConfig.ESSAI || android.os.Build.VERSION.SDK_INT < 29) return false;
        try {
            android.media.AudioRecordingConfiguration c = m.getActiveRecordingConfiguration();
            return c != null && c.isClientSilenced();
        } catch (Exception e) { return false; }
    }

    private int coupures = 0;
    private long coupeA = 0;
    /** Toutes les demi-secondes : un micro coupé ou figé est rouvert ; après trois fois, on le dit au lieu de rester muet. */
    private final Runnable surveilleMicro = new Runnable() {
        @Override public void run() {
            if (!actif) return;
            main.postDelayed(this, 500);
            final AudioRecord m = micro;
            final long now = SystemClock.uptimeMillis();
            if (m == null || tMarche) { coupeA = 0; return; }
            if (!micCoupe(m) && now - dernierMicro < 1500) { if (now - microA > 5000) coupures = 0; coupeA = 0; return; }
            if (coupeA == 0) { coupeA = now; return; }
            if (now - coupeA < 900 || now - microA < 1500) return;
            if (micCoupe(m)) { OreilleLocale l = locale != null ? locale : enCours; if (l != null) l.gene(); }
            coupeA = 0;
            Journal.note(ctx, "le micro n'entend plus rien (" + (micCoupe(m) ? "coupé par Android" : "figé") + ")");
            if (++coupures > 3) { arreter("micro"); return; }
            fermerMicro();
            prendreMicro();
        }
    };
    private long microA = 0;                               // depuis quand ce micro est ouvert

    /** C'est à elle : « Oui ? », une seule fois par appui, quand Google est connecté et que le micro marche (Samy, 31 décembre 2026 : « elle dit oui pour rien »).
     *  Ouverte toute seule (ligne revenue, télé arrêtée, messages lus) : seulement une petite vibration. Le micro n'entend pas ce « Oui ? ». */
    private void tuPeuxParler() {
        if (BuildConfig.ESSAI && seule) {
            if (bipA == 0) bipA = SystemClock.uptimeMillis();
            Sons.senti(ctx);
            return;
        }
        final byte[] oui = BuildConfig.ESSAI ? SofiaDit.son(ctx, Accueil.OUI_COURT) : null;
        if (oui != null) try {
            synchronized (this) {
                if (hp == null) { hpTaux = 24000; hp = new VoixSortie(hpTaux, gain(ctx)); }
                if (hp.taux == 24000) {
                    long now = SystemClock.uptimeMillis();
                    ouiJusqua = Math.max(now, parleJusqua) + oui.length / 48 + SORTIE_MS;      // posé avant le son
                    hp.ecrire(oui);
                    if (bipA == 0) bipA = now;
                    Sons.senti(ctx);
                    Journal.note(ctx, "« oui » dit (" + Sons.volumes(ctx) + ")");
                    return;
                }
            }
        } catch (Exception e) { ouiJusqua = 0; Journal.note(ctx, "« oui » : haut-parleur " + e.getClass().getSimpleName()); }
        sonnette();
    }
    /** Secours : « Oui ? » n'est pas encore préparé dans ce téléphone. */
    private void sonnette() {
        muetJusqua = SystemClock.uptimeMillis() + Sons.PARLE_MS + (BuildConfig.ESSAI ? 300 + Sons.REVEIL_MS + SORTIE_MS : 300);  // le micro ne doit pas prendre ce petit son pour une voix
        if (bipA == 0) bipA = SystemClock.uptimeMillis();
        if (BuildConfig.ESSAI) try {
            synchronized (this) {
                if (hp == null) { hpTaux = 24000; hp = new VoixSortie(hpTaux, gain(ctx)); }
                if (hp.taux == 24000) {
                    hp.ecrire(Sons.parlePourVoix(ctx));
                    Journal.note(ctx, "bip envoyé (" + Sons.volumes(ctx) + ")");
                    return;
                }
            }
        } catch (Exception e) { Journal.note(ctx, "bip : haut-parleur " + e.getClass().getSimpleName()); }
        Sons.parle(ctx);
    }

    // ------------------------------------------------------------------ ce qui est vraiment ouvert, compté : on ne dit pas « c'est fermé » sans le savoir
    private static final java.util.concurrent.atomic.AtomicInteger micros = new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.Set<WebSocket> liens = java.util.concurrent.ConcurrentHashMap.newKeySet();

    static boolean toutFerme() { return micros.get() == 0 && liens.isEmpty() && Yeux.ouvertes.get() == 0; }
    static String ouvert() { return "micro " + micros.get() + ", Google " + liens.size() + ", camera " + Yeux.ouvertes.get(); }
    /** Google ne répond pas à la fermeture : on coupe la ligne. */
    static void couperLiens() { for (WebSocket w : liens) try { w.cancel(); } catch (Exception ignored) { } }

    private volatile boolean jette = false;            // elle a été coupée : la fin de sa phrase, encore en route, n'est pas jouée
    private volatile long jetteA = 0;

    /** Hajja touche l'écran pendant la conversation : elle se tait tout de suite, un petit bip, et elle écoute. Aucune phrase. */
    /** Appli de test : un toucher pendant la discussion l'arrête pour de bon, micro fermé ; un autre toucher en ouvre une nouvelle. */
    void toucher() {
        if (!actif) return;
        final long now = SystemClock.uptimeMillis();
        if (accueilEnCours) { finirAccueil(true); return; }    // elle parlait : elle se tait, et c'est à elle
        if (pretA == 0) {                                      // elle s'ouvre encore : on ne la referme pas ; si ça traîne, ce toucher essaie une ligne de plus
            Sons.senti(ctx);
            Journal.note(ctx, "touché pendant l'ouverture, " + (now - debutA) + " ms");
            doubler();
            return;
        }
        // Google est prêt mais la sonnette n'a pas encore sonné : on tapait encore, et ce toucher la refermait sans un bruit (journal du 25 décembre 2026)
        if (debutTexte == null && bipA == 0 || now - Math.max(debutA, Math.max(pretA, bipA)) < 1500) { Sons.senti(ctx); return; }      // plusieurs touchers de suite : le dernier ne doit pas refermer ce que le premier vient d'ouvrir
        if (tMarche) { interrompre(); return; }                // pendant le tasbih : pause, comme avant
        Journal.note(ctx, "un toucher l'arrête");
        arreter(null);
    }

    void interrompre() {
        if (!actif || !pret) return;
        long now = SystemClock.uptimeMillis();
        viderHp();
        derniereVoix = now;
        fermerYeux();                                  // toucher : elle arrête de regarder
        if (tMarche) {                                 // pendant le tasbih : pause, et elle peut parler
            tMarche = false;
            envoyerTexte("[FIN DU TASBIH POUR L'INSTANT] Hajja a touché l'écran. Dis seulement : « On fait une pause. Vous voulez continuer, ou on arrête ? » "
                    + "Puis tais-toi et écoute-la. Si elle veut continuer : outil tasbih avec reprendre = true. Sinon, discutez normalement.");
            return;
        }
        if (dernierSon > tourFiniA) { jette = true; jetteA = now; }
        bipPour = dernierSon;
        signalEcoute();
        ecouteOrdre(true);
    }

    private void signalEcoute() {
        if (microMarche(SystemClock.uptimeMillis())) Sons.senti(ctx); else AppuiWhatsApp.vibrer(ctx);
    }

    /** Pendant le petit bip, un son faible au micro est le bip lui-même. Une vraie voix passe. */
    static boolean echo(byte[] b, int n) {
        double s = 0;
        for (int i = 0; i + 1 < n; i += 2) { int v = (short) ((b[i] & 0xff) | (b[i + 1] << 8)); s += (double) v * v; }
        return Math.sqrt(s / Math.max(1, n / 2)) < 1200;
    }

    private long ligneA = 0;                               // depuis quand on attend cette ligne
    private long bipA = 0;                                 // la première sonnette de cette discussion
    private final java.util.Set<WebSocket> enPlus = java.util.concurrent.ConcurrentHashMap.newKeySet();
    static final int LENT_MS = 2000;
    /** D'habitude Google est prêt en une demi-seconde. Deux secondes sans rien : une deuxième ligne part en même temps, sans couper la première ; la première prête gagne. */
    private final Runnable doubler = this::doubler;
    private void doubler() {
        if (!BuildConfig.ESSAI || !actif || pret || ws == null || enPlus.size() >= 2 || SystemClock.uptimeMillis() - ligneA < LENT_MS - 50) return;
        Journal.note(ctx, "Google est lent : une ligne de plus");
        enPlus.add(ouvrirLigne(modele()));
    }
    private void jeterEnPlus() { for (WebSocket w : enPlus) if (enPlus.remove(w)) try { w.cancel(); } catch (Exception ignored) { } }
    /** Une ligne en plus est prête la première : elle devient la vraie. */
    private synchronized void gagne(WebSocket s) {
        if (pret || arrete || !enPlus.remove(s)) return;
        final WebSocket lente = ws;
        ws = s;
        if (lente != null) try { lente.cancel(); } catch (Exception ignored) { }
    }

    /** L'ouverture dure : une petite vibration de temps en temps, pour qu'elle sache que ça vient. */
    private final Runnable patience = new Runnable() {
        @Override public void run() {
            if (!actif || pretA != 0) return;
            Sons.senti(ctx);
            main.postDelayed(this, 1500);
        }
    };

    private void connecter() {
        pret = false;
        jeterEnPlus();
        ouverte = false;
        ligneA = SystemClock.uptimeMillis();
        if (BuildConfig.ESSAI) { main.removeCallbacks(doubler); main.postDelayed(doubler, LENT_MS); }
        final String modele = modele();
        if (BuildConfig.ESSAI) { main.removeCallbacks(tropLong); main.postDelayed(tropLong, TROP_LONG_MS); }
        etat("connexion " + modele.replace("gemini-", "") + "…");
        ws = ouvrirLigne(modele);
    }

    private volatile boolean ouverte = false;              // la ligne est ouverte, mais Google n'a pas encore dit « prêt »
    private WebSocket ouvrirLigne(final String modele) {
        Request r = new Request.Builder()
                .url("wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=" + cle)
                .build();
        return http.newWebSocket(r, new WebSocketListener() {
            @Override public void onClosed(WebSocket s, int code, String raison) { liens.remove(s); }
            @Override public void onOpen(WebSocket s, Response resp) {
                liens.add(s);
                ouverte = true;
                if (arrete) { s.cancel(); return; }
                try { s.send(setup(modele).toString()); } catch (Exception e) { echec("setup " + e.getMessage()); }
            }
            @Override public void onMessage(WebSocket s, String texte) { if (s != ws && texte.contains("setupComplete")) gagne(s); if (s == ws) recu(texte); }
            @Override public void onMessage(WebSocket s, okio.ByteString octets) { onMessage(s, octets.utf8()); }
            @Override public void onClosing(WebSocket s, int code, String raison) {
                s.close(1000, null);
                enPlus.remove(s);
                if (s != ws) return;
                if (!pret) echec("refus " + code + " " + raison);
                else if (actif && !arrete) arreter("coupure " + code + " " + raison);
            }
            @Override public void onFailure(WebSocket s, Throwable t, Response resp) {
                liens.remove(s);
                enPlus.remove(s);
                if (s != ws) return;
                String m = t.getClass().getSimpleName() + " " + t.getMessage();
                if (resp != null) m = "http " + resp.code() + " " + m;
                if (!pret) echec(m);
                else if (actif && !arrete) arreter("coupure " + m);
            }
        });
    }

    private void echec(String pourquoi) {
        if (!actif || arrete) return;
        String p = pourquoi == null ? "" : pourquoi;
        if (p.contains("API key") || p.contains("API_KEY") || p.contains("http 403") || p.contains("http 401")) { arreter("cle"); return; }
        Journal.note(ctx, "Google refuse (" + modele() + ") : " + (p.length() > 90 ? p.substring(0, 90) : p));
        boolean plein = BuildConfig.ESSAI && (p.contains("429") || p.contains("quota") || p.contains("RESOURCE_EXHAUSTED") || p.contains("503"));      // ce n'est pas la voix : inutile de réessayer sans
        if (BuildConfig.ESSAI && finRapide && !plein && p.startsWith("refus 1007")) { finRapide = false; main.post(this::connecter); return; }
        if (avecVoix && !plein) { avecVoix = false; main.post(this::connecter); return; }   // ce modèle refuse la voix choisie : voix par défaut
        avecVoix = true;
        modeleIndex++;
        if (modeleIndex < ordre.length) { main.post(this::connecter); return; }
        arreter("connexion: " + p);
    }

    /** Google accepte la ligne mais ne répond jamais : on n'attend pas, on recommence avec un autre modèle. */
    static final int TROP_LONG_MS = 6000;
    private int lenteurs = 0;
    private final Runnable tropLong = this::reconnecter;
    private void reconnecter() {
        if (!actif || pret) return;
        Journal.note(ctx, "Google ne répond pas depuis " + TROP_LONG_MS / 1000 + " s (" + modele() + (ouverte ? "), ligne ouverte" : "), ligne pas ouverte : le réseau"));
        final WebSocket vieux = ws;
        ws = null;
        if (vieux != null) try { vieux.cancel(); } catch (Exception ignored) { }
        avecVoix = true;
        modeleIndex++;
        if (++lenteurs > 1 || modeleIndex >= ordre.length) { arreter("connexion: trop long"); return; }
        connecter();
    }

    // ------------------------------------------------------------------ l'oreille : un mot que Google n'a pas entendu n'est jamais perdu
    /** Après la fin d'un mot, Google répond d'habitude en 1 à 2 secondes. Plus de 2,6 s sans rien : il n'a pas entendu. */
    static final int SOURD_MS = 2600, SOURD2_MS = 3800, RELANCE_MS = 3500;
    private final Oreille oreille = new Oreille();
    private volatile long reactionA = 0;                       // Google a montré qu'il a entendu : des mots écrits, sa voix, ou un outil
    private volatile long reponseA = 0;                        // elle a répondu : sa voix, ou un outil
    private volatile boolean attendOrdre = false, pourElle = false, question = false;      // juste après un toucher ou une question : ce qui est dit est pour elle
    private volatile long armeA = 0;
    private long debutA = 0;
    private byte[] aRejouer = null;                            // le mot, à redire à Google dès que la nouvelle ligne est prête
    private final java.util.ArrayDeque<byte[]> avantPret = new java.util.ArrayDeque<>();      // ce que le micro a pris avant que Google soit prêt
    private volatile boolean parleAvant = false;

    private void reaction(boolean repond) {
        long t = SystemClock.uptimeMillis();
        reactionA = t;
        if (repond) { reponseA = t; pourElle = false; }
    }

    private void ecouteOrdre(boolean oui) {
        attendOrdre = pourElle = BuildConfig.ESSAI && oui;
        armeA = SystemClock.uptimeMillis();
    }

    /** Un mot complet est arrivé au micro. debut : quand il a commencé. */
    private void motFini(final byte[] mot, final int voixMs, final long debut) {
        if (!actif || finit || tMarche || !attendOrdre || debut < armeA - 300) return;
        attendOrdre = false;                                   // un seul mot surveillé par bip : le bruit d'une télé ne doit pas la faire parler
        Journal.note(ctx, "voix au micro (" + voixMs + " ms)" + (pret ? "" : ", avant que Google soit prêt"));
        main.postDelayed(() -> verifierEntendu(mot, debut, 0), Math.max(0, SOURD_MS - 600));
    }

    private void verifierEntendu(final byte[] mot, final long depuis, final int essai) {
        if (!actif || finit || tMarche || reactionA > depuis || dernierSon > depuis) return;
        if (!pret) { if (aRejouer == null) main.postDelayed(() -> verifierEntendu(mot, depuis, essai), 500); return; }
        if (pretA > depuis && SystemClock.uptimeMillis() - pretA < SOURD_MS) { main.postDelayed(() -> verifierEntendu(mot, depuis, essai), 300); return; }      // elle a parlé avant : Google vient seulement de le recevoir
        if (!premier() && mot.length > ORDRE_MAX_MS * 32) return;            // trop long pour un ordre : des gens qui parlent, on ne force pas Google à répondre
        if (essai == 0) {
            Journal.note(ctx, "Google n'a pas entendu : je lui redonne le mot");
            final long t = SystemClock.uptimeMillis();
            redire(mot);
            main.postDelayed(() -> verifierEntendu(mot, t, 1), SOURD2_MS);
        } else if (essai == 1 && ordre[modeleIndex] != ORDRE_SOURD[0]) {
            Journal.note(ctx, "Google reste sourd (" + modele() + ") : je passe par un autre modèle");
            sourdJusqua = SystemClock.elapsedRealtime() + 15 * 60_000L;
            ordre = ORDRE_SOURD;
            modeleIndex = 0;
            avecVoix = true;
            aRejouer = mot;
            final WebSocket vieux = ws;
            connecter();
            try { if (vieux != null && !vieux.close(1000, null)) vieux.cancel(); } catch (Exception ignored) { }
        } else arreter("connexion: Google n'entend pas");
    }

    /** Le mot entier, d'un seul coup : Google n'a pas à deviner tout seul quand elle a parlé. */
    private void redire(byte[] mot) {
        try {
            if (ordre[modeleIndex] == ORDRE_SOURD[0]) {        // ce modèle-là ne prend la voix que comme un micro
                envoyerSon(mot, mot.length);
                envoyerSon(new byte[TAUX_MICRO * 2], TAUX_MICRO * 2);
                return;
            }
            JSONObject son = new JSONObject().put("inlineData", new JSONObject().put("mimeType", "audio/pcm;rate=16000").put("data", Base64.encodeToString(mot, Base64.NO_WRAP)));
            ws.send(new JSONObject().put("clientContent", new JSONObject().put("turns", new JSONArray().put(new JSONObject().put("role", "user").put("parts", new JSONArray().put(son)))).put("turnComplete", true)).toString());
        } catch (Exception ignored) { }
    }

    private static final int TAUX_MICRO = 16000;
    private void envoyerSon(byte[] b, int n) throws Exception {
        for (int i = 0; i < n; i += 3200) ws.send(new JSONObject().put("realtimeInput", new JSONObject().put("audio", new JSONObject()
                .put("mimeType", "audio/pcm;rate=16000").put("data", Base64.encodeToString(b, i, Math.min(3200, n - i), Base64.NO_WRAP)))).toString());
    }

    /** Google a bien écrit ce qu'elle a dit, mais il ne répond pas et ne fait rien (il croit parfois qu'on ne lui parle pas) : on le lui dit, une fois. */
    private final StringBuilder phrase = new StringBuilder();
    private final Runnable relance = this::relancer;
    static final int ORDRE_MAX_MS = 4000;
    /** Plus de 40 mots d'un coup juste après l'appui : plutôt une conversation de famille. Moins : c'est pour elle, elle répond toujours. */
    private boolean longue() { return phrase.toString().trim().split("\\s+").length > 40; }
    private static final java.util.regex.Pattern DEMANDE = java.util.regex.Pattern.compile(" (administrateur|nour|sofia|tiktok|tik tok|youtube|whatsapp|tele\\w*|tv|chaines?|coran|sourate|radio|mets|mettez|ouvre|ouvrez|lance|appelle|appeler|appelez|telephone|envoie|envoyer|message|messages|lis|heure|priere|prieres|tasbih|cherche|trouve|arrete|stop|rappelle|meteo) ");
    /** Un mot qui s'adresse à Nour : un ordre, son nom, « oui », « non ». Sinon, si Google juge que ce n'est pas pour elle, on ne le force pas à répondre. */
    static boolean pourNour(String phrase) {
        if (phrase == null || phrase.trim().isEmpty()) return false;
        if (OrdreSimple.appli(phrase) != null || Cheikh.demande(phrase)) return true;
        String t = MainActivity.norm(phrase);
        int mots = t.trim().split(" +").length;
        if (t.trim().isEmpty()) return phrase.trim().split("\\s+").length <= 4;      // de l'arabe : court, c'est un ordre ou une réponse
        if (mots <= 4 && t.matches(" (oui|non|ok|d accord|si|voila) .*")) return true;
        return mots <= 10 && DEMANDE.matcher(t).find();
    }
    /** L'outil vient de faire poser une question (quel contact ? oui ou non ?) : une réponse courte est pour elle, même un simple prénom. */
    static boolean pourNour(String phrase, boolean choix) {
        return pourNour(phrase) || choix && phrase != null && !phrase.trim().isEmpty() && phrase.trim().split("\\s+").length <= 8;
    }
    static boolean demandeReponse(String resultat) { return resultat != null && (resultat.contains("emande à Hajja") || resultat.contains("elle dit oui")); }
    static final int CHOIX_MS = 45_000;
    private volatile long choixA = 0;
    private boolean choix() { return choixA > 0 && SystemClock.uptimeMillis() - choixA < CHOIX_MS; }

    private void relancer() {
        if (!actif || !pret || finit || tMarche || !pourElle || phrase.length() == 0) return;
        pourElle = false;
        if (!(premier() && !longue()) && !question && !pourNour(phrase.toString(), choix())) { Journal.note(ctx, "ce n'est pas un ordre : elle se tait"); return; }
        Journal.note(ctx, "Google a entendu mais ne répond pas : je le relance");
        envoyerTexte("Elle vient de te dire : « " + phrase.toString().trim() + " ». C'est bien à toi qu'elle parle : réponds-lui, ou utilise tout de suite l'outil qu'il faut.");
    }
    private volatile long pretA = 0;
    private long phraseA = 0;

    // ------------------------------------------------------------------ les outils proposés à Gemini
    static JSONArray outils() throws Exception {
        JSONArray f = new JSONArray();
        f.put(outil("appeler", "Prépare un appel vers un contact du téléphone. Ne lance pas l'appel : il faut ensuite confirmer_appel après le oui de Hajja.",
                new String[][]{{"nom", "STRING", "Le nom du contact, COMPLET : tous les mots que Hajja a dits (prénom ET surnom ou nom, jamais le prénom seul si elle a dit plus), toujours en lettres françaises"},
                               {"moyen", "STRING", "whatsapp (sans vidéo, par défaut), whatsapp_video (avec vidéo) ou telephone"}}, new String[]{"nom"}));
        f.put(outil("confirmer_appel", "Lance l'appel préparé, seulement après que Hajja a dit oui.", new String[0][], new String[0]));
        f.put(outil("ouvrir_application", BuildConfig.ESSAI ? "Ouvre n'importe quelle application du téléphone (TikTok, YouTube, WhatsApp, Viber, Photos…). Jamais pour la télé ni le Coran : ils ont leur outil." : "Ouvre une application autorisée : YouTube, WhatsApp, TikTok, Viber.",
                new String[][]{{"nom", "STRING", "Nom de l'application, toujours en lettres françaises (TikTok)"}}, new String[]{"nom"}));
        f.put(outil("chercher_youtube", "Cherche une vidéo sur YouTube (récitation, nachid, émission…).",
                new String[][]{{"recherche", "STRING", "Ce qu'il faut chercher"}}, new String[]{"recherche"}));
        f.put(outil("mettre_chaine", "Met une chaîne de télévision ou de radio approuvée par son fils (La Mecque, Médine, Radio Coran, et les chaînes algériennes : Canal Algérie, Ennahar, Echorouk, El Bilad, Samira TV, Coran TV Algérie…). Si elle dit seulement « chaîne algérienne » ou « les chaînes algériennes » : nom = « chaîne algérienne ». Lis la réponse : certaines chaînes demandent d'attendre.",
                new String[][]{{"nom", "STRING", "Nom de la chaîne, toujours en lettres françaises, ou vide pour la dernière"}}, new String[0]));
        f.put(outil("lire_sourate", "Lit une sourate du Coran (récitation).",
                new String[][]{{"numero", "INTEGER", "Numéro de la sourate, de 1 à 114"}}, new String[]{"numero"}));
        f.put(outil("regler_volume", "Règle le volume du téléphone.",
                new String[][]{{"action", "STRING", "plus, moins, ou niveau"},
                               {"niveau", "INTEGER", "Niveau de 0 à 100 si action = niveau"}}, new String[]{"action"}));
        f.put(outil("heure_et_date", "Donne l'heure, la date et la date de l'hégire.", new String[0][], new String[0]));
        f.put(outil("tasbih", "À utiliser dès que Hajja accepte ou demande le tasbih / dhikr : tu le dis avec elle, en direct. L'application compte et te dit quoi dire, trois phrases à la fois. Ne compte jamais toi-même.",
                new String[][]{{"quoi", "STRING", "vide = tasbih après la prière (SubhanAllah 33, Alhamdulillah 33, Allahu Akbar) ; sinon : astaghfirullah, la ilaha illallah, salat sur le prophete, subhanallah, alhamdulillah ou allahu akbar"},
                               {"nombre", "INTEGER", "Combien de fois, seulement si elle le demande"},
                               {"lent", "BOOLEAN", "true si elle veut plus lentement"},
                               {"reprendre", "BOOLEAN", "true pour continuer après une pause, là où vous étiez"}}, new String[0]));
        f.put(outil("heures_priere", "Donne les heures des 5 prières d'aujourd'hui et de demain (mosquée de Tourcoing) et la prochaine prière. N'invente jamais ces heures.", new String[0][], new String[0]));
        f.put(outil("regarder", "Ouvre la caméra : TU vois ce qui est devant Hajja (elle est aveugle) et tu le lui dis toi-même. Pour « je cherche mes lunettes », « où sont mes clés ? », « aide-moi à trouver… », « regarde », « c'est quoi », « qu'est-ce qu'il y a sur la table », « lis-moi ça », « chouf », « guide-moi ».",
                new String[][]{{"quoi", "STRING", "Ce qu'elle veut savoir, avec ses mots : « ce qu'il y a sur la table »"},
                               {"cherche", "STRING", "L'objet que Hajja cherche (« ses clés », « ses lunettes ») : l'application te fait alors la guider pas à pas ; sinon vide. Rappelle l'outil dès qu'elle dit ce qu'elle cherche."},
                               {"guider", "BOOLEAN", "true seulement si elle marche et veut être guidée en continu"}}, new String[]{"quoi"}));
        f.put(outil("arreter_regarder", "Ferme la caméra quand elle n'en a plus besoin, ou dit stop.", new String[0][], new String[0]));
        f.put(outil("reprendre_son", "Remet la télé, la radio ou le Coran qui était en pause pendant la conversation.", new String[0][], new String[0]));
        f.put(outil("retenir_info", "Garde pour toujours une chose importante que Hajja a dite sur elle ou sa famille.",
                new String[][]{{"info", "STRING", "Une phrase courte et complète, en français, avec les prénoms"}}, new String[]{"info"}));
        f.put(outil("qui_parle", "À utiliser dès que quelqu'un dit qui il est, ou quand Hajja revient.",
                new String[][]{{"nom", "STRING", "Le prénom de la personne qui parle maintenant, ou Hajja"}}, new String[]{"nom"}));
        f.put(outil("retenir_parler", "Garde pour toujours une correction sur ta façon de parler ou de prononcer.",
                new String[][]{{"correction", "STRING", "Courte : « ne dis pas X, dis Y » ; écris la darija en lettres arabes et comment ça se prononce"}}, new String[]{"correction"}));
        f.put(outil("oublier_info", "Efface un souvenir quand Hajja demande de l'oublier.",
                new String[][]{{"info", "STRING", "Le souvenir à effacer, recopié tel qu'il est écrit dans tes souvenirs"}}, new String[]{"info"}));
        f.put(outil("programmer_rappel", "Prépare un rappel (médicament, rendez-vous…). Il faut ensuite confirmer_rappel après le oui de Hajja.",
                new String[][]{{"quoi", "STRING", "Ce qu'il faut dire, en français, court : « prends tes cachets »"},
                               {"quoi_arabe", "STRING", "La même chose en darija, écrite en lettres arabes"},
                               {"heure", "STRING", "Heure de la sonnerie, HH:MM sur 24 heures"},
                               {"dans_minutes", "INTEGER", "À la place de l'heure : dans combien de minutes"},
                               {"date", "STRING", "AAAA-MM-JJ pour une seule fois ; vide = tous les jours"}}, new String[]{"quoi", "quoi_arabe"}));
        f.put(outil("confirmer_rappel", "Enregistre le rappel préparé, seulement après que Hajja a dit oui.", new String[0][], new String[0]));
        f.put(outil("lister_rappels", "Donne la liste des rappels enregistrés, avec leur numéro.", new String[0][], new String[0]));
        f.put(outil("supprimer_rappel", "Supprime un rappel.",
                new String[][]{{"numero", "INTEGER", "Numéro donné par lister_rappels"},
                               {"confirme", "BOOLEAN", "true seulement si Hajja a dit oui pour supprimer"}}, new String[]{"numero", "confirme"}));
        f.put(outil("changer_langue", "Quand elle demande que tu parles français, ou de nouveau arabe. Gardé pour les prochaines fois.",
                new String[][]{{"langue", "STRING", "francais ou arabe"}}, new String[]{"langue"}));
        f.put(outil("terminer_conversation", "Termine la conversation quand Hajja dit stop, au revoir, c'est bon, barka.", new String[0][], new String[0]));
        if (BuildConfig.ESSAI) {
            f.put(outil("coran", "Le Coran quand elle ne dit pas quelle sourate : reprendre la dernière, passer à la suivante ou à la précédente, arrêter, ou télécharger tout le Coran pour l'écouter sans internet.",
                    new String[][]{{"action", "STRING", "derniere, suivante, precedente, arreter ou telecharger"}}, new String[]{"action"}));
            f.put(outil("chercher_tiktok", "Cherche des vidéos dans TikTok sur un sujet.",
                    new String[][]{{"recherche", "STRING", "Ce qu'il faut chercher"}}, new String[]{"recherche"}));
            f.put(outil(Cheikh.OUTIL, "Met les vidéos drôles du cheikh Chemseddine El Djazairi (« Chemsou », « Shamsou », « الشيخ شمس الدين ») dans TikTok.", new String[0][], new String[0]));
            f.put(outil("vocal_whatsapp", "Enregistre et envoie un message vocal WhatsApp. L'application dit quand parler : ne dis rien.",
                    new String[][]{{"nom", "STRING", "Le nom du contact, COMPLET : tous les mots que Hajja a dits (prénom ET surnom ou nom, jamais le prénom seul si elle a dit plus), toujours en lettres françaises"}}, new String[]{"nom"}));
            f.put(outil("preparer_sms", "Prépare un SMS. Il n'est pas envoyé : il faut le relire à Hajja, puis confirmer_sms après son oui.",
                    new String[][]{{"nom", "STRING", "Le nom du contact, COMPLET : tous les mots que Hajja a dits (prénom ET surnom ou nom, jamais le prénom seul si elle a dit plus), toujours en lettres françaises"},
                                   {"texte", "STRING", "Le message, avec ses mots à elle, sans rien ajouter"}}, new String[]{"nom", "texte"}));
            f.put(outil("confirmer_sms", "Envoie le SMS préparé, seulement après que Hajja a dit oui.", new String[0][], new String[0]));
            f.put(outil("lire_messages", "Lit à Hajja les messages reçus (SMS et WhatsApp), avec la voix du téléphone.",
                    new String[][]{{"quoi", "STRING", "sms, whatsapp, ou vide pour les deux"},
                                   {"encore", "BOOLEAN", "true si elle veut réentendre des messages déjà lus"}}, new String[0]));
            f.put(outil("appels_manques", "Dit qui a appelé sans réponse (appels normaux et WhatsApp), et à quelle heure.", new String[0][], new String[0]));
        }
        if (BuildConfig.ESSAI) f.put(outil(SE_TAIRE, "À utiliser, sans dire un mot, quand ce que tu entends n'est pas pour toi : des gens qui parlent entre eux, quelqu'un au téléphone, une télévision.", new String[0][], new String[0]));
        return new JSONArray().put(new JSONObject().put("functionDeclarations", f));
    }

    private static JSONObject outil(String nom, String desc, String[][] params, String[] requis) throws Exception {
        JSONObject o = new JSONObject().put("name", nom).put("description", desc);
        if (params.length > 0) {
            JSONObject props = new JSONObject();
            for (String[] p : params) props.put(p[0], new JSONObject().put("type", p[1]).put("description", p[2]));
            JSONArray r = new JSONArray(); for (String x : requis) r.put(x);
            o.put("parameters", new JSONObject().put("type", "OBJECT").put("properties", props).put("required", r));
        }
        return o;
    }

    private static String langue(String c) { return Darja.active ? Darja.consigne(c) : c; }

    /** Silence après lequel Google considère qu'elle a fini (environ 800 ms d'habitude ; il conseille entre 500 et 800). */
    static final int FIN_MS = 600;
    private static volatile boolean finRapide = true;          // refusé par Google : on s'en passe
    private JSONObject setup(String modele) throws Exception {
        JSONObject s = new JSONObject()
                .put("model", "models/" + modele)
                .put("generationConfig", gen(modele))
                .put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text",
                        arabe(langue(CONSIGNE + (BuildConfig.ESSAI ? ENTRE_EUX + MESSAGES + EN_PLUS + Arabe.CONSIGNE : "")) + (profil == null || profil.isEmpty() ? "" : "\n\nCe que son fils t'a dit sur Hajja et sa famille :\n" + (BuildConfig.ESSAI ? Arabe.famille(profil) : profil))
                                + "\n\nMaintenant : " + java.time.ZonedDateTime.now().format(java.time.format.DateTimeFormatter
                                        .ofPattern("EEEE d MMMM yyyy (yyyy-MM-dd), HH:mm", java.util.Locale.FRANCE)) + "."
                                + (QuiParle.hajja() ? "" : "\n\nEN CE MOMENT : " + QuiParle.consigne()))
                                + (parler == null || parler.isEmpty() ? "" : "\n\nLa famille t'a appris à parler comme ça (respecte-le toujours) :\n" + (BuildConfig.ESSAI ? Arabe.famille(parler) : parler))
                                + arabe("\n\nTes souvenirs :\n" + (souvenirs == null || souvenirs.isEmpty() ? "(rien encore)" : souvenirs)
                                + (contexte == null || contexte.isEmpty() ? "" : (suite ? SUITE : AVANT) + contexte))
                                + (BuildConfig.ESSAI ? arabe(Darja.REPONSES + (Darja.active ? "" : "EN CE MOMENT TU PARLES FRANÇAIS, elle l'a demandé. ")
                                        + (debutTexte == null ? Darja.ouverture(Accueil.dite(accueil), Accueil.matin(accueil)) : "")) : "")))))
                .put("tools", outils(modele))
                .put("outputAudioTranscription", new JSONObject())
                .put("inputAudioTranscription", new JSONObject())
                .put("contextWindowCompression", new JSONObject().put("slidingWindow", new JSONObject()));
        if (BuildConfig.ESSAI && finRapide) s.put("realtimeInputConfig", new JSONObject().put("automaticActivityDetection", new JSONObject().put("silenceDurationMs", FIN_MS)));
        return new JSONObject().put("setup", s);
    }

    /** Appli de test : les mots arabes sont écrits en arabe, pour être bien prononcés. */
    private static String arabe(String t) { return BuildConfig.ESSAI ? Arabe.ecrire(t) : t; }

    /** Le modèle de secours n'accepte que des outils qui ne le bloquent pas. */
    static JSONArray outils(String modele) throws Exception {
        JSONArray t = outils();
        if (!REFLECHI.equals(modele)) return t;
        JSONArray f = t.getJSONObject(0).getJSONArray("functionDeclarations");
        for (int i = 0; i < f.length(); i++) f.getJSONObject(i).put("behavior", "NON_BLOCKING");
        return t;
    }
    private JSONObject gen(String modele) throws Exception {
        JSONObject g = new JSONObject().put("responseModalities", new JSONArray().put("AUDIO"));
        if (REFLECHI.equals(modele)) g.put("thinkingConfig", new JSONObject().put("thinkingLevel", "low"));      // le plus rapide
        if (avecVoix) g.put("speechConfig", new JSONObject().put("voiceConfig",
                new JSONObject().put("prebuiltVoiceConfig", new JSONObject().put("voiceName", VOIX))));
        return g;
    }

    private void recu(String texte) {
        try {
            JSONObject m = new JSONObject(texte);
            if (m.has("setupComplete")) {
                main.removeCallbacks(tropLong);
                pretA = SystemClock.uptimeMillis();
                jeterEnPlus();
                etat("conversation · " + modele().replace("gemini-", ""));
                if (BuildConfig.ESSAI) {
                    final byte[] mot = aRejouer;
                    aRejouer = null;
                    Journal.note(ctx, "Google est prêt (" + modele() + "), " + (pretA - debutA) + " ms après le toucher");
                    if (mot != null) {                               // on a changé de modèle en cours de route : le mot lui est redit, sans bip
                        redire(mot);
                        pret = true;
                        main.post(this::demarrerSon);
                        main.post(() -> main.postDelayed(() -> verifierEntendu(mot, pretA, 2), SOURD2_MS + 1000));
                        return;
                    }
                }
                pret = true;
                main.post(this::demarrerSon);
                if (tContinuer && tasbihAReprendre()) {          // Google a coupé (15 min) pendant le tasbih : on continue sans rien dire
                    tContinuer = false;
                    main.post(() -> { tMarche = true; main.postDelayed(this::paquetSuivant, 1200); });
                    return;
                }
                tContinuer = false;
                if (debutTexte == null) main.post(() -> bipQuandPret(0));      // aucune phrase : le bip, et elle écoute
                else if (!debutTexte.isEmpty()) envoyerTexte(debutTexte);     // vide : on reprend sans rien dire

                return;
            }
            if (m.has("goAway")) { etat("Google va couper bientôt"); return; }
            JSONObject tc = m.optJSONObject("toolCall");
            if (tc != null) {
                final boolean attendue = pourElle && SystemClock.uptimeMillis() - armeA < (choix() ? 30_000 : 12_000) && (premier() && !longue() || pourNour(phrase.toString(), choix()));      // elle vient de toucher l'écran, ou de recevoir une question
                jette = false;
                reaction(true);
                appelsOutils(tc.optJSONArray("functionCalls"), attendue);
                return;
            }
            JSONObject sc = m.optJSONObject("serverContent");
            if (sc == null) return;
            if (sc.optBoolean("interrupted", false)) { viderHp(); jette = false; reactionA = SystemClock.uptimeMillis(); }
            boolean tourFini = sc.optBoolean("turnComplete", false);
            if (jette && SystemClock.uptimeMillis() - jetteA > 8000) jette = false;
            JSONObject tr = sc.optJSONObject("outputTranscription");
            if (tr != null && tr.optString("text", "").length() > 0) {
                final String t = tr.optString("text");
                if (!t.trim().isEmpty()) question = t.trim().endsWith("?") || t.trim().endsWith("؟");
                main.post(() -> ec.parole(t));
            }
            JSONObject in = sc.optJSONObject("inputTranscription");
            if (in != null && in.optString("text", "").length() > 0) { derniereVoix = SystemClock.uptimeMillis(); derniereVoixReelle = derniereVoix; final String t = in.optString("text"); reaction(false);
                main.post(() -> {
                    if (reponseA > phraseA) phrase.setLength(0);          // une nouvelle phrase
                    phraseA = SystemClock.uptimeMillis();
                    if (phrase.length() == 0 && choix()) Journal.note(ctx, "sa réponse est entendue");
                    phrase.append(t);
                    main.removeCallbacks(relance);
                    if (pourElle) main.postDelayed(relance, RELANCE_MS);
                    ec.entendu(t);
                }); }
            JSONObject tour = sc.optJSONObject("modelTurn");
            JSONArray parts = tour == null ? null : tour.optJSONArray("parts");
            if (parts != null && !jette) for (int i = 0; i < parts.length(); i++) {
                JSONObject d = parts.getJSONObject(i).optJSONObject("inlineData");
                if (d == null) continue;
                String mime = d.optString("mimeType", "");
                if (!mime.isEmpty() && !mime.startsWith("audio")) continue;
                int taux = 24000;
                int k = mime.indexOf("rate=");
                if (k >= 0) try { taux = Integer.parseInt(mime.substring(k + 5).replaceAll("[^0-9].*", "")); } catch (Exception ignored) { }
                byte[] pcm = Base64.decode(d.optString("data", ""), Base64.DEFAULT);
                if (pcm.length > 0) { reaction(true); entreEux = 0; }
                if (tMarche && tAttendFin) synchronized (tSon) { tSon.write(pcm, 0, pcm.length); }
                jouer(pcm, taux);
            }
            if (tourFini && tMarche) main.post(this::paquetFini);
            if (tourFini) { tourFiniA = SystemClock.uptimeMillis(); jette = false; }
            if (tourFini && BuildConfig.ESSAI) { final long d = dernierSon; main.post(() -> bipQuandFini(d, 0)); }
        } catch (Exception e) {
            etat("message illisible " + e.getClass().getSimpleName());
        }
    }

    /** Gemini demande des outils : l'appli les exécute pour de vrai, puis on renvoie chaque résultat. */
    private void appelsOutils(JSONArray appels, final boolean attendue) {
        if (appels == null) return;
        for (int i = 0; i < appels.length(); i++) {
            JSONObject a = appels.optJSONObject(i);
            if (a == null) continue;
            final String id = a.optString("id"), nom = a.optString("name");
            final JSONObject args = a.optJSONObject("args") == null ? new JSONObject() : a.optJSONObject("args");
            if (SE_TAIRE.equals(nom)) { main.post(() -> seTaire(id, attendue)); continue; }
            main.post(() -> { entreEux = 0; choixA = 0; ec.outil(nom, args, resultat -> repondre(id, nom, resultat)); });
        }
    }

    // ------------------------------------------------------------------ des gens parlent entre eux : elle se tait, puis elle ferme le micro si personne ne s'adresse à elle
    static final String SE_TAIRE = "se_taire";
    static final int ENTRE_EUX_MAX = 2, ENTRE_EUX_MS = 6_000;
    private volatile int entreEux = 0;                         // phrases de suite qui n'étaient pas pour elle

    private void seTaire(String id, boolean attendue) {
        if (!actif || finit) return;
        if (attendue) {                                        // juste après un toucher, c'est toujours pour elle : un ordre ne doit pas se perdre
            repondre(id, SE_TAIRE, "Non : elle vient de toucher l'écran ou de t'entendre lui poser une question, c'est bien à toi qu'elle parle. Réponds-lui, ou utilise tout de suite l'outil qu'il faut.");
            return;
        }
        Journal.note(ctx, "des gens parlent entre eux : elle se tait");
        viderHp();
        jette = true;                                          // si Google parle quand même, on ne l'entend pas (3 secondes au plus : après, ça peut être une vraie réponse)
        jetteA = SystemClock.uptimeMillis() - 5000;
        ec.pasPourElle();
        repondre(id, SE_TAIRE, "D'accord. Ne dis rien, et attends qu'on s'adresse à toi.");
        entreEux++;
        main.removeCallbacks(finEntreEux);
        main.postDelayed(finEntreEux, entreEux >= ENTRE_EUX_MAX ? 0 : discute() ? DISCUTE_MS : ENTRE_EUX_MS);
    }
    static final int DISCUTE_MS = 20_000;
    /** Nour lui a déjà répondu : une phrase pour quelqu'un d'autre ne ferme pas la discussion aussi vite. */
    private boolean discute() { return dernierSon > 0; }
    private final Runnable finEntreEux = this::fermerEntreEux;
    private void fermerEntreEux() {
        if (!actif || finit || entreEux == 0 || tMarche || yeux != null) return;
        Journal.note(ctx, "personne ne lui parle : elle ferme le micro");
        arreter("repos");
    }

    private void repondre(String id, String nom, String resultat) {
        if (!actif || ws == null) return;
        if (demandeReponse(resultat)) choixA = SystemClock.uptimeMillis();
        try {
            JSONObject r = new JSONObject().put("id", id).put("name", nom).put("response", new JSONObject().put("resultat", arabe(resultat)));
            ws.send(new JSONObject().put("toolResponse", new JSONObject().put("functionResponses", new JSONArray().put(r))).toString());
        } catch (Exception ignored) { }
    }

    /** Une discussion s'ouvre déjà : elle commencera par cette phrase-là. */
    void commencerPar(String t) { debutTexte = t; }

    /** L'appli demande à Sofia de dire quelque chose maintenant (rappel). Faux si elle n'est pas prête. */
    boolean demander(String t) {
        if (!actif || !pret || ws == null) return false;
        tMarche = false;                               // un rappel pendant le tasbih : pause, le compte est gardé
        envoyerTexte(t);
        return true;
    }

    boolean hajjaAParleDepuis(long t) { return derniereVoix > t; }

    // ------------------------------------------------------------------ les yeux de Sofia (caméra dans la même discussion : c'est elle qui parle)
    static final String REGLES_YEUX = "Réponds à SA question d'abord, en une ou deux phrases courtes, avec ta voix et ta façon de parler habituelles. "
            + "S'il y a un danger (objet par terre, marche, coin, eau, feu, couteau, verre), dis-le en premier. Donne la place : devant toi, à gauche, à droite, près ou loin. "
            + "Dis seulement ce que tu vois vraiment ; si c'est flou, sombre ou mal cadré, dis comment bouger le téléphone (plus haut, plus loin, à gauche). "
            + "N'invente rien ; si tu n'es pas sûre, dis-le. Pour un médicament : lis le nom si tu le vois, mais dis de faire vérifier par quelqu'un, jamais de dose. "
            + "PERSONNES : si tu vois quelqu'un, dis-le (une dame, un homme, un enfant), où il est et comment il est habillé. Ne dis JAMAIS que c'est telle personne d'après son visage : "
            + "tu peux te tromper. Demande gentiment à la personne de dire son prénom. Si on te dit qui c'est, tu peux l'appeler par ce prénom.";
    private volatile String cherche = "";
    // Retrouver un objet : un guidage court et régulier, toujours d'après la dernière image reçue
    static final int CHERCHE_MS = 2200, CHERCHE_MAX_MS = 6 * 60_000, CHERCHE_IMMOBILE_MS = 75_000;
    private int guides = 0;
    private volatile Radar radar;
    private void ouvrirRadar() {
        Radar r = radar;
        radar = null;
        if (r != null) r.fermer();
        if (cherche.isEmpty() || guider) return;
        radar = new Radar(ctx, cle, cherche, new Radar.Etat() {
            @Override public int tenu() { Yeux y = yeux; return y == null ? 0 : y.tenu(); }
            @Override public boolean parle() { return resteAParler() > 0; }
            @Override public boolean ecoute() { return SystemClock.uptimeMillis() - derniereVoixReelle < 1200; }
        });
    }
    private String aide() {                            // la voix et les bips doivent dire la même chose
        Radar r = radar;
        String o = r == null ? "" : r.ou();
        return o.isEmpty() ? "" : " Pour t'aider : le repérage le voit " + o + ". Ne parle pas des bips.";
    }
    static String guideObjet(String objet, int n) {
        return "[YEUX] Hajja cherche : « " + objet + " ». Regarde la DERNIÈRE image et guide-la avec UNE seule phrase de moins de 8 mots, puis tais-toi. "
                + "Danger devant elle : dis-le en premier. "
                + "Tu vois l'objet : à gauche dans l'image, « Plus à gauche. » ; à droite, « Plus à droite. » ; en haut, « Plus haut. » ; en bas, « Plus bas. » ; au milieu mais encore loin, « Tout droit, avancez doucement. » ; "
                + "au milieu et tout près, « C'est devant vous, tendez la main. » La première fois que tu le vois, commence par « Je le vois. » "
                + "Si sa main est dans l'image, guide sa main vers l'objet. Si elle le tient : « Vous l'avez. », puis outil arreter_regarder. "
                + "Tu ne le vois pas : « Pas ici. » et dis de quel côté tourner doucement, toujours le même côté" + (n % 5 == 4 ? ", ou propose un autre endroit à regarder, plus haut, plus bas, ou une autre pièce" : "") + ". "
                + "Tu crois le voir sans être sûre : « Peut-être, approchez. » Image floue ou noire : dis-le en trois mots. "
                + "Ne dis jamais que tu le vois si ce n'est pas vrai, ne donne jamais de distance en mètres ni en centimètres, ne décris pas le reste.";
    }
    /** Le moment de donner l'indication suivante : elle a fini de parler, Hajja aussi, et la dernière indication a eu le temps de servir. */
    static boolean guider(long depuisDemande, long depuisSon, long depuisVoix, long resteAParler) {
        return resteAParler == 0 && depuisSon > 900 && depuisVoix > 1500 && depuisDemande > (depuisSon < depuisDemande ? CHERCHE_MS : 3 * CHERCHE_MS);      // pas encore répondu : on ne redemande pas tout de suite
    }
    private volatile long actifYeux = 0, bougeDepuis = 0;
    private int nouveautes = 0;
    private volatile Yeux yeux;
    private volatile boolean guider = false;
    private int imagesEnvoyees = 0;
    private long yeuxDepuis = 0, derniereQuestion = 0;
    private int[] grilleDite, grilleAvant;

    boolean regarde() { return actif && yeux != null; }

    void ouvrirYeux(String quoi, String objet, boolean g) {
        guider = g;
        cherche = objet == null ? "" : objet.trim();
        nouveautes = 0;
        guides = 0;
        bougeDepuis = 0;
        actifYeux = SystemClock.uptimeMillis();
        yeuxDepuis = SystemClock.uptimeMillis();
        final long demande = yeuxDepuis;
        grilleDite = null;
        imagesEnvoyees = 0;
        if (yeux == null) {
            yeux = new Yeux(ctx, new Yeux.Vue() {
                @Override public void image(byte[] jpeg, int[] grille) { imageVue(jpeg, grille); }
                @Override public void erreur(String e) {
                    yeux = null;
                    main.post(Conversation.this::fermerYeux);
                    main.post(() -> { etat("caméra : " + e); if (actif) envoyerTexte("[YEUX] La caméra ne marche pas. Dis-le simplement, et propose de réessayer. Ne décris rien."); });
                }
            });
            yeux.ouvrir();
        }
        ouvrirRadar();
        final String q = quoi == null || quoi.trim().isEmpty() ? "ce qu'il y a devant elle" : quoi.trim();
        main.postDelayed(new Runnable() {          // au moins 2 images reçues, et Sofia a fini « Je regarde »
            @Override public void run() {
                if (!regarde() || yeuxDepuis != demande) return;
                long now = SystemClock.uptimeMillis();
                if ((imagesEnvoyees >= 2 && resteAParler() == 0 && now - dernierSon > 500) || (imagesEnvoyees >= 1 && now - demande > 6000)) {
                    derniereQuestion = now;
                    grilleDite = grilleAvant;
                    if (!cherche.isEmpty() && !guider) { envoyerTexte(guideObjet(cherche, guides++) + aide()); return; }
                    envoyerTexte("[YEUX] Regarde l'image de la caméra maintenant. Hajja veut savoir : « " + q + " ». " + REGLES_YEUX
                            + (cherche.isEmpty() ? guider ? "" : " Finis par : « Vous cherchez quelque chose ? Vous pouvez bouger le téléphone, je continue. »"
                                    : " Elle cherche : « " + cherche + " ». Si tu le vois, dis où, précisément. Sinon, dis-lui de bouger doucement le téléphone."));
                } else if (now - demande < 12000) main.postDelayed(this, 250);
                else { fermerYeux(); envoyerTexte("[YEUX] La caméra n'envoie pas d'image. Dis-le simplement. Ne décris rien."); }
            }
        }, 900);
    }

    private void imageVue(byte[] jpeg, int[] g) {
        if (!regarde() || ws == null || !pret) return;
        long now = SystemClock.uptimeMillis();
        try {
            ws.send(new JSONObject().put("realtimeInput", new JSONObject().put("video", new JSONObject()
                    .put("mimeType", "image/jpeg").put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP)))).toString());
            imagesEnvoyees++;
            Radar r = radar;
            if (r != null) r.image(jpeg);
        } catch (Exception ignored) { }
        int bouge = grilleAvant == null ? 0 : guider ? Yeux.ecart(g, grilleAvant) : Yeux.change(g, grilleAvant);
        grilleAvant = g;
        if (guider) {                              // elle marche : on dit seulement ce qui est nouveau
            derniereVoix = now;
            if (now - yeuxDepuis > 10 * 60_000L) { finYeux(); return; }
            int depuis = grilleDite == null ? 0 : Yeux.ecart(g, grilleDite);
            if (grilleDite != null && resteAParler() == 0 && now - dernierSon > 900 && now - derniereVoixReelle > 2000 && now - derniereQuestion > 4000 && (depuis > 14 || bouge > 8)) {
                derniereQuestion = now;
                grilleDite = g;
                main.post(() -> { if (regarde()) envoyerTexte("[YEUX] L'image a changé. Dis en UNE phrase courte seulement ce qui est nouveau, danger en premier. Si rien n'est important, ne dis rien."); });
            }
        } else continu(g, bouge, now);
    }

    /** Sofia regarde sans arrêt : quand Hajja bouge le téléphone, elle dit ce qu'il y a de nouveau. */
    private void continu(int[] g, int bougeBrut, long now) {
        derniereVoix = now;                            // elle est occupée à regarder : pas de « je me repose »
        if (bougeBrut >= Yeux.BOUGE) { if (bougeDepuis == 0) bougeDepuis = now; actifYeux = now; } else bougeDepuis = 0;
        if (now - Math.max(actifYeux, Math.max(derniereVoixReelle, derniereQuestion)) > 2 * 60_000L || now - yeuxDepuis > 12 * 60_000L) { finYeux(); return; }   // 2 minutes sans rien
        if (!cherche.isEmpty()) {                      // elle cherche un objet : une indication après l'autre, même si l'image change peu
            if (now - Math.max(actifYeux, derniereVoixReelle) > CHERCHE_IMMOBILE_MS || now - yeuxDepuis > CHERCHE_MAX_MS) { finYeux(); return; }      // téléphone posé, ou trop long
            if (grilleDite == null || !guider(now - derniereQuestion, now - dernierSon, now - derniereVoixReelle, resteAParler())) return;
            derniereQuestion = now;
            grilleDite = g;
            final String o = cherche;
            final int n = guides++;
            main.post(() -> { if (regarde()) envoyerTexte(guideObjet(o, n) + aide()); });
            return;
        }
        if (grilleDite == null || resteAParler() > 0) return;                     // première réponse pas encore donnée, ou elle parle
        if (now - dernierSon < 800 || now - derniereVoixReelle < 2500 || now - derniereQuestion < 3500) return;
        if (!Yeux.nouveau(Yeux.change(g, grilleDite), bougeBrut, bougeDepuis == 0 ? 0 : now - bougeDepuis)) return;
        derniereQuestion = now;
        grilleDite = g;
        final boolean demander = cherche.isEmpty() && ++nouveautes % 3 == 0;       // pas à chaque fois : ce serait fatigant
        main.post(() -> { if (regarde()) envoyerTexte("[YEUX] Hajja a bougé le téléphone. Regarde la nouvelle image et dis en UNE phrase courte seulement ce qui est NOUVEAU, avec la place ; danger en premier. "
                + "Ne répète pas ce que tu as déjà dit. Si c'est flou, dis juste de bouger plus doucement. "
                + (demander ? "Puis demande : « Vous cherchez quelque chose ? »" : "")); });
    }

    private void finYeux() {
        fermerYeux();
        main.post(() -> { if (actif) envoyerTexte("[YEUX] La caméra est fermée. Dis seulement : « La caméra est fermée. » Ne décris plus rien."); });
    }

    void fermerYeux() {
        Yeux y = yeux;
        yeux = null;
        guider = false;
        cherche = "";
        Radar r = radar;
        radar = null;
        if (r != null) r.fermer();
        if (y != null) y.fermer();
    }

    // ------------------------------------------------------------------ le tasbih en direct
    // Sofia dit 3 phrases, Hajja les dit avec elle, l'application compte dans le son et demande les 3 suivantes.
    private static int[][] tPlan;                      // gardé si Google coupe ou si Hajja fait une pause
    private static int tEtape, tFait;
    private static long tQuand;
    private static boolean tLent, tContinuer = false;
    private volatile boolean tMarche = false, tAttendFin = false;
    private int tDemande = 0, tEssais = 0;
    private final java.io.ByteArrayOutputStream tSon = new java.io.ByteArrayOutputStream();

    boolean enTasbih() { return actif && tMarche; }
    static boolean tasbihAReprendre() { return tPlan != null && SystemClock.elapsedRealtime() - tQuand < 60 * 60_000L; }

    /** plan null : on reprend où on s'était arrêté. */
    void lancerTasbih(int[][] plan, boolean lent) {
        if (plan != null) { tPlan = plan; tEtape = 0; tFait = 0; tLent = lent; }
        else if (lent) tLent = true;
        tMarche = true;                                // le micro est coupé : quand Hajja dit la phrase, ça n'arrête pas Sofia
        tAttendFin = false;
        tEssais = 0;
        final long debut = SystemClock.uptimeMillis();
        main.postDelayed(new Runnable() {              // laisser Sofia finir « Bismillah, on y va ensemble »
            @Override public void run() {
                if (!enTasbih()) return;
                long now = SystemClock.uptimeMillis();
                boolean aParle = dernierSon > debut;
                if ((aParle && resteAParler() == 0 && now - dernierSon > 900) || now - debut > 9000) paquetSuivant();
                else main.postDelayed(this, 200);
            }
        }, 800);
    }

    private void paquetSuivant() {
        if (!enTasbih() || tPlan == null) return;
        tQuand = SystemClock.elapsedRealtime();
        derniereVoix = SystemClock.uptimeMillis();
        int i = tPlan[tEtape][0];
        tDemande = Tasbih.paquet(i, tPlan[tEtape][1] - tFait);
        synchronized (tSon) { tSon.reset(); }
        tAttendFin = true;
        etat(Tasbih.NOMS[i] + " " + tFait + " / " + tPlan[tEtape][1]);
        envoyerTexte(Tasbih.ordre(i, tDemande, tLent));
        main.removeCallbacks(tTrop);
        main.postDelayed(tTrop, 30_000);
    }

    /** Pas de réponse en 30 secondes : on redemande, puis on s'arrête proprement. */
    private final Runnable tTrop = () -> {
        if (!enTasbih() || !tAttendFin) return;
        if (++tEssais < 3) { paquetSuivant(); return; }
        tMarche = false;
        envoyerTexte("[FIN DU TASBIH] Dis seulement : « Pardon, internet est lent. On continue plus tard, inch'Allah. »");
    };

    /** Sofia a fini un paquet : on compte, on vibre, et on continue. */
    private void paquetFini() {
        if (!enTasbih() || !tAttendFin) return;
        byte[] son;
        synchronized (tSon) { son = tSon.toByteArray(); tSon.reset(); }
        if (son.length < 24000) return;                // moins d'une demi-seconde : ce n'était pas le tasbih
        tAttendFin = false;
        tEssais = 0;
        main.removeCallbacks(tTrop);
        tFait += Tasbih.compter(son, tDemande);
        final boolean serieFinie = tFait >= tPlan[tEtape][1];
        main.postDelayed(() -> {
            if (!enTasbih()) return;
            if (!serieFinie) { paquetSuivant(); return; }
            vibrer(600);
            tFait = 0;
            if (++tEtape < tPlan.length) { main.postDelayed(this::paquetSuivant, 1500); return; }
            tMarche = false;
            tPlan = null;
            envoyerTexte("[FIN DU TASBIH] Vous avez fini ensemble. Dis seulement : « C'est fini. Allah yataqabbal. » Puis tais-toi et écoute-la.");
        }, resteAParler() + (tLent ? 1500 : 700));
    }

    private void vibrer(int ms) {
        try { ((android.os.Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE)).vibrate(android.os.VibrationEffect.createOneShot(ms, android.os.VibrationEffect.DEFAULT_AMPLITUDE)); }
        catch (Exception ignored) { }
    }

    private void envoyerTexte(String t) {
        try { ws.send(new JSONObject().put("realtimeInput", new JSONObject().put("text", arabe(t))).toString()); } catch (Exception ignored) { }
    }

    private void etat(String t) { main.post(() -> ec.etat(t)); }

    // ------------------------------------------------------------------ son (même méthode que « Regarde »)

    /** Comme un appel en haut-parleur : le téléphone retire sa propre voix du micro. */
    private void modeAppel(boolean oui) {
        try {
            android.media.AudioManager am = (android.media.AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (oui) {
                am.setMode(android.media.AudioManager.MODE_IN_COMMUNICATION);
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    for (android.media.AudioDeviceInfo d : am.getAvailableCommunicationDevices())
                        if (d.getType() == android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) { am.setCommunicationDevice(d); break; }
                } else am.setSpeakerphoneOn(true);
                int max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_VOICE_CALL);
                if (am.getStreamVolume(android.media.AudioManager.STREAM_VOICE_CALL) < max * 3 / 4)
                    am.setStreamVolume(android.media.AudioManager.STREAM_VOICE_CALL, max * 3 / 4, 0);
            } else {
                if (android.os.Build.VERSION.SDK_INT >= 31) am.clearCommunicationDevice(); else am.setSpeakerphoneOn(false);
                // toujours « normal » : avant, on remettait le mode trouvé en ouvrant. Ouverte juste après une autre, elle trouvait celui de la discussion d'avant,
                // et le téléphone restait en mode appel : après un appel demandé, chaque toucher essayait de raccrocher au lieu d'ouvrir la discussion.
                am.setMode(android.media.AudioManager.MODE_NORMAL);
            }
        } catch (Exception ignored) { }
    }

    /** Volume de la voix de Sofia (20 à 100 %), réglé à la voix (« plus fort »), et gardé pour les fois suivantes. */
    static int volumeVoix(Context c) { return c.getSharedPreferences("conversation", Context.MODE_PRIVATE).getInt("volume_voix", 100); }
    /** Avant, les boutons du son baissaient sa voix à elle. Ils ne font plus que le son du téléphone : une seule fois, on remet sa voix au maximum, sinon elle resterait basse. */
    static void voixAuMaximum(Context c) {
        android.content.SharedPreferences p = c.getSharedPreferences("conversation", Context.MODE_PRIVATE);
        if (!p.getBoolean("boutons_libres", false)) p.edit().putBoolean("boutons_libres", true).putInt("volume_voix", 100).apply();
    }
    static float gain(Context c) { return (float) Math.pow(volumeVoix(c) / 100.0, 1.7); }
    static int reglerVoix(Context c, int pourcent, Conversation conv) {
        int p = Math.max(20, Math.min(100, pourcent));
        c.getSharedPreferences("conversation", Context.MODE_PRIVATE).edit().putInt("volume_voix", p).apply();
        VoixSortie h = conv == null ? null : conv.hp;
        if (h != null) h.volume(gain(c));
        return p;
    }

    private void demarrerSon() {
        if (!actif) return;
        if (micro == null) modeAppel(true);
        synchronized (this) {                        // sa voix est peut-être déjà arrivée : un seul haut-parleur
            if (!actif) return;
            try { if (hp == null) hp = new VoixSortie(hpTaux, BuildConfig.ESSAI ? gain(ctx) : 1f); }
            catch (Exception e) { etat("haut-parleur " + e.getMessage()); }
        }
        if (micro == null) prendreMicro();
    }

    /** Dès le toucher, sans attendre Google. */
    private void ouvrirMicro() {
        if (!actif || micro != null) return;
        modeAppel(true);
        prendreMicro();
    }

    private boolean musique() {
        try { return ((android.media.AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE)).isMusicActive(); } catch (Exception e) { return false; }
    }

    private final Proche proche = new Proche();               // la télé et les gens plus loin ne la coupent plus

    private void prendreMicro() {
        try {
            int taux = TAUX_MICRO;
            int min = AudioRecord.getMinBufferSize(taux, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            micro = new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, taux,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, taux));
            try {
                if (android.media.audiofx.AcousticEchoCanceler.isAvailable()) {
                    echo = android.media.audiofx.AcousticEchoCanceler.create(micro.getAudioSessionId());
                    if (echo != null) echo.setEnabled(true);
                }
            } catch (Exception ignored) { }
            micro.startRecording();
        } catch (SecurityException e) { arreter("micro: permission"); return; }
        catch (Exception e) { etat("micro " + e.getMessage()); arreter("micro"); return; }

        lancerFil();
    }

    private void lancerFil() {
        final AudioRecord mien = micro;
        dernierMicro = microA = SystemClock.uptimeMillis();
        if (!pret) Journal.note(ctx, "micro ouvert, " + (microA - debutA) + " ms après le toucher");
        filMicro = new Thread(() -> {
            try { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO); } catch (Exception ignored) { }      // entendre Hajja passe avant tout le reste
            byte[] buf = new byte[3200];              // 100 ms
            byte[] silence = new byte[3200];
            micros.incrementAndGet();
            try { while (actif && micro == mien) {
                int n = mien.read(buf, 0, buf.length);
                if (n <= 0) { try { Thread.sleep(20); } catch (InterruptedException e) { break; } continue; }
                dernierMicro = SystemClock.uptimeMillis();
                // tasbih : Hajja parle en même temps, on n'écoute pas ; sinon micro toujours ouvert : Hajja peut couper la parole (l'écho est retiré comme dans un appel)
                byte[] envoi = tMarche || dernierMicro < ouiJusqua ? silence : buf;
                java.util.List<byte[]> aEnvoyer = null;
                sonPris = true;
                if (!BuildConfig.ESSAI) { if (dernierMicro < muetJusqua && echo(buf, n)) envoi = silence; }
                else {
                    if (!pret && bipA == 0 && musique()) { avantPret.clear(); parleAvant = false; continue; }       // une vidéo, la télé ou une phrase du téléphone finit de se taire : ce n'est pas sa voix
                    if (dernierMicro < muetJusqua) Oreille.sansBip(buf, n);
                    if (radar != null) Oreille.sansBip(buf, n, Radar.NOTE);          // seulement le bip : le début du mot n'est plus effacé avec lui
                    if (!pret) proche.ecouter(Proche.force(envoi, n), false, true);
                    else if (!tMarche) aEnvoyer = proche.filtrer(envoi, n, resteAParler() > 0, pourElle && dernierMicro - armeA < 12_000);
                    int quoi = oreille.ajouter(envoi, n);
                    if (oreille.parle()) voixA = dernierMicro - oreille.calmeMs();
                    if (quoi == Oreille.COMMENCE && !pret) parleAvant = true;
                    if (quoi == Oreille.FINI) motDit = true;
                    final OreilleLocale l = locale;
                    if (l != null) {
                        l.son(envoi, n);
                        if (quoi == Oreille.FINI) { enCours = l; locale = null; l.motFini(); }      // seulement son premier mot
                    }
                    if (quoi == Oreille.FINI) {
                        final byte[] mot = oreille.dernier();
                        final int ms = oreille.voixMs();
                        final long debut = dernierMicro - (oreille.ici() - oreille.debut()) / 32;
                        if (proche.ouverte()) main.post(() -> motFini(mot, ms, debut));       // un mot lointain, retenu exprès : Google n'est pas sourd
                    }
                    if (!pret) {                       // Google n'est pas encore là : on garde les 15 dernières secondes
                        avantPret.addLast(java.util.Arrays.copyOf(envoi, n));
                        while (avantPret.size() > 150) avantPret.removeFirst();
                        continue;
                    }
                    if (!avantPret.isEmpty()) {
                        if (parleAvant || bipA != 0) try { for (byte[] b : avantPret) envoyerSon(b, b.length); } catch (Exception ignored) { }
                        avantPret.clear();
                        parleAvant = false;
                    }
                }
                try { if (aEnvoyer == null) envoyerSon(envoi, n); else for (byte[] b : aEnvoyer) envoyerSon(b, b.length); } catch (Exception ignored) { }
            } } finally { micros.decrementAndGet(); }
        }, "microConv");
        filMicro.start();
    }

    private synchronized void jouer(byte[] pcm, int taux) {
        if (!actif || pcm.length == 0) return;
        // durée de ce morceau, ajoutée à ce qui reste à jouer (+ 0,6 s de marge)
        long ms = pcm.length * 1000L / (2L * taux);
        long now = SystemClock.uptimeMillis();
        dernierSon = now;
        parleJusqua = Math.max(parleJusqua, now) + ms + (parleJusqua < now ? 600 : 0);
        try {
            if (hp == null || hp.taux != taux) {
                if (hp != null) hp.fermer();
                hp = null;
                hpTaux = taux;
                hp = new VoixSortie(taux, BuildConfig.ESSAI ? gain(ctx) : 1f);
            }
            hp.ecrire(pcm);                      // une file : ni Google ni l'écran n'attendent la fin de la phrase
        } catch (Exception e) { etat("haut-parleur " + e.getMessage()); }
    }

    private synchronized void viderHp() {
        VoixSortie h = hp;
        if (h != null) h.vider();
        parleJusqua = 0;
    }


    /** Rendre le micro, et l'effet qui retire l'écho : avant, un effet restait ouvert à chaque discussion. */
    private android.media.audiofx.AcousticEchoCanceler echo = null;
    private volatile OreilleLocale enCours = null;
    private void fermerLocale() {
        final OreilleLocale a = locale, b = enCours;
        locale = enCours = null;
        if (a != null) a.fermer();
        if (b != null) b.fermer();
    }
    private void fermerMicro() {
        final AudioRecord m = micro;
        micro = null;
        try { if (echo != null) echo.release(); } catch (Exception ignored) { }
        echo = null;
        if (m == null) return;
        try { m.stop(); } catch (Exception ignored) { }
        try { m.release(); } catch (Exception ignored) { }
    }

    void arreter(String raison) {
        if (!actif) return;
        tContinuer = tMarche && "duree".equals(raison);
        tMarche = false;
        fermerYeux();
        fermerLocale();
        actif = false;
        arrete = true;
        fermerMicro();
        synchronized (this) { if (hp != null) hp.fermer(); hp = null; }
        modeAppel(false);
        if (BuildConfig.ESSAI && proche.ignoresMs() > 0) Journal.note(ctx, "sons lointains ignorés : " + proche.ignoresMs() / 1000 + " s (voix proche : " + Math.round(proche.habituelle()) + ")");
        jeterEnPlus();
        final WebSocket w = ws;
        try { if (w != null && !w.close(1000, null)) w.cancel(); } catch (Exception ignored) { }
        ws = null;
        main.removeCallbacksAndMessages(null);
        if (BuildConfig.ESSAI && w != null) main.postDelayed(() -> { if (liens.contains(w)) w.cancel(); }, 1500);      // Google n'a pas raccroché : on coupe. Il n'accepte que quelques discussions ouvertes à la fois
        accueilEnCours = false;
        final String r = raison;
        main.post(() -> ec.fini(r));
    }
}
