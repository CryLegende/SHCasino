package org.Cry_Legende.sHCasino.caisse;

import org.Cry_Legende.sHCasino.FilPrincipal;

import java.util.Objects;
import java.util.UUID;

/**
 * La caisse d'une île : l'argent que le propriétaire a mis pour payer les gains de ses jeux, en centimes.
 *
 * <p>Une partie réserve d'abord son gain maximum, puis prend la mise. Tant que la réserve tient, tout gain possible est
 * couvert : le propriétaire ne peut retirer que ce qui reste disponible (le solde moins les réserves). Le solde ne
 * descend jamais sous la réserve.
 *
 * <p>Une caisse n'est pas sûre entre les fils : elle ne sert que sur le fil principal du serveur. Les calculs sont exacts
 * ({@code addExact} / {@code subtractExact}) et un montant négatif est refusé.
 */
public final class Caisse {

    private final UUID ile;
    private long solde;
    private long reserve;
    private long version;

    /** Une caisse de {@code solde} centimes (zéro ou plus), sans réserve. */
    public Caisse(UUID ile, long solde) {
        if (solde < 0) {
            throw new IllegalArgumentException("le solde d'une caisse ne peut pas être négatif (" + solde + " donné)");
        }
        this.ile = Objects.requireNonNull(ile, "ile");
        this.solde = solde;
    }

    public UUID ile() {
        return ile;
    }

    /** Tout l'argent de la caisse, réservé ou non. */
    public long solde() {
        FilPrincipal.verifier("lecture de la caisse");
        return solde;
    }

    /** Ce que les parties en cours peuvent encore gagner au plus : cet argent ne peut pas être retiré. */
    public long reserve() {
        FilPrincipal.verifier("lecture de la caisse");
        return reserve;
    }

    /** Ce qui n'est pas réservé : de quoi couvrir une nouvelle partie ou un retrait. Jamais négatif. */
    public long disponible() {
        FilPrincipal.verifier("lecture de la caisse");
        return Math.max(0, solde - reserve);
    }

    /** Augmente à chaque changement de la caisse ; le fil d'écriture s'en sert pour ne sauver que ce qui a bougé. */
    public long version() {
        FilPrincipal.verifier("lecture de la caisse");
        return version;
    }

    /** Met {@code montant} de côté pour une partie ; faux, sans rien changer, s'il dépasse ce qui est disponible. */
    public boolean reserver(long montant) {
        FilPrincipal.verifier("réserve de la caisse");
        positif(montant);
        if (montant > disponible()) {
            return false;
        }
        if (montant > 0) {
            reserve = Math.addExact(reserve, montant);
            version++;
        }
        return true;
    }

    /** Rend à la caisse une réserve dont la partie n'a plus besoin (mise refusée, partie annulée). */
    public void liberer(long montant) {
        FilPrincipal.verifier("libération de la réserve");
        positif(montant);
        sousReserve(montant);
        if (montant > 0) {
            reserve = Math.subtractExact(reserve, montant);
            version++;
        }
    }

    /** Met en caisse la part du propriétaire dans une mise (la mise moins la taxe). */
    public void encaisser(long montant) {
        FilPrincipal.verifier("encaissement de la caisse");
        positif(montant);
        ajouter(montant);
    }

    /**
     * Termine une partie : rend toute la réserve de la partie ({@code reserveLiberee}) et en sort le gain du joueur, qui
     * ne peut pas dépasser cette réserve. Un joueur qui perd passe {@code gain} à zéro.
     */
    public void payerSurReserve(long reserveLiberee, long gain) {
        FilPrincipal.verifier("paiement sur la réserve");
        positif(reserveLiberee);
        positif(gain);
        if (gain > reserveLiberee) {
            throw new IllegalArgumentException("le gain (" + gain + ") dépasse la réserve de la partie (" + reserveLiberee + ")");
        }
        sousReserve(reserveLiberee);
        if (reserveLiberee > 0 || gain > 0) {
            long nouveauSolde = Math.subtractExact(solde, gain);
            reserve = Math.subtractExact(reserve, reserveLiberee);
            solde = nouveauSolde;
            version++;
        }
    }

    /** Le propriétaire met de l'argent dans la caisse. */
    public void deposer(long montant) {
        FilPrincipal.verifier("dépôt dans la caisse");
        positif(montant);
        ajouter(montant);
    }

    /** Le propriétaire retire de l'argent ; faux, sans rien changer, si cela toucherait à la réserve. */
    public boolean retirer(long montant) {
        FilPrincipal.verifier("retrait de la caisse");
        positif(montant);
        if (montant > disponible()) {
            return false;
        }
        if (montant > 0) {
            solde = Math.subtractExact(solde, montant);
            version++;
        }
        return true;
    }

    private void ajouter(long montant) {
        if (montant > 0) {
            solde = Math.addExact(solde, montant);
            version++;
        }
    }

    private void sousReserve(long montant) {
        if (montant > reserve) {
            throw new IllegalStateException("la caisse n'a que " + reserve + " de réserve, pas " + montant);
        }
    }

    private static void positif(long montant) {
        if (montant < 0) {
            throw new IllegalArgumentException("un montant ne peut pas être négatif (" + montant + " donné)");
        }
    }

    @Override public String toString() {
        return "Caisse{ile=" + ile + ", solde=" + solde + ", reserve=" + reserve + "}";
    }
}
