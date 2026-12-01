package org.Cry_Legende.sHCasino.menus;

import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.caisse.Caisse;
import org.Cry_Legende.sHCasino.caisse.Caisses;
import org.Cry_Legende.sHCasino.caisse.Guichet;
import org.Cry_Legende.sHCasino.dialogues.DialogueMontant;
import org.Cry_Legende.sHCasino.ile.Role;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Registre;
import org.Cry_Legende.sHCasino.machines.Reglages;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.Cry_Legende.sHCasino.prix.PrixInvalide;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Le menu d'une machine pour qui la gère (le chef de l'île, ou un membre qui a le droit d'île « Gérer le casino ») : son
 * ouverture, sa mise, et la caisse de l'île. Un réglage qui change redessine le menu sans le fermer. Chaque clic revérifie
 * que le casino est prêt, que la machine est toujours posée et que le joueur la gère encore. Fil du serveur.
 */
public final class MenuProprietaire extends Menu {

    /** Disposition du menu (cases, objets), dans le dossier du plugin ; les textes sont dans messages.yml. */
    public static final String FICHIER = "menus/proprietaire.yml";
    /** Les boutons que le fichier doit écrire. */
    public static final List<String> BOUTONS = List.of("infos", "ouverture", "mise", "caisse", "fermer");

    private final SHCasino plugin;
    private final Machine machine;

    public MenuProprietaire(SHCasino plugin, Machine machine) {
        super(plugin.menuProprietaire().lignes(), plugin.messages().texte("menus.proprietaire.titre",
                Map.of("nom", nom(plugin, machine))));
        this.plugin = plugin;
        this.machine = machine;
        dessiner();
    }

    /** Le nom donné à la machine, sinon celui de son jeu (messages.yml, section noms). */
    static String nom(SHCasino plugin, Machine machine) {
        if (machine.nom() != null && !machine.nom().isBlank()) {
            return machine.nom();
        }
        return nomDuJeu(plugin, plugin.modeles().get(machine.modele()));
    }

    private static String nomDuJeu(SHCasino plugin, Modele modele) {
        Messages messages = plugin.messages();
        String nom = modele == null ? "" : messages.brut("noms." + modele.jeu(), Map.of());
        return nom.isEmpty() ? messages.brut("noms.machine", Map.of()) : nom;
    }

    /** Pose chaque bouton depuis l'état actuel : un réglage change, le menu se redessine sans se fermer. */
    private void dessiner() {
        ConfigMenu c = this.plugin.menuProprietaire();
        Messages t = this.plugin.messages();
        Map<String, String> v = variables();
        vider();
        ItemStack fond = objetSimple(c.fond(), Component.text(" "), List.of());
        for (int i = 0; i < c.lignes() * 9; i++) {
            poser(i, fond, null);
        }
        poser(c.caseDe("infos"), objetSimple(c.objet("infos", "objet"), t.texte("menus.proprietaire.infos.nom", v),
                t.lignes("menus.proprietaire.infos.description", v)), null);
        boolean ouverte = this.machine.ouverte();
        poser(c.caseDe("ouverture"), objetSimple(c.objet("ouverture", ouverte ? "objet-active" : "objet-eteint"),
                t.texte(ouverte ? "menus.proprietaire.ouverture.nom-ouverte" : "menus.proprietaire.ouverture.nom-fermee", v),
                t.lignes(ouverte ? "menus.proprietaire.ouverture.description-ouverte"
                        : "menus.proprietaire.ouverture.description-fermee", v)),
                e -> basculer((Player) e.getWhoClicked()));
        poser(c.caseDe("mise"), objetSimple(c.objet("mise", "objet"), t.texte("menus.proprietaire.mise.nom", v),
                t.lignes("menus.proprietaire.mise.description", v)),
                e -> changerMise((Player) e.getWhoClicked(), e.isRightClick()));
        poser(c.caseDe("caisse"), objetSimple(c.objet("caisse", "objet"), t.texte("menus.proprietaire.caisse.nom", v),
                t.lignes("menus.proprietaire.caisse.description", v)), e -> caisse((Player) e.getWhoClicked()));
        poser(c.caseDe("fermer"), objetSimple(c.objet("fermer", "objet"), t.texte("menus.proprietaire.fermer.nom", v), List.of()),
                e -> e.getWhoClicked().closeInventory());
    }

    /** Ce que les textes du menu et de la fenêtre de la caisse peuvent dire de la machine et de la caisse de son île. */
    private Map<String, String> variables() {
        Caisses caisses = this.plugin.caisses();
        Registre registre = this.plugin.registre();
        Caisse caisse = caisses == null ? null : caisses.existante(this.machine.ile()).orElse(null);
        return Map.of("nom", nom(this.plugin, this.machine),
                "jeu", nomDuJeu(this.plugin, this.plugin.modeles().get(this.machine.modele())),
                "mise", Prix.ecrire(this.machine.mise()),
                "solde", Prix.ecrire(caisse == null ? 0 : caisse.solde()),
                "disponible", Prix.ecrire(caisse == null ? 0 : caisse.disponible()),
                "ouvertes", String.valueOf(registre == null ? 0 : registre.ouvertes(this.machine.ile())),
                "max", String.valueOf(this.plugin.settings().maxOuvertesParIle()));
    }

    /** Chaque clic revérifie : casino prêt, machine toujours là, joueur toujours chef ou titulaire du droit CASINO. */
    private boolean gere(Player joueur) {
        if (this.plugin.pret() && !this.machine.retiree()
                && this.plugin.acces().role(joueur, this.machine.ile()).orElse(Role.VISITEUR) == Role.GESTIONNAIRE) {
            return true;
        }
        joueur.closeInventory();
        return false;
    }

    private void basculer(Player joueur) {
        if (!gere(joueur)) {
            return;
        }
        Modele modele = this.plugin.modeles().get(this.machine.modele());
        retour(joueur, this.plugin.reglages().basculer(this.machine, this.plugin.settings().maxOuvertesParIle(),
                modele != null && this.plugin.jeux().de(modele.jeu()).isPresent()));
    }

    private void changerMise(Player joueur, boolean precedente) {
        if (!gere(joueur)) {
            return;
        }
        retour(joueur, this.plugin.reglages().changerMise(this.machine, this.plugin.settings().mises(), precedente));
    }

    private void retour(Player joueur, Reglages.Issue issue) {
        if (issue.ok()) {
            this.plugin.sons().jouer(joueur, "clic");
            dessiner();
            return;
        }
        String cle = switch (issue.echec()) {
            case MAX_OUVERTES -> "erreur.max-ouvertes";
            case PARTIE_EN_COURS -> "erreur.partie-en-cours";
            case JEU_INDISPONIBLE -> "erreur.jeu-indisponible";
            case RETIREE -> null;
        };
        if (cle == null) {
            // la machine vient de disparaître sous la main du joueur : plus rien à régler, le menu se ferme
            joueur.closeInventory();
            return;
        }
        this.plugin.messages().envoyer(joueur, cle, Map.of("ouvertes", String.valueOf(issue.ouvertes()), "max", String.valueOf(issue.max())));
        this.plugin.sons().jouer(joueur, "refus");
    }

    private void caisse(Player joueur) {
        if (!gere(joueur)) {
            return;
        }
        this.plugin.sons().jouer(joueur, "navigation");
        joueur.closeInventory();
        this.plugin.dialogueMontant().ouvrir(joueur, this.plugin.messages().lignes("dialogue.caisse.titre", variables()),
                this::apresSaisie);
    }

    /** Fil du serveur, fenêtre fermée : le montant tapé, puis le guichet, puis le menu rouvert à jour. */
    private void apresSaisie(Player joueur, DialogueMontant.Saisie saisie) {
        if (!gere(joueur)) {
            return;
        }
        long montant;
        try {
            montant = Prix.lire(saisie.texte());
        } catch (PrixInvalide e) {
            this.plugin.messages().envoyer(joueur, e.cleMessage(), Map.of("saisie", saisie.texte()));
            this.plugin.sons().jouer(joueur, "refus");
            rouvrir(joueur);
            return;
        }
        Guichet.Issue issue;
        // le versement d'un retrait est rappelé après l'écriture en base, donc le plus souvent après le retour de retirer() ;
        // la suite attend les deux (ce qui est retiré, et si c'est versé) pour dire le montant vraiment retiré, plafonné ou non
        SuiteDeRetrait suite = new SuiteDeRetrait((verse, retire) -> this.plugin.messages().envoyer(joueur,
                verse ? "succes.retrait" : "alerte.retrait-garde", Map.of("montant", Prix.ecrire(retire))),
                e -> this.plugin.getLogger().log(Level.WARNING, "message de retrait de " + joueur.getName() + " pas envoyé", e));
        try {
            UUID id = joueur.getUniqueId();
            issue = saisie.sens() == DialogueMontant.Sens.DEPOT
                    ? this.plugin.guichet().deposer(id, this.machine.ile(), montant)
                    : this.plugin.guichet().retirer(id, this.machine.ile(), montant, suite);
        } catch (RuntimeException e) {
            this.plugin.getLogger().log(Level.WARNING, "caisse de l'île " + this.machine.ile() + " : opération de "
                    + joueur.getName() + " interrompue", e);
            this.plugin.messages().envoyer(joueur, "erreur.base", Map.of());
            this.plugin.sons().jouer(joueur, "refus");
            rouvrir(joueur);
            return;
        }
        if (!issue.ok()) {
            String cle = switch (issue.echec()) {
                case MONTANT_NUL -> "erreur.montant-nul";
                case SOLDE_JOUEUR -> "erreur.solde-joueur";
                case CAISSE_VIDE -> "erreur.caisse-vide";
                case ECRITURE -> "erreur.base";
                case ILE_FERMEE -> null;
            };
            if (cle == null) {
                // l'île n'existe plus : plus de caisse à remplir, le menu ne se rouvre pas
                joueur.closeInventory();
                return;
            }
            this.plugin.messages().envoyer(joueur, cle, Map.of("montant", Prix.ecrire(montant)));
            this.plugin.sons().jouer(joueur, "refus");
        } else if (saisie.sens() == DialogueMontant.Sens.DEPOT) {
            this.plugin.messages().envoyer(joueur, "succes.depot",
                    Map.of("montant", Prix.ecrire(issue.montant()), "solde", Prix.ecrire(issue.soldeCaisse())));
            this.plugin.sons().jouer(joueur, "validation");
        } else {
            if (issue.montant() < montant) {
                this.plugin.messages().envoyer(joueur, "alerte.retrait-plafonne", Map.of("montant", Prix.ecrire(issue.montant())));
            }
            suite.montant(issue.montant());
            this.plugin.sons().jouer(joueur, "validation");
        }
        rouvrir(joueur);
    }

    private void rouvrir(Player joueur) {
        if (gere(joueur)) {
            new MenuProprietaire(this.plugin, this.machine).ouvrir(joueur);
        }
    }
}
