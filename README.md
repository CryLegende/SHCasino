<div align="center">

<img src="assets/logo.png" alt="SkyHand" width="140">

# SHCasino

*Machines à sous et roulettes en décorations, jouées par les visiteurs des îles.*

<img src="https://img.shields.io/badge/Paper-26.3-f2a900?style=for-the-badge" alt="Paper 26.3"> <img src="https://img.shields.io/badge/Java-25-e76f00?style=for-the-badge" alt="Java 25"> <img src="https://img.shields.io/badge/SkyHand-Opale%20(pr%C3%A9vu)-3aa655?style=for-the-badge" alt="SkyHand Opale (prévu)">

</div>

---

## Présentation

Machines à sous et roulettes en décorations, jouées par les visiteurs des îles.

Le propriétaire d'une île pose une machine à sous ou une roulette (des décorations de BlockDisplayCreator), l'ouvre aux
visiteurs et l'alimente par la caisse de son île. Un visiteur clique sur la décoration, choisit sa mise et joue : les
mises entrent dans la caisse, les gains en sortent, et la caisse couvre toujours le plus gros gain possible avant
d'accepter une mise. Tout se joue sur la décoration, il n'y a aucune commande pour les joueurs.

Prévu pour : **Opale** (pas encore installé).

## Dépendances

- Optionnelles : `Vault` (argent des joueurs et des caisses), `SuperiorSkyblock2` (privilège et propriétaire d'île), `BlockDisplayCreator` (décorations des machines et des roulettes), `SHLogs` (journal des parties)

HikariCP et le pilote MariaDB sont chargés par `libraries:` de `plugin.yml`.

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

## Permissions

| Permission | Description | Par défaut |
|---|---|---|
| `shcasino.play` | Jouer aux machines à sous et aux roulettes des îles. | `true` |
| `shcasino.admin` | Toutes les sous-commandes de `/shcasino`. | `op` |
| `shcasino.admin.reload` | `/shcasino reload`, recharge les fichiers de configuration. | `op` |
| `shcasino.admin.info` | `/shcasino info`, fiche de la machine ou de la roulette visée. | `op` |
| `shcasino.admin.cashbox` | `/shcasino cashbox <joueur> [add\|remove <montant>]`, caisse d'un joueur. | `op` |
| `shcasino.admin.close` | `/shcasino close`, ferme la machine ou la roulette visée. | `op` |
| `shcasino.admin.pause` | `/shcasino pause`, coupe toutes les parties du serveur. | `op` |
| `shcasino.admin.resume` | `/shcasino resume`, rouvre les parties. | `op` |

## Configuration

Fichiers par défaut, avec des valeurs d'exemple (le mot de passe de la base de données est à remplir). Cliquez sur un fichier pour l'ouvrir :

<pre>
plugins/SHCasino/
├── <a href="src/main/resources/config.yml">config.yml</a>     base de données, permission de jeu, mises, taxe, retour des profils, roulette, rendu, sons
└── <a href="src/main/resources/messages.yml">messages.yml</a>   tous les textes
</pre>

Le nom du serveur (`serveur`) et la section `base-de-donnees` de `config.yml` demandent un redémarrage. Si la base ne répond pas au démarrage, le casino reste fermé et réessaie de démarrer tout seul, de plus en plus lentement (`base.reessai-secondes` et `base.reessai-plafond-secondes`). Un jeu de tables (préfixe) ne sert qu'à un seul serveur : un deuxième serveur sur les mêmes tables est refusé au démarrage.

Chaque partie (une ligne par joueur) va dans le fichier `parties` de SHLogs, chaque mouvement de caisse (dépôt, retrait, réglage du staff, île supprimée) dans le fichier `caisse` ; sans SHLogs, la console les montre. Au démarrage, la caisse d'une île que SuperiorSkyblock2 ne connaît plus est rendue une seule fois au chef de l'île, tel que le dernier mouvement de sa caisse l'a écrit, jamais au joueur du mouvement ; sans chef écrit elle reste en base et la console le dit (`suivi.reconciliation`). Le chef d'une île, ou un membre qui gère le casino, lit à sa connexion un résumé des parties jouées pendant son absence. Un clic droit accroupi sur une machine ouverte montre sa fiche des gains (`menus/gains.yml`).

## Compilation

Java 25 et Maven :

```bash
mvn clean package
```

Le jar est généré dans `target/`. Les tests unitaires sont lancés par la construction.

---

<div align="center">

<sub>Développé par <b>Cry_Legende</b> pour le serveur <b>SkyHand</b> · Tous droits réservés</sub>

</div>
