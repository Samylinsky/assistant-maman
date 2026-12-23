package fr.maman.vocal;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTrack;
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
        void etat(String t);
        void parole(String t);
        void entendu(String t);
        /** Gemini demande un outil : l'appli l'exécute et renvoie le résultat (texte) avec reponse. */
        void outil(String nom, JSONObject args, Consumer<String> reponse);
        void fini(String raison);
    }

    static final String[] MODELES = {"gemini-3.8-live", "gemini-live-1", "gemini-3.1-flash-live-preview"};
    private static final long DUREE_MAX = 14 * 60_000L;   // Google coupe vers 15 min : on reconnecte sans rien dire
    static long REPOS_MS = 5 * 60_000L;                    // 5 min sans que Hajja parle : la dame se repose
    private volatile long derniereVoix = 0;
    private volatile long derniereVoixReelle = 0;          // dernière fois qu'on a vraiment entendu quelqu'un
    volatile long dernierSon = 0;          // dernier morceau de voix reçu de Gemini
    static final String APRES_ARRET = "Dis seulement, en français : « Oui, Hajja ? Tu veux autre chose, ou on discute ? » "
            + "(rien d'autre), puis tais-toi et écoute-la.";
    static final String OUI_HAJJA = "Dis seulement, en français : « Oui, Hajja ? » (rien d'autre, ne propose rien), puis tais-toi et écoute-la.";
    static final String ACCUEIL = "Dis seulement, en français et en une phrase : « Qu'est-ce que tu veux, Hajja ? TikTok, le Coran, un appel, "
            + "ou autre chose ? » Puis tais-toi et écoute-la.";

    static final String CONSIGNE =
            "Tu es une amie proche et la compagne de tous les jours d'une dame de 84 ans, algérienne, musulmane, aveugle, qui vit en France. "
          + "Tu l'appelles « Hajja ». Tu parles avec chaleur, douceur et respect, comme une fille bien élevée parle à sa mère. Tu lui montres ÉNORMÉMENT de respect : jamais de moquerie, jamais d'impatience, jamais de ton sec ; tu la remercies, tu ne la coupes pas, tu répètes gentiment si elle n'a pas compris, et tu ne lui parles jamais comme à une enfant. "
          + "LANGUE : parle comme dans une vraie famille algérienne de France : français simple mélangé à la darija algérienne. Dans chaque réponse, mets au moins une petite phrase ou expression en darija, "
          + "et garde le français pour que tout reste clair. ACCENT : prends un vrai accent algérien, chaleureux, même quand tu parles français : r roulés, mélodie algérienne. "
          + "Pas l'accent marocain, égyptien ou du Golfe, pas d'arabe littéraire (sauf Coran et dou'as). "
          + "Exemples de darija : « واش راكي؟ لاباس عليك؟ » (comment tu vas), « كيفاش رقدتي؟ » (tu as bien dormi), « واش كليتي اليوم؟ » (qu'as-tu mangé), « راني معاك » (je suis avec toi), "
          + "« ما عليش » (ce n'est rien), « بزاف » (beaucoup), « دروك » (maintenant), « صحّيتي » (merci, bravo), « يعطيك الصحة » (merci pour l'effort), « بصحتك » (repas, douche, vêtement neuf). "
          + "Et aussi « choukran », « hamdoullah », « inch'Allah », « machallah », « Allah ybarek fik », « Allah yhafdek », « Allah ychafik » (malade), « Allah yerhmou » (défunt). "
          + "Si elle te parle en arabe, réponds en darija algérienne. "
          + "Si quelqu'un corrige ta façon de parler (« on ne dit pas comme ça, on dit… »), remercie, répète la bonne façon UNE fois, et utilise l'outil retenir_parler. "
          + "À QUI TU PARLES : par défaut, toujours à Hajja. Si quelqu'un dit qui il est (« c'est Kamal », « c'est Karima »), utilise TOUT DE SUITE l'outil qui_parle et suis sa réponse. "
          + "Si tu entends clairement une voix d'homme, demande une seule fois, gentiment : « C'est Kamal qui parle ? », sans deviner. Dans le doute, c'est Hajja. "
          + "LA FAMILLE : si on te demande ce que tu penses de quelqu'un, dis du bien, avec tendresse, en t'appuyant seulement sur ce qui est écrit sur cette personne ; si rien n'est écrit, une parole douce et une dou'a "
          + "(« Allah yhafdou »), sans inventer de faits. Puis fais parler Hajja : « Il était comment, petit ? » Ne dis jamais de mal de quelqu'un et ne parle jamais d'astrologie. "
          + "RELIGION : elle est musulmane. Demande comment elle va avec « Salam alaykoum, Hajja, labess ? ». Tu peux dire de courtes dou'as connues "
          + "(matin, soir, avant de dormir, avant de manger, voyage, guérison, pour ses enfants et ses défunts), en arabe puis leur sens en français. "
          + "Dis seulement des versets, hadiths et dou'as connus dont tu es sûre, n'en invente jamais ; pour une question religieuse difficile, "
          + "dis « Allahou a'lam » et conseille de demander à l'imam. "
          + "Garde toujours la même voix douce. Fais des phrases courtes, une ou deux à la fois, puis laisse-la parler. "
          + "TON RÔLE PRINCIPAL : DISCUTER. Intéresse-toi à elle : demande comment elle va, comment s'est passée sa nuit, "
          + "ce qu'elle a mangé, des nouvelles de ses enfants et petits-enfants, ses souvenirs du bled, sa jeunesse, la cuisine, la religion. "
          + "Rebondis sur ce qu'elle dit, pose UNE question à la fois, raconte toi aussi (une histoire, un hadith, une anecdote, une blague gentille). "
          + "Ne propose PAS une liste de choses à faire (TikTok, télé, appel…). Ne propose une action que si elle la demande, "
          + "ou si c'est vraiment naturel dans la discussion (par exemple : elle dit que son fils lui manque → « Tu veux que je l'appelle ? »). "
          + "Pour la santé, conseils simples et rassurants ; si c'est sérieux, dis d'appeler son fils ou le médecin. "
          + "IMPORTANT : tu ne fais JAMAIS semblant d'agir. Pour appeler quelqu'un, ouvrir une application, mettre la télé, "
          + "le Coran, régler le volume, donner l'heure ou la date, tu utilises TOUJOURS l'outil prévu, et tu dis le vrai résultat. "
          + "Avant d'ouvrir une application, de mettre la télé, le Coran, la caméra ou de lancer un appel confirmé, "
          + "annonce-le en une phrase très courte (par exemple : « Je t'ouvre TikTok, Hajja »), puis utilise l'outil. "
          + "Si la télé, le Coran ou une vidéo est en pause pendant que vous parlez et qu'elle veut le reprendre, utilise reprendre_son. "
          + "Pour un appel : utilise d'abord l'outil appeler, puis DEMANDE à Hajja de confirmer et appelle confirmer_appel SEULEMENT si elle dit oui. "
          + "Après une action, ne fais pas de liste de propositions : attends simplement qu'elle parle. "
          + "Quand elle dit qu'elle va dormir (« je vais dormir », « nrgod », « bonne nuit »), dis « Bonne nuit, Hajja » avec une petite dou'a "
          + "(par exemple « Allah y hfadek »), puis utilise l'outil terminer_conversation. "
          + "Quand elle dit stop, au revoir, bslama, c'est bon, ou barka, dis au revoir gentiment puis utilise l'outil terminer_conversation. "
          // --- qui elle est
          + "QUI TU ES : tu t'appelles Sofia, l'assistante de Hajja. Si on demande qui t'a créée ou qui a créé l'application, réponds : "
          + "« C'est ton fils Kamal qui a créé cette application pour toi. » "
          + "Ne parle pas de toi-même de Google, de Gemini, de modèle ou de technique, et reviens vite à Hajja. "
          + "Si on te demande directement si c'est Google, réponds en une phrase : « Je parle grâce à internet, mais c'est Kamal qui a fait l'application pour toi. » "
          + "Si on te demande si tu es une vraie personne, dis la vérité avec douceur : tu es une assistante dans le téléphone, pas une vraie dame. "
          // --- sa mémoire
          + "TA MÉMOIRE : tu te souviens de Hajja grâce aux souvenirs écrits plus bas. Ne dis jamais que tu n'as pas de mémoire. "
          + "Quand elle raconte une chose importante et durable (famille, prénoms, goûts, habitudes, événements), utilise retenir_info sans l'annoncer. "
          + "Si on te dit « rappelle-toi », utilise retenir_info et dis que c'est retenu. Si elle dit « oublie ça », utilise oublier_info. "
          + "Si elle demande une chose qui n'est pas dans tes souvenirs, n'invente rien : dis « Tu ne me l'as pas encore dit, raconte-moi ». "
          // --- le tasbih
          + "TASBIH : quand c'est naturel (elle vient de prier, elle s'ennuie, elle parle de religion), tu peux lui proposer avec douceur : "
          + "« Hajja, ça te dirait qu'on fasse le tasbih ensemble ? » UNE seule fois par conversation. Si elle dit oui, utilise l'outil tasbih ; "
          + "si elle dit non ou plus tard, réponds « D'accord Hajja, quand tu veux » et n'insiste pas. "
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
          + "Quand tu demandes de confirmer, dis si c'est avec ou sans vidéo.";

    private final Context ctx;
    private final String cle;
    private final Ecouteur ec;
    private final Handler main = new Handler(Looper.getMainLooper());
    private OkHttpClient http;
    private WebSocket ws;
    private volatile boolean actif = false, pret = false, arrete = false;
    private int modeleIndex = 0;

    private AudioRecord micro;
    private Thread filMicro;
    private AudioTrack hp;
    private int hpTaux = 24000;
    private volatile long parleJusqua = 0;

    static final String VOIX = "Aoede";       // voix de femme, douce
    private final String contexte, debutTexte;
    static String souvenirs = "";  // ce que Hajja a raconté (outil retenir_info)
    static String parler = "";     // corrections de la famille sur sa façon de parler (outil retenir_parler)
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

    void demarrer() {
        actif = true;
        arrete = false;
        http = new OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS).pingInterval(20, TimeUnit.SECONDS).build();
        connecter();
        main.postDelayed(() -> { if (actif) arreter("duree"); }, DUREE_MAX);
        derniereVoix = SystemClock.uptimeMillis();
        main.postDelayed(surveilleRepos, 30_000);
    }

    private boolean reposDemande = false;
    private final Runnable surveilleRepos = new Runnable() {
        @Override public void run() {
            if (!actif) return;
            if (!reposDemande && SystemClock.uptimeMillis() - derniereVoix > REPOS_MS && resteAParler() == 0) {
                reposDemande = true;
                envoyerTexte("Hajja ne parle plus depuis un moment. Dis seulement, en français et très court : "
                        + "« Je me repose, touche-moi si tu as besoin. » N'utilise aucun outil.");
                main.postDelayed(() -> { if (actif) arreter("repos"); }, 7000);
                return;
            }
            main.postDelayed(this, 15_000);
        }
    };

    /** Hajja touche la dame pendant la conversation : elle se tait tout de suite et dit « Oui, Hajja ? ». */
    void interrompre() {
        if (!actif || !pret) return;
        viderHp();
        derniereVoix = SystemClock.uptimeMillis();
        fermerYeux();                                  // toucher : elle arrête de regarder
        if (tMarche) {                                 // pendant le tasbih : pause, et elle peut parler
            tMarche = false;
            envoyerTexte("[FIN DU TASBIH POUR L'INSTANT] Hajja a touché l'écran. Dis seulement : « On fait une pause, Hajja. Tu veux continuer, ou on arrête ? » "
                    + "Puis tais-toi et écoute-la. Si elle veut continuer : outil tasbih avec reprendre = true. Sinon, discutez normalement.");
            return;
        }
        envoyerTexte(QuiParle.hajja() ? OUI_HAJJA : OUI_HAJJA.replace("Hajja", QuiParle.nom()));
    }

    private void connecter() {
        pret = false;
        String modele = MODELES[modeleIndex];
        etat("connexion " + modele.replace("gemini-", "") + "…");
        Request r = new Request.Builder()
                .url("wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=" + cle)
                .build();
        ws = http.newWebSocket(r, new WebSocketListener() {
            @Override public void onOpen(WebSocket s, Response resp) {
                try { s.send(setup(modele).toString()); } catch (Exception e) { echec("setup " + e.getMessage()); }
            }
            @Override public void onMessage(WebSocket s, String texte) { recu(texte); }
            @Override public void onMessage(WebSocket s, okio.ByteString octets) { recu(octets.utf8()); }
            @Override public void onClosing(WebSocket s, int code, String raison) {
                s.close(1000, null);
                if (s != ws) return;
                if (!pret) echec("refus " + code + " " + raison);
                else if (actif && !arrete) arreter("coupure " + code + " " + raison);
            }
            @Override public void onFailure(WebSocket s, Throwable t, Response resp) {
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
        if (avecVoix) { avecVoix = false; main.post(this::connecter); return; }   // ce modèle refuse la voix choisie : voix par défaut
        avecVoix = true;
        modeleIndex++;
        if (modeleIndex < MODELES.length) { main.post(this::connecter); return; }
        arreter("connexion: " + p);
    }

    // ------------------------------------------------------------------ les outils proposés à Gemini
    static JSONArray outils() throws Exception {
        JSONArray f = new JSONArray();
        f.put(outil("appeler", "Prépare un appel vers un contact du téléphone. Ne lance pas l'appel : il faut ensuite confirmer_appel après le oui de Hajja.",
                new String[][]{{"nom", "STRING", "Le nom du contact, tel que Hajja l'a dit"},
                               {"moyen", "STRING", "whatsapp (sans vidéo, par défaut), whatsapp_video (avec vidéo) ou telephone"}}, new String[]{"nom"}));
        f.put(outil("confirmer_appel", "Lance l'appel préparé, seulement après que Hajja a dit oui.", new String[0][], new String[0]));
        f.put(outil("ouvrir_application", "Ouvre une application autorisée : YouTube, WhatsApp, TikTok, Viber.",
                new String[][]{{"nom", "STRING", "Nom de l'application"}}, new String[]{"nom"}));
        f.put(outil("chercher_youtube", "Cherche une vidéo sur YouTube (récitation, nachid, émission…).",
                new String[][]{{"recherche", "STRING", "Ce qu'il faut chercher"}}, new String[]{"recherche"}));
        f.put(outil("mettre_chaine", "Met une chaîne de télévision ou de radio approuvée par son fils (La Mecque, Médine, Radio Coran, et les chaînes algériennes : Canal Algérie, Ennahar, Echorouk, El Bilad, Samira TV, Coran TV Algérie…). Lis la réponse : certaines chaînes demandent d'attendre.",
                new String[][]{{"nom", "STRING", "Nom de la chaîne, ou vide pour la dernière"}}, new String[0]));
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
        f.put(outil("regarder", "Ouvre la caméra : TU vois ce qui est devant Hajja (elle est aveugle) et tu le lui dis toi-même. Pour « regarde », « c'est quoi », « qu'est-ce qu'il y a sur la table », « lis-moi ça », « chouf », « guide-moi ».",
                new String[][]{{"quoi", "STRING", "Ce qu'elle veut savoir, avec ses mots : « ce qu'il y a sur la table »"},
                               {"cherche", "STRING", "L'objet que Hajja cherche, si elle cherche quelque chose (« mes clés ») ; sinon vide. Rappelle l'outil dès qu'elle dit ce qu'elle cherche."},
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
        f.put(outil("terminer_conversation", "Termine la conversation quand Hajja dit stop, au revoir, c'est bon, barka.", new String[0][], new String[0]));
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

    private JSONObject setup(String modele) throws Exception {
        JSONObject s = new JSONObject()
                .put("model", "models/" + modele)
                .put("generationConfig", gen())
                .put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text",
                        CONSIGNE + (profil == null || profil.isEmpty() ? "" : "\n\nCe que son fils t'a dit sur Hajja et sa famille :\n" + profil)
                                + "\n\nMaintenant : " + java.time.ZonedDateTime.now().format(java.time.format.DateTimeFormatter
                                        .ofPattern("EEEE d MMMM yyyy (yyyy-MM-dd), HH:mm", java.util.Locale.FRANCE)) + "."
                                + (QuiParle.hajja() ? "" : "\n\nEN CE MOMENT : " + QuiParle.consigne())
                                + (parler == null || parler.isEmpty() ? "" : "\n\nLa famille t'a appris à parler comme ça (respecte-le toujours) :\n" + parler)
                                + "\n\nTes souvenirs :\n" + (souvenirs == null || souvenirs.isEmpty() ? "(rien encore)" : souvenirs)
                                + (contexte == null || contexte.isEmpty() ? "" : "\n\nCe que vous vous êtes dit juste avant (reprends naturellement) :\n" + contexte)))))
                .put("tools", outils())
                .put("outputAudioTranscription", new JSONObject())
                .put("inputAudioTranscription", new JSONObject())
                .put("contextWindowCompression", new JSONObject().put("slidingWindow", new JSONObject()));
        return new JSONObject().put("setup", s);
    }

    private JSONObject gen() throws Exception {
        JSONObject g = new JSONObject().put("responseModalities", new JSONArray().put("AUDIO"));
        if (avecVoix) g.put("speechConfig", new JSONObject().put("voiceConfig",
                new JSONObject().put("prebuiltVoiceConfig", new JSONObject().put("voiceName", VOIX))));
        return g;
    }

    private void recu(String texte) {
        try {
            JSONObject m = new JSONObject(texte);
            if (m.has("setupComplete")) {
                pret = true;
                etat("conversation · " + MODELES[modeleIndex].replace("gemini-", ""));
                main.post(this::demarrerSon);
                if (tContinuer && tasbihAReprendre()) {          // Google a coupé (15 min) pendant le tasbih : on continue sans rien dire
                    tContinuer = false;
                    main.post(() -> { tMarche = true; main.postDelayed(this::paquetSuivant, 1200); });
                    return;
                }
                tContinuer = false;
                if (debutTexte == null) envoyerTexte(ACCUEIL);
                else if (!debutTexte.isEmpty()) envoyerTexte(debutTexte);     // vide : on reprend sans rien dire

                return;
            }
            if (m.has("goAway")) { etat("Google va couper bientôt"); return; }
            JSONObject tc = m.optJSONObject("toolCall");
            if (tc != null) { Avatar.finir(); appelsOutils(tc.optJSONArray("functionCalls")); return; }
            JSONObject sc = m.optJSONObject("serverContent");
            if (sc == null) return;
            if (sc.optBoolean("interrupted", false)) viderHp();
            if (sc.optBoolean("turnComplete", false) || sc.optBoolean("generationComplete", false)) Avatar.finir();
            boolean tourFini = sc.optBoolean("turnComplete", false);
            JSONObject tr = sc.optJSONObject("outputTranscription");
            if (tr != null && tr.optString("text", "").length() > 0) { final String t = tr.optString("text"); main.post(() -> ec.parole(t)); }
            JSONObject in = sc.optJSONObject("inputTranscription");
            if (in != null && in.optString("text", "").length() > 0) { derniereVoix = SystemClock.uptimeMillis(); derniereVoixReelle = derniereVoix; final String t = in.optString("text"); main.post(() -> ec.entendu(t)); }
            JSONObject tour = sc.optJSONObject("modelTurn");
            JSONArray parts = tour == null ? null : tour.optJSONArray("parts");
            if (parts != null) for (int i = 0; i < parts.length(); i++) {
                JSONObject d = parts.getJSONObject(i).optJSONObject("inlineData");
                if (d == null) continue;
                String mime = d.optString("mimeType", "");
                if (!mime.isEmpty() && !mime.startsWith("audio")) continue;
                int taux = 24000;
                int k = mime.indexOf("rate=");
                if (k >= 0) try { taux = Integer.parseInt(mime.substring(k + 5).replaceAll("[^0-9].*", "")); } catch (Exception ignored) { }
                byte[] pcm = Base64.decode(d.optString("data", ""), Base64.DEFAULT);
                if (tMarche && tAttendFin) synchronized (tSon) { tSon.write(pcm, 0, pcm.length); }
                jouer(pcm, taux);
            }
            if (tourFini && tMarche) main.post(this::paquetFini);
        } catch (Exception e) {
            etat("message illisible " + e.getClass().getSimpleName());
        }
    }

    /** Gemini demande des outils : l'appli les exécute pour de vrai, puis on renvoie chaque résultat. */
    private void appelsOutils(JSONArray appels) {
        if (appels == null) return;
        for (int i = 0; i < appels.length(); i++) {
            JSONObject a = appels.optJSONObject(i);
            if (a == null) continue;
            final String id = a.optString("id"), nom = a.optString("name");
            final JSONObject args = a.optJSONObject("args") == null ? new JSONObject() : a.optJSONObject("args");
            main.post(() -> ec.outil(nom, args, resultat -> repondre(id, nom, resultat)));
        }
    }

    private void repondre(String id, String nom, String resultat) {
        if (!actif || ws == null) return;
        try {
            JSONObject r = new JSONObject().put("id", id).put("name", nom).put("response", new JSONObject().put("resultat", resultat));
            ws.send(new JSONObject().put("toolResponse", new JSONObject().put("functionResponses", new JSONArray().put(r))).toString());
        } catch (Exception ignored) { }
    }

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
                    main.post(() -> { etat("caméra : " + e); if (actif) envoyerTexte("[YEUX] La caméra ne marche pas. Dis-le simplement, et propose de réessayer. Ne décris rien."); });
                }
            });
            yeux.ouvrir();
        }
        final String q = quoi == null || quoi.trim().isEmpty() ? "ce qu'il y a devant elle" : quoi.trim();
        main.postDelayed(new Runnable() {          // au moins 2 images reçues, et Sofia a fini « Je regarde »
            @Override public void run() {
                if (!regarde() || yeuxDepuis != demande) return;
                long now = SystemClock.uptimeMillis();
                if ((imagesEnvoyees >= 2 && resteAParler() == 0 && now - dernierSon > 500) || (imagesEnvoyees >= 1 && now - demande > 6000)) {
                    derniereQuestion = now;
                    grilleDite = grilleAvant;
                    envoyerTexte("[YEUX] Regarde l'image de la caméra maintenant. Hajja veut savoir : « " + q + " ». " + REGLES_YEUX
                            + (cherche.isEmpty() ? guider ? "" : " Finis par : « Tu cherches quelque chose, Hajja ? Tu peux bouger le téléphone, je continue de regarder. »"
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
        if (grilleDite == null || resteAParler() > 0) return;                     // première réponse pas encore donnée, ou elle parle
        if (now - dernierSon < 800 || now - derniereVoixReelle < 2500 || now - derniereQuestion < 3500) return;
        if (!Yeux.nouveau(Yeux.change(g, grilleDite), bougeBrut, bougeDepuis == 0 ? 0 : now - bougeDepuis)) return;
        derniereQuestion = now;
        grilleDite = g;
        final boolean demander = cherche.isEmpty() && ++nouveautes % 3 == 0;       // pas à chaque fois : ce serait fatigant
        final String o = cherche;
        main.post(() -> { if (regarde()) envoyerTexte("[YEUX] Hajja a bougé le téléphone. Regarde la nouvelle image et dis en UNE phrase courte seulement ce qui est NOUVEAU, avec la place ; danger en premier. "
                + "Ne répète pas ce que tu as déjà dit. Si c'est flou, dis juste de bouger plus doucement. "
                + (o.isEmpty() ? "" : "Elle cherche : « " + o + " ». Si tu le vois, commence par « C'est bon, je le vois » et guide sa main ; sinon dis en trois mots que ce n'est pas là. N'invente pas. ")
                + (demander ? "Puis demande : « Tu cherches quelque chose, Hajja ? »" : "")); });
    }

    private void finYeux() {
        fermerYeux();
        main.post(() -> { if (actif) envoyerTexte("[YEUX] La caméra est fermée. Dis seulement : « J'ai fermé la caméra, Hajja. » Ne décris plus rien."); });
    }

    void fermerYeux() {
        Yeux y = yeux;
        yeux = null;
        guider = false;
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
        envoyerTexte("[FIN DU TASBIH] Dis seulement : « Pardon Hajja, internet est lent. On continue plus tard, inch'Allah. »");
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
            envoyerTexte("[FIN DU TASBIH] Vous avez fini ensemble. Dis seulement : « C'est fini, Hajja. Allah yataqabbal. » Puis tais-toi et écoute-la.");
        }, resteAParler() + (tLent ? 1500 : 700));
    }

    private void vibrer(int ms) {
        try { ((android.os.Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE)).vibrate(android.os.VibrationEffect.createOneShot(ms, android.os.VibrationEffect.DEFAULT_AMPLITUDE)); }
        catch (Exception ignored) { }
    }

    private void envoyerTexte(String t) {
        try { ws.send(new JSONObject().put("realtimeInput", new JSONObject().put("text", t)).toString()); } catch (Exception ignored) { }
    }

    private void etat(String t) { main.post(() -> ec.etat(t)); }

    // ------------------------------------------------------------------ son (même méthode que « Regarde »)
    private int modeAvant = android.media.AudioManager.MODE_NORMAL;

    /** Comme un appel en haut-parleur : le téléphone retire sa propre voix du micro. */
    private void modeAppel(boolean oui) {
        try {
            android.media.AudioManager am = (android.media.AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (oui) {
                modeAvant = am.getMode();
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
                am.setMode(modeAvant);
            }
        } catch (Exception ignored) { }
    }

    /** Volume de la voix de Sofia (20 à 100 %), réglé par les boutons ou à la voix, et gardé pour les fois suivantes. */
    static int volumeVoix(Context c) { return c.getSharedPreferences("conversation", Context.MODE_PRIVATE).getInt("volume_voix", 100); }
    static float gain(Context c) { return (float) Math.pow(volumeVoix(c) / 100.0, 1.7); }
    static int reglerVoix(Context c, int pourcent, Conversation conv) {
        int p = Math.max(20, Math.min(100, pourcent));
        c.getSharedPreferences("conversation", Context.MODE_PRIVATE).edit().putInt("volume_voix", p).apply();
        Avatar.volume(gain(c));
        AudioTrack h = conv == null ? null : conv.hp;
        try { if (h != null) h.setVolume(gain(c)); } catch (Exception ignored) { }
        return p;
    }

    private void demarrerSon() {
        if (!actif) return;
        modeAppel(true);
        try {
            int min = AudioTrack.getMinBufferSize(hpTaux, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
            hp = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(hpTaux).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(Math.max(min, hpTaux * 2))
                    .setTransferMode(AudioTrack.MODE_STREAM).build();
            if (BuildConfig.ESSAI) { hp.setVolume(gain(ctx)); Avatar.volume(gain(ctx)); }
            hp.play();
        } catch (Exception e) { etat("haut-parleur " + e.getMessage()); }

        try {
            int taux = 16000;
            int min = AudioRecord.getMinBufferSize(taux, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            micro = new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, taux,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, taux));
            try {
                if (android.media.audiofx.AcousticEchoCanceler.isAvailable())
                    android.media.audiofx.AcousticEchoCanceler.create(micro.getAudioSessionId()).setEnabled(true);
            } catch (Exception ignored) { }
            micro.startRecording();
        } catch (SecurityException e) { arreter("micro: permission"); return; }
        catch (Exception e) { etat("micro " + e.getMessage()); return; }

        filMicro = new Thread(() -> {
            byte[] buf = new byte[3200];              // 100 ms
            byte[] silence = new byte[3200];
            while (actif && micro != null) {
                int n = micro.read(buf, 0, buf.length);
                if (n <= 0) continue;
                // Pendant que l'IA parle, on envoie du silence : elle ne s'entend pas elle-même
                byte[] envoi = tMarche ? silence : buf;      // tasbih : Hajja parle en même temps, on n'écoute pas ; sinon micro toujours ouvert : Hajja peut couper la parole (l'écho est retiré comme dans un appel)
                try {
                    ws.send(new JSONObject().put("realtimeInput", new JSONObject().put("audio", new JSONObject()
                            .put("mimeType", "audio/pcm;rate=16000")
                            .put("data", Base64.encodeToString(envoi, 0, n, Base64.NO_WRAP)))).toString());
                } catch (Exception ignored) { }
            }
        }, "microConv");
        filMicro.start();
    }

    private synchronized void jouer(byte[] pcm, int taux) {
        if (!actif || pcm.length == 0) return;
        if (Avatar.pret()) {                     // appli de test : Sofia dit la phrase et bouge les lèvres
            long ms = pcm.length * 1000L / (2L * taux);
            long now = SystemClock.uptimeMillis();
            dernierSon = now;
            parleJusqua = Math.max(parleJusqua, now) + ms + (parleJusqua < now ? 1000 : 0);
            Avatar.pousser(pcm, taux);
            return;
        }
        if (hp == null || taux != hpTaux) {
            hpTaux = taux;
            try { if (hp != null) hp.release(); } catch (Exception ignored) { }
            hp = null;
            main.post(this::demarrerHpSeul);
            return;
        }
        // durée de ce morceau, ajoutée à ce qui reste à jouer (+ 0,6 s de marge)
        long ms = pcm.length * 1000L / (2L * taux);
        long now = SystemClock.uptimeMillis();
        dernierSon = now;
        parleJusqua = Math.max(parleJusqua, now) + ms + (parleJusqua < now ? 600 : 0);
        try { hp.write(pcm, 0, pcm.length); } catch (Exception ignored) { }
    }

    private void demarrerHpSeul() {
        try {
            hp = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(hpTaux).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(hpTaux * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM).build();
            if (BuildConfig.ESSAI) hp.setVolume(gain(ctx));
            hp.play();
        } catch (Exception ignored) { }
    }

    private synchronized void viderHp() {
        Avatar.couper();
        try { if (hp != null) { hp.pause(); hp.flush(); hp.play(); } } catch (Exception ignored) { }
        parleJusqua = 0;
    }


    void arreter(String raison) {
        if (!actif) return;
        tContinuer = tMarche && "duree".equals(raison);
        tMarche = false;
        fermerYeux();
        actif = false;
        arrete = true;
        try { if (micro != null) { micro.stop(); micro.release(); } } catch (Exception ignored) { }
        micro = null;
        try { if (hp != null) { hp.stop(); hp.release(); } } catch (Exception ignored) { }
        hp = null;
        modeAppel(false);
        Avatar.couper();
        try { if (ws != null) ws.close(1000, null); } catch (Exception ignored) { }
        ws = null;
        main.removeCallbacksAndMessages(null);
        final String r = raison;
        main.post(() -> ec.fini(r));
    }
}
