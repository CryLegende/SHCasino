package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.bdc.Animation;
import org.Cry_Legende.sHCasino.bdc.PontBdc;
import org.Cry_Legende.sHCasino.ile.AccesIle;
import org.Cry_Legende.sHCasino.ile.Role;
import org.Cry_Legende.sHCasino.machines.Jeu;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.menus.MenuGains;
import org.Cry_Legende.sHCasino.machines.Reperes;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.IllegalPluginAccessException;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Où va un clic sur un modèle du casino, une fois sur le fil du serveur : la situation est relue là (casino prêt, machine,
 * île, rôle du joueur, jeu), {@link Routage} décide, et l'action part. Un modèle posé au sol d'une île sans être une
 * machine le devient au clic de qui gère l'île ; une ligne laissée par un autre modèle au même bloc part. Le départ d'un
 * joueur oublie ses clics et ses derniers refus.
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
        if (machine != null && !machine.modele().equals(clic.modele()) && !machine.occupee()) {
            // la ligne d'un autre modèle, cassé pendant l'absence du casino et remplacé par celui-ci : elle part, et le
            // modèle cliqué est jugé à neuf
            this.plugin.retirerMachine(machine);
            machine = null;
        }
        if (pret && machine == null) {
            machine = adopter(joueur, clic);
        }
        Modele modele = machine == null ? null : this.plugin.modeles().get(machine.modele());
        Role role = modele == null ? null : this.plugin.acces().role(joueur, machine.ile()).orElse(null);
        // le jeu gardé sur la machine, le même que celui de son retrait (modeles.yml rechargé à chaud ne les sépare pas)
        Optional<Jeu> jeu = modele == null ? Optional.empty() : this.plugin.jeux().du(machine, modele.jeu());
        boolean membresJouent = membresJouent(modele, this.plugin.settings());
        Routage.Action action = Routage.decider(new Routage.Situation(pret, modele != null, role,
                machine != null && machine.ouverte(), jeu.isPresent(), clic.accroupi(), membresJouent));
        switch (action) {
            case INDISPONIBLE -> this.plugin.retours().refus(joueur, Refus.INDISPONIBLE, Map.of());
            case DECORATION -> Animation.decoration(clic.bloc(), clic.interaction(), e -> this.plugin.getLogger().log(Level.WARNING,
                    "animation de clic de " + clic.modele() + " pas jouée par BlockDisplayCreator (signalé une seule fois)", e));
            case MENU_PROPRIETAIRE -> this.plugin.ouvrirMenuProprietaire(joueur, machine);
            case REFUS_MEMBRE -> this.plugin.retours().refus(joueur, Refus.MEMBRE, Map.of());
            case JOUER -> jeu.orElseThrow().clic(joueur, machine, modele);
            case FICHE_GAINS -> {
                // jamais une partie : seulement la fiche des gains de la machine
                MenuGains fiche = MenuGains.de(this.plugin, machine, modele, jeu.orElseThrow().id());
                if (fiche == null) {
                    this.plugin.retours().refus(joueur, Refus.INDISPONIBLE, Map.of());
                } else {
                    this.plugin.sons().jouer(joueur, "navigation");
                    fiche.ouvrir(joueur);
                }
            }
        }
    }

    /**
     * Les membres de l'île jouent-ils sur leurs propres machines de ce modèle ? Seulement au Pile ou Face, quand
     * pile-ou-face.membres-jouent le permet : une machine à sous, une roulette ou une Cascade ne se joue jamais depuis son île.
     */
    static boolean membresJouent(Modele modele, org.Cry_Legende.sHCasino.Settings settings) {
        return modele != null && Modeles.PILE_OU_FACE.equals(modele.jeu()) && settings.pileOuFace().membresJouent();
    }

    /**
     * Un modèle du casino qui n'est pas une machine, cliqué par qui gère l'île où il est posé : posé au sol, il devient la
     * machine qu'il aurait dû être (posé pendant l'absence du casino, ou sa ligne perdue), et son menu s'ouvre ; au mur ou
     * au plafond, le joueur lit pourquoi ce n'est qu'une décoration. Rend la machine, ou null : pour tous les autres, ce
     * n'est qu'une décoration.
     */
    private Machine adopter(Player joueur, PontBdc.Clic clic) {
        PontBdc pont = this.plugin.pont();
        World monde = this.plugin.getServer().getWorld(clic.bloc().monde());
        if (pont == null || monde == null || !this.plugin.modeles().containsKey(clic.modele())) {
            return null;
        }
        Optional<AccesIle.Ile> ile = this.plugin.acces().ileA(PontBdc.lieu(monde, clic.bloc()));
        if (ile.isEmpty() || this.plugin.acces().role(joueur, ile.get().id()).orElse(Role.VISITEUR) != Role.GESTIONNAIRE) {
            return null;
        }
        // BDC ne donne pas toujours la face : sans elle, le modèle est pris pour posé au sol
        BlockFace face = Reperes.faceDAdoption(clic.face());
        if (!Reperes.auSol(face)) {
            this.plugin.retours().avertir(joueur, "sous-titres.pas-au-sol", Map.of());
            return null;
        }
        return pont.enregistrer(clic.modele(), clic.bloc(), face).orElse(null);
    }

    @EventHandler
    public void depart(PlayerQuitEvent evenement) {
        UUID joueur = evenement.getPlayer().getUniqueId();
        try {
            this.plugin.surLeFilDuServeur(() -> {
                this.plugin.retours().oublier(joueur);
                if (this.plugin.pret()) {
                    this.plugin.confirmations().oublier(joueur);
                }
            });
        } catch (IllegalPluginAccessException arret) {
            // le plugin s'arrête : ses confirmations partent avec lui
        }
    }
}
