package org.Cry_Legende.sHCasino.menus;

import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.parties.JeuCascade;
import org.Cry_Legende.sHCasino.parties.JeuMachineASous;
import org.Cry_Legende.sHCasino.parties.JeuRoulette;
import org.Cry_Legende.sHCasino.parties.Refus;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Map;

/**
 * La fiche des gains d'une machine, d'une roulette ou d'une table de Pile ou Face, pour qui la regarde : ce que rend le jeu,
 * chaque ligne de gain avec sa chance, et les derniers gains de la machine. Ouverte d'un clic droit accroupi ; ne change
 * rien, seuls les boutons de page et de fermeture répondent. Fil du serveur.
 */
public final class MenuGains extends Menu {

    private final SHCasino plugin;
    private final Machine machine;
    private final ConfigGains config;
    private final FicheGains.Fiche fiche;
    private final String jeu;
    private int page;

    private MenuGains(SHCasino plugin, Machine machine, FicheGains.Fiche fiche, String jeu) {
        super(plugin.menuGains().menu().lignes(), plugin.messages().texte("menus.gains.titre",
                Map.of("nom", MenuProprietaire.nom(plugin, machine))));
        this.plugin = plugin;
        this.machine = machine;
        this.config = plugin.menuGains();
        this.fiche = fiche;
        this.jeu = jeu;
        dessiner();
    }

    /**
     * La fiche de cette machine, ou null quand son jeu n'a rien à montrer (profil introuvable).
     *
     * @param jeu l'identifiant du jeu qui fait tourner la machine ({@link Modeles#MACHINE_A_SOUS}…)
     */
    public static MenuGains de(SHCasino plugin, Machine machine, Modele modele, String jeu) {
        Messages messages = plugin.messages();
        FicheGains.Fiche fiche = null;
        if (Modeles.MACHINE_A_SOUS.equals(jeu)) {
            var profil = JeuMachineASous.profil(plugin.profilsSous(), machine.profil(), plugin.settings().profilSousParDefaut());
            fiche = profil == null ? null : FicheGains.sous(messages, profil);
        } else if (Modeles.ROULETTE.equals(jeu)) {
            var profil = JeuRoulette.profil(plugin.profilsRoulette(), modele, machine.profil(),
                    plugin.settings().profilRouletteParDefaut());
            fiche = profil == null ? null : FicheGains.roulette(messages, profil);
        } else if (Modeles.PILE_OU_FACE.equals(jeu)) {
            fiche = FicheGains.duel(messages, plugin.settings(), machine);
        } else if (Modeles.CASCADE.equals(jeu)) {
            var profil = JeuCascade.profil(plugin.profilsCascade(), machine.profil(), plugin.settings().profilCascadeParDefaut());
            fiche = profil == null ? null : FicheGains.cascade(messages, profil,
                    plugin.menuGains().objetsCascade().stream().map(Enum::name).toList());
        }
        return fiche == null ? null : new MenuGains(plugin, machine, fiche, jeu);
    }

    private int pages() {
        int parPage = this.config.casesLignes().size();
        return Math.max(1, (this.fiche.entrees().size() + parPage - 1) / parPage);
    }

    private void dessiner() {
        Messages t = this.plugin.messages();
        ConfigMenu c = this.config.menu();
        vider();
        ItemStack fond = objetSimple(c.fond(), Component.text(" "), List.of());
        for (int i = 0; i < c.lignes() * 9; i++) {
            poser(i, fond, null);
        }
        poser(c.caseDe("entete"), objetSimple(c.objet("entete", "objet"), this.fiche.nom(), this.fiche.description()), null);
        List<FicheGains.Entree> entrees = this.fiche.entrees();
        List<Integer> cases = this.config.casesLignes();
        for (int i = 0; i < cases.size(); i++) {
            int index = this.page * cases.size() + i;
            if (index >= entrees.size()) {
                break;
            }
            FicheGains.Entree entree = entrees.get(index);
            poser(cases.get(i), objetSimple(materiau(entree), entree.nom(), entree.description()), null);
        }
        poser(c.caseDe("dernieres"), objetSimple(c.objet("dernieres", "objet"), t.texte("menus.gains.dernieres.nom", Map.of()),
                FicheGains.dernieres(t, this.plugin.gagnants().derniers(this.machine.id()), System.currentTimeMillis())), null);
        if (this.page > 0) {
            poser(c.caseDe("precedent"), objetSimple(c.objet("precedent", "objet"), t.texte("menus.gains.precedent.nom",
                    Map.of("page", String.valueOf(this.page), "pages", String.valueOf(pages()))), List.of()), e -> aller(e, -1));
        }
        if (this.page < pages() - 1) {
            poser(c.caseDe("suivant"), objetSimple(c.objet("suivant", "objet"), t.texte("menus.gains.suivant.nom",
                    Map.of("page", String.valueOf(this.page + 2), "pages", String.valueOf(pages()))), List.of()), e -> aller(e, 1));
        }
        poser(c.caseDe("boutique"), objetSimple(c.objet("boutique", "objet"), t.texte("menus.gains.boutique.nom", Map.of()),
                t.lignes("menus.gains.boutique.description", Map.of())), e -> boutique((Player) e.getWhoClicked()));
        poser(c.caseDe("fermer"), objetSimple(c.objet("fermer", "objet"), t.texte("menus.gains.fermer.nom", Map.of()), List.of()),
                e -> e.getWhoClicked().closeInventory());
    }

    /** Clic sur « Boutique du casino » : la boutique, dont le bouton retour rouvre cette fiche. */
    private void boutique(Player joueur) {
        if (this.plugin.boutique() == null) {
            this.plugin.retours().avertir(joueur, Refus.INDISPONIBLE.cle(), Map.of());
            return;
        }
        this.plugin.sons().jouer(joueur, "navigation");
        new MenuBoutique(this.plugin, joueur, this::rouvrir).ouvrir(joueur);
    }

    /** Rouvre la fiche des gains de la machine (retour de la boutique) ; rien quand la machine n'existe plus. */
    private void rouvrir(Player joueur) {
        if (this.plugin.pret() && !this.machine.retiree()) {
            MenuGains fiche = de(this.plugin, this.machine, this.plugin.modeles().get(this.machine.modele()), this.jeu);
            if (fiche != null) {
                fiche.ouvrir(joueur);
            }
        }
    }

    private void aller(org.bukkit.event.inventory.InventoryClickEvent evenement, int sens) {
        this.page = Math.max(0, Math.min(pages() - 1, this.page + sens));
        this.plugin.sons().jouer((Player) evenement.getWhoClicked(), "clic");
        dessiner();
    }

    /** L'objet d'une entrée : celui de son symbole (une barrière s'il est inconnu), sinon celui du jeu dans gains.yml. */
    private Material materiau(FicheGains.Entree entree) {
        if (entree.objet() != null) {
            Material symbole = Material.matchMaterial(entree.objet());
            return symbole == null || symbole == Material.AIR ? Material.BARRIER : symbole;
        }
        return Modeles.PILE_OU_FACE.equals(this.jeu) ? this.config.objetDuel() : this.config.objetRoulette();
    }
}
