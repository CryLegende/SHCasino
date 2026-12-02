<div align="center">

<img src="assets/logo.png" alt="SkyHand" width="140">

# SHCasino

*Machines à sous, roulettes, Pile ou Face et Cascades en décorations, jouées par les visiteurs des îles.*

<img src="https://img.shields.io/badge/Paper-26.3-f2a900?style=for-the-badge" alt="Paper 26.3"> <img src="https://img.shields.io/badge/Java-25-e76f00?style=for-the-badge" alt="Java 25"> <img src="https://img.shields.io/badge/SkyHand-Opale-3aa655?style=for-the-badge" alt="SkyHand Opale">
## Présentation

Machines à sous, roulettes, Pile ou Face et Cascades en décorations, jouées par les visiteurs des îles.

Sept décorations de BlockDisplayCreator sont des jeux : deux machines à sous (Classique et Compacte), deux roulettes (une table de roulette et une roulette seule, roue européenne), un Pile ou Face et deux Cascades (Néon et Foraine). Le propriétaire d'une île pose la décoration au sol, l'ouvre depuis son menu (clic dessus) et remplit la caisse de son île. Un visiteur clique sur la décoration, choisit sa mise et joue : les mises entrent dans la caisse, les gains en sortent, et la caisse doit toujours couvrir le plus gros gain possible avant d'accepter une mise. Une taxe de 2 % de chaque mise est prise sur la part du propriétaire.

Le Pile ou Face est un duel entre deux joueurs, visiteurs ou membres de l'île (`pile-ou-face.membres-jouent`) : chacun mise la même somme, le gagnant prend le pot moins la commission choisie par le propriétaire, qui va dans la caisse. Qui gère le casino de l'île trouve dans le menu du duel un bouton vers le menu de la table. Une table peut aussi se jouer seul contre la caisse de l'île (`pile-ou-face.contre-la-caisse`) : la pièce tombe tout de suite et la caisse paie ×1,9 la mise quand le côté du joueur sort ; le propriétaire l'allume ou l'éteint dans les réglages de sa table.

La fenêtre de la caisse montre le solde de la banque de l'île et vire de l'argent dans les deux sens entre la caisse et la banque (boutons « Depuis la banque d'île » et « Vers la banque d'île »), selon les droits de banque du rang du joueur dans SuperiorSkyblock2 et le plafond de la banque ; chaque virement s'écrit dans l'historique de la banque et dans les mouvements de la caisse.

Une partie gagnée à la machine à sous (ou à la Cascade, quand son gain atteint la mise) fait une fête à la mesure du gain, par paliers (`fete.paliers` : petit, beau, gros, jackpot par défaut) : les symboles gagnants grossissent et brillent, le gain s'écrit en grand au-dessus de la machine et compte jusqu'à sa valeur, des pièces sautent du bac et volent jusqu'au gagnant, des feux d'artifice éclatent au-dessus ; chaque palier a ses particules, ses sons et ses textes. La machine elle-même réagit : quand les deux premiers rouleaux promettent un beau gain, le troisième tarde et ralentit pendant que la machine s'agite (`tension.paliers`, animations `tension_*` du modèle) ; au gain, le modèle joue l'animation de son palier (`fete_*` : fronton qui s'allume, gyrophare, levier, yeux en étoiles sur la Compacte), plus grande à chaque palier. Le titre des gros gains arrive après (`titre-apres-ticks`), pour ne pas cacher la machine qui s'emballe. `/shcasino fete <palier>` montre tout cela sur la machine visée, sans argent.

La Cascade se joue seul, comme une machine à sous : un clic droit lâche une bille dans la trémie, à la mise de la machine (la rafale, plus bas, en lâche plusieurs à la fois). Elle rebondit sur huit rangées de picots, à gauche ou à droite à pile ou face, et tombe dans un des neuf bacs, dont le multiplicateur est écrit dessous (plus gros au bord, très rare : un chemin sur 256, contre 70 pour le bac du centre). Le bac est tiré au clic, la partie dure 3 à 4 secondes : le bac où la bille tombe s'allume et pulse, puis le résultat, le gain et la fête. Trois profils de gains (`jeux/cascade.yml`, Douce jusqu'à ×5, Normale jusqu'à ×11, Risquée jusqu'à ×27, chacun rendant environ 95 % des mises, retour calculé exactement) se choisissent dans le menu du propriétaire ; la caisse doit couvrir la mise fois le plus gros multiplicateur du profil. Un bac qui paie moins que la mise en rend une part : ce n'est pas un gain, le résultat dit ce qui revient, sans fête, sans record ni ligne dans les derniers gains. À partir de ×1, le gain passe par les mêmes paliers `fete.paliers` que les machines à sous, et les pièces sortent du bac où la bille est tombée. Quand la bille peut encore atteindre, à partir de la rangée 5, un bac qui paie le seuil d'un palier de `tension.paliers`, ses derniers rebonds ralentissent, le cœur bat et le modèle joue son animation de tension (`cascade.tension`). Un clic droit accroupi montre les neuf multiplicateurs et leur chance, en pourcent.

La rafale de la Cascade (`cascade.rafale`) : une fois la mise confirmée par le premier clic, chaque clic lâche une bille tout de suite, même quand d'autres roulent encore, et un clic droit maintenu en lâche une tous les `intervalle-ticks` (4 par défaut, le rythme où le client répète un clic maintenu ; les machines à sous ignorent toujours un clic maintenu). Jusqu'à `billes-max` billes (10) roulent en même temps sur une machine, au-delà un clic est ignoré sans rien dire. Chaque bille est une partie à part, réglée à son clic : sa mise, sa ligne dans l'historique, son gain dû, son versement quand elle tombe, et la caisse doit couvrir le plus gros gain de chacune ; une caisse vide ou un solde trop bas se dit une seule fois. La machine est à celui qui joue tant qu'une de ses billes roule : un autre joueur lit « Machine occupée ». Pendant une rafale, ni titre ni ligne de chat par bille : le bac où chaque bille tombe s'allume et pulse avec un son qui monte avec son multiplicateur, une barre d'action compte les billes, la mise et le gain (« 7 billes • misé 35 000 • gagné 31 200 »), et le résultat se dit une seule fois, `fin-serie-ticks` après la dernière bille posée : une ligne sous le viseur et une ligne dans le chat. Une bille qui gagne au moins `fete-a-partir-de` (le palier beau) fait sa fête entière, avec son titre ; une fête plus petite ne coupe pas une plus grande, une seule tension à la fois joue sur le modèle (une bille dont le palier est plus haut la relance, les autres la rejoignent) et l'animation de clic du modèle ne repart que quand il n'en joue plus aucune. Une bille lâchée seule se joue comme avant. Pour limiter les paquets, une bille lâchée pendant qu'une autre roule change de place tous les `pas-ticks` (2) et les déplacements de toutes les billes d'une machine partent en un seul paquet par tick. `actif: false` rend la Cascade à une bille à la fois.

Pendant les attentes, une barre se vide sur l'étiquette : les mises de la roulette (avec le décompte en grand au-dessus de la roue, la barre d'objets des joueurs qui ont misé et un tic les dernières secondes) et le duel qui attend un adversaire (la pièce flotte et tourne au-dessus du plateau, celui qui a ouvert le duel lit son attente au-dessus de sa barre d'objets).

La boutique du casino (`boutique` de `config.yml`, `menus/boutique.yml`) vend les sept décorations du casino : un bouton « Boutique du casino » dans le menu d'une machine et dans sa fiche des gains l'ouvre à tout joueur, qui y lit pour chaque décoration son nom, ce qu'elle est en une ligne et son prix, chaque ligne du prix en vert quand il peut payer et en rouge avec ce qui lui manque sinon. Le prix par défaut est 10 000 000 Monnaie, 500 points de métier et 3 éclats d'écho ; un montant à 0 retire ce paiement du prix. Un clic ouvre une fenêtre de confirmation, dont le bouton « Acheter » revérifie tout avant de rien prendre : le joueur doit avoir une île et y gérer le casino (chef, ou droit « Gérer le casino »), avoir une case libre dans son inventaire, avoir de quoi payer chaque ligne du prix, et ne pas avoir atteint la limite. Le paiement est tout ou rien : les éclats, la Monnaie, les points, puis la décoration est donnée ; un paiement ou une livraison qui échoue rend tout ce qui a été pris. La limite est glissante (`boutique.limite`, 168 heures par défaut) : un achat par joueur et un par île, donc un second membre de l'île ne peut pas acheter pendant la semaine de l'île ; la boutique dit quand le prochain achat est possible (« dans 3 j 4 h »), à la minute près vers le haut. Les points de métier sont ceux de SHJobs, sans dépendre de son code : ils se lisent par le placeholder `%shjobs_player_points%` de PlaceholderAPI (sans lui, ou si le placeholder ne rend pas un nombre, le paiement en points compte comme manquant), se prennent par la commande de console `shjobsadmin points remove {joueur} {points}` (que SHJobs exécute au tick suivant : le casino relit les points `boutique.points.verification-ticks` plus tard et le dit à la console s'ils n'ont pas baissé), et se rendent par `shjobsadmin points give {joueur} {points}` si l'achat n'aboutit pas. Seuls les éclats d'écho simples du sac comptent : un éclat renommé, décrit ou marqué par un plugin n'est jamais compté ni pris. La décoration est donnée par la commande de console `blockdisplaycreator custom-block give {modele} {joueur} 1 silent`, telle que le fichier de BlockDisplayCreator la définit, sans être liée à une île. Chaque achat est écrit dans la table `achats` (numéro, joueur, île, modèle, Monnaie, points, éclats, date, relue au démarrage pour la limite) et dans le fichier « achats » de SHLogs.

Un nouveau propriétaire de machine lit une explication en quatre étapes (remplir la caisse, choisir la mise et le profil, ouvrir la machine, faire venir des joueurs : les visiteurs jouent, le propriétaire ne joue pas sur ses machines et la marge de la maison va dans sa caisse), dans une fenêtre avec les boutons « Configurer la machine » (le menu de cette machine) et « Compris ». Elle s'ouvre toute seule la première fois qu'un joueur pose une machine de casino (`accueil.delai-pose-ticks` après la pose, pour qui gère l'île), par le lien « Comment ça marche » de la ligne de bienvenue, et par le livre du menu de la machine. Un joueur qui l'a lue est noté dans la table `accueil` : elle ne s'ouvre plus d'elle-même et la ligne de bienvenue ne lui est plus dite. `/shcasino accueil <joueur>` envoie cette ligne de bienvenue (deux lignes de chat, la première avec le lien cliquable, resté valable `accueil.lien-heures`) à un joueur en ligne qui n'a jamais lu l'explication : à lancer depuis la console après avoir donné une machine, par exemple dans les `commandes` d'un lot d'enchère du serveur (`blockdisplaycreator custom-block give casino_machine_classique %player% 1 silent`, puis `shcasino accueil %player%`) ; la boutique la lance elle-même après un achat. Le menu d'une machine met en avant la prochaine étape : le bouton de la caisse brille avec la ligne « Étape suivante » tant que la caisse ne couvre pas le plus gros gain de la machine, puis le bouton d'ouverture tant que la machine est fermée ; et quand sa machine est ouverte, il rappelle à son propriétaire qu'il n'y joue pas.

Une permission de jeu se règle dans `config.yml` (`jouer.permission`), par exemple celle qu'un plugin de temps de jeu donne après quelques heures. Tout se joue sur les décorations, il n'y a aucune commande pour les joueurs.

Utilisé sur : **Opale**.

## Dépendances

- Nécessaires au jeu : `BlockDisplayCreator` 1.5.4.4 version SkyHand (avec ses événements de clic et de pose des blocs), `Vault` (argent des joueurs et des caisses), `SuperiorSkyblock2` (propriétaire d'île et privilège « Gérer le casino »)
- Optionnelles : `SHLogs` (journal des parties, des caisses et des achats), `PlaceholderAPI` (les points de métier de SHJobs, pour payer dans la boutique ; sans lui, le prix en points ne peut pas se payer)

HikariCP et le pilote MariaDB sont chargés par `libraries:` de `plugin.yml` ; les tables vont dans une base MariaDB.

plugin.yml`.

## Commandes

Les commandes du staff sont des sous-commandes de `/shcasino`, utilisables aussi depuis la console, chacune avec sa permission `shcasino.admin.<sous-commande>`.

| Commande | Alias | Description | Permission |
|---|---|---|---|
| `/shcasino reload` | — | Recharge les fichiers de configuration. | `shcasino.admin.reload` |
| `/shcasino info` | — | Fiche de la machine ou de la roulette visée. | `shcasino.admin.info` |
| `/shcasino cashbox <joueur> [add\|remove <montant>]` | — | Caisse de l'île d'un joueur : la lire, y ajouter ou en retirer de la Monnaie. | `shcasino.admin.cashbox` |
| `/shcasino close` | — | Ferme la machine ou la roulette visée. | `shcasino.admin.close` |
| `/shcasino pause` | — | Coupe toutes les parties du serveur ; celles en cours se terminent. | `shcasino.admin.pause` |
| `/shcasino resume` | — | Rouvre les parties. | `shcasino.admin.resume` |
| `/shcasino fete <palier>` | — | Joue la fête d'un palier sur la machine à sous ou la Cascade visée, sans argent (pour régler `fete.paliers`). | `shcasino.admin.fete` |
| `/shcasino accueil <joueur>` | — | Dit à un joueur en ligne qu'il a une machine de casino, avec le lien « Comment ça marche », tant qu'il n'a pas lu l'explication. À lancer depuis la console après avoir donné une machine. | `shcasino.admin.accueil` |

## Permissions

| Permission | Description | Par défaut |
|---|---|---|
| `shcasino.play` | Jouer aux machines à sous, aux roulettes, au Pile ou Face et aux Cascades des îles. | `true` |
| `shcasino.admin` | Toutes les sous-commandes de `/shcasino`. | `op` |
| `shcasino.admin.reload` | `/shcasino reload`, recharge les fichiers de configuration. | `op` |
| `shcasino.admin.info` | `/shcasino info`, fiche de la machine ou de la roulette visée. | `op` |
| `shcasino.admin.cashbox` | `/shcasino cashbox <joueur> [add\|remove <montant>]`, caisse d'un joueur. | `op` |
| `shcasino.admin.close` | `/shcasino close`, ferme la machine ou la roulette visée. | `op` |
| `shcasino.admin.pause` | `/shcasino pause`, coupe toutes les parties du serveur. | `op` |
| `shcasino.admin.resume` | `/shcasino resume`, rouvre les parties. | `op` |
| `shcasino.admin.fete` | `/shcasino fete <palier>`, montre la fête d'un palier sur la machine à sous ou la Cascade visée. | `op` |
| `shcasino.admin.accueil` | `/shcasino accueil <joueur>`, envoie la ligne de bienvenue du casino à un joueur qui n'a jamais lu l'explication. | `op` |

## Configuration

Fichiers par défaut, avec des valeurs d'exemple (le mot de passe de la base de données est à remplir). Cliquez sur un fichier pour l'ouvrir :

<pre>
plugins/SHCasino/
├── <a href="src/main/resources/config.yml">config.yml</a>               base de données, permission de jeu, mises, taxe, retour des profils, roulette, Pile ou Face, Cascade, boutique, accueil, rendu, sons
├── <a href="src/main/resources/messages.yml">messages.yml</a>             tous les textes
├── <a href="src/main/resources/modeles.yml">modeles.yml</a>              les décorations qui sont des jeux : rouleaux, roue, bille, pièce, picots et bacs de la Cascade
├── jeux/
│   ├── <a href="src/main/resources/jeux/machine-a-sous.yml">machine-a-sous.yml</a>   symboles et profils de gains des machines à sous
│   ├── <a href="src/main/resources/jeux/roulette.yml">roulette.yml</a>         types de mise, profils et roues des roulettes
│   └── <a href="src/main/resources/jeux/cascade.yml">cascade.yml</a>          profils de gains des Cascades (cinq multiplicateurs, du bord au centre)
└── menus/
    ├── <a href="src/main/resources/menus/proprietaire.yml">proprietaire.yml</a>     menu d'une machine pour qui la gère
    ├── <a href="src/main/resources/menus/tapis.yml">tapis.yml</a>            tapis de mise d'une roulette
    ├── <a href="src/main/resources/menus/pile-ou-face.yml">pile-ou-face.yml</a>     les deux menus du Pile ou Face
    ├── <a href="src/main/resources/menus/gains.yml">gains.yml</a>            fiche des gains d'une machine
    └── <a href="src/main/resources/menus/boutique.yml">boutique.yml</a>         menu de la boutique du casino
</pre>

Le nom du serveur (`serveur`) et la section `base-de-donnees` de `config.yml` demandent un redémarrage. Si la base ne répond pas au démarrage, le casino reste fermé et réessaie de démarrer tout seul, de plus en plus lentement (`base.reessai-secondes` et `base.reessai-plafond-secondes`). Un jeu de tables (préfixe) ne sert qu'à un seul serveur : un deuxième serveur sur les mêmes tables est refusé au démarrage.

Chaque partie (une ligne par joueur) va dans le fichier `parties` de SHLogs, chaque mouvement de caisse (dépôt, retrait, réglage du staff, île supprimée) dans le fichier `caisse`, chaque achat de la boutique dans le fichier `achats` ; sans SHLogs, la console les montre. Au démarrage, la caisse d'une île que SuperiorSkyblock2 ne connaît plus est rendue une seule fois au chef de l'île, tel que le dernier mouvement de sa caisse l'a écrit, jamais au joueur du mouvement ; sans chef écrit elle reste en base et la console le dit (`suivi.reconciliation`). Le chef d'une île, ou un membre qui gère le casino, lit à sa connexion un résumé des parties jouées pendant son absence. Un clic droit accroupi sur une machine ouverte montre sa fiche des gains (`menus/gains.yml`).

## Compilation

Java 25 et Maven. Le jar de BlockDisplayCreator version SkyHand (branche `skyhand` du fork) doit d'abord être installé dans le dépôt Maven local :

```bash
mvn install          # dans le fork BlockDisplayCreator
mvn clean package    # ici
```

Le jar est généré dans `target/`. Les tests unitaires sont lancés par la construction.

---

<div align="center">

<sub>Développé par <b>Cry_Legende</b> pour le serveur <b>SkyHand</b> · Tous droits réservés</sub>

</div>
