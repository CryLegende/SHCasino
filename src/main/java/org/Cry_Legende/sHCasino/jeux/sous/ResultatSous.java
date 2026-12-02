package org.Cry_Legende.sHCasino.jeux.sous;

import org.Cry_Legende.sHCasino.jeux.ResultatJeu;

/**
 * Une partie tirée : l'indice du symbole de chaque rouleau (dans {@link ProfilSous#symboles()}), le gain en centièmes de
 * mise et la combinaison obtenue, {@code trois:<id>}, {@code deux:<id>} ou {@code rien}.
 */
public record ResultatSous(int[] rouleaux, int multiplicateurCentiemes, String combinaison) implements ResultatJeu {
}
