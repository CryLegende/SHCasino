package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.machines.Machine;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Une partie à la fois par machine et par joueur (toutes machines confondues). Le verrou se prend quand l'argent commence
 * à bouger et se rend à la fin de l'animation, ou tout de suite si la partie est refusée ou annulée en route. Ne sert que
 * sur le fil du serveur ; les fils des régions lisent {@link Machine#occupee()}, que le verrou tient à jour.
 */
public final class Verrous {

    private final Map<UUID, Long> parJoueur = new HashMap<>();
    private final Map<Long, UUID> parMachine = new HashMap<>();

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
        machine.occupee(true);
    }

    /** Rend la machine ; sans effet si ce joueur ne la tenait pas (deux appels, ou le verrou d'un autre). */
    public void rendre(UUID joueur, Machine machine) {
        FilPrincipal.verifier("verrous des parties");
        if (this.parMachine.remove(machine.id(), joueur)) {
            this.parJoueur.remove(joueur, machine.id());
            machine.occupee(false);
        }
    }

    /** Vrai pendant que le joueur a une partie en cours. */
    public boolean joue(UUID joueur) {
        FilPrincipal.verifier("verrous des parties");
        return this.parJoueur.containsKey(joueur);
    }
}
