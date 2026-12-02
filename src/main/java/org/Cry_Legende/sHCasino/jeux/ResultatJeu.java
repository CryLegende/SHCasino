package org.Cry_Legende.sHCasino.jeux;

/**
 * Ce que tout jeu à profil rend d'une partie tirée : le gain en centièmes de la mise, et la combinaison écrite en base et dans
 * le journal ({@code trois:charbon}, {@code cascade:3}…).
 */
public interface ResultatJeu {

    /** Le gain en centièmes de la mise (150 = une mise et demie, 0 = rien). */
    int multiplicateurCentiemes();

    /** La combinaison obtenue, lisible. */
    String combinaison();
}
