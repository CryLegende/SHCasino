package org.Cry_Legende.sHCasino.menus;

import java.util.List;

/**
 * Pure : ce qu'un menu de mise a fait lire au joueur, face à ce que la table dit à l'instant du clic. Une mise ne se prend
 * qu'aux réglages que le joueur a pu lire : si le propriétaire (ou un rechargement) les a changés depuis, le clic ne bouge
 * aucun argent, le menu se redessine avec les nouveaux réglages et le joueur lit pourquoi.
 */
final class ReglagesLus {

    private ReglagesLus() {
    }

    /** Un tapis de roulette : la valeur d'un jeton, en centimes, et le profil des types de mise (son identifiant). */
    record Tapis(long jeton, String profil) {

        /** Vrai quand la table mise encore aux réglages lus. */
        boolean accepte(Tapis maintenant) {
            return equals(maintenant);
        }
    }

    /** Un menu de Pile ou Face : la mise choisie, en centimes, et la commission de la table, en pourcent. */
    record PileOuFace(long mise, int commission) {

        /** La mise d'une table qui ne la permet plus : elle ne ressemble à aucune mise lue, donc le clic est refusé. */
        static final long INTERDITE = -1;

        /** Ce que la table dit maintenant de la mise que le joueur a choisie : elle-même si elle est permise, sinon {@link #INTERDITE}. */
        static PileOuFace maintenant(long choisie, List<Long> permises, int commission) {
            return new PileOuFace(permises.contains(choisie) ? choisie : INTERDITE, commission);
        }

        /** Vrai quand la mise lue est encore permise et que la commission est la même. */
        boolean accepte(PileOuFace maintenant) {
            return equals(maintenant);
        }

        /** Le joueur vient de choisir lui-même cette mise : elle est lue, la commission lue ne change pas. */
        PileOuFace avecMise(long autre) {
            return new PileOuFace(autre, this.commission);
        }
    }
}
