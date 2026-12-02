package org.Cry_Legende.sHCasino.menus;

import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.boutique.AcheteurBukkit;
import org.Cry_Legende.sHCasino.boutique.Boutique;
import org.Cry_Legende.sHCasino.boutique.FicheBoutique;
import org.Cry_Legende.sHCasino.boutique.LimitesAchats;
import org.Cry_Legende.sHCasino.boutique.PrixBoutique;
import org.Cry_Legende.sHCasino.dialogues.DialogueChoix;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * La boutique du casino : une case par décoration du casino (nom, ce qu'elle est, prix en vert ou en rouge selon ce que le
 * joueur a), et en haut ce qui empêche ou permet d'acheter. Tout joueur l'ouvre depuis le menu d'une machine ou la fiche de ses
 * gains. Un clic sur une décoration ouvre une fenêtre de confirmation, qui montre le prix une dernière fois ; son bouton
 * « Acheter » revérifie tout avant de rien prendre. Un clic refusé dit pourquoi dans le chat, avec le son « refus ». Fil du
 * serveur.
 */
public final class MenuBoutique extends Menu {

    private final SHCasino plugin;
    private final Player joueur;
    private final Consumer<Player> retour;
    /** Les modèles vendus, dans l'ordre de modeles.yml, autant que le menu a de cases. */
    private final List<String> modeles;

    /**
     * @param retour ce que fait le bouton « Retour » : rouvrir le menu d'où le joueur vient
     */
    public MenuBoutique(SHCasino plugin, Player joueur, Consumer<Player> retour) {
        super(plugin.menuBoutique().menu().lignes(), plugin.messages().texte("menus.boutique.titre", Map.of()));
        this.plugin = plugin;
        this.joueur = joueur;
        this.retour = retour;
        List<String> tous = new ArrayList<>(plugin.modeles().keySet());
        this.modeles = tous.subList(0, Math.min(tous.size(), plugin.menuBoutique().casesArticles().size()));
        dessiner();
    }

    private void dessiner() {
        Messages t = this.plugin.messages();
        ConfigBoutique c = this.plugin.menuBoutique();
        Boutique boutique = this.plugin.boutique();
        vider();
        ItemStack fond = objetSimple(c.menu().fond(), Component.text(" "), List.of());
        for (int i = 0; i < c.menu().lignes() * 9; i++) {
            poser(i, fond, null);
        }
        AcheteurBukkit acheteur = new AcheteurBukkit(this.plugin, this.joueur);
        poser(c.menu().caseDe("entete"), objetSimple(c.menu().objet("entete", "objet"), t.texte("menus.boutique.entete.nom", Map.of()),
                entete(boutique, acheteur)), null);
        PrixBoutique prix = boutique.reglages().prix();
        PrixBoutique.Possession possession = boutique.possession(acheteur);
        for (int i = 0; i < this.modeles.size(); i++) {
            String modele = this.modeles.get(i);
            ItemStack article = objetSimple(c.objetDe(modele), t.texte("menus.boutique.article.nom",
                    Map.of("nom", FicheBoutique.nom(t, modele))), FicheBoutique.article(t, modele, prix, possession));
            poser(c.casesArticles().get(i), article, e -> cliquer(modele));
        }
        poser(c.menu().caseDe("retour"), objetSimple(c.menu().objet("retour", "objet"), t.texte("menus.boutique.retour.nom", Map.of()),
                List.of()), e -> {
            this.plugin.sons().jouer(this.joueur, "navigation");
            this.retour.accept(this.joueur);
        });
        poser(c.menu().caseDe("fermer"), objetSimple(c.menu().objet("fermer", "objet"), t.texte("menus.boutique.fermer.nom", Map.of()),
                List.of()), e -> e.getWhoClicked().closeInventory());
    }

    /** L'en-tête : ce qu'est la boutique, la limite, puis ce qui permet ou empêche d'acheter pour ce joueur maintenant. */
    private List<Component> entete(Boutique boutique, AcheteurBukkit acheteur) {
        Messages t = this.plugin.messages();
        List<Component> lignes = new ArrayList<>(t.lignes("menus.boutique.entete.description", Map.of()));
        LimitesAchats.Fenetre fenetre = boutique.reglages().limite();
        String periode = FicheBoutique.delai(t, fenetre.dureeMs());
        if (fenetre.parJoueur() > 0) {
            lignes.add(t.texte("menus.boutique.entete.limite-joueur", Map.of("n", String.valueOf(fenetre.parJoueur()), "periode", periode)));
        }
        if (fenetre.parIle() > 0) {
            lignes.add(t.texte("menus.boutique.entete.limite-ile", Map.of("n", String.valueOf(fenetre.parIle()), "periode", periode)));
        }
        if (this.modeles.isEmpty()) {
            return lignes;
        }
        lignes.add(Component.empty());
        Boutique.Issue issue = boutique.verifier(acheteur, this.modeles.get(0));
        Component statut = FicheBoutique.refus(t, issue, System.currentTimeMillis(), fenetre.dureeMs());
        lignes.add(statut != null ? statut : t.texte("menus.boutique.statut-ok", Map.of()));
        return lignes;
    }

    /** Clic sur une décoration : un refus se dit tout de suite, sinon la fenêtre de confirmation s'ouvre. */
    private void cliquer(String modele) {
        Boutique boutique = this.plugin.boutique();
        if (boutique == null) {
            this.plugin.retours().avertir(this.joueur, "sous-titres.machine-retiree", Map.of());
            return;
        }
        Boutique.Issue issue = boutique.verifier(new AcheteurBukkit(this.plugin, this.joueur), modele);
        if (!issue.ok()) {
            refuser(boutique, issue);
            dessiner();
            return;
        }
        this.plugin.sons().jouer(this.joueur, "navigation");
        Messages t = this.plugin.messages();
        PrixBoutique prix = boutique.reglages().prix();
        Map<String, String> v = Map.of("nom", FicheBoutique.nom(t, modele));
        List<Component> lignes = new ArrayList<>(t.lignes("dialogue.boutique.titre", v));
        lignes.addAll(FicheBoutique.prix(t, prix, boutique.possession(new AcheteurBukkit(this.plugin, this.joueur))));
        lignes.addAll(t.lignes("dialogue.boutique.pied", v));
        this.joueur.closeInventory();
        this.plugin.dialogueChoix().ouvrir(this.joueur, lignes, List.of(new DialogueChoix.Bouton(
                t.texte("dialogue.boutique.acheter", Map.of()), acheteur -> acheter(acheteur, modele))),
                t.texte("dialogue.boutique.annuler", Map.of()));
    }

    /** Bouton « Acheter » de la confirmation : tout est revérifié, puis payé, ou rien. */
    private void acheter(Player acheteur, String modele) {
        Boutique boutique = this.plugin.boutique();
        if (boutique == null) {
            this.plugin.dialogueChoix().fermer(acheteur);
            return;
        }
        Boutique.Issue issue = boutique.acheter(new AcheteurBukkit(this.plugin, acheteur), modele);
        this.plugin.dialogueChoix().fermer(acheteur);
        if (!issue.ok()) {
            refuser(boutique, issue);
            return;
        }
        this.plugin.sons().jouer(acheteur, "validation");
        this.plugin.messages().envoyer(acheteur, "succes.boutique-achat", Map.of("nom", FicheBoutique.nom(this.plugin.messages(), modele)));
        if (this.plugin.accueil() != null) {
            this.plugin.accueil().apresAchat(acheteur);
        }
    }

    /** Le refus dans le chat, avec le son « refus ». */
    private void refuser(Boutique boutique, Boutique.Issue issue) {
        Messages t = this.plugin.messages();
        t.envoyer(this.joueur, FicheBoutique.cle(t, issue), FicheBoutique.variables(t, issue, System.currentTimeMillis(),
                boutique.reglages().limite().dureeMs()));
        this.plugin.sons().jouer(this.joueur, "refus");
    }
}
