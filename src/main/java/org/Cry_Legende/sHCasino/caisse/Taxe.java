package org.Cry_Legende.sHCasino.caisse;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * La taxe du serveur sur une mise, prise sur la part du propriétaire : le joueur qui gagne n'est jamais taxé, et la taxe
 * disparaît de l'économie.
 */
public final class Taxe {

    private static final BigDecimal CENT = BigDecimal.valueOf(100);

    private Taxe() {
    }

    /**
     * La taxe sur {@code mise} centimes à {@code pourcent} pour cent (de 0 à 100), arrondie au centime inférieur : une
     * mise trop petite pour donner un centime n'est pas taxée.
     */
    public static long sur(long mise, BigDecimal pourcent) {
        Objects.requireNonNull(pourcent, "pourcent");
        if (mise < 0) {
            throw new IllegalArgumentException("une mise ne peut pas être négative (" + mise + " donné)");
        }
        if (pourcent.signum() < 0 || pourcent.compareTo(CENT) > 0) {
            throw new IllegalArgumentException("la taxe doit aller de 0 à 100 % (" + pourcent.toPlainString() + " donné)");
        }
        return BigDecimal.valueOf(mise).multiply(pourcent).divide(CENT, 0, RoundingMode.FLOOR).longValueExact();
    }
}
