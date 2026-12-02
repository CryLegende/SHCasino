package org.Cry_Legende.sHCasino.boutique;

import org.bukkit.Material;

import java.util.List;

/**
 * Les éclats d'écho d'un inventaire. Seuls comptent les objets simples du jeu, sans nom, sans description, sans modèle ni
 * donnée ajoutée : un éclat renommé ou marqué par un plugin n'est jamais compté ni pris. Ne touche pas le serveur : une pile
 * se décrit par {@link Pile}, que l'inventaire du joueur implémente.
 */
public final class Eclats {

    /** Une pile d'objets d'un inventaire. */
    public interface Pile {

        /** L'objet de la pile. */
        Material type();

        /** Vrai quand l'objet n'a rien de plus que ce que le jeu lui donne : ni nom, ni description, ni modèle, ni donnée. */
        boolean simple();

        int nombre();

        /** Fixe le nombre d'objets de la pile ; 0 la vide. */
        void nombre(int nombre);
    }

    private Eclats() {
    }

    /** Le nombre d'objets simples de ce type dans ces piles. */
    public static int compter(Iterable<? extends Pile> piles, Material type) {
        long total = 0;
        for (Pile pile : piles) {
            if (retenue(pile, type)) {
                total += pile.nombre();
            }
        }
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    /**
     * Prend exactement {@code nombre} objets simples de ce type, pile après pile. Rend faux, sans rien prendre, quand il n'y en
     * a pas assez : tout ou rien. Un nombre de 0 ou moins ne prend rien et rend vrai.
     */
    public static boolean retirer(List<? extends Pile> piles, Material type, int nombre) {
        if (nombre <= 0) {
            return true;
        }
        if (compter(piles, type) < nombre) {
            return false;
        }
        int reste = nombre;
        for (Pile pile : piles) {
            if (reste == 0) {
                break;
            }
            if (!retenue(pile, type)) {
                continue;
            }
            int pris = Math.min(reste, pile.nombre());
            pile.nombre(pile.nombre() - pris);
            reste -= pris;
        }
        return true;
    }

    private static boolean retenue(Pile pile, Material type) {
        return pile.simple() && pile.nombre() > 0 && type == pile.type();
    }
}
