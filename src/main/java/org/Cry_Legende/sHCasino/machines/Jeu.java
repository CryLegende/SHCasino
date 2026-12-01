package org.Cry_Legende.sHCasino.machines;

import org.bukkit.entity.Player;

/**
 * Un jeu que des machines font tourner : machine à sous, roulette, plus tard le duel. Fil du serveur seulement.
 * <ul>
 *   <li>{@link #clic} : un visiteur clique une machine ouverte de ce jeu ; le jeu vérifie, prend l'argent et répond
 *       lui-même.</li>
 *   <li>{@link #retrait} : la machine disparaît (cassée, île supprimée) ; le jeu rend ce qui doit l'être.</li>
 * </ul>
 */
public interface Jeu {

    /** Le nom du jeu, celui que les modèles de modeles.yml portent dans leur {@code jeu}. */
    String id();

    void clic(Player joueur, Machine machine, Modele modele);

    /**
     * La machine disparaît : le jeu rend ce qui doit l'être. Ignore une machine que ce jeu ne fait pas tourner : une machine
     * qui ne connaît pas son jeu ({@link Machine#jeu()} null) passe par tous les jeux.
     */
    void retrait(Machine machine);
}
