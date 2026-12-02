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
 *   <li><b>Cadence</b> ({@link #lancer}, {@link #cadence}) : à la Cascade, un clic maintenu joue, mais pas plus souvent qu'une
 *       bille tous les {@code cascade.rafale.intervalle-ticks} ; on retient quand la dernière est partie.</li>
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
    /** Quand la dernière bille d'une rafale est partie, en millisecondes. */
    private final Map<Cle, Long> lancers = new HashMap<>();
    private final LongSupplier horloge;

    /** La durée d'un tick du serveur, en millisecondes : la cadence d'une rafale se compte en ticks entiers. */
    public static final long MS_PAR_TICK = 50;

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

    /**
     * Vrai quand la mise de cette machine est déjà confirmée par un clic qui comptait : un clic maintenu peut alors jouer (à la
     * Cascade), sans jamais confirmer lui-même. Ne change rien.
     */
    public boolean confirmee(UUID joueur, long machine, long mise) {
        FilPrincipal.verifier("confirmation d'une mise");
        Etat etat = this.etats.get(new Cle(joueur, machine));
        return etat != null && etat.mise() == mise && etat.confirmee();
    }

    /** Une bille part : le prochain clic maintenu attendra {@link #cadence}. */
    public void lancer(UUID joueur, long machine) {
        FilPrincipal.verifier("cadence d'une rafale");
        this.lancers.put(new Cle(joueur, machine), this.horloge.getAsLong());
    }

    /**
     * Vrai quand une nouvelle bille peut partir : aucune n'est partie depuis ce joueur sur cette machine, ou au moins
     * {@code intervalleTicks} ticks entiers se sont écoulés depuis la dernière (le temps se compte au tick le plus proche : le
     * fil du serveur lit les clics à un tick près, un clic répété tous les 4 ticks doit passer à chaque fois). Ne change rien.
     */
    public boolean cadence(UUID joueur, long machine, int intervalleTicks) {
        FilPrincipal.verifier("cadence d'une rafale");
        Long derniere = this.lancers.get(new Cle(joueur, machine));
        return derniere == null
                || Math.round((this.horloge.getAsLong() - derniere) / (double) MS_PAR_TICK) >= intervalleTicks;
    }

    /** Le joueur s'en va : ses confirmations, ses clics et sa cadence sont oubliés. */
    public void oublier(UUID joueur) {
        FilPrincipal.verifier("confirmation d'une mise");
        this.etats.keySet().removeIf(c -> c.joueur().equals(joueur));
        this.clics.keySet().removeIf(c -> c.joueur().equals(joueur));
        this.lancers.keySet().removeIf(c -> c.joueur().equals(joueur));
    }

    /** La machine est retirée : ce qu'on retenait d'elle est oublié. */
    public void oublierMachine(long machine) {
        FilPrincipal.verifier("confirmation d'une mise");
        this.etats.keySet().removeIf(c -> c.machine() == machine);
        this.clics.keySet().removeIf(c -> c.machine() == machine);
        this.lancers.keySet().removeIf(c -> c.machine() == machine);
    }
}
