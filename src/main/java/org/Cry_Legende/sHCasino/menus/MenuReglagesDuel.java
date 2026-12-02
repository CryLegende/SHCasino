package org.Cry_Legende.sHCasino.menus;

import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.duel.Duels;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Reglages;
import org.Cry_Legende.sHCasino.parties.JeuMachineASous;
import org.Cry_Legende.sHCasino.parties.JeuPileOuFace;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.IllegalPluginAccessException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Le menu de qui gère une table de Pile ou Face, ouvert depuis le menu de la table : un interrupteur par mise de
 * pile-ou-face.mises (vert « ACTIVÉ » ou rouge « ÉTEINT », il change de couleur à sa place quand on clique) et la commission
 * prise sur chaque duel (clic gauche la suivante, clic droit la précédente). Un réglage vaut pour le duel suivant : un duel
 * ouvert garde ce qu'il a pris à son ouverture. Un réglage refusé dit sa raison sur le bouton cliqué, jusqu'au clic suivant.
 * Chaque clic revérifie que le casino est prêt, que la table est posée et que le joueur la gère encore. Fil du serveur.
 */
public final class MenuReglagesDuel extends Menu {

    private final SHCasino plugin;
    private final Machine table;
    /** Le bouton dont le dernier clic a été refusé, et la raison qu'il montre jusqu'au clic suivant ; null sinon. */
    private String boutonRefuse;
    private Component raison;
    /** Nombre de fois que le menu a été dessiné : dit si un clic l'a déjà redessiné. */
    private int dessins;

    public MenuReglagesDuel(SHCasino plugin, Machine table) {
        super(plugin.menuPileOuFace().reglages().lignes(), plugin.messages().texte("menus.reglages-pile-ou-face.titre",
                Map.of("nom", MenuProprietaire.nom(plugin, table))));
        this.plugin = plugin;
        this.table = table;
        dessiner();
    }

    /**
     * Pure : les variables du bouton de la commission, « 5 % » avec l'espace insécable. {@code part} est ce que garde la
     * caisse de l'île de chaque pot, la commission moins la taxe du serveur de chacune des deux mises.
     */
    static Map<String, String> variablesCommission(int commission, BigDecimal taxePourcent) {
        // la taxe de chaque mise, prise sur la mise, pèse la même part du pot : la part de la caisse est la commission moins la taxe
        BigDecimal part = BigDecimal.valueOf(commission).subtract(taxePourcent).max(BigDecimal.ZERO);
        return Map.of("commission", Duels.pourcent(commission), "part", pourcent(part), "taxe", pourcent(taxePourcent));
    }

    /** « 3 % » : un nombre sans zéros inutiles, l'espace insécable, le signe. */
    private static String pourcent(BigDecimal valeur) {
        return valeur.stripTrailingZeros().toPlainString() + "\u00A0%";
    }

    private void dessiner() {
        this.dessins++;
        ConfigPileOuFace config = this.plugin.menuPileOuFace();
        ConfigMenu c = config.reglages();
        Messages t = this.plugin.messages();
        Settings.PileOuFace duel = this.plugin.settings().pileOuFace();
        vider();
        ItemStack fond = objetSimple(c.fond(), Component.text(" "), List.of());
        for (int i = 0; i < c.lignes() * 9; i++) {
            poser(i, fond, null);
        }
        Map<String, String> nom = Map.of("nom", MenuProprietaire.nom(this.plugin, this.table));
        poser(c.caseDe("entete"), objetSimple(c.objet("entete", "objet"), t.texte("menus.reglages-pile-ou-face.entete.nom", nom),
                t.lignes("menus.reglages-pile-ou-face.entete.description", nom)), null);
        List<Long> permises = JeuPileOuFace.misesPermises(this.table, duel);
        for (int i = 0; i < duel.mises().size() && i < config.casesReglages().size(); i++) {
            long mise = duel.mises().get(i);
            boolean active = permises.contains(mise);
            Map<String, String> v = Map.of("mise", Prix.ecrire(mise));
            String cle = active ? "activee" : "eteinte";
            poser(config.casesReglages().get(i), objetSimple(active ? config.objetActive() : config.objetEteint(),
                    t.texte("menus.reglages-pile-ou-face.mise.nom-" + cle, v),
                    avecRaison("mise-" + mise, t.lignes("menus.reglages-pile-ou-face.mise.description-" + cle, v))),
                    e -> basculerMise((Player) e.getWhoClicked(), mise));
        }
        int commission = JeuPileOuFace.commission(this.table, duel);
        poser(c.caseDe("commission"), objetSimple(c.objet("commission", "objet"),
                t.texte("menus.reglages-pile-ou-face.commission.nom", variablesCommission(commission, this.plugin.settings().taxePourcent())),
                avecRaison("commission", t.lignes("menus.reglages-pile-ou-face.commission.description",
                        variablesCommission(commission, this.plugin.settings().taxePourcent())))),
                e -> changerCommission((Player) e.getWhoClicked(), e.isRightClick()));
        boolean caisse = JeuPileOuFace.contreCaisseActif(this.table, duel);
        Map<String, String> paie = Map.of("paie", JeuMachineASous.multiplicateur(duel.contreCaisse().paieCentiemes()));
        poser(c.caseDe("contre-caisse"), objetSimple(c.objet("contre-caisse", caisse ? "objet-active" : "objet-eteint"),
                t.texte(caisse ? "menus.reglages-pile-ou-face.contre-caisse.nom-active" : "menus.reglages-pile-ou-face.contre-caisse.nom-eteinte", paie),
                avecRaison("contre-caisse", t.lignes(caisse ? "menus.reglages-pile-ou-face.contre-caisse.description-active"
                        : "menus.reglages-pile-ou-face.contre-caisse.description-eteinte", paie))),
                e -> basculerCaisse((Player) e.getWhoClicked(), caisse));
        poser(c.caseDe("retour"), objetSimple(c.objet("retour", "objet"), t.texte("menus.reglages-pile-ou-face.retour.nom", Map.of()),
                List.of()), e -> retourAuMenu((Player) e.getWhoClicked()));
        poser(c.caseDe("fermer"), objetSimple(c.objet("fermer", "objet"), t.texte("menus.reglages-pile-ou-face.fermer.nom", Map.of()),
                List.of()), e -> e.getWhoClicked().closeInventory());
    }

    private List<Component> avecRaison(String bouton, List<Component> lignes) {
        if (this.raison == null || !bouton.equals(this.boutonRefuse)) {
            return lignes;
        }
        List<Component> toutes = new ArrayList<>(lignes.size() + 1);
        toutes.add(this.raison);
        toutes.addAll(lignes);
        return toutes;
    }

    // --- clics ---------------------------------------------------------------------------------------------------------

    @Override
    void clicEnHaut(InventoryClickEvent evenement) {
        surLeFil(evenement, () -> super.clicEnHaut(evenement));
    }

    @Override
    protected void clicEnBas(InventoryClickEvent evenement) {
        surLeFil(evenement, () -> { });
    }

    /** Le clic passe sur le fil du serveur avant de toucher à quoi que ce soit (il arrive parfois sur le fil d'une région). */
    private void surLeFil(InventoryClickEvent evenement, Runnable bouton) {
        if (!(evenement.getWhoClicked() instanceof Player cliqueur)) {
            return;
        }
        try {
            this.plugin.surLeFilDuServeur(() -> apresClic(cliqueur, bouton));
        } catch (IllegalPluginAccessException arret) {
            // le plugin s'arrête : ses menus se ferment, le clic ne compte pas
        }
    }

    /** Un clic efface la raison du dernier refus ; s'il ne redessine pas le menu lui-même, le menu se redessine sans elle. */
    private void apresClic(Player cliqueur, Runnable bouton) {
        if (cliqueur.getOpenInventory().getTopInventory().getHolder(false) != this) {
            return;
        }
        boolean affichee = this.raison != null;
        this.raison = null;
        this.boutonRefuse = null;
        int avant = this.dessins;
        bouton.run();
        if (affichee && this.dessins == avant
                && cliqueur.getOpenInventory().getTopInventory().getHolder(false) == this) {
            dessiner();
        }
    }

    private void basculerMise(Player joueur, long mise) {
        if (!MenuProprietaire.gere(this.plugin, this.table, joueur)) {
            return;
        }
        retour(joueur, "mise-" + mise, this.plugin.reglages().basculerMise(this.table, mise, this.plugin.settings().pileOuFace().mises()));
    }

    private void basculerCaisse(Player joueur, boolean actif) {
        if (!MenuProprietaire.gere(this.plugin, this.table, joueur)) {
            return;
        }
        retour(joueur, "contre-caisse", this.plugin.reglages().basculerOption(this.table, JeuPileOuFace.OPTION_CAISSE, actif));
    }

    private void changerCommission(Player joueur, boolean precedente) {
        if (!MenuProprietaire.gere(this.plugin, this.table, joueur)) {
            return;
        }
        retour(joueur, "commission", this.plugin.reglages().changerCommission(this.table,
                this.plugin.settings().pileOuFace().commissions(), precedente));
    }

    /** Un réglage fait redessine le menu à sa place ; un réglage refusé montre sa raison sur le bouton cliqué, avec le son « refus ». */
    private void retour(Player joueur, String bouton, Reglages.Issue issue) {
        if (issue.ok()) {
            this.plugin.sons().jouer(joueur, "clic");
            dessiner();
            return;
        }
        String cle = switch (issue.echec()) {
            case PARTIE_EN_COURS -> "erreur.partie-en-cours";
            case DERNIERE_MISE -> "erreur.derniere-mise";
            case MAX_OUVERTES -> "erreur.max-ouvertes";
            case JEU_INDISPONIBLE -> "erreur.jeu-indisponible";
            case RETIREE -> null;
        };
        if (cle == null) {
            // la table vient de disparaître sous la main du joueur : plus rien à régler, le menu se ferme
            MenuProprietaire.gere(this.plugin, this.table, joueur);
            return;
        }
        this.boutonRefuse = bouton;
        this.raison = this.plugin.messages().texte(cle, Map.of());
        dessiner();
        this.plugin.sons().jouer(joueur, "refus");
    }

    /** Retour au menu de la table. */
    private void retourAuMenu(Player joueur) {
        if (!MenuProprietaire.gere(this.plugin, this.table, joueur)) {
            return;
        }
        this.plugin.sons().jouer(joueur, "navigation");
        new MenuProprietaire(this.plugin, this.table).ouvrir(joueur);
    }
}
