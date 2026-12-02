package org.Cry_Legende.sHCasino.donnees;

import java.util.Objects;
import java.util.UUID;

/**
 * Une écriture en base, décrite par des valeurs qui ne bougent plus : elle part sur le fil d'écriture, jamais sur celui du
 * serveur, et se lit dans les journaux telle quelle si elle ne peut pas être écrite.
 *
 * <p>Les montants sont en centimes, les dates en millisecondes. Chaque écriture se rejoue sans danger (une ligne écrite
 * deux fois reste une seule ligne) : si la base a validé mais que la réponse s'est perdue, le nouvel essai ne casse rien.
 * Un champ obligatoire absent est refusé tout de suite, sur le fil qui crée l'opération, plutôt que de bloquer plus tard
 * toute la file d'écriture.
 */
public sealed interface Operation {

    /** Une partie jouée, une ligne de l'historique. */
    record PartieJouee(long id, long machine, UUID ile, UUID joueur, String jeu, long mise, long taxe, long gain,
                       String resultat, long date) implements Operation {
        public PartieJouee {
            Objects.requireNonNull(ile, "ile");
            Objects.requireNonNull(joueur, "joueur");
            Objects.requireNonNull(jeu, "jeu");
            Objects.requireNonNull(resultat, "resultat");
        }
    }

    /** Le solde de la caisse d'une île ; la dernière écriture remplace les précédentes. */
    record SoldeCaisse(UUID ile, long solde, long date) implements Operation {
        public SoldeCaisse {
            Objects.requireNonNull(ile, "ile");
        }
    }

    /** Un gain que le joueur n'a pas encore reçu, gardé en base jusqu'à ce qu'il soit payé. {@code date} = sa création. */
    record GainDuCree(long id, UUID joueur, long montant, String raison, Long partie, long date) implements Operation {
        public GainDuCree {
            Objects.requireNonNull(joueur, "joueur");
            Objects.requireNonNull(raison, "raison");
        }
    }

    /** Un gain dû qui n'est plus dû : sa ligne disparaît, et l'argent est versé juste après. */
    record GainDuSolde(long id) implements Operation {
    }

    /**
     * Un mouvement de la caisse d'une île (dépôt, retrait, réglage du staff, île fermée), avec le solde qu'il laisse. {@code chef} :
     * le chef de l'île au moment où la ligne s'écrit, null quand il n'est pas connu ; c'est à lui que revient la caisse d'une île
     * qui disparaît sans que le casino l'ait vu.
     */
    record MouvementCaisse(long id, UUID ile, UUID joueur, long montant, long soldeApres, String raison, long date,
                           UUID chef) implements Operation {
        public MouvementCaisse {
            Objects.requireNonNull(ile, "ile");
            Objects.requireNonNull(raison, "raison");
        }

        /** Sans chef connu. */
        public MouvementCaisse(long id, UUID ile, UUID joueur, long montant, long soldeApres, String raison, long date) {
            this(id, ile, joueur, montant, soldeApres, raison, date, null);
        }
    }

    /**
     * Une machine ou une roulette posée, avec son état : créée la première fois, mise à jour ensuite. {@code mises} : les mises
     * qu'une table de Pile ou Face autorise, en centimes, de la plus petite à la plus grande, séparées par des virgules
     * (« 100000,500000 ») ; null = toutes celles de pile-ou-face.mises, et pour les autres jeux. {@code options} : les réglages
     * de la machine qui n'ont pas de colonne à eux, « clé=valeur;clé=valeur » (« caisse=non ») ; null = aucun.
     */
    record MachineEcrite(long id, String serveur, String monde, int x, int y, int z, String modele, UUID ile,
                         boolean ouverte, long mise, String profil, String nom, long recordGain, UUID recordJoueur,
                         Long recordDate, long pose, String mises, String options) implements Operation {
        public MachineEcrite {
            Objects.requireNonNull(serveur, "serveur");
            Objects.requireNonNull(monde, "monde");
            Objects.requireNonNull(modele, "modele");
            Objects.requireNonNull(profil, "profil");
        }

        /** Une machine sans mises choisies (toutes celles du jeu). */
        public MachineEcrite(long id, String serveur, String monde, int x, int y, int z, String modele, UUID ile,
                             boolean ouverte, long mise, String profil, String nom, long recordGain, UUID recordJoueur,
                             Long recordDate, long pose) {
            this(id, serveur, monde, x, y, z, modele, ile, ouverte, mise, profil, nom, recordGain, recordJoueur, recordDate, pose,
                    null, null);
        }

        /** Une machine sans options. */
        public MachineEcrite(long id, String serveur, String monde, int x, int y, int z, String modele, UUID ile,
                             boolean ouverte, long mise, String profil, String nom, long recordGain, UUID recordJoueur,
                             Long recordDate, long pose, String mises) {
            this(id, serveur, monde, x, y, z, modele, ile, ouverte, mise, profil, nom, recordGain, recordJoueur, recordDate, pose,
                    mises, null);
        }
    }

    /** Une machine ou une roulette retirée. */
    record MachineSupprimee(long id) implements Operation {
    }

    /**
     * Une décoration du casino achetée dans la boutique : l'historique des achats, que la limite par semaine relit au
     * démarrage. {@code argent} en centimes, {@code points} de métier, {@code eclats} d'écho : ce que l'achat a coûté.
     */
    record AchatBoutique(long id, UUID joueur, UUID ile, String modele, long argent, long points, int eclats, long date)
            implements Operation {
        public AchatBoutique {
            Objects.requireNonNull(joueur, "joueur");
            Objects.requireNonNull(ile, "ile");
            Objects.requireNonNull(modele, "modele");
        }
    }

    /** Un joueur a lu l'explication du casino (fenêtre d'accueil) : elle ne s'ouvre plus d'elle-même pour lui. */
    record AccueilVu(UUID joueur, long date) implements Operation {
        public AccueilVu {
            Objects.requireNonNull(joueur, "joueur");
        }
    }

    /** Une île supprimée : sa caisse et ses machines s'en vont, l'historique des parties reste. */
    record IleSupprimee(UUID ile) implements Operation {
        public IleSupprimee {
            Objects.requireNonNull(ile, "ile");
        }
    }
}
