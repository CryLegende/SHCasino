package org.Cry_Legende.sHCasino.duel;

import org.Cry_Legende.sHCasino.caisse.Taxe;

import java.math.BigDecimal;

/**
 * Le partage du pot de deux mises égales, en centimes : la commission du propriétaire est prise sur le pot, la taxe du
 * serveur sur chaque mise, et elle sort de la commission. Le gagnant reçoit le pot moins la commission ; la caisse de l'île
 * reçoit le reste de la commission, jamais moins de 0.
 *
 * @param mise           la mise de chaque joueur
 * @param pot            les deux mises
 * @param commission     la commission du propriétaire, arrondie au centime inférieur sur le pot
 * @param taxeChallenger la taxe de la mise de celui qui a ouvert le duel
 * @param taxeAdversaire la taxe de la mise de celui qui l'a relevé
 * @param gain           ce que reçoit le gagnant : le pot moins la commission
 * @param part           ce que reçoit la caisse : la commission moins les deux taxes
 */
public record Partage(long mise, long pot, long commission, long taxeChallenger, long taxeAdversaire, long gain, long part) {

    /**
     * Le partage d'un pot de deux mises de {@code mise} centimes.
     *
     * @throws IllegalArgumentException quand la mise n'est pas positive, que la commission sort de 0 à 100 %, ou que les taxes
     *                                  dépassent la commission (la part serait négative)
     * @throws ArithmeticException      quand un montant dépasse ce qu'un long peut dire
     */
    public static Partage de(long mise, int commissionPourcent, BigDecimal taxePourcent) {
        if (mise <= 0) {
            throw new IllegalArgumentException("la mise d'un duel doit être positive (" + mise + " donné)");
        }
        if (commissionPourcent < 0 || commissionPourcent > 100) {
            throw new IllegalArgumentException("la commission d'un duel doit aller de 0 à 100 % (" + commissionPourcent + " donné)");
        }
        long pot = Math.multiplyExact(mise, 2L);
        long commission = Taxe.sur(pot, BigDecimal.valueOf(commissionPourcent));
        long taxe = Taxe.sur(mise, taxePourcent);
        long gain = pot - commission;
        long part = commission - Math.multiplyExact(taxe, 2L);
        if (part < 0) {
            throw new IllegalArgumentException("les taxes (" + taxe + " + " + taxe + ") dépassent la commission de "
                    + commission + " sur une mise de " + mise);
        }
        return new Partage(mise, pot, commission, taxe, taxe, gain, part);
    }

    /**
     * Le partage d'une partie contre la caisse : le joueur mise {@code mise} centimes ; s'il gagne, la caisse lui paie
     * {@code paieCentiemes} centièmes de sa mise (mise comprise, {@code gain} et {@code pot}) ; quoi qu'il arrive, elle reçoit sa
     * mise moins la taxe du serveur ({@code part}). Aucune commission.
     *
     * @throws IllegalArgumentException quand la mise n'est pas positive ou que la caisse paierait une fois la mise ou moins
     * @throws ArithmeticException      quand un montant dépasse ce qu'un long peut dire
     */
    public static Partage contreLaCaisse(long mise, int paieCentiemes, BigDecimal taxePourcent) {
        if (mise <= 0) {
            throw new IllegalArgumentException("la mise d'une partie contre la caisse doit être positive (" + mise + " donné)");
        }
        if (paieCentiemes <= 100) {
            throw new IllegalArgumentException("la caisse doit payer plus d'une fois la mise (" + paieCentiemes + " centièmes donnés)");
        }
        long gain = Math.multiplyExact(mise, (long) paieCentiemes) / 100;
        long taxe = Taxe.sur(mise, taxePourcent);
        return new Partage(mise, gain, 0, taxe, 0, gain, mise - taxe);
    }
}
