package org.Cry_Legende.sHCasino.jeux.sous;

import java.util.List;

/**
 * Une ligne du tableau des gains : la combinaison ({@code trois:<id>} ou {@code deux:<id>}), les symboles à montrer (trois
 * pour trois pareils, deux pour deux pareils suivis d'un autre), le gain en centièmes de mise et la chance de la voir sortir
 * sur une partie (0 à 1).
 */
public record LigneGain(String combinaison, List<Symbole> symboles, int multiplicateurCentiemes, double chance) {
}
