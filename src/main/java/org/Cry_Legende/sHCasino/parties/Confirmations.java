package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.FilPrincipal;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * Ce qu'on retient des clics d'un joueur sur une machine, jusqu'à ce qu'il se déconnecte ou que la machine soit retirée.
 *
 * <ul>
 *   <li><b>Clic maintenu</b> ({@link #compte}) : tant que le clic droit reste enfoncé, le jeu répète le clic tout seul.
 *       Ces clics répétés ne comptent pas : seul le premier compte, et il faut relâcher puis recliquer pour que le suivant
 *       compte. Un clic maintenu ne confirme donc jamais une mise et ne lance jamais une partie de lui-même.</li>
 *   <li><b>Confirmation</b> ({@link #confirmer}) : le premier clic sur une machine ne joue pas, il demande de recliquer ;
 *       une fois confirmée, la mise de cette machine joue à chaque clic jusqu'au départ du joueur ou un changement de
 *       mise.</li>
 * </ul>
 *
 * <p>Ne sert que sur le fil du serveur. L'horloge est en millisecondes.
 */
public final class Confirmations {

    private record Cle(UUID joueur, long machine) {
    }

    private record Etat(long mise, long depuis, boolean confirmee) {
    }

    /** Le dernier clic d'un joueur sur une machine, et s'il fait partie d'un clic maintenu. */
    private record Clic(long dernier, boolean maintenu) {
    }

    private final Map<Cle, Etat> etats = new HashMap<>();
    private final Map<Cle, Clic> clics = new HashMap<>();
    private final LongSupplier horloge;

    public Confirmations(LongSupplier horloge) {
        this.horloge = Objects.requireNonNull(horloge, "horloge");
    }

    /**
     * Note un clic du joueur sur la machine et dit s'il compte. Un clic qui suit le précédent de moins de
     * {@code maintienMs} vient d'un clic maintenu : il ne compte pas. Après un clic maintenu, un clic ne compte de nouveau
     * qu'une fois passées {@code relacheMs} sans aucun clic (le joueur a relâché puis recliqué). Chaque clic, qu'il compte
     * ou non, repart de zéro pour le suivant. Un {@code maintienMs} à 0 fait compter tous les clics.
     */
    public boolean compte(UUID joueur, long machine, long maintienMs, long relacheMs) {
        FilPrincipal.verifier("clics sur une machine");
        Cle cle = new Cle(joueur, machine);
        long maintenant = this.horloge.getAsLong();
        Clic avant = this.clics.get(cle);
        boolean compte;
        if (avant == null) {
            compte = true;
        } else {
            long ecart = maintenant - avant.dernier();
            compte = ecart >= (avant.maintenu() ? relacheMs : maintienMs);
        }
        this.clics.put(cle, new Clic(maintenant, !compte));
        return compte;
    }

    /**
     * Vrai si ce clic joue : mise déjà confirmée sur cette machine, ou premier clic il y a au plus {@code fenetreMs}. Faux :
     * ce clic est retenu comme premier clic (le joueur doit recliquer). Une autre mise sur la même machine redemande.
     */
    public boolean confirmer(UUID joueur, long machine, long mise, long fenetreMs) {
        FilPrincipal.verifier("confirmation d'une mise");
        Cle cle = new Cle(joueur, machine);
        long maintenant = this.horloge.getAsLong();
        Etat etat = this.etats.get(cle);
        if (etat != null && etat.mise() == mise) {
            if (etat.confirmee()) {
                return true;
            }
            if (maintenant - etat.depuis() <= fenetreMs) {
                this.etats.put(cle, new Etat(mise, etat.depuis(), true));
                return true;
            }
        }
        this.etats.put(cle, new Etat(mise, maintenant, false));
        return false;
    }

    /** Le joueur s'en va : ses confirmations et ses clics sont oubliés. */
    public void oublier(UUID joueur) {
        FilPrincipal.verifier("confirmation d'une mise");
        this.etats.keySet().removeIf(c -> c.joueur().equals(joueur));
        this.clics.keySet().removeIf(c -> c.joueur().equals(joueur));
    }

    /** La machine est retirée : ce qu'on retenait d'elle est oublié. */
    public void oublierMachine(long machine) {
        FilPrincipal.verifier("confirmation d'une mise");
        this.etats.keySet().removeIf(c -> c.machine() == machine);
        this.clics.keySet().removeIf(c -> c.machine() == machine);
    }
}
