package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.machines.Machine;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Une partie à la fois par machine et par joueur (toutes machines confondues), sauf en rafale : la Cascade laisse son joueur
 * lâcher d'autres billes tant qu'une de ses billes roule ({@link #libreEnRafale}, {@link #prendreEnRafale}). Le verrou se prend
 * quand l'argent commence à bouger et se rend à la fin de l'animation, ou tout de suite si la partie est refusée ou annulée en
 * route ; chaque bille de la rafale en prend un et en rend un, et la machine ne se libère qu'avec la dernière. Ne sert que sur le
 * fil du serveur ; les fils des régions lisent {@link Machine#occupee()}, que le verrou tient à jour.
 */
public final class Verrous {

    private final Map<UUID, Long> parJoueur = new HashMap<>();
    private final Map<Long, UUID> parMachine = new HashMap<>();
    /** Les parties qui tiennent chaque machine prise : une, sauf pendant une rafale. */
    private final Map<Long, Integer> parties = new HashMap<>();

    /**
     * Null quand le joueur peut jouer sur cette machine ; {@link Refus#TOUR_EN_COURS} quand il a déjà une partie (ici ou
     * ailleurs), {@link Refus#OCCUPEE} quand la machine tourne pour un autre.
     */
    public Refus libre(UUID joueur, Machine machine) {
        FilPrincipal.verifier("verrous des parties");
        if (this.parJoueur.containsKey(joueur)) {
            return Refus.TOUR_EN_COURS;
        }
        if (this.parMachine.containsKey(machine.id())) {
            return Refus.OCCUPEE;
        }
        return null;
    }

    /**
     * Comme {@link #libre}, sauf que le joueur qui tient déjà cette machine peut y lâcher une bille de plus : null aussi pour
     * lui. Il a toujours {@link Refus#TOUR_EN_COURS} sur une autre machine, et un autre joueur {@link Refus#OCCUPEE} ici.
     */
    public Refus libreEnRafale(UUID joueur, Machine machine) {
        FilPrincipal.verifier("verrous des parties");
        return joueur.equals(this.parMachine.get(machine.id())) ? null : libre(joueur, machine);
    }

    /**
     * Prend la machine pour le joueur et la marque occupée.
     *
     * @throws IllegalStateException si le joueur ou la machine n'est pas libre
     */
    public void prendre(UUID joueur, Machine machine) {
        Refus refus = libre(joueur, machine);
        if (refus != null) {
            throw new IllegalStateException("verrou pris (" + refus + ") pour la machine " + machine.id());
        }
        this.parJoueur.put(joueur, machine.id());
        this.parMachine.put(machine.id(), joueur);
        this.parties.put(machine.id(), 1);
        machine.occupee(true);
    }

    /**
     * Comme {@link #prendre}, mais le joueur qui tient déjà la machine y ajoute une partie : la machine se libère quand toutes
     * ses parties ont rendu leur verrou.
     *
     * @throws IllegalStateException si le joueur tient une autre machine, ou la machine est tenue par un autre
     */
    public void prendreEnRafale(UUID joueur, Machine machine) {
        if (!joueur.equals(this.parMachine.get(machine.id()))) {
            prendre(joueur, machine);
            return;
        }
        FilPrincipal.verifier("verrous des parties");
        this.parties.merge(machine.id(), 1, Integer::sum);
    }

    /**
     * Rend une partie de la machine ; elle se libère avec la dernière. Sans effet si ce joueur ne la tenait pas (deux appels
     * de trop, ou le verrou d'un autre).
     */
    public void rendre(UUID joueur, Machine machine) {
        FilPrincipal.verifier("verrous des parties");
        if (!joueur.equals(this.parMachine.get(machine.id()))) {
            return;
        }
        int restantes = this.parties.merge(machine.id(), -1, Integer::sum);
        if (restantes <= 0) {
            this.parties.remove(machine.id());
            this.parMachine.remove(machine.id(), joueur);
            this.parJoueur.remove(joueur, machine.id());
            machine.occupee(false);
        }
    }

    /** Vrai pendant que le joueur a une partie en cours. */
    public boolean joue(UUID joueur) {
        FilPrincipal.verifier("verrous des parties");
        return this.parJoueur.containsKey(joueur);
    }

    /** Le nombre de parties qui tiennent cette machine en ce moment (les billes qui roulent) ; 0 quand elle est libre. */
    public int enCours(Machine machine) {
        FilPrincipal.verifier("verrous des parties");
        return this.parties.getOrDefault(machine.id(), 0);
    }

    /** Le joueur qui tient cette machine ; null quand elle est libre. */
    public UUID tenuePar(Machine machine) {
        FilPrincipal.verifier("verrous des parties");
        return this.parMachine.get(machine.id());
    }
}
