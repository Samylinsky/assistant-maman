# Le décor « Nour vivante »

La Mecque, la mer, le ciel et les 99 noms d'Allah autour du logo de Nour (version 85). Cinq décors, choisis selon l'heure :

| Décor | Heure |
|---|---|
| 3. Aube de Fajr | 5 h à 9 h |
| 4. Jardin turquoise | 9 h à 17 h |
| 1. Nuit d'or | 17 h à 20 h |
| 2. Pleine lune | 20 h à 5 h |
| 5. Nuit du Destin | jamais toute seule, seulement dans le menu |

Menu : Réglages, Nour et rappels, « Décor autour de Nour ». L'ancien décor y est aussi. Il revient tout seul si le téléphone est trop lent, si sa carte graphique refuse un dessin, ou après deux plantages (tout est noté dans le journal).

## Les règles à garder
- Les Noms d'Allah : toujours droits, entiers, lisibles, jamais dans l'eau, rien posé dessus (ni mot, ni croix, ni image). Certains vont par deux et restent ensemble (`NomsAllah.PAIRES`).
- Personne ne marche dans la Kaaba ni dans le Hijr. Pendant la prière, rien ne saute dans la mer.
- Rien de nouveau ne commence pendant que Nour parle, pendant un appel ou pendant le message caché.
- Aucun son : la voix de Nour passe avant tout.
- Le logo ne change pas.

Ces règles sont vérifiées par `NonRegressionTest` (essais « version 85 »).

## Où est quoi
- `app/src/main/java/fr/maman/vocal/` : les calculs, sans Android. `DecorModele` (les cinq décors), `DecorLieux` (la place de chaque chose selon la forme de l'écran), `DecorTawaf` (les pèlerins, la prière), `DecorArdoises` et `NomsAllah` (les 99 noms), `DecorVie` (la mer, la baleine, les colombes...), `DecorMonde` (le chef d'orchestre), `Hasard`.
- `app/src/essai/java/fr/maman/vocal/DecorPeintre.java` : le dessin. `LogoVue.java` : le moteur, qui choisit le décor et surveille la vitesse.
- `app/src/essai/assets/decor/` : les programmes de la carte graphique, les images et la police.

## Refaire ou vérifier (dossiers à côté)
- `images/` : les scripts Blender (module Python `bpy`) et la mise au point des images ; `noms.py` écrit les 99 noms (police Amiri, licence OFL).
- `page/` : les sources de la page « Nour vivante », le même dessin dans un navigateur.
- `essais/` : le vrai moteur et le vrai dessin de l'appli, lancés sur un ordinateur sans téléphone (Mesa). `compiler.sh`, puis `java -cp cls fr.maman.vocal.EssaiMoteur` (toute la vie du moteur, avec les pannes) ou `EssaiDecor` (une image à un instant donné).

Les chemins `/home/claude/...` dans ces scripts sont ceux de l'ordinateur où ils ont servi : à adapter.
