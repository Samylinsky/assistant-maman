# Assistant Maman : dossier complet pour avis

Date : 23 décembre 2026. Version décrite : appli de test « Maman TEST Gemini », version 29.

Ce dossier est écrit pour être lu par une IA (Gemini) ou par une personne. Il décrit l'application, les choix faits, ce qui marche, ce qui ne marche pas encore, et les questions posées. Les noms de la famille, la ville et les clés ne sont pas dans ce dossier.

## 1. À qui sert l'application

- Une dame de 84 ans, **aveugle**, algérienne, musulmane pratiquante, qui vit en France. On l'appelle « Hajja ».
- Elle parle français et arabe algérien (darija). Elle articule mal et a un accent : l'application doit comprendre une prononciation approximative.
- Elle tient le téléphone dans la main. Elle ne lit rien, ne vise pas un bouton, et ne sait pas quoi faire si le téléphone se tait.
- Téléphone : Samsung Galaxy S23 Ultra, Android 17.
- Son fils règle tout, dans un mode administrateur. Il n'est pas développeur : il décide et il essaie, une IA (Claude) écrit le code.
- Usage privé, pour une seule famille. L'application n'est pas sur le Play Store.

**Point de départ :** le téléphone pour seniors « Olga » ne passait plus les appels WhatsApp à la voix.

## 2. Les règles que le fils a fixées

1. Tout à la voix, avec un seul toucher n'importe où sur l'écran.
2. Une seule dame et **une seule voix**, partout.
3. Très fluide, comme une vraie conversation.
4. Zéro bug : une personne aveugle ne peut pas se débrouiller seule si ça bloque.
5. Énormément de respect dans la façon de parler.
6. Pas de publicité, pas de flux pirates, pas de contournement.
7. Un écran propre, sans texte technique.
8. Ne pas secouer le téléphone : ce geste a été refusé.

## 3. Deux applications aujourd'hui

| | Assistant Maman (ancienne) | Maman TEST Gemini (nouvelle) |
|---|---|---|
| Version | 1.78 | test 29 |
| Cerveau | Mots-clés, reconnaissance vocale du téléphone | Conversation en direct avec Gemini Live |
| Visage | Vidéo d'une dame au foulard | « Sofia », visage animé Duix Mobile |
| Voix | Voix du téléphone et phrases enregistrées | Voix Gemini « Aoede » |

**Décision prise :** les deux seront fusionnées dans une seule application, avec Sofia. La fusion attend que les appels soient validés sur un vrai téléphone. Aujourd'hui, les deux installées ensemble se gênent, parce qu'elles écoutent le même bouton volume +.

## 4. Les gestes

| Geste | Effet |
|---|---|
| Toucher l'écran n'importe où | Sofia écoute : « Oui, Hajja ? » |
| Toucher pendant que Sofia parle | Elle se tait et écoute |
| Toucher pendant TikTok, la télé ou le Coran | Pause, et on parle à Sofia |
| Appui long de 2 secondes pendant une vidéo | Arrêt |
| Glisser le pouce en haut ou en bas | Suivant ou précédent (sourate, chaîne, vidéo) |
| Toucher quand ça sonne | Décrocher |
| Toucher pendant un appel | Raccrocher |
| Volume +, appuyé 1 seconde pendant un appel | Haut-parleur allumé (1 vibration) ou éteint (2 vibrations) |
| Volume +, appuyé longtemps sans appel | Réveille l'assistante |

Après un toucher, Sofia reste attentive sans qu'il faille retoucher. Elle se repose après 5 minutes de silence.

## 5. Les fonctions

### Conversation avec Sofia
- Elle discute comme une amie de la famille : la nuit, le repas, les souvenirs, la religion. Elle pose une question à la fois et ne récite pas une liste de choses à faire.
- Elle parle français simple mélangé à la darija, avec un accent algérien demandé dans les consignes.
- Elle retient les informations importantes, et les oublie si on le demande.
- Elle retient aussi les corrections de la famille sur sa façon de parler.
- Elle sait à qui elle parle si la personne dit son prénom. Dans le doute, c'est Hajja.
- Elle dit que c'est le fils qui a créé l'application. Si on lui demande si elle est une vraie personne, elle dit la vérité.
- Elle n'invente ni verset, ni hadith, ni heure de prière, ni dose de médicament.

### Appels
- Téléphone, WhatsApp, WhatsApp vidéo, avec confirmation à la voix avant de lancer l'appel.
- Quand ça sonne : toucher, ou dire « oui » pour décrocher et « non » pour refuser.
- Un hologramme « Décroche Maman » ou « Raccroche Maman » se déplace sur l'écran, avec Sofia transparente derrière. C'est surtout pour la famille.

### Caméra : « Regarde » ou « Chouf »
- Sofia reçoit environ une image par seconde et décrit elle-même ce qu'elle voit, danger en premier.
- Quand la caméra bouge, elle dit seulement ce qui est nouveau.
- Elle peut aider à chercher un objet, ou guider pendant la marche.
- Elle ne reconnaît pas les gens d'après leur visage : elle demande le prénom.

### Religion
- Récitation du Coran par sourate, en ligne ou téléchargée, et radios Coran.
- Rappel 10 minutes avant chaque prière : seulement 3 petits « bip bip », sans voix. Les horaires viennent du calendrier annuel de la mosquée.
- Tasbih en direct : Sofia dit les phrases avec Hajja, l'application compte et vibre à la fin de chaque série.

### Télévision, radio, vidéos
- Lecteur intégré (Media3) pour des flux officiels : La Mecque, Médine, radios Coran, quelques chaînes algériennes.
- Autres chaînes algériennes par l'application DZ TV, pilotée automatiquement. Il faut attendre 10 à 15 secondes, donc Sofia prévient puis dit « c'est bon » quand le son démarre.
- TikTok et YouTube : recherche à la voix, pause, suivant, arrêt.

### Rappels
- Médicaments et rendez-vous, avec confirmation. Ils sonnent même quand le téléphone est en veille.

## 6. Comment c'est fait

- Application Android native en Java, environ 10 500 lignes, minSdk 26, targetSdk 34.
- **Gemini Live** par WebSocket (`BidiGenerateContent`, v1beta), réponse en audio seulement, transcription dans les deux sens. Modèles essayés dans l'ordre : `gemini-3.8-live`, `gemini-live-1`, `gemini-3.1-flash-live-preview`.
- La session est relancée toutes les 14 minutes, avec un résumé texte de ce qui vient d'être dit. La reprise de session de l'API n'est pas utilisée.
- Compression de contexte par fenêtre glissante activée.
- Son : micro et haut-parleur en mode communication, pour enlever l'écho. On peut couper la parole à Sofia.
- Images : JPEG envoyés dans la même session, environ un par seconde. Le téléphone compare les images et prévient Gemini par un message texte quand la scène a changé.
- Mémoire : textes gardés dans le téléphone et ajoutés aux consignes à chaque connexion.
- **Service d'accessibilité Android** : appuie sur les vrais boutons de WhatsApp, TikTok et DZ TV, et reçoit les boutons de volume.
- Visage : Duix Mobile, calculé dans le téléphone, environ 170 Mo à télécharger, 610 à 690 Mo de mémoire vive mesurés sur un téléphone virtuel.
- Fabrication : GitHub Actions, avec tests de non-régression et Android Lint. Pas d'APK si un contrôle échoue.

### Les outils que Gemini peut appeler

`appeler`, `confirmer_appel`, `ouvrir_application`, `chercher_youtube`, `mettre_chaine`, `lire_sourate`, `regler_volume`, `heure_et_date`, `tasbih`, `heures_priere`, `regarder`, `arreter_regarder`, `reprendre_son`, `retenir_info`, `oublier_info`, `retenir_parler`, `qui_parle`, `programmer_rappel`, `confirmer_rappel`, `lister_rappels`, `supprimer_rappel`, `terminer_conversation`.

Règle : Gemini ne fait jamais semblant d'agir. L'application exécute l'action et renvoie le vrai résultat. Un appel ou un rappel demande toujours un « oui ».

## 7. Ce qu'on a essayé puis changé

| Idée | Ce qui s'est passé |
|---|---|
| Assistant par mots-clés | Marche, mais ne discute pas |
| XiaoZhi AI comme cerveau | Conversation correcte, n'ouvre pas les applications : abandonné pour Gemini |
| Photo envoyée à l'IA pour « Regarde » | Trop lent et pas assez juste : remplacé par la caméra en continu |
| Voix enregistrées, voix ElevenLabs, voix algérienne de synthèse | Deux voix différentes ou résultat décevant : tout passe par la voix de Sofia |
| Télévision par YouTube | Trop de publicité, pas fluide : enlevé |
| Annonce parlée des prières | Trop bruyant le matin : 3 bips seulement |
| Mode blague | Ajouté puis enlevé |
| SMS | Pas dans l'application, décision du fils |
| Avatar d'une femme voilée | Souhaité, pas encore trouvé |

## 8. Ce que l'audit a trouvé

Audit fait le 23 décembre 2026 sur la version 26, avec des téléphones virtuels (Android 12 et 17), de faux contacts et de fausses copies de WhatsApp, TikTok et Gemini. Résultat : 0 plantage en 72 000 gestes au hasard, mais 29 bugs, dont 10 graves.

**Corrigés dans la version 28, à confirmer sur un vrai téléphone :**
- Toucher ne décrochait pas si Sofia parlait.
- Un « oui » pouvait appeler la personne demandée juste avant.
- Un nom complet pouvait appeler quelqu'un d'autre avec le même prénom. Deux contacts avec exactement le même nom restent un problème.
- L'application pouvait se figer au moment de décrocher.

**Encore à corriger, les plus importants :**
- Silence de 20 à 90 secondes quand internet ou Google ne répond pas.
- Un rendez-vous est perdu si le téléphone était éteint à l'heure prévue.
- Deux Sofia peuvent parler en même temps, par exemple quand le téléphone passe en mode sombre.
- Le premier toucher est parfois perdu après avoir rallumé l'écran.
- Rien ne prévient Hajja si le volume est à zéro ou si le service d'accessibilité est coupé.
- Le Coran ne se tait pas pendant un rappel de médicament.
- Les contacts écrits en arabe ne sont pas trouvés.
- Certaines sourates sont confondues.
- Les rappels sont muets en mode « Ne pas déranger » total.
- Si l'application s'arrête d'un coup, elle ne revient pas toute seule.
- Quelques points de sécurité à corriger avant la version finale.

**Jamais testé pour de vrai :** la voix de Hajja avec du bruit, une journée de batterie, une nuit complète (Samsung endort parfois les applications), un deuxième appel pendant un appel.

## 9. Ce qui est encore ouvert

- Fusionner les deux applications.
- Garder Sofia, ou remplacer le visage par quelque chose de moderne : une boule de lumière qui respire, des vagues de voix, ou un hologramme. Hajja ne voit pas l'écran : pour elle, seuls la voix, les sons et les vibrations comptent. Le visage est pour la famille.
- Un appel d'urgence. Difficulté : Hajja ne sait pas dire « au secours ».
- Un meilleur accent algérien.
- Prévenir quand la batterie est faible.

## 10. Questions

### L'expérience de Hajja
1. Qu'est-ce qui est trop compliqué pour une dame aveugle de 84 ans ? Qu'est-ce qu'il faut enlever ?
2. Quelles fonctions utiles manquent ?
3. Quels sons et quelles vibrations ajouter pour qu'elle sache toujours ce qui se passe, sans que ce soit fatigant ?
4. Comment faire un appel d'urgence simple, sans mot à retenir et sans fausse alerte ?

### Gemini
5. Quelles possibilités de Gemini et de Live API n'utilisons-nous pas, et lesquelles changeraient vraiment quelque chose ? Regarder au moins : reprise de session, outils asynchrones, audio proactif, réglage de la détection de la parole, choix de la voix et de la langue, recherche Google.
6. Comment obtenir une darija plus naturelle et un meilleur accent ?
7. Comment réduire le délai de réponse et éviter les silences quand le réseau est mauvais ? Que faire sans internet ?
8. Les consignes données à Sofia et la liste de 22 outils sont-elles trop longues ?
9. Comment améliorer la description par la caméra et le guidage, et quelles sont les limites de sécurité ?
10. Quel coût et quelle utilisation des données prévoir, avec l'offre gratuite et avec l'offre payante ?

### Le visage et la technique
11. Visage humain ou forme moderne ? Pourquoi ?
12. Piloter WhatsApp, TikTok et DZ TV par l'accessibilité est fragile. Y a-t-il mieux ?
13. Quels risques n'avons-nous pas vus ?

## 11. Limites à respecter dans les idées

- Ne pas proposer de secouer le téléphone, d'afficher des menus à lire, ou d'ajouter une deuxième voix.
- Ne pas proposer de contourner la publicité, un abonnement ou une protection.
- Pas de conseil médical ni de dose donnés par l'IA.
- Dire clairement ce qui est sûr et ce qui est à vérifier.
