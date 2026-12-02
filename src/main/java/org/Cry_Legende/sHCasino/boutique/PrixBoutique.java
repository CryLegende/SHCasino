package org.Cry_Legende.sHCasino.boutique;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;

/**
 * Ce que coûte une décoration de la boutique du casino : de la Monnaie (en centimes), des points de métier et des éclats
 * d'écho. Un montant à 0 retire ce paiement du prix.
 *
 * @param argent la Monnaie, en centimes
 * @param points les points de métier
 * @param eclats les éclats d'écho (des objets simples du jeu)
 */
public record PrixBoutique(long argent, long points, int eclats) {

    /** Les trois paiements d'un prix, dans l'ordre où le prix les écrit. */
    public enum Composant {
        ARGENT,
        POINTS,
        ECLATS
    }

    /**
     * Ce que le joueur a pour payer.
     *
     * @param argent sa Monnaie, en centimes
     * @param points ses points de métier ; vide quand ils ne se lisent pas (PlaceholderAPI ou son placeholder absent)
     * @param eclats ses éclats d'écho simples, ceux qu'une vente peut prendre
     */
    public record Possession(long argent, OptionalLong points, int eclats) {
    }

    /**
     * Une ligne du prix, avec ce que le joueur a et ce qui lui manque.
     *
     * @param prix     ce que ce paiement demande
     * @param possede  ce que le joueur en a (0 quand ses points ne se lisent pas)
     * @param illisible vrai quand le joueur a peut-être de quoi payer mais que le casino ne peut pas le lire
     */
    public record Ligne(Composant composant, long prix, long possede, boolean illisible) {

        /** Ce que le joueur a de quoi payer ; faux aussi quand ce qu'il a ne se lit pas. */
        public boolean suffisant() {
            return !this.illisible && this.possede >= this.prix;
        }

        /** Ce qui manque pour payer, 0 quand le joueur a assez ou que son avoir ne se lit pas. */
        public long manque() {
            return this.illisible ? 0 : Math.max(0, this.prix - this.possede);
        }
    }

    public PrixBoutique {
        if (argent < 0 || points < 0 || eclats < 0) {
            throw new IllegalArgumentException("un prix ne peut pas être négatif (" + argent + " centimes, " + points + " points, "
                    + eclats + " éclats)");
        }
    }

    /** Vrai quand rien n'est à payer. */
    public boolean gratuit() {
        return this.argent == 0 && this.points == 0 && this.eclats == 0;
    }

    /** Une ligne par paiement que le prix demande (ceux à 0 n'y sont pas), dans l'ordre Monnaie, points, éclats. */
    public List<Ligne> lignes(Possession possession) {
        List<Ligne> lignes = new ArrayList<>(3);
        if (this.argent > 0) {
            lignes.add(new Ligne(Composant.ARGENT, this.argent, possession.argent(), false));
        }
        if (this.points > 0) {
            lignes.add(new Ligne(Composant.POINTS, this.points, possession.points().orElse(0), possession.points().isEmpty()));
        }
        if (this.eclats > 0) {
            lignes.add(new Ligne(Composant.ECLATS, this.eclats, possession.eclats(), false));
        }
        return List.copyOf(lignes);
    }

    /** Les paiements que le joueur ne peut pas faire, dans l'ordre du prix ; vide quand il peut tout payer. */
    public List<Ligne> manques(Possession possession) {
        return lignes(possession).stream().filter(ligne -> !ligne.suffisant()).toList();
    }
}
