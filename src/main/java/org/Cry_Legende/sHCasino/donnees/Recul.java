package org.Cry_Legende.sHCasino.donnees;

import java.time.Duration;

/**
 * Le temps à attendre avant de réessayer quelque chose qui vient d'échouer (la base qui ne répond pas au démarrage) : le
 * premier délai, doublé à chaque échec, jamais plus que le plafond. Rien ne tourne en boucle et l'attente ne grandit pas
 * sans fin.
 */
public final class Recul {

    private Recul() {
    }

    /**
     * Le délai après le {@code echecs}-ième échec de suite (1 pour le premier) : {@code premier} × 2^(échecs - 1), au plus
     * {@code plafond}.
     *
     * @throws IllegalArgumentException si {@code echecs} est inférieur à 1
     */
    public static Duration delai(int echecs, Duration premier, Duration plafond) {
        if (echecs < 1) {
            throw new IllegalArgumentException("il faut au moins un échec pour attendre (" + echecs + " donné)");
        }
        if (premier.compareTo(plafond) >= 0) {
            return plafond;
        }
        // au-delà de 30 doublements le plafond est de toute façon dépassé, et le décalage ne déborde jamais
        long facteur = 1L << Math.min(echecs - 1, 30);
        Duration delai = premier.multipliedBy(facteur);
        return delai.compareTo(plafond) > 0 ? plafond : delai;
    }
}
