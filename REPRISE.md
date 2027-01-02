# Reprise du projet (24 décembre 2026)

Notes techniques pour continuer dans une nouvelle discussion. Rien de personnel ici : ce dépôt est public.

## État
- Dernière version publiée : **Nour 100** = release `v200` = commit `391355e` de `main`. Rien n'est en attente.
- Secours : Nour 99 = `v199` ; avant : 96 = `v196` (97 et 98 : mer transparente, une demande mal comprise, annulée).
- Liens : `releases/latest/download/Maman-TEST-Gemini.apk` (toujours la dernière), `releases/download/v121/Maman-TEST-Gemini.apk` (35).
- Pas encore essayé sur un vrai téléphone : fluidité du décor (carte graphique), vrai WhatsApp, vraie télé DZ TV, vrais appels.

## Deux applis, un seul code
- `fr.maman.vocal` : l'ancienne « Assistant Maman » v1.78 (type `debug`). Depuis la version 50 elle n'est plus publiée : Nour (`fr.maman.vocal.essai`, type `essai`) est la seule application. Le type `debug` sert encore aux tests automatiques et à Lint, donc on garde `BuildConfig.ESSAI`.
- `fr.maman.vocal.essai` : « Maman TEST Gemini » (type `essai`). C'est là qu'on travaille. Numéro affiché : « TEST Gemini N » dans `MainActivity`.
- Java natif, minSdk 26, targetSdk 34. Ressources et dessin du logo : `app/src/essai/`.

## Mettre en place un nouvel espace de travail
```
git clone https://github.com/Samylinsky/assistant-maman /home/claude/assistant-maman
cd /home/claude/assistant-maman && git fetch origin audit:audit && git worktree add /home/claude/banc audit
cp /home/claude/banc/outils/*.sh /home/claude/banc/outils/*.py /home/claude/ && mkdir -p /tmp/lg /tmp/jx /home/claude/resultats
```
Il faut l'accès en écriture au dépôt (add_repo, access=push). GraphQL de `gh` est bloqué par endroits : utiliser `gh api` (REST).

## Fabriquer et publier
- Pas de SDK Android ici : la vraie compilation se fait seulement sur GitHub Actions.
- Vérification d'écriture : `javac -proc:none -d /tmp/jx Fichier.java` (ignorer « cannot find symbol », « package does not exist »…), puis `python3 outils/avant.py` (références en avant dans les lambdas de champs, que ce contrôle ne voit pas).
- Les dessins (shaders OpenGL ES 2) : `python3 outils/gl.py` les compile avec la norme WebGL.
- **Pousser sur `main` publie une version** : tests automatiques, Lint (0 erreur obligatoire), puis release `vN`, environ 5 minutes. Ajouter `[skip ci]` dans le message pour ne rien publier. `build.yml` se lance sur toutes les branches qui le contiennent.
- Signature des commits : `git -c user.name=Claude -c user.email=noreply@anthropic.com commit`.
- Après publication : télécharger l'APK, vérifier « TEST Gemini N » dans les `.dex` et la même signature que la version d'avant.

## Banc d'essai (branche `audit`)
- `porter.sh "message" suite1 "suite2~17" …` : copie l'appli en cours, la fabrique et l'essaie sur des téléphones simulés. Sans suffixe : Android 12 ; `~17` : Android 17 ; `#2` : deuxième passage ; `+` : plusieurs suites sur le même téléphone.
- `attendre.sh RUN N` (résultats de l'essai n° N), `journaux.sh RUN [filtre]` (lire sans attendre la fin), `lire.py N`. Dernier essai : n° 43 ; le prochain sera le 44 ou plus.
- Faux WhatsApp, TikTok, DZ TV et faux serveur Gemini dans `audit/faux`. Aucun vrai appel, aucun vrai message.
- Suites utiles : `voile` (chaque image filmée ne montre que Nour), `croix`, `eteint36`, `joue`, `android36`, `echecs`, `vivant36`, `tv`, `tele`, `apercu28`, `batterie`, `quitter`, `personne`, `repete`, `logo`, `dessin`, `sofia`, `actions`, `stress`, `maestro`, `deuxapplis`, `appels` (ancienne appli), `decroche`, `rappels`, `veille`, `reveil`, `ecran`, `fond`, `micro`, `absents`, `limites`, `imprevus`.
- Pour comparer avec une version publiée : enlever `audit/candidat.txt` et mettre son numéro dans `audit/version.txt`.

### Défauts connus, déjà là avant la 36
`youtube` (page d'acceptation), `tiktok-puis-coran` (« reprends » relance TikTok au lieu du Coran), `appeler Leila` (doublons), contacts écrits en arabe (`محمد`, `Mohamed`), `sofia/accueil`, `reveil-ordre` (un ordre dit juste après le rallumage est compris mais la réponse n'est pas dite), `intent-appel`, `eteint-a-l-heure`, `google-muet`, `wifi-sans-internet`, `volume-zero`, `micro-muet`, `appli-tuee`, `telephone-plein` ; ancienne appli : `wa-sans-bouton`, `faux-appel`, `sans-micro`, `sans-acces-*`.
Le téléphone simulé Android 17 coupe parfois un appel tout seul, même sans l'appli (témoin : 5 sur 6 restent). Ce n'est pas un défaut de l'appli.

## Carte du code (`app/src/main/java/fr/maman/vocal/`)
- `MainActivity` : écran, toucher, menus (« administrateur » puis « Sofia et rappels »), outils donnés à Gemini, ouvertures d'applis.
- `Conversation` : discussion Gemini Live (son, outils, mémoire, silence). `Niveau`, `VoixSortie`, `Sons` : voix et petits sons.
- `AppuiWhatsApp` : service d'accessibilité. Appels, WhatsApp, TikTok, DZ TV, boutons de volume, **logo devant les autres applis**.
- `LogoScene`, `LogoEtat`, `LogoRythme` (purs, testés) et `essai/…/LogoVue`, `Avatar` : le logo Nour et le décor.
- `CroixVue`, `Pastille`, `ToujoursDroit`, `AppelVue` : croix, petit rond, image toujours debout, hologramme des appels.
- `Chaines`, `CatalogueTV`, `DzTv`, `SofiaDit` : télé et radio. `CoranLecteur` : Coran. `Tasbih`, `Prieres`, `Bips`, `Rappels*`, `Batterie`, `QuiParle`, `OuiNon`, `Yeux`, `LiveIA`, `VueIA`, `EcouteActivity`, `EcouteService`, `Notifs`.

## Version 100
- L'image du cercle est beaucoup plus transparente : `VOILE` 0.10, `ECLAT` 0.22 (`logo.frag`), 50 sur 255 dans `Avatar`. Pas essayée sur un téléphone.

## Version 99
- L'image complète du cercle est transparente (`VOILE`, `ECLAT` dans `logo.frag` ; image fixe : `Avatar`), ses traits et les lettres d'or restent nets. La mer est exactement celle de 96. Pas essayée sur un téléphone.

## Version 98
- La mer est presque invisible (fin de `mer()` : le ciel à travers, 5 % d'eau, plus de reflet ni de brume brillante à l'horizon ; l'écume de la baleine reste). Pas essayée sur un téléphone.

## Version 97
- La mer est plus transparente dans les 5 décors (fin de `mer()` dans `decor.frag` : le ciel à travers, 34 % d'eau). Pas essayée sur un téléphone.

## Version 96
- Menu « Photo au milieu du cercle » > « Mon image est déjà complète (la choisir) » : `Portrait.garderEntier`, montrée telle quelle sur tout le rond (`logo.frag`, réglage `entier`), sans emblème, sans graduations, sans particules ni comètes dessus.
- Lettres d'or en paillettes : `LettresOr` (minutage, testé), `Lettres` (dessin), `mot.*`, `paillettes.*`, `phrase.webp` (écrite avec la police Amiri, licence OFL). Le prénom se tape dans l'appli ; rien dans le dépôt. Cachées pendant un appel.
- Lumière chaude qui respire et suit la voix, jamais sur le visage (`face`). Pas essayée sur un téléphone ; programmes vérifiés dans une page WebGL seulement.

## Version 95
- Photo au milieu du cercle, choisie dans « administrateur » > « Nour et rappels » > « Photo au milieu du cercle ». `Portrait` (lire, trouver les yeux avec `FaceDetector` d'Android, composer un carré de 1024, garder dans `getNoBackupFilesDir`), `PortraitVue` (déplacer, agrandir). Jamais de photo ni de prénom dans le dépôt, le journal ou les sauvegardes d'Android ; le prénom écrit dans le menu va dans la sauvegarde des réglages (préférence `ecran/portrait_nom`).
- Dessin : `LogoVue.interieur` remplace les images centre, relief, zones quand `Portrait.version` change (ancien et nouveau décor) ; `logo.frag` a le réglage `photo` : pas de déformation ni de grande lumière sur le visage, pas d'onde. Calques : `cercle.webp`, `relief_photo.png`, `zones_photo.png`, tirés du logo. L'image fixe (`Avatar.Fixe`) montre aussi la photo.
- Essayé : seulement le dessin du cercle dans un navigateur (WebGL). Pas essayé sur un téléphone.

## Version 94
- Le nom dès la première sonnerie (demande après essai de la 93, sur WhatsApp). Avant : vérification toutes les 800 ms, nouvel essai au tour suivant, puis nom écrit en 1,3 s. Maintenant `AppuiWhatsApp.appelArrive()` est appelé dès la notification (`Notifs.onNotificationPosted`), l'état du téléphone, le mode « sonnerie » du son ou l'écran d'appel WhatsApp ; puis recherche toutes les 150 ms pendant 4 s au plus. Nom entier dès la première image.
- L'écran d'appel est lu à part (pas sur le fil principal). Journal : « appel : nom trouvé en N ms (source) », jamais le nom. Le temps part du moment où Nour voit l'appel. Pas essayé sur un téléphone.

## Version 93
- Le nom pendant un appel : `NomDore` (dessin en or, police Playfair Display dans `assets/police`, licence OFL) et `QuiAppelle` (d'où vient le nom : appel lancé par Nour, notification d'appel, numéro donné par Android puis répertoire, écran d'appel). Sans nom : le numéro. Aucune parole. Le nom n'est jamais écrit dans le journal.
- Bande du nom : 140 à 252 dp ; l'hologramme passe en dessous (`AppelVue.debutChemin`). Zones des boutons inchangées.
- Sources : accès aux notifications (WhatsApp), journal d'appels ou notifications (appels normaux). L'image de Nour ne vient que sur les appels qu'elle voit (un appel WhatsApp fait sans elle n'a pas d'image). Pas essayé sur un téléphone.

## Version 92
- « Oui ? » : une fois par appui, dans `bipQuandPret` seulement (Google prêt + micro qui marche). Ouverture toute seule (`Conversation.SEULE`), toucher, message vocal, sans internet : pas de « Oui ». « J'ouvre… », « Je mets… » sans « Oui » devant.
- Vitesse : ligne chauffée d'avance (`Conversation.chauffer`, écran allumé / Nour affichée ; jetée après 50 s ou si le réseau change), `silenceDurationMs` 600 (retiré tout seul si Google le refuse), `CALME_MS` 350, ordre d'appli au milieu d'une discussion 300 ms au lieu de 1500, un ordre coupe la voix de Nour.
- Journal : lignes « vitesse : action lancée N ms après la fin de sa voix » et « autre écran devant N ms… ». But de Samy : environ 2 secondes, comme Siri. Rien de mesuré sur un téléphone.

## Version 91
- Discussion libre : `Conversation.DISCUTER` (vraies réponses à toutes les questions ; un ordre au milieu reste un ordre ; parler d'une chose n'est pas la demander). `ENTRE_EUX` et `Darja.REPONSES` ne demandent plus de se taire au moindre doute ni de répondre court.
- Fin : bouton du côté ou 30 s de silence (nouveau réglage `silence91`, l'ancien `silence60` n'est plus lu). Une phrase pour quelqu'un d'autre en pleine discussion : 20 s au lieu de 6.
- « Oui ? » à l'appui seulement ; après chaque réponse, une petite vibration. Pas de nouvelles du jour ni de météo (pas de recherche internet). Pas essayé sur un téléphone.

## Version 90 (et 89)
- 89 (`v189`, `6705b15`) : sans internet, seulement « Pas d'internet », aussi pour le Coran et les chaînes.
- 90 : « Oui ? » (voix de Nour, `Accueil.OUI_COURT`) remplace la sonnette « tu peux parler » : `Conversation.tuPeuxParler(apresQuestion)`, et `SofiaDit.oui` hors discussion (message vocal, sans internet). Micro muet pendant ce son (`ouiJusqua`).
- Après une question ou après la phrase d'accueil : seulement une petite vibration (sinon « J'appelle… ? — Oui ? » semble une réponse).
- Phrase pas encore préparée : l'ancienne sonnette sert de secours. Pas essayé sur un téléphone.

## Version 88 (31 décembre 2026) : moins de phrases ; pas essayée sur un téléphone
Cinq points acceptés par Samy, en français et en darija (`Darja.PHRASES`, `COURANTES`) :
- Internet : `Darja.SANS_INTERNET` = « Pas d'internet. » partout où elle disait « Il n'y a pas internet… » ou « Pas de connexion internet. Réessayez. ». Gardées : « Je mets le Coran enregistré », « Les chaînes ne marchent pas sans internet ».
- Panne de discussion (`direPanne`, connexion ou coupure) : vibration, puis le téléphone écoute, sans phrase.
- « Gardez le doigt sur l'écran et recommencez » enlevé des erreurs (gardé dans « Bonjour » et pour choisir entre plusieurs contacts).
- « C'est arrêté », « Coran arrêté », « D'accord » : `arreterVoix()` à la place. « Je regarde encore » : enlevé.
- `voixEnregistree` : les vieux enregistrements 2, 3, 4, 5, 12 et 14 ne sont plus joués, ils disaient les phrases longues.

## Version 87 (30 décembre 2026) : « Oui ? » à la place de « Naâm ? » ; pas essayée sur un téléphone, voix pas entendue
- Samy n'aimait pas l'accent de « نْعَمْ؟ ». Même choix (numéro 4), même voix, mot français : `Accueil.OUI_COURT`, `OUI_SEUL`, `ouiBon`. Le reste comme dans la 86.

## Version 86 (30 décembre 2026) : « Naâm ? » tout seul ; pas essayée sur un téléphone, voix pas entendue
- `Accueil.NAAM_SEUL` = 4, cinquième choix de « Quand on appuie sur Nour » (les numéros 0 à 3 ne bougent pas). Texte envoyé : « نْعَمْ؟ », voix Aoede, gardé par `SofiaDit`. Choisi par personne au départ : le réglage d'avant reste.
- `Accueil.naamBon` : 0,25 à 3 s et 10 lettres au plus (`Darja.bonne` refusait sous 0,5 s). Pas encore prêt : le son tout de suite (`sansAttendre`). Sans internet, sauf le premier appui du jour : le son, puis le téléphone écoute.
- `Accueil.peutPreparer` : pour toutes les phrases d'accueil, six essais de suite sans rien de nouveau, puis une heure de pause (limite gratuite de Google).

## Version 84 (30 décembre 2026) : haut-parleur sur un appel normal ; pas essayée sur un téléphone
- Cause, lue dans le Journal de Samy : sur l'écran d'appel de son Samsung (`com.samsung.android.incallui`), le bouton s'appelle « Désactivé, HP, Touche ». On cherchait « haut parleur » ou « speaker ».
- `SonAppel.hp` / `etatBouton` : « HP » reconnu seulement dans l'écran d'appel ; « Activé / Désactivé » lu avant de presser. `hautParleurAllume` : pendant un appel normal, seulement la vraie sortie du son (`sortie()`).
- Si ça échoue encore : accès spécial `MANAGE_ONGOING_CALLS` (une commande adb, une fois) et un `InCallService` sans écran.

## Version 83 (30 décembre 2026) : le scroll ; pas essayée sur un téléphone
- TikTok : `demanderSuivante` demande à la liste verticale (`ACTION_SCROLL_FORWARD/BACKWARD`, `trouverListe`), vérifie qu'elle a bougé (`typeViewScrolled`, `defileA`), sinon le geste d'avant (`glisserDerriere`). Au moindre doute sur le sens de la liste : le geste (une liste de côté mène aux profils). La liste qui bouge après un geste est retenue (`aDefile`). On ne sait pas si TikTok accepte : lignes du Journal « demandée à TikTok », « TikTok n'a pas bougé », « TikTok ne répond pas ».
- « Chemsou » et recherches : `glisserDoigt`. Avant que la première vidéo soit touchée (25 s au plus), un scroll ne fait que vibrer ; après, il arrête les touchers automatiques ; si la page des résultats est encore là, il ouvre la première vidéo.
- Télé : `Pouce` (vitre de DZ TV et écran de Nour) remplace `onFling` ; la vitre reste pendant un changement de chaîne.

## Version 82 (30 décembre 2026) : le nom de chaque chaîne ; pas essayée sur un téléphone
- Avant, `dire` se taisait dès que Google marchait (`voixSofia`) : au zap, le nom était seulement écrit. À l'ouverture par « chaîne algérienne » : maintenant « Voilà Canal Algérie, Hajja. » au lieu de « Voilà les chaînes algériennes ».
- `MainActivity.direNomChaine` : le nom seul, tout de suite. DZ TV : on attend que l'ancienne chaîne se taise (1,2 s au plus). Flux direct : muet le temps du nom. Un deuxième essai de la même chaîne ne le redit pas (`memeChaine`).
- `SofiaDit.nomsSeuls`, `CatalogueTV.nomDit` : noms préparés d'avance (`preparerPhrases`), et les deux voisines à chaque zap.

## Version 81 (30 décembre 2026) : décrocher WhatsApp ; pas essayée sur un téléphone
- Samy : l'image « Décroche Maman » apparaît, on touche, WhatsApp ne décroche pas (téléphone déverrouillé). Le code n'avait pas changé depuis le 24/12 ; cause exacte pas prouvée. L'ancien code croyait l'appui réussi sans vérifier.
- `decrocherWhatsApp(pas)` : bouton de la notification (`Notifs.repondreWhatsApp`), bouton à l'écran, vrai toucher, grand écran ouvert, son bouton, glissement. Entre chaque : `whatsappSonneEncore`. Si tout rate : longue vibration, l'image s'en va, Journal « décrocher WhatsApp : RATÉ » avec ce qui a été vu.
- `Notifs.whatsapp()` : SONNE / EN_COURS d'après la notification (« Répondre » ET « Refuser », jamais un message).
- `boutonCote` : ça sonne = décrocher (normal aussi) ; pendant l'appel : rien.
- `appelPourSon` : le haut-parleur tout seul marche aussi sur un appel WhatsApp pris ou lancé sans Nour. Son image ne vient toujours que sur ses appels à elle.

## Version 80 (30 décembre 2026) : « Hajja » écrit « الحَاجَّة » partout ; ni écoutée, ni essayée sur un téléphone
- La voix disait « harga ». L'écriture avec voyelles (`Arabe.HAJJA`), choisie à l'oreille pour l'essai 52, n'était pas dans `main`. Ne plus jamais l'écrire sans voyelles.
- `Arabe.titre` : le prénom tapé « Hadja », « el Hajja », « الحاجة »… redevient « Hajja ». `Arabe.famille` : pareil dans les textes écrits par la famille. Les noms des contacts ne changent pas.
- `SofiaDit.envoyee` : le son gardé porte le nom du texte envoyé, donc les anciennes phrases sont refaites toutes seules.

## Version 79 (30 décembre 2026) : un appui sur le bouton du côté ferme toujours Nour ; pas essayée sur un téléphone
- Demande : l'appui coupe Nour tout de suite, qu'elle salue, pose sa question, écoute ou agisse ; l'appui suivant la rouvre. Remplace « un appui pendant la question la répète » (`redemander` est enlevé).
- `AppuiWhatsApp.boutonCote` : le même appui reçu deux fois en moins de 500 ms ne compte qu'une fois ; une action qui part est arrêtée, sauf un appel déjà lancé (vibration seulement) ; pendant un appel, rien.
- `MainActivity.toutFermer` coupe toutes ses voix (`couperVoix`) et annule une ouverture en cours (`ouverture`).

## Version 78 (30 décembre 2026) : le mot « Nour » n'est plus attendu ; pas faite dans la même discussion que les autres
- `Veille`, `VeilleService`, `MotNour`, les modèles et onnxruntime sont enlevés (toujours dans `v177`). Un doigt gardé posé 1 s (2 au choix dans le menu) ouvre Nour (`Appui.java`) ; un toucher court ne l'ouvre plus.

## Version 77 (29 décembre 2026) : haut-parleur automatique pendant les appels ; pas essayée sur un téléphone
- `SonAppel.java` (décision) et `AppuiWhatsApp.suivreOreille` (toutes les 250 ms pendant un appel) : capteur libre 0,7 s = haut-parleur, couvert 0,7 s = écouteur. Le changement passe par `reglage`, comme le bouton, sans vibration.
- Rien si un casque, une voiture ou un appareil auditif est branché. Deux essais au plus par position. Si quelqu'un appuie sur le bouton haut-parleur, son choix reste jusqu'au prochain mouvement vers l'oreille ou de l'oreille.
- `joue` protège aussi quand le haut-parleur est allumé : la joue arrive avant que le son change, elle raccrochait.
- `sonSuivi` : si le bouton a changé mais qu'Android dit le contraire, on croit le bouton (sinon on l'éteindrait au tour suivant).
- Journal : « tout seul : haut-parleur allumé / éteint (moyen) », « RATÉ » et les boutons vus.

## Version 76 (29 décembre 2026) : volume + et − seulement pour le son ; pas essayée sur un téléphone
- Nour ne reçoit plus les touches : `app/src/essai/res/xml/appui_whatsapp.xml` n'a plus le filtre des touches (celui de `main` le garde pour l'autre appli). Ne pas le remettre.
- Partis avec : volume + tenu (ouvrir, fermer, haut-parleur), volume − tenu (tout arrêter, micro), volume − deux fois, les deux ensemble. Remplacés par le bouton du côté, et l'écran pendant un appel.
- La voix de Nour a son propre réglage (`volume_voix`), que les boutons baissaient : remis à 100 une seule fois (`Conversation.voixAuMaximum`). « Plus fort » à la voix marche toujours.

## Version 75 (29 décembre 2026) : « Chemsou » = ses vidéos drôles ; pas essayée sur un téléphone
- Le compte TikTok de la 74 est abandonné (trop sérieux). « Chemsou » : TikTok repart de l'accueil, recherche `Cheikh.DROLE`, première vidéo de l'onglet Vidéos (`AppuiWhatsApp.chercherCheikh`).
- `passerPhotos` : si TikTok affiche « Photo », on glisse à la suivante ; dès qu'une vidéo joue, plus rien n'est touché.
- « Chemsou » avec un sujet : `Cheikh.RECHERCHE` (nom complet) et le sujet.

## Version 74 (29 décembre 2026) : « Chemsou » ; pas essayée sur un téléphone
- `Cheikh.java` : reconnaît son nom (français, arabe, formes mal écrites) quand c'est toute la phrase ; « appelle Chemsou » reste un appel. Outil `cheikh_chemsou`.
- `AppuiWhatsApp.compteTiktok` : ouvre `tiktok.com/@chemseddine_aljazairi`, cherche la première case de la grille (`Cheikh.estCase` : un tiers de la largeur, à gauche), attend que Nour ait fini sa phrase, touche la case, vérifie qu'il y a du son. Sinon TikTok repart de l'accueil et la recherche habituelle cherche son nom complet en arabe.
- Recherche TikTok en arabe : la suggestion n'est plus comparée (le texte arabe devenait vide et n'importe quel texte non latin était touché).
- Compte trouvé par une recherche web ; on ne sait pas s'il est officiel. Pour en changer : `Cheikh.COMPTE`.
- Journal : lignes « Chemsou : … ».

## Version 73 (29 décembre 2026) : bouton du côté, darja, réponses courtes ; pas essayée sur un téléphone
- Bouton du côté gardé appuyé : `CoteActivity` (manifeste `essai`, action ASSIST), donc Nour est proposée comme assistant numérique. Volontairement PAS de VoiceInteractionService : Android exigerait un service de reconnaissance qui remplacerait celui du téléphone. À régler à la main (menu « Bouton du côté »).
- `AppuiWhatsApp.boutonCote` : ouvre ; pendant la question, la redit (`Conversation.redemander`, aussi avec volume +) ; sinon ferme, arrête ce que Nour avait mis et montre l'écran normal. Pendant un appel : rien. Volume + : comme en 72.
- `Darja.java` : chaque phrase de l'application garde son texte français comme clé ; `SofiaDit.dits` donne ce qui est vraiment dit. Une nouvelle phrase a donc besoin d'une ligne dans `Darja.PHRASES`, sinon elle reste en français. Phrases préparées six par six.
- Langue : outil `changer_langue` et menu ; gardée. La consigne remplace ses morceaux français par `Darja.consigne`.
- `Accueil` : question complète, courte moins de 2 minutes après, salut le matin plus une phrase que le fils écrit dans le menu (jamais dans le dépôt).
- Plus de bip d'échec : une vibration et une phrase ; « pas d'internet » seulement si c'est vrai.
- `sansOrdres` et `sansEchecs` reconnaissent aussi l'arabe, sinon les anciens ordres reviendraient.
- Pousser une branche autre que `audit` (`[skip ci]`) crée aussi une version publique : ne pas le faire.

## Version 72 (29 décembre 2026) : volume + ouvre et ferme ; pas essayée sur un téléphone
- Volume + tenu 1 s : au repos ou ailleurs, Nour s'ouvre et écoute ; si elle est occupée (`MainActivity.occupee`), `fermerParBouton` → `toutFermer` (micro, caméra, Google), puis l'application d'avant (`dessous`) ou l'écran normal. Appel ou sonnerie : inchangé (haut-parleur).
- `AppuiWhatsApp.ferme` (gardé dans les réglages « voile ») bloque tous les retours automatiques : écran éteint, 2 minutes, fin d'appel, pastille. Remis à faux dès que Nour revient à l'écran (`nourArrive`).
- Corrigé au passage : pendant une discussion, `enAppel()` est vrai (mode communication), donc volume + long touchait au haut-parleur au lieu d'agir sur Nour.
- Du long message « un seul bouton », seul ce point a été accepté.

## Version 71 (29 décembre 2026) : les anciens ordres ; pas essayée sur un téléphone
Samy : Nour remettait TikTok ou refaisait un appel demandés dix minutes avant.
- `sansOrdres` : les ordres et leurs réponses sont retirés de la mémoire envoyée à Google (elle reste entière dans le téléphone). Consigne `AVANT` : tout ce qui précède est terminé. Après une coupure de ligne (`suite`), la mémoire est gardée entière avec la consigne `SUITE`.
- `rienEntendu` + `AGIT` : un outil qui agit est refusé si aucune voix n'a été entendue depuis l'appui (vérifié encore 1,2 s après). Journal : « ancien ordre refusé ».
- Nouvel appui : appel, SMS et rappel préparés sont oubliés ; `videoEnPause` et `sonEnPause` de plus de 2 minutes aussi (sinon la vidéo repartait en refermant Nour).

## Versions 69 et 70 (29 décembre 2026) : l'accueil muet de la 68 ; pas essayées sur un téléphone
Journal de Samy (68) : jamais « accueil dit », toujours le bip seul. Les phrases se préparaient 8 s après l'ouverture et seulement si rien n'était en cours ; or Nour écoute dès son ouverture. Et chaque appui, même muet, relançait les 2 minutes.
- `preparerAccueil` : dès l'affichage, même pendant une discussion, recommencé toutes les 10 s jusqu'à ce que les trois phrases soient gardées. `attendAccueil` : la première fois, on attend la phrase 4 s au plus.
- Les 2 minutes comptent à partir d'une phrase vraiment dite.
- 70 : Samy sentait la vibration sans entendre le bip. Le bip de départ passe par `VoixSortie` (la voix de Nour) avec 80 ms de silence devant. Cause supposée, pas prouvée. Journal : « bip envoyé (voix x/y, média x/y, sortie …) ».
- Samy, 28/12 23:55 (67) : « appeler », question, « oui », appel réussi d'après le journal.

## Version 68 (29 décembre 2026) : l'accueil ; pas essayée sur un téléphone
Demande de Samy : vibration, « Salam alaykoum, Hajja » (premier appui du jour) ou « Naâm, Hajja ? », puis le son « parlez ». Son seul si moins de 2 minutes, ou pendant TikTok, YouTube, la télé, le Coran, un appel.
- `Accueil.java` : le choix de la phrase, le réglage (`conversation/accueil`), l'état (`accueil/jour`, `accueil/vu`). Phrases envoyées à la voix en lettres arabes, gardées dans le téléphone comme les autres. « Hajja » toujours, pas le prénom réglé.
- `Conversation.direAccueil` / `finirAccueil` : micro muet pendant la phrase, son après ; un appui pendant la phrase la coupe.
- Appelée par la voix (« Nour », éteint par défaut) : toujours « Oui, [prénom], dites-moi », comme avant.
- Phrase pas encore préparée : son seul, et elle est préparée ensuite.

## Versions 66 et 67 (28 décembre 2026) : le nom complet ; pas essayées sur un téléphone
Samy : « Nour ne garde que le prénom », « elle doit tenir compte du nom comme il est dans le répertoire », et « je ne peux pas appeler [surnom] ».
- 67 : `proximite(…, entier)` : chaque mot dit compte autant, même court (avant, un mot de moins de 4 sons était ignoré, donc toutes les personnes au même prénom étaient à égalité). Chaque mot doit ressembler à plus de 0,5, la moyenne à plus de 0,7 (`NOM_ENTIER`). Fiche écrite en un seul mot : comparée d'un bloc.
- `mieux` : nom exact du répertoire d'abord, puis nom complet, puis un seul mot. `memeNom` faux : Nour dit que ce n'est pas exactement ce nom et demande. `nomComplet` : si Google n'a gardé que le prénom, le mot suivant est repris dans la phrase entendue.
- 66 : `sansEchecs` retire « je ne trouve pas… » et « je ne peux pas appeler… » de la mémoire envoyée à Google ; consigne : toujours refaire l'outil. Cause supposée, pas prouvée.

## Version 65 (28 décembre 2026) : la réponse à « lequel ? » ; pas essayée sur un téléphone
Journal de Samy (version 63) : après l'outil `appeler`, « des gens parlent entre eux » ou « ce n'est pas un ordre : elle se tait ». Depuis la 60, seuls un ordre, « oui » ou « non » comptaient : un prénom répondu à « lequel ? » était ignoré.
- `choix()` : quand le résultat d'un outil fait poser une question (`demandeReponse`), toute réponse de 8 mots au plus est pour elle (45 s), `se_taire` est refusé, et le silence avant de se fermer est doublé. Une question ordinaire garde la règle stricte de la 60.
- `personnes()` : deux fiches avec un même numéro = une personne ; quand il en reste plusieurs, une ligne fixe française sans WhatsApp ne compte pas (Samy : « qu'avec les portables »).
- Journal, sans nom : « un contact trouvé », « plusieurs contacts », « question posée », « sa réponse est entendue », « Nour n'est plus à l'écran ».
- Pas expliqué : essai de 23:32 avec la 64, `appeler` puis plus rien, et une nouvelle ouverture 10 s après. Le nouveau journal doit le dire.

## Version 64 (28 décembre 2026) : « œ » et noms de deux mots ; pas essayée sur un téléphone
- `norm()` : « œ » et « æ » deviennent « oe » et « ae » (avant, la lettre disparaissait et coupait le mot : la fiche était introuvable).
- `mieux` : si tous les mots dits vont avec une seule fiche, c'est elle (« Prénom Surnom » ne donne plus « plusieurs Prénom ») ; sinon un seul mot suffit. `sonDuNom` : « oeu », « eu », « e » se valent, « ette » garde son t.

## Version 63 (28 décembre 2026) : contacts ; pas essayée sur un téléphone
Samy : « je ne trouve pas le contact » pour un surnom, même renommé. Le nom devait être écrit exactement pareil par Google et dans la fiche (seuls les accents étaient ignorés), et les contacts n'étaient relus qu'au retour devant l'écran.
- `contactProche` / `proximite` : écriture proche (plus de 0,8, lettres muettes de la fin et chiffres ignorés). Seulement par les outils de Google, qui demandent « oui » avec le vrai nom ; le vocal WhatsApp redemande d'abord. L'ordre sans internet reste exact : il appelle sans demander.
- `relireContacts` : introuvable → contacts relus une fois, puis on recommence. Nom reçu en arabe : on le redemande en lettres françaises.

## Version 62 (28 décembre 2026) : haut-parleur pendant un appel normal ; pas essayée sur un téléphone
Samy (Samsung S23 Ultra) : marche sur WhatsApp, pas sur un appel normal. Cause NON prouvée ; Android n'autorise pas une autre application à le régler directement pendant un appel normal, il faut presser le bouton de l'écran d'appel. Trois causes possibles trouvées dans le code, corrigées ensemble :
- écran d'appel pas affiché derrière Nour, donc pas de bouton : on le ramène (`showInCallScreen`, puis la notification de l'appel), on attend jusqu'à 3 s, on presse ;
- état mal lu (allumé sans qu'on le voie, puis éteint par le moyen suivant) : `sortie()` lit la vraie sortie du son (Android 13+) ;
- main près du capteur en haut prise pour l'oreille, toucher ignoré sans un bruit : `joueHautParleur`, 3 s.
Aussi : bouton cherché par son nom interne (`parIdentifiant`). En cas d'échec le Journal dit : boutons, fenêtres, sortie du son, accès aux notifications.

## Version 61 (28 décembre 2026) : « administrateur » et réponses ; pas essayée sur un téléphone
- Samy : « administrateur » n'ouvrait pas le menu, puis « elle répond rien ». Google envoie la transcription en morceaux et chaque morceau était regardé seul : `OrdreSimple.admin` regarde la phrase recollée ; le téléphone le reconnaît aussi. Nouveau bouton « ⚙ Réglages » en haut à gauche, à garder 3 s.
- La 60 était trop sévère : appui de 250 ms (un toucher normal dure moins) → 120 ms ; la première phrase après l'appui a de nouveau toujours une réponse (sauf plus de 15 mots). Les règles de silence de la 60 restent pour la suite.

## Version 60 (28 décembre 2026) : elle ne se déclenche plus pour rien ; pas essayée sur un téléphone
Samy : « à chaque fois, elle se déclenche… je la touche à peine… elle entend des conversations, elle parle ». Causes trouvées dans le code et corrigées :
- mot « Nour » allumé au départ : éteint (`veille/mode60`, NON), et sans voix apprise toujours le seuil strict ;
- écoute automatique quand l'écran s'allume (`ouiAuReveilMaintenant`) : supprimée ;
- tout toucher, même glissé, ouvrait la discussion : il faut un appui de 250 ms (ou deux petits touchers en 1,5 s), pas au bord, pas la main (`Doigt.expres`, `frole`). Arrêter Nour, un appel, un rappel : le moindre toucher compte, comme avant ;
- retour après une action (`reprendreApres`) : elle recommençait seule ; supprimé ;
- « Vous êtes toujours là ? » : supprimé. 15 s sans rien d'utile : fermée sans un mot (`inutile`, réglage 10/15/30/60 s/jamais), même si des gens parlent (30 s) ;
- l'application forçait Google à répondre après un toucher ou une question : seulement si la phrase ressemble à un ordre (`pourNour`) ; après `se_taire`, fermeture en 6 s ;
- consignes : ne jamais demander « besoin de quelque chose ? », qui parle, ni proposer le tasbih.
Nouveau : appui → vibration → « Oui, <prénom>, dites-moi. » (phrase gardée, `direOui`) → ordre. Si la phrase n'est pas encore prête : le son « parlez ». Volume + : 1 seconde.

## Version 59 (28 décembre 2026) : « Nour » sans toucher, boutons, dialogue ; pas essayée sur un téléphone
- Mot « Nour » reconnu dans le téléphone (rien ne part chez Google avant) : `MotNour` (openWakeWord mel + embedding, puis petit réseau à nous `assets/nour/nour.bin`), `Veille` (quand écouter, réglages, apprentissage de la voix), `VeilleService` (notification micro). Elle n'écoute pas pendant un appel, une vidéo, la télé, le Coran, ou si une autre appli prend le micro.
- Mesuré avec des voix de synthèse jamais entendues à l'apprentissage : sans la voix apprise (seuil 0,97) entre 54 et 66 % des « Nour » dits au calme et environ 4 à 5 fausses alertes par heure de lecture française continue ; avec cinq exemples (0,995 + ressemblance 0,55) 69 % au calme, 54 % dans le bruit, 1,8 par heure. Le modèle publié est réappris avec toutes les voix : ses propres chiffres ne sont donc pas indépendants. Aucune voix humaine réelle essayée pour le mot.
- Réglages : administrateur > « Nour et rappels » : répondre au nom (oui / moins sensible / non), prénom, apprendre sa voix. Le prénom n'est JAMAIS dans le code (dépôt public), défaut « Hajja ».
- Bouton du côté (réglage Samsung, ouvrir Nour) et volume + long : Nour écoute tout de suite (`ouverteExpres`, `nourParBouton`).
- Dialogue : `SofiaDit.oui/jouvre/ouvert`. « Voilà » sauté si le son de la vidéo a commencé.
- Si « Nour » est mal reconnu : lire le journal (« presque « Nour » »), puis SEUIL, SEUIL_APPRIS, PROCHE. Refaire le modèle : `outils/mot-nour/` (gen, g2, g3 = voix ; feat ; jeu2 ; train2 ; enr = essai voix apprise ; fin = toutes les voix). L'APK passe de 9 à 43 Mo (onnxruntime).

## Version 58 (28 décembre 2026) : rapide et fluide, pas essayée sur un téléphone
- `Conversation.bipTot` : le son « parlez » part dès que le micro prend le son, sans attendre Google (`bipQuandPret` ne sert plus que si Google est prêt avant). Tout ce qui est dit ensuite est gardé (`avantPret`, 15 s) et envoyé quand Google est prêt. Une seule sonnette par toucher (`bipA`).
- `OreilleLocale` : reconnaissance du téléphone (Android 13+, `createOnDeviceSpeechRecognizer` + `EXTRA_AUDIO_SOURCE`), nourrie avec notre micro ; premier mot après le toucher seulement. Repli silencieux sur Google. Jamais essayée en vrai : si le français manque, Android le télécharge en wifi (erreur 13 dans le journal).
- `OrdreSimple.commande` : TikTok, YouTube, WhatsApp, Coran, télé, « chaîne algérienne », noms des chaînes. Les noms qui sont aussi des prénoms (Samira, Bahia, Maher…) demandent « chaîne » devant. `MainActivity.ordreDirect` l'exécute une seule fois (`dejaFait`), aussi quand c'est Google qui a écrit l'ordre (200 ms au lieu de 1500).
- « chaîne algérienne » : `phraseTele` = « Voilà les chaînes algériennes, Hajja. », puis un toucher et le nom de la chaîne.
- `v147` = la même version, sans les phrases des chaînes préparées sous leur vrai nom.

## Version 57
Les 5 corrections du contrôle du 27 décembre, acceptées par Samy (« Oui »).
- Autorisations : `prevenirAutorisations` (6 s après l'ouverture, puis toutes les 3 h au plus), menu « Autorisations », `verifierAppelSansAcces`. Attention : `dire()` est muet quand Gemini marche ; pour un échec, utiliser `rater()`.
- Télé : `raisonTele` et `redonnerTele` (une demande à la voix efface une ancienne pub, après 2 min, ou une ancienne panne).
- Modèles : `gemini-3.1-flash-live-preview` arrêté le 17/11/2026, remplacé par `gemini-3.8-live-extended-thinking` (outils NON_BLOCKING obligatoires, thinkingLevel low). Jamais essayé avec une vraie clé.
- Coupure : `reconnecter`, 2 fois par minute au plus, attend internet 10 s.
- `Sauvegarde` : fichier JSON choisi par le fils (contient la clé, en clair), mis à jour chaque jour ; remise possible aussi depuis la fenêtre de la clé.
- Pas essayé sur un téléphone.

## Version 56
Retour de Samy sur 55 : « Voilà… » tombait au milieu de la vidéo ou du direct. Règle : la phrase tient dans le temps d'ouverture, jamais par-dessus, et elle ne retarde rien.
- TikTok / YouTube / reprise : `AppuiWhatsApp.direAvantSon` parle dès que l'écran de Nour est parti (le téléphone a accepté d'ouvrir). `dejaDit` garde `aDire` pour signaler un échec ensuite (pas devant, ou pas de son après 10 s : double son).
- `SofiaDit.direAvantVideo` : si un autre son démarre avant la fin (`autresSons`, 250 ms de suite, plus de 350 ms restantes), la phrase s'efface. Le Journal le note.
- `sansBlancs` coupe le silence autour des phrases gardées. Phrase pas encore gardée : voix du téléphone tout de suite.
- DZ TV : `dzOuvert` (la liste a disparu, 2 regards de suite) → phrase ; si le direct a déjà du son, aucune phrase. Recherche toutes les 200 ms au lieu de 400 (400 après un défilement).
- Chaînes jouées par Nour : direct muet (`couperTele`) le temps de la phrase.
- Recherche TikTok : `direTrouve` juste après l'appui, tant que rien ne joue.
- Pas essayé sur un téléphone.

## Version 55
- Demande de Samy (25 décembre) : à chaque action, elle se tait tant que ce n'est pas vraiment réussi, puis « Voilà TikTok, Hajja. ». Jamais de « voilà » si ça rate : double son, puis une phrase (`MainActivity.rater`).
- `bientot(phrase)` (outil reçu) prépare la voix et confie la phrase à `AppuiWhatsApp.annoncer` ; `reussi()` la dit : vidéo = devant ET du son ; application = devant ; appel = `vraiAppel()` ; recherche TikTok = une vidéo joue après la recherche ; télé = `annoncerQuandSon` ; Coran = sourate chargée (`CoranLecteur.avant`), la phrase d'abord, la récitation après ; vocal WhatsApp = `vocalSuite`. SMS, rappels, volume : Gemini le dit d'après la réponse de l'outil.
- La télé ne dit plus « Veuillez patienter » : petite vibration toutes les 3 s.
- Sans internet ou sans clé, l'ancienne voix annonce encore avant. La branche `nour-algerien` n'a PAS ce changement (elle est à 54). Pas essayé sur un téléphone.

## Version 54
- « Sofia » devient « Nour » dans les menus, les messages et la consigne de la voix. Elle répond encore si on l'appelle Sofia. Les noms dans le code (`SofiaDit`, `adminSofia`) n'ont pas changé. Essai algérien : même changement sur sa branche, sans nouvelle release.

## Version 53 (`main` = release `v141` = commit `a34d155` ; en algérien : branche `nour-algerien`, release suivante)
- 53 normale = 50 + sons + touchers, en français. L'essai algérien (52) reste sur sa branche, avec les mêmes corrections, jusqu'à ce que Samy valide la voix.
- Journal de Samy (25 décembre, 1 h 05 à 1 h 07, Nour 50) : Google prêt d'habitude en 0,5 s, là 5 à 10 s ou jamais. Et un toucher après « Google est prêt » mais AVANT la sonnette refermait la discussion (4 fois). Corrigé : `bipA` ; deuxième ligne en parallèle après 2 s (`doubler`, `gagne`) ; abandon et double son après 12 s au lieu de 18 ; petite vibration toutes les 1,5 s pendant l'attente ; le journal dit si la ligne était ouverte ou pas.
- `Sons` : `sonnette` (659 puis 988 Hz, collées, 300 ms) = « à vous de parler » ; `refus` (deux coups de 330 Hz) + deux vibrations = « ça n'a pas marché » ; `fin` inchangé (descend). `senti` = petite vibration, le toucher est reçu.
- La vidéo Dona : sonnette qui monte d'une octave (587 puis 1175 Hz, environ 0,27 s). La nôtre est différente exprès.
- Autres causes possibles vues dans le code : muet tant que Google n'est pas prêt (jusqu'à 18 s) ; le deuxième toucher refermait ce qui venait de s'ouvrir ; doigt qui glisse = rien ; `modeAppel(false)` remettait MODE_IN_COMMUNICATION (donc `vraiAppel()` vrai après un appel demandé : chaque toucher essayait de raccrocher).
- Pas essayé sur un téléphone.

## Version 50 : une seule application
Demande de Samy : fusionner. Nour garde son identifiant (`.essai`), sa clé de signature et ses réglages ; nom « Nour », icône tirée du logo (`src/essai/res`).
- Repris de l'ancienne : outil `coran` (dernière sourate, suivante, précédente, arrêter, télécharger pour écouter sans internet), toutes les applications du téléphone (avant : 4), `chercher_tiktok`, « aide », menu : Coran sans internet, remettre les chaînes en panne, désinstaller l'ancienne.
- Sans internet, `traiter` (les ordres simples de l'ancienne) marche déjà dans Nour.
- Pas repris : le visage de la dame (remplacé par le logo), volume + long pour raccrocher (= haut-parleur dans Nour). Pas transférable : les réglages enregistrés dans l'ancienne (chaînes approuvées, sourates téléchargées), Android sépare les deux.
- Fichiers publiés : `Nour.apk` et `Maman-TEST-Gemini.apk` (le même, pour les anciens liens). Pas essayé sur un téléphone.
- À faire : grand test global.

## Version 49
Demande de Samy : la télé ou d'autres voix coupaient Nour.
- `Proche` : apprend la force de la voix dans les 500 premières ms de voix après le toucher, puis remplace par du silence ce qui est nettement plus faible (0,35 ; 0,5 pendant que Nour parle ; 0,25 quand elle attend une réponse). 400 ms gardées pour le début du mot. 3 s de voix faible pendant une attente : elle réapprend.
- Ne reconnaît pas une personne. Une télé aussi forte que la voix passe. Le Journal écrit « sons lointains ignorés ».
- `startOfSpeechSensitivity` de Google PAS baissée exprès : il rate déjà les mots courts.
- Seuils jamais réglés sur un vrai téléphone. Pas essayé.

## Version 48
Retour de Samy sur la 47 : l'image s'en allait pendant un appel, le haut-parleur ne marchait pas (le micro oui). Son téléphone est un Samsung.
- Défaut trouvé dans le code : la discussion avec Nour utilise MODE_IN_COMMUNICATION ; quand elle finissait, `surveilleAppel` croyait l'appel fini et remettait `appelLance` à faux, donc plus d'image. Maintenant `appelFini` ne compte que les vrais appels.
- `appelNormalVu` : tout appel normal (`CALL_STATE_OFFHOOK` ou MODE_IN_CALL), même composé au clavier, met l'image une fois ; si on l'enlève, elle ne revient pas toute seule avant la fin.
- « Enlever l'image » : vrai toucher court (doigt levé), plus au premier contact. Capteur couvert : on attend 1 s (`lancerBouton`).
- `reglage` : bouton de l'écran, puis notification (`Notifs.boutonAppel`), puis vrai toucher, puis AudioManager. Cause de la panne du haut-parleur inconnue ; en cas d'échec, `noterBoutons` écrit dans le Journal les noms des boutons de l'écran d'appel.
- Pas essayé sur un téléphone.

## Version 47
Demande de Samy : pendant un appel normal, la croix et le haut-parleur ne marchaient pas, l'écran s'éteignait, l'appel se coupait. Cause probable (non prouvée) : la main couvre le capteur de proximité en haut, et `joue()` ignorait le toucher ; la croix demandait 2 secondes.
- `AppelVue.zone` : en bas, « Haut-parleur », « Couper le micro », « Enlever l'image » ; en haut, croix à gauche, haut-parleur à droite (non dessiné) ; au milieu, raccrocher. Les boutons partent quand le doigt se POSE. `joueBouton` : la joue compte seulement si le capteur est couvert depuis 1,2 s.
- `reglage` : essaie chaque bouton de l'écran d'appel, vérifie, puis `AudioManager`. Vibrations : 1 = allumé / coupé, 2 = normal, 1 longue = raté. `remettreSon` à la fin de l'appel. Le Journal dit quel moyen a marché.
- Boutons du son : + long = haut-parleur, − long pendant un appel = micro, + et − ensemble 0,6 s = image enlevée (ou remise pendant un appel), sans raccrocher.
- Quand ça sonne, la croix demande toujours 2 secondes. Pas essayé sur un téléphone.

## Version 46
- Bip du message vocal : `Sons.parleVocal` (300 ms, son « media »). L'enregistrement commence 170 ms après la fin du bip. Les autres sons n'ont pas changé.

## Version 45 : la prononciation de l'arabe (pas écoutée)
- `Arabe.ecrire` : tout ce qui part chez Gemini (consigne, souvenirs, réponses des outils, messages) a « Hajja », dou'as et formules en lettres arabes. Le code garde « Hajja » en lettres latines ; `Arabe.nom` fait le chemin inverse. Un contact « Hajja Untel » n'est pas changé.
- `Arabe.CONSIGNE` : sons, darija algérienne, dou'as sûres avec leurs voyelles. Seulement l'appli de test.

## Version 44 : les bips de la recherche d'objet (pas essayée)
- `Radar.java` : une image toutes les 4,2 s à `gemini-flash-lite-latest` (cadre `box_2d`), le gyroscope suit entre deux images. Rythme de 1000 à 130 ms selon la visée et la grandeur dans l'image ; ce n'est pas une distance. Pas vu : silence.
- Refus de Google (429) : l'autre modèle, puis la voix seule ; c'est écrit dans le Journal des pannes (« radar : … »).
- Le bip du radar (1480 Hz) est retiré du micro par `Oreille.sansBip`, et la voix reçoit la même position (`aide()`).

## Version 43 : retrouver un objet (pas essayée)
- Outil `regarder` avec `cherche` : `Conversation.continu` demande une indication courte (`guideObjet`) dès que Nour et Hajja se taisent (`guider`), d'après la dernière image. Fin : trouvé (`arreter_regarder`), 75 s sans bouger ni parler, ou 6 minutes.
- `Yeux.tenu` : l'image est redressée selon la façon de tenir le téléphone, sinon la gauche et la droite seraient fausses.
- Pas de mémoire du dernier endroit vu, pas de distance.

## Versions 41 et 42 : le vocal WhatsApp
- Samy, vrai téléphone, version 40 : messages et appels manqués marchent ; le vocal ne partait pas (bouton Envoyer jamais trouvé en 15 s). Cause exacte inconnue, correction à l'aveugle. **Confirmé par Samy sur la 42 : SMS et vocal partent.**
- `vocalSuite` : gère la discussion, la liste « Envoyer à… » (nom exact, sinon recherche), la question « OK », et une deuxième ouverture sans `jid`. « Envoyé » seulement si WhatsApp a ouvert le fichier (`VocalProvider.pris`) et que plus rien n'attend.
- En cas d'échec, le Journal des pannes donne l'étape et les noms techniques de l'écran.
- La croix est visible pendant l'envoi du vocal : elle enlève l'image sans annuler. Un toucher ailleurs annule.

## Version 40 : comment ça marche (aucun essai, ni téléphone simulé ni vrai)
- Outils Gemini : `vocal_whatsapp`, `preparer_sms`/`confirmer_sms`, `lire_messages`, `appels_manques` (`MainActivity.executerOutil`), consigne `Conversation.MESSAGES`.
- Lecture (`Messages.java`) : la discussion est fermée, la voix du téléphone lit (`voixTelephone`), jamais `direVite` (qui envoie à Google). Le texte n'est ni rendu à Gemini, ni dans le Journal. Un toucher arrête.
- WhatsApp reçus : seulement ceux encore dans les notifications (accès aux notifications nécessaire).
- Vocal : `Vocal.java` enregistre, `VocalProvider` le prête à WhatsApp, `AppuiWhatsApp.vocalSuite` appuie une fois sur « Envoyer » derrière l'image de Nour. L'extra `jid` n'est pas documenté par WhatsApp : si la liste des contacts s'ouvre à la place, Nour dit que ce n'est pas parti.
- Autorisations : demandées deux fois à l'ouverture, puis menu de réglage, « Messages et appels manqués : autorisations ».

## Version 39 : comment ça marche
- `Conversation.toucher` : un toucher ferme la discussion (sauf dans la première seconde et demie, et pendant le tasbih : pause). Un autre en ouvre une nouvelle.
- `ENTRE_EUX` + outil `se_taire` : Google l'utilise quand on ne lui parle pas ; l'appli coupe le son, ne garde pas ce qui a été dit, et ferme après 3 fois de suite ou 20 s (`arreter("repos")`). Juste après un toucher ou une question, l'appli refuse `se_taire`.
- Publiée sans essai sur téléphone simulé, à la demande de Samy. La suite `entre39` est écrite mais n'a jamais tourné ; `repete`, `logo` et `couper-parole` ont été adaptées sans être relancées.

## Version 37 : comment ça marche
- `Oreille` : le téléphone détecte lui-même un mot, le garde et le redonne à Google si Google n'a rien entendu ; sinon changement de modèle, puis relance (`Conversation`). Elle doit marcher dans un silence parfait (micro qui nettoie tout) ; un bruit qui continue après le mot = ventilateur.
- `Conversation.surveilleMicro` : micro coupé par Android ou figé, rouvert ; après 3 échecs, Nour le dit.
- `Volet` : le doigt qui descend du haut ouvre les notifications ; `ecarterLogo` / `surveillerMenu` écartent puis remettent le logo. Pendant TikTok c'est Android qui ouvre le volet, parfois il le referme : `rouvrirVolet`.
- `pageEnlevee` : « ✕ Écran normal », un seul toucher ; Nour revient avec le bouton du côté.
- `Doigt` : un glissement est jugé quand le doigt se lève. Android 17 : pas de trou dans la vitre, elle laisse tout passer un tiers de seconde.
- `Journal` : boîte noire, dans le menu de réglage.
- Suites : `micro37`, `boucle37`, `page37`, `doigt37`, `ouvrir37`. Défaut du banc sur Android 17 (déjà avec la 36) : un appel décroché est parfois coupé aussitôt par le réseau simulé. Le micro simulé d'Android 17 perd parfois le mot injecté (`forces` : 0 exact au lieu du mot, alors que la pièce vaut 4) : `voix-question`, et un `voix-*` de temps en temps. Ce n'est pas l'Oreille : vu à l'essai n° 52.

## Version 36 : comment ça marche
- Fenêtres du service : « vitre » (invisible, reçoit les gestes), « voile » (image de Nour, opaque, non touchable, montrée seulement après sa première image), « vitre tele », « pastille » (petit rond quand le logo est enlevé).
- `derriere(quoi, pkg, ouvrir)` : l'image se pose d'abord, l'application s'ouvre ensuite. `prepFin` : ouverture en cours ; `finVoile` : l'image reste encore un peu ; `yeux` : quelqu'un a enlevé le logo avec la croix ; `lancee` : appli ouverte par Nour sans vidéo.
- Croix : 2 s. En haut à droite ; pendant un appel, en haut à gauche (le haut-parleur est à droite).
- Retour toute seule : fin d'appel ou de vidéo, bouton rond, bouton des pages, écran éteint, 2 min sans toucher ni son ; si le logo a été enlevé et qu'une vidéo joue : 30 min, et le son continue. Réglages d'essai : préférences « voile » (`retour_s`, `retour_son_s`, `retour_auto`, `oreille`).
- Raccrocher : un simple toucher, sauf contre la joue (`aLOreille`, `pres`, `joue`). Si l'écran de WhatsApp n'est plus devant : par la notification (`Notifs.raccrocher`).
- Un seul moteur OpenGL (`LogoVue.Moteur`) dessine pour l'écran de Nour et pour l'image devant les autres applis. Sans carte graphique (téléphone simulé) : image fixe. Message caché : environ 13 s après le début, puis toutes les 100 s, jamais pendant un appel.

## Pièges découverts
- `setTurnScreenOn` part « sans attendre » : il faut 250 ms avant de rouvrir l'écran, sinon le téléphone se rallume tout seul.
- Deux services d'accessibilité (les deux applis) qui lisent les fenêtres l'un de l'autre se bloquent 5 s : utiliser `racine()` et `racineActive()`, jamais `getRoot()` directement.
- L'ordre des images de deux services dépend du premier activé : on ne peut pas passer devant l'ancienne dame ; il faut désactiver l'accessibilité de l'ancienne appli.
- Les écrans d'accueil doivent être déclarés dans `<queries>` (fait dans `essai/AndroidManifest.xml`).
- Première mise en plein écran : Android pose une bulle « OK », fermée toute seule par `fermerBulle`.
- Le mode « en communication » retombe après 6 s si l'application n'émet pas de son.
- L'appli n'a pas la permission MODIFY_AUDIO_SETTINGS : la discussion ne met jamais vraiment le mode « en communication ».

## Redessiner le décor
`outils/decor` : `grand.jpg` (image de départ, à convertir en `/home/claude/apercu/grand.png`), `prep.py` (fond, détails, vagues), `mots.py` (message en étoiles, police Great Vibes, licence OFL), `rendu.py`, `film.py`, `scene.py`, `jouer.py` (aperçu : `python3 jouer.py 19.9` donne `v.jpg`). Les shaders sont ceux de `app/src/essai/assets/logo/` : garder les deux copies pareilles.

## Idées étudiées, rien de commencé (attendre l'accord avant tout code)
Ordre proposé après les vrais essais de la 36 :
1. Étiquettes NFC (NTAG213) et QR avec sa propre voix : rien n'existe. Faire nos propres QR (les codes NaviLens passent par leurs serveurs).
2. Recherche d'objets guidée et mémoire visuelle (dernier endroit vu, date, heure) : « regarder » sait déjà chercher un peu ; la mémoire visuelle n'existe pas.
3. Essai des lunettes Ray-Ban Meta : outils de Meta en mode développeur, pays autorisés à vérifier. En appel vidéo WhatsApp, les lunettes peuvent montrer leur vue (double appui sur le bouton de prise de vue).
4. « Montre à … » : appel vidéo WhatsApp vers un proche. L'appel vidéo existe déjà.
5. Mémoire de la maison et aide pour les vêtements : en partie possible avec « regarder ».
6. Radar sonore : bips seulement, jamais de distance inventée. ARCore est fiable entre 0,5 et 5 m, selon le téléphone. Ne remplace jamais la canne blanche.
7. Reconnaissance des proches : avec leur accord seulement ; aujourd'hui les consignes données à Gemini l'interdisent.

À savoir : avec l'offre gratuite de Gemini, Google peut utiliser ce qui est envoyé. Garder le plus possible dans le téléphone.
Plus tard : réouverture après un plantage, tutoriel vocal, météo, appel d'urgence, calendrier de prières 2027, fusion des deux applis.
