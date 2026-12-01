package org.Cry_Legende.sHCasino.argent;

import java.util.UUID;

/**
 * Le compte d'un joueur, en centimes. Les échanges de l'argent des joueurs passent par là pour que les tests puissent
 * mettre un faux compte à la place de Vault. Ne sert que sur le fil du serveur.
 */
public interface PorteMonnaie {

    /** Ce que le joueur a, en centimes ; 0 si l'économie n'est pas là. */
    long solde(UUID joueur);

    /**
     * Prend {@code centimes} au joueur. Rend faux, ou lève, seulement si aucun argent n'a bougé : le joueur n'a pas assez,
     * ou l'économie refuse, ou elle est en panne.
     */
    boolean retirer(UUID joueur, long centimes);

    /**
     * Ajoute {@code centimes} au joueur. Rend faux, ou lève, seulement si aucun argent n'a bougé : l'économie refuse ou
     * elle est en panne.
     */
    boolean deposer(UUID joueur, long centimes);
}
