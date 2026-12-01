package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.bdc.Animation;
import org.Cry_Legende.sHCasino.bdc.PontBdc;
import org.Cry_Legende.sHCasino.ile.Role;
import org.Cry_Legende.sHCasino.machines.Jeu;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.IllegalPluginAccessException;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Où va un clic sur un modèle du casino, une fois sur le fil du serveur : la situation est relue là (casino prêt, machine,
 * île, rôle du joueur, jeu), {@link Routage} décide, et l'action part. Le départ d'un joueur oublie ses clics.
 */
public final class Aiguillage implements Listener {

    private final SHCasino plugin;

    public Aiguillage(SHCasino plugin) {
        this.plugin = plugin;
    }

    /** Fil du serveur. */
    public void clic(PontBdc.Clic clic) {
        FilPrincipal.verifier("clic sur une machine");
        Player joueur = this.plugin.getServer().getPlayer(clic.joueur());
        if (joueur == null) {
            return;
        }
        boolean pret = this.plugin.pret();
        Machine machine = pret ? this.plugin.registre().a(clic.bloc()).orElse(null) : null;
        Modele modele = machine == null ? null : this.plugin.modeles().get(machine.modele());
        Role role = modele == null ? null : this.plugin.acces().role(joueur, machine.ile()).orElse(null);
        Optional<Jeu> jeu = modele == null ? Optional.empty() : this.plugin.jeux().de(modele.jeu());
        Routage.Action action = Routage.decider(new Routage.Situation(pret, modele != null, role,
                machine != null && machine.ouverte(), jeu.isPresent(), clic.accroupi()));
        switch (action) {
            case INDISPONIBLE -> this.plugin.retours().refus(joueur, Refus.INDISPONIBLE, Map.of());
            case DECORATION -> Animation.decoration(clic.bloc(), clic.interaction());
            case MENU_PROPRIETAIRE -> this.plugin.ouvrirMenuProprietaire(joueur, machine);
            case REFUS_MEMBRE -> this.plugin.retours().refus(joueur, Refus.MEMBRE, Map.of());
            case JOUER -> jeu.orElseThrow().clic(joueur, machine, modele);
            case FICHE_GAINS -> {
                // la fiche des gains viendra avec les menus de suivi ; jamais une partie
            }
        }
    }

    @EventHandler
    public void depart(PlayerQuitEvent evenement) {
        UUID joueur = evenement.getPlayer().getUniqueId();
        try {
            this.plugin.surLeFilDuServeur(() -> {
                if (this.plugin.pret()) {
                    this.plugin.confirmations().oublier(joueur);
                }
            });
        } catch (IllegalPluginAccessException arret) {
            // le plugin s'arrête : ses confirmations partent avec lui
        }
    }
}
