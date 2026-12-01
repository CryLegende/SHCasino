package org.Cry_Legende.sHCasino.ile;

/**
 * Ce qu'un joueur est pour l'île d'une machine. Le coop d'une île est un visiteur comme les autres : il joue sur ses
 * machines.
 */
public enum Role {
    /** Le chef de l'île, ou un membre à qui le droit « Gérer le casino » a été donné : il règle les machines et la caisse. */
    GESTIONNAIRE,
    /** Un membre de l'île sans ce droit : il ne règle rien et ne joue pas sur les machines de son île. */
    MEMBRE,
    /** Tous les autres : ils jouent sur les machines ouvertes. */
    VISITEUR
}
